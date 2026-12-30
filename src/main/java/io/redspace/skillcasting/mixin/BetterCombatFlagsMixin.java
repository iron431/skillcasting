package io.redspace.skillcasting.mixin;

import io.redspace.skillcasting.cast.SkillcastingData;
import net.bettercombat.api.CombatFlags;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(CombatFlags.class)
public class BetterCombatFlagsMixin {
    // Better Combat swings without posting an attack input event
    @Inject(method = "isAttackDisabled", at = @At("HEAD"), cancellable = true)
    private static void disableAttacksWhileCasting(Player player, CallbackInfoReturnable<Boolean> cir) {
        if (SkillcastingData.has(player) && SkillcastingData.get(player).isCasting()) {
            cir.setReturnValue(true);
        }
    }
}
