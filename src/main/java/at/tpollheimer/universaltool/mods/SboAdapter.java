// From One For All, https://github.com/OFASkyblock/one-for-all (559a939), Copyright (c) 2026 OFASkyblock, MIT license:
// see licenses/one-for-all-MIT.txt. Changed for Universal Tool.
package at.tpollheimer.universaltool.mods;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.screens.Screen;

/**
 * SkyblockOverhaul's own config system (net.sbo.mod.config, in SBO since October 2026; older
 * SBO builds used ResourcefulConfig and are read by that adapter instead).
 *
 * Settings live under the Kotlin object net.sbo.mod.settings.Settings as categories with entries.
 * Each entry has a name, a description, its saved value and set(), which runs SBO's own change
 * listeners. The hub shows the saved value, like SBO's settings screen does, so a setting that a
 * master toggle is currently overriding still shows what you picked.
 */
final class SboAdapter implements Adapter {
	private static final String SETTINGS = "net.sbo.mod.settings.Settings";

	@Override
	public String name() {
		return "SBO config";
	}

	@Override
	public boolean supports(ModContainer mod) {
		return "sbo".equals(mod.getMetadata().getId()) && Reflect.findClass(SETTINGS) != null;
	}

	@Override
	public void load(ModContainer mod, ModEntry entry, Screen host) {
		Object root = Reflect.getStatic(Reflect.requireClass(SETTINGS), "INSTANCE");
		// The root's own entries (if any), then each category, which can have sub-categories
		readElements(entry, root, List.of());
		for (Object category : children(root)) walk(entry, category, List.of());

		entry.setSaver(() -> Reflect.call(root, "save", true));
		entry.setOpener(ModMenuBridge.plainOpener(entry.id));
	}

	private static Collection<?> children(Object category) {
		Object children = Reflect.callIfPresent(category, "getChildren");
		return children instanceof Collection<?> c ? c : List.of();
	}

	private static void walk(ModEntry entry, Object category, List<String> parent) {
		List<String> path = new ArrayList<>(parent);
		// SBO's sidebar puts categories under headings like "Diana"
		Object section = Reflect.callIfPresent(category, "getSection");
		if (parent.isEmpty() && section != null && !String.valueOf(section).isBlank()) path.add(String.valueOf(section));
		path.add(String.valueOf(Reflect.call(category, "getName")));
		readElements(entry, category, path);
		for (Object child : children(category)) walk(entry, child, path);
	}

	/**
	 * Goes through a category's elements in menu order. Titled subs are the boxes SBO's menu
	 * shows (and can switch off as a whole); within one, a setting is an option of the panel named
	 * in its {@code under}, or else of the last setting above it that it needs switched on, the way
	 * SBO's menu indents it.
	 */
	private static void readElements(ModEntry entry, Object category, List<String> path) {
		List<?> elements = elements(category);
		List<String> category0 = path;
		String subTitle = "";
		Map<Object, Setting> made = new IdentityHashMap<>();
		List<Object> inSub = new ArrayList<>();
		for (Object element : elements) {
			String kind = element.getClass().getSimpleName();
			if (kind.equals("Sub")) {
				subTitle = String.valueOf(Reflect.call(element, "getTitle"));
				category0 = subTitle.isBlank() ? path : plus(path, subTitle);
				inSub.clear();
				if (Boolean.TRUE.equals(Reflect.callIfPresent(element, "getToggleable"))) entry.settings.add(subSwitch(entry, element, path));
				continue;
			}
			if (kind.equals("Button")) continue; // panels and buttons: their settings name them in `under`
			if (!Reflect.isASimple(element, "ConfigEntry")) continue;

			Setting setting = read(entry, element, String.join(" > ", category0));
			if (setting == null) continue;
			Object under = Reflect.callIfPresent(element, "getUnder");
			List<String> group = under == null || String.valueOf(under).isBlank() ? List.of() : List.of(String.valueOf(under));
			setting.place(category0, group);
			if (group.isEmpty()) setting.parent = requiredAbove(element, inSub, made);
			made.put(element, setting);
			inSub.add(element);
			entry.settings.add(setting);
		}
	}

	private static List<?> elements(Object category) {
		// "elements" is Kotlin-internal (its getter has a mangled name), the field itself is plain
		try {
			Object elements = Reflect.get(category, "elements");
			if (elements instanceof List<?> list) return list;
		} catch (Reflect.Missing ignored) {
			// Older layout: entries only
		}
		Object entries = Reflect.callIfPresent(category, "getEntries");
		return entries instanceof List<?> list ? list : List.of();
	}

	/** The last setting above this one, in the same box, that one of its requirements points at. */
	private static Setting requiredAbove(Object element, List<Object> above, Map<Object, Setting> made) {
		Object requirements = Reflect.callIfPresent(element, "getRequirements");
		if (!(requirements instanceof Collection<?> list) || list.isEmpty()) return null;
		Set<Object> needed = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
		for (Object requirement : list) {
			Object conditions = Reflect.callIfPresent(requirement, "getConditions");
			if (!(conditions instanceof Collection<?> cs)) continue;
			for (Object condition : cs) {
				// Only "needs X on" makes it an option of X; "needs X off" or "needs X = Nether" doesn't
				Object state = Reflect.callIfPresent(condition, "getState");
				if (state != null && !String.valueOf(state).isBlank()) continue;
				Object target = Reflect.callIfPresent(condition, "getEntry");
				if (target != null) needed.add(target);
			}
		}
		for (int i = above.size() - 1; i >= 0; i--) {
			if (needed.contains(above.get(i))) return made.get(above.get(i));
		}
		return null;
	}

	/** A titled sub can be switched off as a whole in SBO's menu, which turns off every switch in it. */
	private static Setting subSwitch(ModEntry entry, Object sub, List<String> path) {
		String title = String.valueOf(Reflect.call(sub, "getTitle"));
		String description = String.valueOf(Reflect.callIfPresent(sub, "getDescription"));
		String note = "Switches all of SBO's " + title + " settings on or off at once.";
		description = description.isBlank() || "null".equals(description) ? note : description + " " + note;
		return Setting.toggle(entry, title, description, String.join(" > ", path),
				() -> Boolean.TRUE.equals(Reflect.call(sub, "getEnabled")),
				on -> Reflect.call(sub, "setEnabled", on)).place(path, List.of());
	}

	private static List<String> plus(List<String> list, String part) {
		List<String> out = new ArrayList<>(list);
		out.add(part);
		return out;
	}

	private static Setting read(ModEntry entry, Object configEntry, String path) {
		String kind = configEntry.getClass().getSimpleName();
		String name = String.valueOf(Reflect.call(configEntry, "getName"));
		if (name.isBlank()) name = Texts.pretty(String.valueOf(Reflect.call(configEntry, "getId")));
		String description = String.valueOf(Reflect.call(configEntry, "getDescription"));
		// SBO asks with this warning before it turns the setting on (some can get you banned). Never skip that
		Object warning = Reflect.callIfPresent(configEntry, "getWarning"), risk = Reflect.callIfPresent(configEntry, "getRisk");
		if (warning != null || risk != null) {
			String text = warning != null ? String.valueOf(warning) : String.valueOf(risk);
			return Setting.link(entry, name, "SBO warns about this one: " + text + (description.isBlank() ? "" : "\n" + description), path,
					() -> kind.equals("BooleanEntry") ? Boolean.TRUE.equals(Reflect.call(configEntry, "getValue")) ? "On" : "Off" : "");
		}

		switch (kind) {
			case "BooleanEntry":
				return Setting.toggle(entry, name, description, path,
						() -> Boolean.TRUE.equals(Reflect.call(configEntry, "getValue")),
						on -> Reflect.call(configEntry, "set", on));
			case "NumberEntry": {
				Object current = Reflect.call(configEntry, "getValue");
				boolean integer = current instanceof Integer || current instanceof Long;
				Object range = Reflect.callIfPresent(configEntry, "getRange");
				if (range != null) {
					double min = ((Number) Reflect.call(range, "getStart")).doubleValue();
					double max = ((Number) Reflect.call(range, "getEndInclusive")).doubleValue();
					return Setting.slider(entry, name, description, path, min, max, integer ? 1 : 0, integer,
							() -> ((Number) Reflect.call(configEntry, "getValue")).doubleValue(),
							number -> Reflect.call(configEntry, "setNumber", (Number) number));
				}
				return Setting.text(entry, name, description, path,
						() -> String.valueOf(Reflect.call(configEntry, "getValue")),
						text -> {
							try {
								Reflect.call(configEntry, "setNumber", (Number) Double.parseDouble(text.trim().replace(",", "")));
								return true;
							} catch (NumberFormatException e) {
								return false;
							}
						});
			}
			case "StringEntry":
				return Setting.text(entry, name, description, path,
						() -> String.valueOf(Reflect.call(configEntry, "getValue")),
						text -> {
							Reflect.call(configEntry, "set", text);
							return true;
						});
			case "OptionEntry":
				return Setting.cycle(entry, name, description, path,
						() -> Texts.enumLabel(Reflect.call(configEntry, "getValue")),
						direction -> {
							Object current = Reflect.call(configEntry, "getValue");
							if (!(current instanceof Enum<?> e)) return;
							Object[] constants = e.getDeclaringClass().getEnumConstants();
							Reflect.call(configEntry, "set", constants[Math.floorMod(e.ordinal() + direction, constants.length)]);
						});
			case "ChoiceEntry":
				return Setting.cycle(entry, name, description, path,
						() -> choiceLabel(configEntry),
						direction -> {
							List<?> choices = choices(configEntry);
							if (choices.isEmpty()) return;
							int index = indexOf(choices, String.valueOf(Reflect.call(configEntry, "getValue")));
							Object next = choices.get(Math.floorMod(index + direction, choices.size()));
							Reflect.call(configEntry, "set", String.valueOf(Reflect.call(next, "getId")));
						});
			default:
				// Colours, keybinds, string lists
				return Setting.link(entry, name, description, path, () -> {
					Object value = Reflect.call(configEntry, "getValue");
					if (value instanceof Object[] items) return items.length + " entries";
					if (kind.equals("KeybindEntry")) return Texts.pretty(String.valueOf(value).replace("key.keyboard.", "").replace("key.mouse.", "mouse "));
					if (kind.equals("ColorEntry") && value instanceof Integer argb) return String.format("#%06X", argb & 0xFFFFFF);
					return "";
				});
		}
	}

	private static List<?> choices(Object configEntry) {
		Object supplier = Reflect.call(configEntry, "getOptions");
		Object list = Reflect.call(supplier, "invoke");
		return list instanceof List<?> l ? l : List.of();
	}

	private static int indexOf(List<?> choices, String id) {
		for (int i = 0; i < choices.size(); i++) {
			if (id.equals(String.valueOf(Reflect.call(choices.get(i), "getId")))) return i;
		}
		return 0;
	}

	private static String choiceLabel(Object configEntry) {
		String id = String.valueOf(Reflect.call(configEntry, "getValue"));
		for (Object choice : choices(configEntry)) {
			if (id.equals(String.valueOf(Reflect.call(choice, "getId")))) return String.valueOf(Reflect.call(choice, "getLabel"));
		}
		return id;
	}
}
