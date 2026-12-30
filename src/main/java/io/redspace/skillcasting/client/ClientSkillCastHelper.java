package io.redspace.skillcasting.client;

import io.redspace.skillcasting.skill.PlayableSound;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class ClientSkillCastHelper {
    private static boolean suppressRightClicks;

    public static boolean shouldSuppressRightClicks() {
        return suppressRightClicks;
    }

    public static void setSuppressRightClicks(boolean suppress) {
        suppressRightClicks = suppress;
    }

    public static void stopSound(PlayableSound playableSound){
        Minecraft.getInstance().getSoundManager().stop(playableSound.soundEventHolder().value().getLocation(), null);
    }
}
