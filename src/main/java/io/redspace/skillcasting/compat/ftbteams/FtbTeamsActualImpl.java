package io.redspace.skillcasting.compat.ftbteams;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.ApiStatus;

import java.util.Optional;

@ApiStatus.Internal
public class FtbTeamsActualImpl implements IFtbTeamsProxy {
    @Override
    public boolean areInSameParty(Player player, Player other) {
        if (player.level().isClientSide) {
            return areInSamePartyOnClient(player, other);
        }
        return FTBTeamsAPI.api().isManagerLoaded()
                && FTBTeamsAPI.api().getManager().arePlayersInSameTeam(player.getUUID(), other.getUUID());
    }

    private static boolean areInSamePartyOnClient(Player player, Player other) {
        if (!FTBTeamsAPI.api().isClientManagerLoaded()) {
            return false;
        }
        Optional<Team> team = FTBTeamsAPI.api().getClientManager().getTeamForPlayer(player);
        Optional<Team> otherTeam = FTBTeamsAPI.api().getClientManager().getTeamForPlayer(other);
        return team.isPresent() && otherTeam.isPresent() && team.get().getId().equals(otherTeam.get().getId());
    }
}
