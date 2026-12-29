// From One For All, https://github.com/OFASkyblock/one-for-all (559a939), Copyright (c) 2026 OFASkyblock, MIT license:
// see licenses/one-for-all-MIT.txt. Changed for Universal Tool.
package at.tpollheimer.universaltool.mods;

import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.screens.Screen;

/** Reads the settings of mods that use one particular config system. */
interface Adapter {
	/** Short name of the config system, shown in the sidebar tooltip. */
	String name();

	/** Cheap check: can this adapter read the given mod? Must not build any screens. */
	boolean supports(ModContainer mod);

	/**
	 * Fills the entry with the mod's settings, sets how to save them and how to open the mod's
	 * own menu. Throwing marks the mod as unreadable and the search falls back to a plain link.
	 *
	 * @param host the search screen, passed to mods whose menus need a parent
	 */
	void load(ModContainer mod, ModEntry entry, Screen host) throws Exception;
}
