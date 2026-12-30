package io.redspace.skillcasting.network;

import io.redspace.skillcasting.Skillcasting;
import io.redspace.skillcasting.cooldown.CooldownInstance;
import io.redspace.skillcasting.skill.AbstractSkill;
import io.redspace.skillcasting.cast.CastContext;
import io.redspace.skillcasting.cast.SkillcastingData;
import io.redspace.skillcasting.cast.ActiveCast;
import io.redspace.skillcasting.cast.CastEndReason;
import io.redspace.skillcasting.cast.CasterRef;
import io.redspace.skillcasting.component.CastComponentMap;
import io.redspace.skillcasting.component.ComponentType;
import io.redspace.skillcasting.recast.RecastInstance;
import io.redspace.skillcasting.cast.SkillcastingManager;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.ApiStatus;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

@ApiStatus.Internal
public final class SkillcastingNetwork {
    public static void syncSelection(ServerPlayer player, SkillcastingData data) {
        SyncSelectionPacket.sendToPlayer(player, data.selectionManager().copy());
    }

    public static void syncAll(ServerPlayer player) {
        var casterRef = CasterRef.entity(player);
        var data = casterRef.skillcastingData();
        SkillcastingManager.refreshSelection(player);
        SkillcastingNetwork.syncAllCooldowns(casterRef, data);
        SkillcastingNetwork.syncAllRecasts(casterRef, data);
    }

    public static void syncCastStart(CasterRef casterRef, ActiveCast activeCast) {
        casterRef.distributeToClients(castStartPacket(casterRef, activeCast));
    }

    public static void syncCastStart(ServerPlayer recipient, CasterRef casterRef, ActiveCast activeCast) {
        PacketDistributor.sendToPlayer(recipient, castStartPacket(casterRef, activeCast));
    }

    private static CastStartPacket castStartPacket(CasterRef casterRef, ActiveCast activeCast) {
        CastContext context = activeCast.context();
        return new CastStartPacket(
                casterRef.id(),
                context.skill(),
                activeCast.durationTicks(),
                activeCast.elapsedTicks(casterRef.level().getGameTime()),
                CastComponentMap.from(context.components().getAllSynced()));
    }

    public static void syncCastEnd(CasterRef casterRef, CastContext castContext, CastEndReason reason) {
        casterRef.distributeToClients(new CastStopPacket(casterRef.id(), castContext.skill(), castContext.components(), reason));
    }

    public static void syncCooldown(CasterRef caster, Holder<AbstractSkill> skill, CooldownInstance instance) {
        caster.distributeToClients(SyncCooldownPacket.set(caster, skill, instance));
    }

    public static void syncCooldownRemove(CasterRef caster, Holder<AbstractSkill> skill) {
        caster.distributeToClients(SyncCooldownPacket.remove(caster, skill));
    }

    public static void syncRecast(CasterRef caster, Holder<AbstractSkill> skill, RecastInstance instance) {
        caster.distributeToClients(SyncRecastPacket.set(caster, skill, instance));
    }

    public static void syncRecastRemove(CasterRef caster, Holder<AbstractSkill> skill) {
        caster.distributeToClients(SyncRecastPacket.remove(caster, skill));
    }

    public static void syncAllCooldowns(CasterRef caster, SkillcastingData data) {
        Map<Holder<AbstractSkill>, CooldownInstance> synced = new HashMap<>();
        for (var entry : data.cooldowns().view().entrySet()) {
            CooldownInstance instance = entry.getValue();
            synced.put(entry.getKey(), new CooldownInstance(instance.totalTicks(), instance.remainingTicks()));
        }
        caster.distributeToClients(new SyncAllCooldownsPacket(caster.id(), synced));
    }

    public static void syncAllRecasts(CasterRef caster, SkillcastingData data) {
        caster.distributeToClients(SyncAllRecastsPacket.from(caster, data));
    }

    public static void syncDirtyCastComponents(CasterRef caster, CastContext context) {
        Map<ComponentType<?>, Object> dirty = context.components().popDirtySync();
        Set<ComponentType<?>> removed = context.components().popDirtyRemovals();
        if (!dirty.isEmpty() || !removed.isEmpty()) {
            caster.distributeToClients(SyncCastComponentsPacket.of(caster, context.skill(), CastComponentMap.from(dirty), removed));
        }
    }
}
