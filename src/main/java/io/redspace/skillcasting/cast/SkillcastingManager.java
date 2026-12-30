package io.redspace.skillcasting.cast;

import io.redspace.skillcasting.event.BuildCastContextEvent;
import io.redspace.skillcasting.event.BuildCooldownEvent;
import io.redspace.skillcasting.event.SkillCastEvent;
import io.redspace.skillcasting.event.SkillRecastEvent;
import io.redspace.skillcasting.cooldown.CooldownInstance;
import io.redspace.skillcasting.skill.AbstractSkill;
import io.redspace.skillcasting.recast.RecastConfig;
import io.redspace.skillcasting.recast.RecastInstance;
import io.redspace.skillcasting.recast.RecastManager;
import io.redspace.skillcasting.resolver.CasterDirectionResolver;
import io.redspace.skillcasting.resolver.CasterPositionResolver;
import io.redspace.skillcasting.selection.SkillSelection;
import io.redspace.skillcasting.selection.SkillSelectionManager;
import io.redspace.skillcasting.network.SkillcastingNetwork;
import io.redspace.skillcasting.registry.SkillRegistry;
import io.redspace.skillcasting.registry.SkillcastingComponentTypes;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class SkillcastingManager {
    /**
     * Live refs for active skillcasts being tracked by the manager
     */
    private static final Map<CasterId, CasterRef> TRACKED = new ConcurrentHashMap<>();

    private SkillcastingManager() {
    }

    // ---- generic core --------------------------------------------------------------------------

    public static boolean attemptInitiateFromSelection(CasterRef caster) {
        SkillcastingData data = caster.skillcastingData();
        SkillSelectionManager.SelectionOption selected = data.selectionManager().getSelection();
        if (selected == null) {
            return false;
        }
        return attemptInitiateCast(caster, SkillRegistry.holder(selected.getSkill()), selected.getLevel(), selected.castSource());
    }

    public static boolean attemptInitiateFromQuickCastSlot(CasterRef caster, int globalIndex) {
        SkillcastingData data = caster.skillcastingData();
        SkillSelectionManager.SelectionOption option = data.selectionManager().getOptionAt(globalIndex);
        if (option == null) {
            return false;
        }
        return attemptInitiateCast(caster, SkillRegistry.holder(option.skillData().getSkill()), option.skillData().getLevel(), option.castSource());
    }

    public static CastContext buildCastContext(CasterRef caster, Holder<AbstractSkill> skillHolder, int baseLevel, CastSource castSource) {
        CastContext context = new CastContext(skillHolder, caster, caster.level());
        AbstractSkill skill = skillHolder.value();
        context.set(SkillcastingComponentTypes.POSITION_RESOLVER, CasterPositionResolver.INSTANCE);
        context.set(SkillcastingComponentTypes.DIRECTION_RESOLVER, CasterDirectionResolver.INSTANCE);
        context.set(SkillcastingComponentTypes.CAST_SOURCE, castSource);

        BuildCastContextEvent.Level levelEvent = new BuildCastContextEvent.Level(context, baseLevel);
        NeoForge.EVENT_BUS.post(levelEvent);
        context.set(SkillcastingComponentTypes.SKILL_LEVEL, levelEvent.getLevel());

        context.set(SkillcastingComponentTypes.CAST_TIME, skill.provideCastTimeTicks(context));
        context.set(SkillcastingComponentTypes.COOLDOWN_TICKS, skill.provideCooldownTicks(context));
        skill.buildContextComponents(context);

        NeoForge.EVENT_BUS.post(new BuildCastContextEvent.Post(context));

        skill.provideRecastConfig(context).ifPresent(recast -> context.set(SkillcastingComponentTypes.RECAST_CONFIG, recast));
        return context;
    }

    /**
     * Checks physical ability constraints via {@link AbstractSkill#checkPreCastConditions(CastContext)}, then initiates a cast absent any other criteria
     *
     * @return whether the cast is initiated
     */
    public static boolean initiateCast(CasterRef caster, CastContext castContext) {
        if (caster.level().isClientSide() || !caster.isValid()) {
            return false;
        }
        SkillcastingData skillcastingData = caster.skillcastingData();
        ActiveCast existingCast = skillcastingData.getActiveCast();
        if (existingCast != null && !existingCast.canBeCancelled()) {
            return false;
        }
        Holder<AbstractSkill> skillHolder = castContext.skill();
        AbstractSkill skill = skillHolder.value();
        RecastManager recastManager = skillcastingData.recasts();
        if (recastManager.hasRecast(skillHolder)) {
            castContext.components().applyFrom(recastManager.get(skillHolder).components());
        }
        if (!skill.checkPreCastConditions(castContext)) {
            return false;
        }
        SkillCastEvent.PreCast preEvent = NeoForge.EVENT_BUS.post(new SkillCastEvent.PreCast(castContext));
        if (preEvent.isCanceled()) {
            showActionBarMessage(caster, preEvent.getCancelMessage());
            return false;
        }
        cancelCast(caster, CastEndReason.INTERRUPTED);

        // interrupts item usage
        if (caster.get() instanceof ServerPlayer player) {
            player.stopUsingItem();
        }
        skillcastingData.activateCast(new ActiveCast(castContext));
        skill.onServerCastStart(castContext);
        castContext.components().markAllSyncedDirty();
        track(caster);
        SkillcastingNetwork.syncCastStart(caster, skillcastingData.getActiveCast());
        return true;
    }

    /**
     * Helper for building a {@link CastContext}, and evaluating the capability for a caster to initiate a cast via {@link AbstractSkill#canBeCastBy(CastContext)}. Forwards to {@link SkillcastingManager#initiateCast(CasterRef, CastContext)}.
     *
     * @return whether the cast is successfully initiated
     */
    public static boolean attemptInitiateCast(CasterRef caster, Holder<AbstractSkill> skillHolder, int baseLevel, CastSource castSource) {
        if (caster.level().isClientSide() || !caster.isValid()) {
            return false;
        }
        SkillcastingData skillcastingData = caster.skillcastingData();
        ActiveCast existingCast = skillcastingData.getActiveCast();
        if (existingCast != null && existingCast.context().skill().equals(skillHolder)) {
            cancelCast(caster, CastEndReason.INTERRUPTED);
            return false;
        }
        CastContext castContext = buildCastContext(caster, skillHolder, baseLevel, castSource);
        CastResult result = NeoForge.EVENT_BUS.post(new SkillCastEvent.Check(castContext, skillHolder.value().canBeCastBy(castContext))).getResult();
        showActionBarMessage(caster, result.message());
        if (result.isFailure()) {
            return false;
        }
        return initiateCast(caster, castContext);
    }

    /**
     * Helper for setting a mob's cast context and skillcast utilizing {@link AbstractSkill#setupAIContext(CastContext, Mob)} and {@link AbstractSkill#shouldAIStopCasting(CastContext, Mob, LivingEntity)}
     *
     * @param configure runs on the built context before the cast starts
     * @return Whether cast is initiated
     */
    public static boolean initiateMobCast(Mob mob, Holder<AbstractSkill> skill, int skillLevel, @Nullable Consumer<CastContext> configure) {
        CasterRef casterRef = CasterRef.entity(mob);
        var castContext = buildCastContext(casterRef, skill, skillLevel, CastSource.EMPTY);
        if (mob.getTarget() != null && skill.value().shouldAIStopCasting(castContext, mob, mob.getTarget())) {
            return false;
        }
        skill.value().setupAIContext(castContext, mob);
        if (configure != null) {
            configure.accept(castContext);
        }
        return initiateCast(casterRef, castContext);
    }

    /**
     * Casts a skill from a point, through a {@link VirtualCaster} that exists for this one cast, and acts for {@code owner}.
     *
     * @param configure runs on the built context before the cast starts
     * @return the virtual caster, if the cast started
     */
    public static Optional<VirtualCasterRef> castAt(ServerLevel level, Vec3 position, Vec3 direction, Holder<AbstractSkill> skill, int skillLevel, CastSource source, @Nullable Entity owner, @Nullable Consumer<CastContext> configure) {
        VirtualCasterRef caster = VirtualCasterManager.create(level, position, direction, owner);
        CastContext castContext = buildCastContext(caster, skill, skillLevel, source);
        // a caster that lives for one cast cannot hold a recast window. it dies anyway though so.
        castContext.remove(SkillcastingComponentTypes.RECAST_CONFIG);
        if (configure != null) {
            configure.accept(castContext);
        }
        if (!initiateCast(caster, castContext)) {
            VirtualCasterManager.discard(caster);
            return Optional.empty();
        }
        return Optional.of(caster);
    }

    public static Optional<VirtualCasterRef> castAt(ServerLevel level, Vec3 position, Vec3 direction, Holder<AbstractSkill> skill, int skillLevel, CastSource source, @Nullable Entity owner) {
        return castAt(level, position, direction, skill, skillLevel, source, owner, null);
    }

    private static void showActionBarMessage(CasterRef caster, @Nullable Component message) {
        if (message != null && caster.get() instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(message, true);
        }
    }

    public static void select(ServerPlayer player, SkillSelection selection) {
        SkillcastingData.get(player).selectionManager().applySelection(selection);
    }

    public static void refreshSelection(ServerPlayer player) {
        SkillcastingData data = SkillcastingData.get(player);
        data.selectionManager().refresh(player);
        SkillcastingNetwork.syncSelection(player, data);
    }

    public static void cancelCast(CasterRef caster, CastEndReason reason) {
        if (caster.level().isClientSide()) {
            return;
        }
        ActiveCast active = caster.skillcastingData().getActiveCast();
        if (active == null || !active.canBeCancelled()) {
            return;
        }
        endCast(caster, caster.skillcastingData(), active, reason);
    }

    public static void cancelCastWithCooldown(CasterRef caster, CastEndReason reason) {
        if (caster.level().isClientSide()) {
            return;
        }
        ActiveCast active = caster.skillcastingData().getActiveCast();
        if (active == null || !active.canBeCancelled()) {
            return;
        }
        CastContext context = active.context();
        cancelCast(caster, reason);
        if (!caster.skillcastingData().cooldowns().isOnCooldown(context.skill())) {
            triggerCooldown(context);
        }
    }

    static void serverTick() {
        for (Map.Entry<CasterId, CasterRef> entry : TRACKED.entrySet()) {
            CasterId id = entry.getKey();
            CasterRef caster = entry.getValue();

            if (!caster.isValid()) {
                ActiveCast activeCast = caster.skillcastingData().getActiveCast();
                if (activeCast != null) {
                    endCast(caster, caster.skillcastingData(), activeCast, CastEndReason.INTERRUPTED);
                }
                TRACKED.remove(id, caster);
                continue;
            }

            SkillcastingData skillcastingData = caster.skillcastingData();
            ActiveCast active = skillcastingData.getActiveCast();
            if (active != null) {
                tickActiveCast(caster, skillcastingData, active);
            } else {
                TRACKED.remove(id, caster);
            }
        }
        VirtualCasterManager.tickServer();
    }

    static void serverStopped() {
        TRACKED.clear();
    }

    private static void tickActiveCast(CasterRef caster, SkillcastingData data, ActiveCast active) {
        CastContext castContext = active.context();
        AbstractSkill skill = castContext.skill().value();
        castContext.find(SkillcastingComponentTypes.DIRECTION_RESOLVER).ifPresent(resolver -> resolver.onServerCastTick(castContext));
        SkillcastingNetwork.syncDirtyCastComponents(caster, castContext);
        long gameTime = caster.level().getGameTime();
        CastType castType = skill.getCastType();
        if (castType == CastType.INSTANT) {
            onCast(castContext);
            endCast(caster, data, active, CastEndReason.COMPLETED);
            return;
        }
        skill.onServerCastTick(castContext);
        int elapsed = active.elapsedTicks(gameTime);
        if (castType == CastType.CONTINUOUS) {
            int interval = Math.max(1, skill.continuousInterval());
            if (elapsed % interval == 0 && data.getActiveCast() == active) {
                onCast(castContext);
            }
            if (data.getActiveCast() != active) {
                return;
            }
        }
        if (elapsed >= active.durationTicks()) {
            if (castType == CastType.LONG) {
                onCast(castContext);
            }
            endCast(caster, data, active, CastEndReason.COMPLETED);
        }
    }

    // ---- execution / completion ----------------------------------------------------------------

    private static void onCast(CastContext castContext) {
        castContext.skill().value().onCast((ServerLevel) castContext.level(), castContext);
        castContext.skill().value().onPostCast(castContext);
        NeoForge.EVENT_BUS.post(new SkillCastEvent.PostCast(castContext));
    }

    private static void endCast(CasterRef caster, SkillcastingData data, ActiveCast active, CastEndReason reason) {
        data.endActiveCast();
        onCastComplete(caster, data, active.context(), reason);
    }

    private static void onCastComplete(CasterRef caster, SkillcastingData data, CastContext castContext, CastEndReason reason) {
        AbstractSkill skill = castContext.skill().value();
        // on cast complete
        skill.onServerCastComplete(castContext, reason);
        NeoForge.EVENT_BUS.post(new SkillCastEvent.Complete(castContext, reason));
        // handle recasting
        boolean hadRecast = false;
        boolean startedRecast = false;
        boolean completedToFruition = reason.isCompletion() || skill.getCastType() == CastType.CONTINUOUS;
        if (completedToFruition) {
            RecastManager recasts = castContext.getSkillcastingData().recasts();
            Holder<AbstractSkill> skillHolder = castContext.skill();
            hadRecast = recasts.hasRecast(skillHolder);
            if (hadRecast) {
                if (recasts.handleRecastConsumption(castContext)) {
                    RecastInstance recast = recasts.get(skillHolder);
                    recast.components().applyFrom(castContext.components());
                    SkillcastingNetwork.syncRecast(caster, skillHolder, recast);
                }
            } else {
                RecastConfig recastConfig = castContext.getOrNull(SkillcastingComponentTypes.RECAST_CONFIG);
                if (recastConfig != null && recastConfig.totalCasts() > 1) {
                    RecastInstance instance = new RecastInstance(recastConfig, castContext);
                    if (!NeoForge.EVENT_BUS.post(new SkillRecastEvent.Start(castContext, instance)).isCanceled()) {
                        data.recasts().addRecast(instance);
                        startedRecast = true;
                        SkillcastingNetwork.syncRecast(caster, instance.skill(), instance);
                    }
                }
            }
        }
        // a finished recast triggers its own cooldown
        if (completedToFruition && !hadRecast && !startedRecast) {
            triggerCooldown(castContext);
        }
        // sync
        SkillcastingNetwork.syncCastEnd(caster, castContext, reason);
    }

    public static void triggerCooldown(CastContext castContext) {
        Holder<AbstractSkill> skill = castContext.skill();
        if (castContext.has(SkillcastingComponentTypes.IGNORE_COOLDOWN)) {
            return;
        }
        int cooldownTicks = castContext.getOrDefault(SkillcastingComponentTypes.COOLDOWN_TICKS, 0);
        if (cooldownTicks == 0) {
            return;
        }
        triggerCooldown(castContext, cooldownTicks);
    }

    public static void triggerCooldown(CastContext castContext, int cooldownTicks) {
        Holder<AbstractSkill> skill = castContext.skill();
        BuildCooldownEvent cooldownEvent = new BuildCooldownEvent(castContext, cooldownTicks);
        NeoForge.EVENT_BUS.post(cooldownEvent);
        if (cooldownEvent.getTicks() > 0) {
            CooldownInstance instance = CooldownInstance.of(cooldownEvent.getTicks());
            castContext.getSkillcastingData().cooldowns().addCooldown(skill, instance);
            SkillcastingNetwork.syncCooldown(castContext.caster(), skill, instance);
        }
    }

    public static void syncCooldowns(CasterRef caster) {
        SkillcastingNetwork.syncAllCooldowns(caster, caster.skillcastingData());
    }

    private static void track(CasterRef caster) {
        TRACKED.put(caster.id(), caster);
    }
}
