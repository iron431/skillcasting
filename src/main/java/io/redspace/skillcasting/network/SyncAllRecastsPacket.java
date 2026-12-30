package io.redspace.skillcasting.network;

import io.redspace.skillcasting.Skillcasting;
import io.redspace.skillcasting.cast.CasterId;
import io.redspace.skillcasting.cast.CasterRef;
import io.redspace.skillcasting.recast.RecastInstance;
import io.redspace.skillcasting.skill.AbstractSkill;
import io.redspace.skillcasting.cast.SkillcastingData;
import io.redspace.skillcasting.registry.SkillcastingRegistries;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.ApiStatus;

import java.util.HashMap;
import java.util.Map;

@ApiStatus.Internal
public record SyncAllRecastsPacket(CasterId casterId, Map<Holder<AbstractSkill>, RecastInstance> entries)
        implements CustomPacketPayload {

    public static final Type<SyncAllRecastsPacket> TYPE = new Type<>(Skillcasting.id("sync_recasts"));

    private static final StreamCodec<RegistryFriendlyByteBuf, Map<Holder<AbstractSkill>, RecastInstance>> RECASTS_MAP =
            ByteBufCodecs.map(HashMap::new, SkillcastingRegistries.SKILL_HOLDER_STREAM_CODEC, RecastInstance.STREAM_CODEC);

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncAllRecastsPacket> STREAM_CODEC = StreamCodec.composite(
            CasterId.STREAM_CODEC, SyncAllRecastsPacket::casterId,
            RECASTS_MAP, SyncAllRecastsPacket::entries,
            SyncAllRecastsPacket::new);

    public static SyncAllRecastsPacket from(CasterRef caster, SkillcastingData data) {
        return new SyncAllRecastsPacket(caster.id(), Map.copyOf(data.recasts().asMap()));
    }

    public static void handle(SyncAllRecastsPacket packet, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            CasterRef caster = packet.casterId().resolve(ctx.player().level());
            if (caster == null) {
                return;
            }
            SkillcastingData data = caster.skillcastingData();
            if (data == null) {
                return;
            }
            data.recasts().replaceFrom(packet.entries);
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
