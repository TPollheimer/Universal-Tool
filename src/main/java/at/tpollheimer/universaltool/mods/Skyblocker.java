// From One For All, https://github.com/OFASkyblock/one-for-all (559a939), Copyright (c) 2026 OFASkyblock, MIT license:
// see licenses/one-for-all-MIT.txt. Changed for Universal Tool.
package at.tpollheimer.universaltool.mods;

import net.minecraft.client.gui.screens.Screen;

/**
 * Skyblocker specifics. Since 6.11 (October 2026) Skyblocker describes its options with Dandelion
 * and lets the player choose which library draws the menu (misc.configBackend: MOUL_CONFIG by
 * default, or YACL). The YACL adapter needs the YACL version, so it flips that field for the
 * moment it takes to build the screen.
 */
final class Skyblocker {
	private static final String MANAGER = "de.hysky.skyblocker.config.SkyblockerConfigManager";

	private Skyblocker() {}

	static boolean isSkyblocker(String modId) {
		return "skyblocker".equals(modId) && Reflect.findClass(MANAGER) != null;
	}

	/** Sets the menu backend to YACL and returns what puts the player's choice back. */
	static Runnable forceYaclBackend(String modId) {
		if (!isSkyblocker(modId)) return () -> {};
		try {
			Object config = Reflect.callStatic(Reflect.requireClass(MANAGER), "get");
			Object misc = Reflect.get(config, "misc");
			Object current = Reflect.get(misc, "configBackend");
			if (!(current instanceof Enum<?> backend) || backend.name().equals("YACL")) return () -> {};
			Object yacl = yaclConstant(backend);
			if (yacl == null) return () -> {};
			Reflect.set(misc, "configBackend", yacl);
			return () -> Reflect.set(misc, "configBackend", current);
		} catch (RuntimeException e) {
			// Older Skyblocker without Dandelion: its menu is YACL already
			return () -> {};
		}
	}

	private static Object yaclConstant(Enum<?> backend) {
		for (Object constant : backend.getDeclaringClass().getEnumConstants()) {
			if (((Enum<?>) constant).name().equals("YACL")) return constant;
		}
		return null;
	}

	/** Skyblocker's own createGUI(parent, search): the player's chosen menu, already searched. */
	static Screen createGui(Screen parent, String query) {
		Class<?> manager = Reflect.requireClass(MANAGER);
		if (Reflect.hasMethodStatic(manager, "createGUI", 2)) {
			return (Screen) Reflect.callStatic(manager, "createGUI", parent, query == null ? "" : query);
		}
		return (Screen) Reflect.callStatic(manager, "createGUI", parent);
	}
}
