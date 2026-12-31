package io.redspace.skillcasting.compat.ftbteams;

import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public class FtbTeamsProxy {
    public static IFtbTeamsProxy PROXY = (player, other) -> false;
}
