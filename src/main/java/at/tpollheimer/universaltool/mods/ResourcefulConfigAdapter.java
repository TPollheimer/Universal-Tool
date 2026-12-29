// From One For All, https://github.com/OFASkyblock/one-for-all (559a939), Copyright (c) 2026 OFASkyblock, MIT license:
// see licenses/one-for-all-MIT.txt. Changed for Universal Tool.
package at.tpollheimer.universaltool.mods;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * ResourcefulConfig (Feesh, SkyOcean, older SBO versions), including configs written with
 * ResourcefulConfigKt.
 *
 * ResourcefulConfig keeps every registered config in one registry (Configurations.INSTANCE, with
 * a mod id to config ids map), so this needs no screen at all: it walks each config's elements and
 * categories and uses the entries' own typed getters and setters, which check ranges themselves.
 */
final class ResourcefulConfigAdapter implements Adapter {
	private static final String PKG = "com.teamresourceful.resourcefulconfig.";
	private static final String REGISTRY = PKG + "common.config.Configurations";

	@Override
	public String name() {
		return "ResourcefulConfig";
	}

	private static Object registry() {
		Class<?> type = Reflect.findClass(REGISTRY);
		return type == null ? null : Reflect.getStatic(type, "INSTANCE");
	}

	private static Set<String> configIds(Object registry, String modId) {
		Object ids = Reflect.call(registry, "getConfigsForMod", modId);
		Set<String> sorted = new TreeSet<>();
		if (ids instanceof Collection<?> collection) for (Object id : collection) sorted.add(String.valueOf(id));
		return sorted;
	}

	@Override
	public boolean supports(ModContainer mod) {
		Object registry = registry();
		return registry != null && !configIds(registry, mod.getMetadata().getId()).isEmpty();
	}

	@Override
	public void load(ModContainer mod, ModEntry entry, Screen host) {
		Object registry = registry();
		List<Object> roots = new ArrayList<>();
		Map<String, Object> rootOfSetting = new HashMap<>();
		Set<String> ids = configIds(registry, entry.id);
		for (String id : ids) {
			Object config = Reflect.call(registry, "getConfig", id);
			if (config == null) continue;
			roots.add(config);
			List<String> prefix = ids.size() > 1 ? List.of(title(config)) : List.of();
			int before = entry.settings.size();
			walk(entry, config, prefix);
			for (int i = before; i < entry.settings.size(); i++) rootOfSetting.putIfAbsent(entry.settings.get(i).name, config);
		}
		if (roots.isEmpty()) throw new Reflect.Missing("no configs registered");

		entry.setSaver(() -> {
			for (Object root : roots) Reflect.call(root, "save");
		});
		ModEntry.MenuOpener plain = ModMenuBridge.plainOpener(entry.id);
		entry.setOpener((parent, query) -> {
			Object root = query == null ? null : rootOfSetting.get(query);
			if (root == null && roots.size() == 1) root = roots.get(0);
			Class<?> screens = Reflect.findClass(PKG + "api.client.ResourcefulConfigScreen");
			if (root == null || screens == null) {
				if (plain == null) throw new Reflect.Missing("no way to open this config");
				plain.open(parent, query);
				return;
			}
			Object builder = Reflect.callStatic(screens, "make", root);
			builder = Reflect.call(builder, "withParent", parent);
			if (query != null && !query.isBlank()) builder = Reflect.call(builder, "withQuery", query);
			ModList.setScreen((Screen) Reflect.call(builder, "build"));
		});
	}

	private static String title(Object config) {
		Object info = Reflect.callIfPresent(config, "info");
		String title = info == null ? "" : Texts.of(Reflect.callIfPresent(info, "title"));
		return Texts.tidy(title.isBlank() ? String.valueOf(Reflect.callIfPresent(config, "id")) : title);
	}

	private static void walk(ModEntry entry, Object config, List<String> category) {
		walkElements(entry, (List<?>) Reflect.call(config, "elements"), category, List.of());
		Object categories = Reflect.call(config, "categories");
		if (categories instanceof Map<?, ?> map) {
			for (Object child : map.values()) walk(entry, child, plus(category, title(child)));
		}
	}

	/**
	 * Categories are the mod's menu; separators and object entries (boxes of related options) are
	 * the groups a feature's options sit in.
	 */
	private static void walkElements(ModEntry entry, List<?> elements, List<String> category, List<String> outer) {
		List<String> group = outer;
		for (Object element : elements) {
			if (Boolean.TRUE.equals(Reflect.callIfPresent(element, "isHidden"))) continue;
			String path = Texts.joinPath(String.join(" > ", category), String.join(" > ", group));
			if (Reflect.isA(element, PKG + "api.types.elements.ResourcefulConfigSeparatorElement")) {
				group = plus(outer, Texts.of(Reflect.call(element, "title")));
			} else if (Reflect.isA(element, PKG + "api.types.ResourcefulConfigButton")) {
				entry.settings.add(Setting.action(entry, String.valueOf(Reflect.call(element, "title")),
						String.valueOf(Reflect.call(element, "description")), path,
						String.valueOf(Reflect.call(element, "text")), () -> Reflect.call(element, "invoke"))
						.place(category, group));
			} else if (Reflect.isA(element, PKG + "api.types.elements.ResourcefulConfigEntryElement")) {
				String id = String.valueOf(Reflect.callIfPresent(element, "id"));
				Object value = Reflect.call(element, "entry");
				if (isObject(value)) {
					Object inner = Reflect.callIfPresent(value, "elements");
					if (inner instanceof List<?> list) walkElements(entry, list, category, plus(group, entryName(value, id)));
					continue;
				}
				Setting setting = readEntry(entry, value, id, path);
				if (setting != null) entry.settings.add(setting.place(category, group));
			}
		}
	}

	private static boolean isObject(Object value) {
		return "OBJECT".equals(((Enum<?>) Reflect.call(value, "type")).name());
	}

	private static String entryName(Object value, String id) {
		String name = Texts.of(Reflect.call(Reflect.call(value, "options"), "title"));
		return name.isBlank() ? Texts.pretty(id) : Texts.tidy(name);
	}

	private static List<String> plus(List<String> list, String part) {
		List<String> out = new ArrayList<>(list);
		if (part != null && !part.isBlank()) out.add(part);
		return out;
	}

	private static Setting readEntry(ModEntry entry, Object value, String id, String path) {
		String type = ((Enum<?>) Reflect.call(value, "type")).name();
		Object data = Reflect.call(value, "options");
		String name = Texts.of(Reflect.call(data, "title"));
		name = name.isBlank() ? Texts.pretty(id) : Texts.tidy(name);
		String description = Texts.of(Reflect.call(data, "comment"));

		boolean array = Boolean.TRUE.equals(Reflect.callIfPresent(value, "isArray"));
		if (type.equals("LIST") || array) {
			return Setting.link(entry, name, description, path, () -> {
				Object current = array ? Reflect.call(value, "getArray") : Reflect.call(value, "get");
				if (current instanceof Object[] items) return items.length + " entries";
				if (current instanceof Collection<?> items) return items.size() + " entries";
				return "";
			});
		}
		if (option(data, "KEYBIND") != null) {
			return Setting.link(entry, name, description, path, () -> KeyNames.of(((Number) Reflect.call(value, "getInt")).intValue()));
		}
		if (option(data, "COLOR") != null) {
			return Setting.link(entry, name, description, path,
					() -> String.format("#%06X", ((Number) Reflect.call(value, "getInt")).intValue() & 0xFFFFFF));
		}

		switch (type) {
			case "BOOLEAN":
				return Setting.toggle(entry, name, description, path,
						() -> (Boolean) Reflect.call(value, "getBoolean"),
						on -> accepted(Reflect.call(value, "setBoolean", on), on));
			case "BYTE": case "SHORT": case "INTEGER": case "LONG": case "FLOAT": case "DOUBLE": {
				boolean integer = !type.equals("FLOAT") && !type.equals("DOUBLE");
				Object range = option(data, "RANGE");
				if (range != null) {
					double min = ((Number) Reflect.annotationValue(range, "min")).doubleValue();
					double max = ((Number) Reflect.annotationValue(range, "max")).doubleValue();
					return Setting.slider(entry, name, description, path, min, max, integer ? 1 : 0, integer,
							() -> getNumber(value, type), number -> setNumber(value, type, number));
				}
				return Setting.text(entry, name, description, path,
						() -> integer ? Long.toString(Math.round(getNumber(value, type))) : Double.toString(getNumber(value, type)),
						text -> {
							try {
								setNumber(value, type, Double.parseDouble(text.trim().replace(",", "")));
								return true;
							} catch (NumberFormatException | IllegalStateException e) {
								return false;
							}
						});
			}
			case "STRING":
				return Setting.text(entry, name, description, path,
						() -> String.valueOf(Reflect.call(value, "getString")),
						text -> Boolean.TRUE.equals(Reflect.call(value, "setString", text)));
			case "ENUM":
				return Setting.cycle(entry, name, description, path,
						() -> enumText(Reflect.call(value, "getEnum")),
						direction -> {
							Object current = Reflect.call(value, "getEnum");
							Object[] constants = current instanceof Enum<?> e
									? e.getDeclaringClass().getEnumConstants()
									: ((Class<?>) Reflect.call(value, "objectType")).getEnumConstants();
							int index = current instanceof Enum<?> e ? e.ordinal() : 0;
							Object next = constants[Math.floorMod(index + direction, constants.length)];
							accepted(Reflect.call(value, "setEnum", next), next);
						});
			default:
				return Setting.link(entry, name, description, path, () -> "");
		}
	}

	private static double getNumber(Object value, String type) {
		Object number = switch (type) {
			case "BYTE" -> Reflect.call(value, "getByte");
			case "SHORT" -> Reflect.call(value, "getShort");
			case "INTEGER" -> Reflect.call(value, "getInt");
			case "LONG" -> Reflect.call(value, "getLong");
			case "FLOAT" -> Reflect.call(value, "getFloat");
			default -> Reflect.call(value, "getDouble");
		};
		return ((Number) number).doubleValue();
	}

	private static void setNumber(Object value, String type, double number) {
		Object result = switch (type) {
			case "BYTE" -> Reflect.call(value, "setByte", (byte) Math.round(number));
			case "SHORT" -> Reflect.call(value, "setShort", (short) Math.round(number));
			case "INTEGER" -> Reflect.call(value, "setInt", (int) Math.round(number));
			case "LONG" -> Reflect.call(value, "setLong", Math.round(number));
			case "FLOAT" -> Reflect.call(value, "setFloat", (float) number);
			default -> Reflect.call(value, "setDouble", number);
		};
		accepted(result, number);
	}

	/** The typed setters return false for values outside the allowed range. */
	private static void accepted(Object result, Object value) {
		if (Boolean.FALSE.equals(result)) throw new IllegalStateException("the mod refused " + value);
	}

	private static String enumText(Object constant) {
		if (Reflect.isA(constant, PKG + "api.types.info.Translatable")) {
			return Component.translatable(String.valueOf(Reflect.call(constant, "getTranslationKey"))).getString();
		}
		return Texts.enumLabel(constant);
	}

	/** EntryData.getOption(Option.NAME), or null when the entry doesn't have that option. */
	private static Object option(Object data, String optionName) {
		Class<?> options = Reflect.findClass(PKG + "api.types.options.Option");
		if (options == null) return null;
		Object key;
		try {
			key = Reflect.getStatic(options, optionName);
		} catch (Reflect.Missing e) {
			return null;
		}
		if (!Boolean.TRUE.equals(Reflect.call(data, "hasOption", key))) return null;
		return Reflect.call(data, "getOption", key);
	}
}
