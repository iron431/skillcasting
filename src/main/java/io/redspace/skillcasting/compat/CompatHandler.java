package io.redspace.skillcasting.compat;

import io.redspace.skillcasting.compat.ftbteams.FtbTeamsActualImpl;
import io.redspace.skillcasting.compat.ftbteams.FtbTeamsProxy;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.ApiStatus;

import java.util.Map;

@ApiStatus.Internal
public class CompatHandler {
    private static final Map<String, Runnable> MOD_MAP = Map.of(
            "ftbteams", CompatHandler::initFtbTeams
    );

    public static void init() {
        MOD_MAP.forEach((modid, setup) -> {
            if (ModList.get().isLoaded(modid)) {
                setup.run();
            }
        });
    }

    private static void initFtbTeams() {
        // Teams Friendly Fire already hooks canHarmPlayer and isAlliedTo with its own toggleable pvp flag for teams,
        // so this same-party check would just override it
        if (!ModList.get().isLoaded("teamsfriendlyfire")) {
            FtbTeamsProxy.PROXY = new FtbTeamsActualImpl();
        }
    }
}
