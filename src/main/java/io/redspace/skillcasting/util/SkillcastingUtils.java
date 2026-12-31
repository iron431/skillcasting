package io.redspace.skillcasting.util;

import dev.ryanhcode.sable.companion.SableCompanion;
import io.redspace.skillcasting.skill.AbstractSkill;
import io.redspace.skillcasting.cast.CastContext;
import io.redspace.skillcasting.cast.ActiveCast;
import io.redspace.skillcasting.cast.CastSource;
import io.redspace.skillcasting.cast.PositionAnchor;
import io.redspace.skillcasting.cast.PreventDismount;
import io.redspace.skillcasting.component.TargetedEntitiesData;
import io.redspace.skillcasting.container.ISkillContainer;
import io.redspace.skillcasting.registry.SkillcastingComponentTypes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.entity.PartEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

public final class SkillcastingUtils {

    private static final List<AABB> CONE_LAYER_TEMPLATES = List.of(
            new AABB(0, 0, 0, 1, 1, 1),
            new AABB(0, 0, 0, 2.5, 1.5, 2.5),
            new AABB(0, 0, 0, 3.5, 2, 3.5),
            new AABB(0, 0, 0, 4.5, 3, 4.5)
    );

    private static final float CONE_HALF_ANGLE = 20 * Mth.DEG_TO_RAD;

    public static List<AABB> buildConeHitboxes(Vec3 origin, Vec3 direction) {
        List<AABB> coneColliders = new ArrayList<>(CONE_LAYER_TEMPLATES.size());
        for (AABB template : CONE_LAYER_TEMPLATES) {
            coneColliders.add(new AABB(template.minX, template.minY, template.minZ, template.maxX, template.maxY, template.maxZ));
        }
        for (int i = 0; i < coneColliders.size(); i++) {
            AABB collider = coneColliders.get(i);
            double distance = 1 + (i * collider.getXsize() / 2);
            Vec3 position = origin.add(direction.scale(distance));
            position = position.subtract(collider.getXsize() / 2, 0, collider.getZsize() / 2);
            coneColliders.set(i, collider.move(position));
        }
        return coneColliders;
    }

    public static Set<Entity> collectConeTargets(Level level, @Nullable Entity caster, Vec3 origin, Vec3 direction, float range, Predicate<Entity> filter) {
        return collectConeTargets(level, caster, origin, origin, direction, range, filter);
    }

    private static Set<Entity> collectConeTargets(Level level, @Nullable Entity caster, Vec3 origin, Vec3 sightOrigin, Vec3 direction, float range, Predicate<Entity> filter) {
        float radius = range / 2;
        Vec3 end = origin.add(direction.scale(range));
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 right;
        if (Math.abs(up.dot(direction)) > .99) {
            up = new Vec3(1, 0, 0);
            right = new Vec3(0, 0, 1);
        } else {
            right = direction.cross(up).normalize();
            up = right.cross(direction).normalize();
        }
        AABB box = new AABB(end, origin)
                .expandTowards(up.scale(radius))
                .expandTowards(up.scale(-radius))
                .expandTowards(right.scale(radius))
                .expandTowards(right.scale(-radius))
                .inflate(1);
        List<? extends Entity> entities = level.getEntities(caster, box, filter);
        HashSet<Entity> set = new HashSet<>();
        for (Entity e : entities) {
            if (touchesCone(e.getBoundingBox(), origin, direction, range) &&
                    SkillcastingUtils.hasLineOfSight(level, sightOrigin, e.getBoundingBox().getCenter(), true)
            ) {
                set.add(e);
            }
        }
        return set;
    }

    private static boolean touchesCone(AABB box, Vec3 origin, Vec3 direction, float range) {
        float stepLength = 0.25f;
        for (float distance = 0; distance <= range; distance += stepLength) {
            Vec3 axisPoint = origin.add(direction.scale(distance));
            Vec3 nearestInBox = new Vec3(
                    Mth.clamp(axisPoint.x, box.minX, box.maxX),
                    Mth.clamp(axisPoint.y, box.minY, box.maxY),
                    Mth.clamp(axisPoint.z, box.minZ, box.maxZ));
            if (isInCone(nearestInBox, origin, direction, range)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isInCone(Vec3 point, Vec3 origin, Vec3 direction, float range) {
        if (point.subtract(origin).dot(direction) < 0) {
            return false;
        }
        // the tip is a block behind the origin, so the cone already has width where it starts
        Vec3 delta = point.subtract(origin.subtract(direction));
        return delta.lengthSqr() <= (range + 1) * (range + 1) &&
                delta.normalize().dot(direction) >= Mth.cos(CONE_HALF_ANGLE);
    }

    public static Set<Entity> collectConeTargets(CastContext castContext, Predicate<Entity> filter) {
        return collectConeTargets(
                castContext.level(),
                castContext.entityOwner(),
                castContext.position(PositionAnchor.CASTING_POSITION_CENTER),
                // the center of a block caster is inside its own collision
                castContext.position(PositionAnchor.CASTING_POSITION),
                castContext.direction(),
                castContext.getOrDefault(SkillcastingComponentTypes.CAST_RANGE, 7.75f),
                filter
        );
    }

    public static boolean isSameItemSameComponentsIgnoreDurability(ItemStack a, ItemStack b) {
        ItemStack left = a.copy();
        ItemStack right = b.copy();
        left.remove(DataComponents.DAMAGE);
        right.remove(DataComponents.DAMAGE);
        return ItemStack.isSameItemSameComponents(left, right);
    }

    public static boolean shouldCancelCastOnEquipmentChange(
            ActiveCast activeCast,
            ItemStack from,
            ItemStack to,
            EquipmentSlot changedSlot) {
        if (activeCast == null) {
            return false;
        }
        CastSource castSource = activeCast.context().getOrNull(SkillcastingComponentTypes.CAST_SOURCE);
        boolean isChangingActiveCast = castSource != null && castSource.equipmentSlot().equals(changedSlot.getName());
        if (!isChangingActiveCast) {
            return false;
        }
        return !SkillcastingUtils.isSameItemSameComponentsIgnoreDurability(from, to) || from.getCount() != to.getCount();
    }

    public static @Nullable Entity getTargetedEntity(ServerLevel level, CastContext castContext) {
        return castContext.find(SkillcastingComponentTypes.TARGETED_ENTITIES)
                .map(data -> data.getFirstEntityTarget(level))
                .orElse(null);
    }

    public static Optional<Vec3> getTargetedEntityPosition(ServerLevel level, CastContext castContext) {
        return Optional.ofNullable(getTargetedEntity(level, castContext)).map(Entity::position);
    }

    public static @Nullable LivingEntity getTargetedLivingEntity(ServerLevel level, CastContext castContext) {
        return castContext.find(SkillcastingComponentTypes.TARGETED_ENTITIES)
                .map(data -> data.getFirstLivingEntityTarget(level))
                .orElse(null);
    }

    /**
     * Raycasts out from the cast context's casting position, and sets {@link SkillcastingComponentTypes#TARGETED_ENTITIES} to the first Living Entity hit
     *
     * @return <code>true</code> if a Living Entity is hit
     */
    public static boolean preCastTargetHelper(CastContext castContext, float aimAssist) {
        return preCastTargetHelper(castContext, castContext.getOrDefault(SkillcastingComponentTypes.CAST_RANGE, 0f), aimAssist);
    }

    /**
     * Raycasts out from the cast context's casting position, and sets {@link SkillcastingComponentTypes#TARGETED_ENTITIES} to the first Living Entity hit
     *
     * @return <code>true</code> if a Living Entity is hit
     */
    public static boolean preCastTargetHelper(CastContext castContext, float aimAssist, boolean sendFailureMessage) {
        return preCastTargetHelper(castContext, castContext.getOrDefault(SkillcastingComponentTypes.CAST_RANGE, 0f), aimAssist, sendFailureMessage);
    }

    /**
     * Raycasts out from the cast context's casting position, and sets {@link SkillcastingComponentTypes#TARGETED_ENTITIES} to the first Living Entity hit according to the filter
     *
     * @return <code>true</code> if a Living Entity is hit
     */
    public static boolean preCastTargetHelper(
            CastContext castContext,
            float aimAssist,
            boolean sendFailureMessage,
            Predicate<LivingEntity> filter) {
        return preCastTargetHelper(castContext, castContext.getOrDefault(SkillcastingComponentTypes.CAST_RANGE, 0f), aimAssist, sendFailureMessage, filter);
    }

    /**
     * Raycasts out from the cast context's casting position to the specified range, and sets {@link SkillcastingComponentTypes#TARGETED_ENTITIES} to the first Living Entity hit
     *
     * @return <code>true</code> if a Living Entity is hit
     */
    public static boolean preCastTargetHelper(CastContext castContext, float range, float aimAssist) {
        return preCastTargetHelper(castContext, range, aimAssist, true);
    }

    /**
     * Raycasts out from the cast context's casting position to the specified range, and sets {@link SkillcastingComponentTypes#TARGETED_ENTITIES} to the first Living Entity hit
     *
     * @return <code>true</code> if a Living Entity is hit
     */
    public static boolean preCastTargetHelper(CastContext castContext, float range, float aimAssist, boolean sendFailureMessage) {
        return preCastTargetHelper(castContext, range, aimAssist, sendFailureMessage, entity -> true);
    }

    /**
     * Raycasts out from the cast context's casting position to the specified range, and sets {@link SkillcastingComponentTypes#TARGETED_ENTITIES} to the first Living Entity hit according to the filter
     *
     * @return <code>true</code> if a Living Entity is hit
     */
    public static boolean preCastTargetHelper(
            CastContext castContext,
            float range,
            float aimAssist,
            boolean sendFailureMessage,
            Predicate<LivingEntity> filter) {
        Entity caster = castContext.entityOwner();
        AbstractSkill skill = castContext.skill().value();
        if (castContext.has(SkillcastingComponentTypes.TARGETED_ENTITIES) && castContext.level() instanceof ServerLevel serverLevel) {
            LivingEntity livingTarget = castContext.find(SkillcastingComponentTypes.TARGETED_ENTITIES).map(data -> data.getFirstLivingEntityTarget(serverLevel)).orElse(null);
            if (livingTarget != null) {
                // immediately pass for pre-configured contexts
                sendTargetSuccessMessage(caster, livingTarget, skill);
                sendTargetedMessage(livingTarget, caster, skill);
                return true;
            }
        }
        HitResult hitResult = RaycastBuilder.fromCast(castContext, PositionAnchor.CASTING_POSITION, range)
                .checkForBlocks(true)
                .bbInflation(aimAssist)
                .build();
        LivingEntity livingTarget = resolveLivingTarget(hitResult, filter);
        if (livingTarget == caster) {
            return false;
        }
        if (livingTarget != null) {
            castContext.set(SkillcastingComponentTypes.TARGETED_ENTITIES, new TargetedEntitiesData(livingTarget));
            sendTargetSuccessMessage(caster, livingTarget, skill);
            sendTargetedMessage(livingTarget, caster, skill);
            return true;
        }
        if (sendFailureMessage && caster instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetActionBarTextPacket(
                    Component.translatable("ui.skillcasting.cast_error_target").withStyle(ChatFormatting.RED)));
        }
        return false;
    }

    public static void sendTargetSuccessMessage(Entity caster, Entity livingTarget, AbstractSkill skill) {
        if (caster instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetActionBarTextPacket(
                    Component.translatable("ui.skillcasting.skill_target_success",
                            livingTarget.getDisplayName().getString(),
                            Component.translatable(skill.getDescriptionId())
                    ).withStyle(ChatFormatting.GREEN)));
        }
    }

    public static void sendTargetedMessage(Entity target, Entity caster, AbstractSkill skill) {
        if (target instanceof ServerPlayer serverPlayer) {
            MutableComponent message = caster == null ?
                    Component.translatable("ui.skillcasting.skill_target_warning_no_source", Component.translatable(skill.getDescriptionId())) :
                    Component.translatable("ui.skillcasting.skill_target_warning", caster.getDisplayName().getString(), Component.translatable(skill.getDescriptionId()));
            serverPlayer.connection.send(new ClientboundSetActionBarTextPacket(message.withStyle(ChatFormatting.LIGHT_PURPLE)));
        }
    }

    @Nullable
    private static LivingEntity resolveLivingTarget(HitResult target, Predicate<LivingEntity> filter) {
        if (!(target instanceof EntityHitResult entityHit)) {
            return null;
        }
        if (entityHit.getEntity() instanceof PreventDismount
                && entityHit.getEntity().getFirstPassenger() instanceof LivingEntity livingRooted
                && filter.test(livingRooted)) {
            return livingRooted;
        }
        if (entityHit.getEntity() instanceof LivingEntity livingEntity && filter.test(livingEntity)) {
            return livingEntity;
        }
        if (entityHit.getEntity() instanceof PartEntity<?> partEntity
                && partEntity.getParent() instanceof LivingEntity livingParent
                && filter.test(livingParent)) {
            return livingParent;
        }
        return null;
    }

    public static Vec3 slerp(double t, Vec3 from, Vec3 to) {
        from = from.normalize();
        to = to.normalize();
        double dot = from.dot(to);
        double theta = Math.acos(Mth.clamp(dot, -1, 1)) * t;
        Vec3 relative = to.subtract(from.scale(dot)).normalize();
        Vec3 result = from.scale(Math.cos(theta)).add(relative.scale(Math.sin(theta)));
        return result;
    }

    public static HitResult checkEntityIntersecting(Entity entity, Vec3 start, Vec3 end, float bbInflation) {
        if (entity.isMultipartEntity()) {
            for (PartEntity<?> p : entity.getParts()) {
                var hit = p == null ? null : p.getBoundingBox().inflate(bbInflation).clip(start, end).orElse(null);
                if (hit != null) {
                    return new EntityHitResult(entity, hit);
                }
            }
        } else {
            var hit = entity.getBoundingBox().inflate(bbInflation).clip(start, end).orElse(null);
            if (hit != null) {
                return new EntityHitResult(entity, hit);
            }
        }
        return BlockHitResult.miss(end, Direction.getNearest(start.subtract(end)), BlockPos.containing(end));
    }

    public static boolean canHitWithRaycast(Entity entity) {
        return entity.isPickable() && entity.isAlive() && !entity.isSpectator();
    }

    /**
     * Blocks on a Sable ship are stored far from where the ship is.
     */
    public static Vec3 toWorldPosition(Level level, Vec3 pos) {
        return SableCompanion.INSTANCE.projectOutOfSubLevel(level, pos);
    }

    public static Vec3 toWorldDirection(Level level, Vec3 pos, Vec3 direction) {
        Vec3 worldPos = toWorldPosition(level, pos);
        if (worldPos.equals(pos)) {
            return direction;
        }
        return toWorldPosition(level, pos.add(direction)).subtract(worldPos);
    }

    /**
     * On a Sable ship, the hit location is in the world and the block position is the stored one.
     */
    public static BlockHitResult clip(Level level, ClipContext clipContext) {
        BlockHitResult hit = level.clip(clipContext);
        if (hit.getType() == HitResult.Type.MISS) {
            return hit;
        }
        return new BlockHitResult(toWorldPosition(level, hit.getLocation()), hit.getDirection(), hit.getBlockPos(), hit.isInside());
    }

    public static boolean hasLineOfSight(Level level, Vec3 start, Vec3 end, boolean checkForCollidableEntities) {
        if (checkForCollidableEntities) {
            List<Entity> collisions = level.getEntities((Entity) null, new AABB(start, end), e -> e.canBeCollidedWith() && e.canBeHitByProjectile());
            for (var e : collisions) {
                var impact = checkEntityIntersecting(e, start, end, 0);
                if (impact.getType() != HitResult.Type.MISS) {
                    return false;
                }
            }
        }
        return level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS;
    }

    /**
     * adds a horizontal asymptote of y = 2 to soft-cap reductive attribute calculations
     */
    public static double softCapFormula(double x) {
        return x <= 1.5 ? x : -.25 * (1 / (x - 1)) + 2;
    }

    public static boolean hasAnySkillContainers(ItemStack stack) {
        return stack.getComponents().stream().anyMatch(component -> component.value() instanceof ISkillContainer);
    }

    public static float getCastRateSpeed(CastContext castContext) {
        float effectiveCastTime = castContext.getOrDefault(SkillcastingComponentTypes.CAST_TIME, 0);
        return effectiveCastTime == 0 ? 1f : castContext.skill().value().provideCastTimeTicks(castContext) / effectiveCastTime;
    }

    /**
     * Adds the entity to {@link SkillcastingComponentTypes#ATTACHED_ENTITIES}, creating the component if it did not exist. It is expected that skillcasts which create entities, such as projectiles, attach it to the context
     */
    public static void attachToContext(@NotNull Entity entity, CastContext castContext) {
        castContext.getOrCreate(SkillcastingComponentTypes.ATTACHED_ENTITIES, TargetedEntitiesData::new).addUnique(entity.getUUID());
    }

    public static HumanoidArm castingArm(LivingEntity entity, @Nullable CastSource castSource) {
        if (castSource != null && castSource.isFromSlot(EquipmentSlot.OFFHAND)) {
            return entity.getMainArm().getOpposite();
        }
        return entity.getMainArm();
    }
}
