package io.redspace.skillcasting.compat.ftbteams;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public class FtbTeamsActualImpl implements IFtbTeamsProxy {
    @Override
    public boolean areInSameParty(Player player, Player other) {
        return FTBTeamsAPI.api().isManagerLoaded()
                && FTBTeamsAPI.api().getManager().arePlayersInSameTeam(player.getUUID(), other.getUUID());
    }
}
