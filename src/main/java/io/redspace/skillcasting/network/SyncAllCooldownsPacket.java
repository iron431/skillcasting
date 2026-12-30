package io.redspace.skillcasting.network;

import io.redspace.skillcasting.Skillcasting;
import io.redspace.skillcasting.cast.CasterId;
import io.redspace.skillcasting.cast.CasterRef;
import io.redspace.skillcasting.skill.AbstractSkill;
import io.redspace.skillcasting.cooldown.CooldownInstance;
import io.redspace.skillcasting.cast.SkillcastingData;
import io.redspace.skillcasting.registry.SkillcastingRegistries;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

@ApiStatus.Internal
public record SyncAllCooldownsPacket(CasterId casterId,
                                     Map<Holder<AbstractSkill>, CooldownInstance> cooldowns) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SyncAllCooldownsPacket> TYPE = new CustomPacketPayload.Type<>(Skillcasting.id("sync_cooldowns"));

    private static final StreamCodec<RegistryFriendlyByteBuf, Map<Holder<AbstractSkill>, CooldownInstance>> COOLDOWNS_MAP =
            ByteBufCodecs.map(HashMap::new, SkillcastingRegistries.SKILL_HOLDER_STREAM_CODEC, CooldownInstance.STREAM_CODEC);

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncAllCooldownsPacket> STREAM_CODEC = StreamCodec.composite(
            CasterId.STREAM_CODEC, SyncAllCooldownsPacket::casterId,
            COOLDOWNS_MAP, SyncAllCooldownsPacket::cooldowns,
            SyncAllCooldownsPacket::new);

    public static void handle(SyncAllCooldownsPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            CasterRef caster = packet.casterId().resolve(context.player().level());
            if (caster == null) {
                return;
            }
            SkillcastingData data = caster.skillcastingData();
            if (data != null) {
                data.cooldowns().replaceFrom(packet.cooldowns);
            }
        });
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
