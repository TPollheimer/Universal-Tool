package at.tpollheimer.universaltool.mods;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.screens.Screen;

/** One installed mod: its settings, how to save them and how to open its own menu. */
public final class ModEntry {
	/** Opens the mod's own menu, at this setting if the mod can search. */
	interface MenuOpener {
		void open(Screen parent, String query);
	}

	public final String id, name;
	public final List<Setting> settings = new ArrayList<>();
	/** Why its settings couldn't be read, or saved; null if all is well. */
	public String problem;
	boolean changed;
	private Runnable saver;
	private MenuOpener opener;

	public ModEntry(String id, String name) {
		this.id = id;
		this.name = name;
	}

	void setSaver(Runnable saver) {
		this.saver = saver;
	}

	void setOpener(MenuOpener opener) {
		this.opener = opener;
	}

	public boolean hasMenu() {
		return opener != null;
	}

	/** Has the mod write its settings file, if something was changed here. */
	public void save() {
		if (!changed || saver == null) return;
		try {
			saver.run();
			changed = false;
		} catch (Exception | LinkageError e) {
			problem = "Couldn't save: " + Setting.describe(e);
			ModList.LOG.error("Couldn't save the settings of {}", name, e);
		}
	}

	/** False if it didn't work; then {@link #problem} says why. */
	public boolean openMenu(Screen parent, String query) {
		if (opener == null) return false;
		save();
		try {
			opener.open(parent, query);
			return true;
		} catch (Exception | LinkageError e) {
			problem = "Couldn't open its menu: " + Setting.describe(e);
			ModList.LOG.error("Couldn't open the menu of {}", name, e);
			return false;
		}
	}
}
