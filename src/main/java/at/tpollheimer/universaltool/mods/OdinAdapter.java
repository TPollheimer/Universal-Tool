// From One For All, https://github.com/OFASkyblock/one-for-all (559a939), Copyright (c) 2026 OFASkyblock, MIT license:
// see licenses/one-for-all-MIT.txt. Changed for Universal Tool.
package at.tpollheimer.universaltool.mods;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.screens.Screen;

/**
 * Odin (odtheking). Odin is a list of modules, each switched on and off as a whole, with its own
 * settings. ModuleManager.INSTANCE has them all; a module's settings map keeps the order Odin's
 * click GUI shows them in, and a DropdownSetting there is a collapsible header over the settings
 * after it. Switching a module goes through Module.toggle(), which also runs its onEnable or
 * onDisable like Odin's own GUI and keybinds do.
 */
final class OdinAdapter implements Adapter {
	private static final String PKG = "com.odtheking.odin.";
	private static final String SETTINGS = PKG + "clickgui.settings.";

	@Override
	public String name() {
		return "Odin modules";
	}

	@Override
	public boolean supports(ModContainer mod) {
		return "odin".equals(mod.getMetadata().getId()) && Reflect.findClass(PKG + "features.ModuleManager") != null;
	}

	@Override
	public void load(ModContainer mod, ModEntry entry, Screen host) {
		Object manager = Reflect.getStatic(Reflect.requireClass(PKG + "features.ModuleManager"), "INSTANCE");
		Object modules = Reflect.call(manager, "getModules");
		Collection<?> list = modules instanceof Map<?, ?> map ? map.values() : (Collection<?>) modules;
		for (Object module : list) {
			// Dev modules are hidden from players in Odin's own GUI too
			if (Boolean.TRUE.equals(Reflect.callIfPresent(module, "isDevModule"))) continue;
			readModule(entry, module);
		}
		if (entry.settings.isEmpty()) throw new Reflect.Missing("Odin has no modules loaded");

		entry.setSaver(() -> {
			// Odin keeps a set of config files now, one per add-on; older versions had one call for all of them
			if (Reflect.hasMethod(manager, "getConfigs", 0)) {
				for (Object config : (Collection<?>) Reflect.call(manager, "getConfigs")) Reflect.call(config, "save");
			} else Reflect.call(manager, "saveConfigurations");
		});
		entry.setOpener((parent, query) -> {
			Object gui = Reflect.getStatic(Reflect.requireClass(PKG + "clickgui.ClickGUI"), "INSTANCE");
			// Odin's search box filters its panels down to matching modules
			if (query != null) Reflect.callIfPresent(gui, "setSearchString", query);
			ModList.setScreen((Screen) gui);
		});
	}

	private static void readModule(ModEntry entry, Object module) {
		String name = Texts.of(Reflect.call(module, "getName"));
		String description = Texts.of(Reflect.callIfPresent(module, "getDescription"));
		Object category = Reflect.callIfPresent(module, "getCategory");
		String categoryName = category == null ? "" : Texts.of(Reflect.callIfPresent(category, "getName"));
		List<String> where = categoryName.isBlank() ? List.of() : List.of(categoryName);
		String path = Texts.joinPath(categoryName, name);

		Setting enabled = Setting.toggle(entry, "Enabled", description, path,
				() -> Boolean.TRUE.equals(Reflect.call(module, "getEnabled")),
				on -> {
					// The setter is private; toggle() flips it and runs onEnable/onDisable
					if (Boolean.TRUE.equals(Reflect.call(module, "getEnabled")) != on) Reflect.call(module, "toggle");
				});
		enabled.primary = true;
		entry.settings.add(enabled.place(where, List.of(name)));

		Object settings = Reflect.call(module, "getSettings");
		if (!(settings instanceof Map<?, ?> map)) return;
		String section = "";
		for (Object setting : map.values()) {
			// Plain settings (lists, maps) are data the module keeps, not something Odin's GUI shows
			if (!Reflect.isA(setting, SETTINGS + "RenderableSetting")) continue;
			if (Boolean.TRUE.equals(Reflect.callIfPresent(setting, "getHidden"))) continue;
			String kind = setting.getClass().getSimpleName();
			if (kind.equals("DropdownSetting")) {
				section = Texts.of(Reflect.call(setting, "getName"));
				continue;
			}
			Setting read = read(entry, setting, kind, Texts.joinPath(path, section));
			if (read == null) continue;
			List<String> group = new ArrayList<>(List.of(name));
			if (!section.isBlank()) group.add(section);
			entry.settings.add(read.place(where, group));
		}
	}

	private static Setting read(ModEntry entry, Object s, String kind, String path) {
		String name = Texts.of(Reflect.call(s, "getName"));
		String description = Texts.of(Reflect.callIfPresent(s, "getDescription"));
		switch (kind) {
			case "BooleanSetting":
				return Setting.toggle(entry, name, description, path,
						() -> Boolean.TRUE.equals(Reflect.call(s, "getValue")),
						on -> Reflect.call(s, "setValue", on));
			case "NumberSetting": {
				Object sample = Reflect.call(s, "getDefault");
				double min = ((Number) Reflect.get(s, "minimum")).doubleValue();
				double max = ((Number) Reflect.get(s, "maximum")).doubleValue();
				double step = ((Number) Reflect.get(s, "step")).doubleValue();
				boolean integer = sample instanceof Integer || sample instanceof Long;
				// Odin's setter rounds to the step and clamps to the range itself
				return Setting.slider(entry, name, description, path, min, max, step, integer,
						() -> ((Number) Reflect.call(s, "getValue")).doubleValue(),
						number -> Reflect.call(s, "setValue", Numbers.convert(number, sample)));
			}
			case "SelectorSetting":
				return Setting.cycle(entry, name, description, path,
						() -> label(Reflect.call(s, "getValue")),
						direction -> {
							List<?> options = (List<?>) Reflect.call(s, "getOptions");
							if (options.isEmpty()) return;
							int index = options.indexOf(Reflect.call(s, "getValue"));
							Reflect.call(s, "setValue", options.get(Math.floorMod(index + direction, options.size())));
						});
			case "StringSetting":
				return Setting.text(entry, name, description, path,
						() -> String.valueOf(Reflect.call(s, "getValue")),
						text -> {
							Object length = Reflect.callIfPresent(s, "getLength");
							if (length instanceof Integer max && text.length() > max) return false;
							Reflect.call(s, "setValue", text);
							return true;
						});
			case "ActionSetting": {
				Setting action = Setting.action(entry, name, description, path, "Run",
						() -> Reflect.call(Reflect.call(s, "getValue"), "invoke"));
				return action;
			}
			case "KeybindSetting":
				return Setting.link(entry, name, description, path, () -> {
					Object key = Reflect.call(s, "getValue");
					return key == null ? "" : Texts.of(Reflect.callIfPresent(key, "getDisplayName"));
				});
			default:
				// Colours, HUD positions and anything newer than this adapter
				return Setting.link(entry, name, description, path, () -> "");
		}
	}

	/** Odin's own way of naming an option: its toString if it has one, else Each_Word capitalised. */
	private static String label(Object option) {
		if (!(option instanceof Enum<?> e)) return Texts.of(option);
		String text = e.toString();
		if (!text.equals(e.name())) return Setting.clean(text);
		StringBuilder out = new StringBuilder();
		for (String word : e.name().split("_")) {
			if (word.isEmpty()) continue;
			if (out.length() > 0) out.append(' ');
			out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1).toLowerCase(java.util.Locale.ROOT));
		}
		return out.toString();
	}
}
