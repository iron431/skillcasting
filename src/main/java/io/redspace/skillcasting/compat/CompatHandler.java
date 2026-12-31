package io.redspace.skillcasting.compat;

import io.redspace.skillcasting.compat.ftbteams.FtbTeamsActualImpl;
import io.redspace.skillcasting.compat.ftbteams.FtbTeamsProxy;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.ApiStatus;

import java.util.Map;

@ApiStatus.Internal
public class CompatHandler {
    private static final Map<String, Runnable> MOD_MAP = Map.of(
            "ftbteams", () -> FtbTeamsProxy.PROXY = new FtbTeamsActualImpl()
    );

    public static void init() {
        MOD_MAP.forEach((modid, setup) -> {
            if (ModList.get().isLoaded(modid)) {
                setup.run();
            }
        });
    }
}
