package at.tpollheimer.universaltool.keep;

import java.nio.file.Path;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/** Runs before any mod has read its settings, the only moment a copy can be put back. Must not load Minecraft classes. */
public final class EarlyStart implements PreLaunchEntrypoint {
	private static Keeper keeper;

	@Override
	public void onPreLaunch() {
		FabricLoader fabric = FabricLoader.getInstance();
		// The in-game tests use a folder of their own
		String folder = System.getProperty("universal_tool.settings_folder");
		Path store = folder != null ? Path.of(folder)
				: SettingsStore.defaultFolder(System.getProperty("os.name", ""), System.getenv(), Path.of(System.getProperty("user.home", ".")));
		keeper = new Keeper(store, fabric.getGameDir(), fabric.getConfigDir());
		keeper.start();
	}

	/** Null only if Fabric never called us. */
	public static Keeper keeper() {
		return keeper;
	}

	public static void useForTest(Keeper k) {
		keeper = k;
	}
}
