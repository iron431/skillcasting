package io.redspace.skillcasting.compat.ftbteams;

import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public interface IFtbTeamsProxy {
    boolean areInSameParty(Player player, Player other);
}
