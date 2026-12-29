package at.tpollheimer.universaltool.mods;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/**
 * Mods that use MidnightLib (MIT; written from its source), like Enhanced Storage. It keeps an entry per setting with the
 * value being edited, and copies it to the mod's field; both are done here, so its own menu shows the same.
 */
final class MidnightLibAdapter implements Adapter {
	private static final String CONFIG = "eu.midnightdust.lib.config.MidnightConfig";
	/** Its own menu does more than set the value when these change. */
	private static final List<String> ONLY_THERE = List.of("enhanced_storage:layoutDensity");

	@Override
	public String name() {
		return "MidnightLib";
	}

	@Override
	public boolean supports(ModContainer mod) {
		Class<?> type = Reflect.findClass(CONFIG);
		try {
			return type != null && Reflect.getStatic(type, "configInstances") instanceof Map<?, ?> all && all.containsKey(mod.getMetadata().getId());
		} catch (Reflect.Missing old) {
			return false;
		}
	}

	@Override
	public void load(ModContainer mod, ModEntry entry, Screen host) {
		Class<?> type = Reflect.requireClass(CONFIG);
		Object config = ((Map<?, ?>) Reflect.getStatic(type, "configInstances")).get(entry.id);
		Map<?, ?> entries = (Map<?, ?>) Reflect.getStatic(type, "entries");
		String heading = "", page = null;
		synchronized (entries) {
			for (Object info : entries.values()) {
				if (!entry.id.equals(Reflect.get(info, "modid"))) continue;
				Object setting = Reflect.get(info, "entry"), comment = Reflect.get(info, "comment");
				String key = String.valueOf(Reflect.get(info, "translationKey"));
				Object about = setting != null ? setting : comment;
				if (about == null) continue;
				String category = String.valueOf(Reflect.annotationValue(about, "category"));
				if (!category.equals(page)) heading = "";
				page = category;
				if (setting == null) {
					// A centred comment is a heading; the others are notes and gaps
					if (Boolean.TRUE.equals(Reflect.annotationValue(comment, "centered"))) heading = translate(key, "");
					continue;
				}
				String tab = category.equals("default") ? "" : translate(entry.id + ".midnightconfig.category." + category, Texts.pretty(category));
				entry.settings.add(read(entry, config, info, setting, key).place(List.of(tab), List.of(heading)));
			}
		}
		entry.setSaver(() -> Reflect.callStatic(type, "write", entry.id));
		entry.setOpener((parent, query) -> ModList.setScreen((Screen) Reflect.callStatic(type, "getScreen", parent, entry.id)));
	}

	private static Setting read(ModEntry entry, Object config, Object info, Object setting, String key) {
		Field field = (Field) Reflect.get(info, "field");
		String name = translate(key, Texts.pretty(field.getName()));
		String about = translate(key + ".tooltip", translate(key + ".label.tooltip", ""));
		boolean locked = false;
		if (Boolean.FALSE.equals(Reflect.get(info, "conditionsMet"))) {
			locked = true;
			about = (about.isEmpty() ? "" : about + "\n") + "Does nothing right now: it depends on another setting.";
		}
		Setting s = control(entry, config, info, setting, field, name, about);
		s.readOnly = locked;
		return s;
	}

	private static Setting control(ModEntry entry, Object config, Object info, Object setting, Field field, String name, String about) {
		Class<?> type = field.getType();
		if (!ONLY_THERE.contains(entry.id + ":" + field.getName())) {
			if (type == boolean.class || type == Boolean.class) {
				return Setting.toggle(entry, name, about, "", () -> Boolean.TRUE.equals(Reflect.get(info, "value")), v -> set(info, v));
			}
			if (type.isEnum()) {
				Object[] all = type.getEnumConstants();
				return Setting.cycle(entry, name, about, "", () -> Texts.of(Reflect.call(config, "getEnumTranslatableText", Reflect.get(info, "value"), info)),
						way -> set(info, all[Math.floorMod(((Enum<?>) Reflect.get(info, "value")).ordinal() + way, all.length)]));
			}
			if (Numbers.isNumber(type)) {
				double min = (Double) Reflect.annotationValue(setting, "min"), max = (Double) Reflect.annotationValue(setting, "max");
				boolean whole = Numbers.isInteger(type);
				// The library's own default for "no maximum"
				if (max < 1e9) {
					double step = whole ? 1 : 1.0 / Math.max(1, (Integer) Reflect.annotationValue(setting, "precision"));
					return Setting.slider(entry, name, about, "", whole ? Math.ceil(min) : min, max, step, whole, () -> ((Number) Reflect.get(info, "value")).doubleValue(), v -> set(info, Numbers.convert(v, type)));
				}
				return Setting.text(entry, name, about, "", () -> Numbers.plain((Number) Reflect.get(info, "value")), text -> {
					Object v = Numbers.parse(text, type);
					if (v == null || ((Number) v).doubleValue() < (whole ? (int) min : min)) return false;
					set(info, v);
					return true;
				});
			}
			if (type == String.class && !Boolean.TRUE.equals(Reflect.annotationValue(setting, "isColor")) && Integer.valueOf(-1).equals(Reflect.annotationValue(setting, "selectionMode"))) {
				int width = (Integer) Reflect.annotationValue(setting, "width");
				return Setting.text(entry, name, about, "", () -> String.valueOf(Reflect.get(info, "value")), text -> {
					if (text.length() > width) return false;
					set(info, text);
					return true;
				});
			}
		}
		// Lists, colours, files and ids have pickers in its own menu
		return Setting.link(entry, name, about, "", () -> type == String.class ? String.valueOf(Reflect.get(info, "value")) : "");
	}

	private static void set(Object info, Object value) {
		Reflect.call(info, "setValue", value);
		Reflect.call(info, "updateFieldValue");
	}

	private static String translate(String key, String otherwise) {
		return Language.getInstance().has(key) ? Component.translatable(key).getString() : otherwise;
	}
}
