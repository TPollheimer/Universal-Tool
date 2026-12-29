// From One For All, https://github.com/OFASkyblock/one-for-all (559a939), Copyright (c) 2026 OFASkyblock, MIT license:
// see licenses/one-for-all-MIT.txt. Changed for Universal Tool.
package at.tpollheimer.universaltool.mods;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Type;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.screens.Screen;

/**
 * MoulConfig, as used by SkyHanni.
 *
 * SkyHanni ships its own copy of MoulConfig renamed to at.hannibal2.skyhanni.deps.moulconfig, so
 * nothing here names a MoulConfig class: it uses the processor SkyHanni already built
 * (SkyHanniMod.configManager.processor), whose options have get()/set(), and tells option types
 * apart by the simple names of the editor annotations on their fields.
 */
final class MoulConfigAdapter implements Adapter {
	@Override
	public String name() {
		return "MoulConfig";
	}

	@Override
	public boolean supports(ModContainer mod) {
		return "skyhanni".equals(mod.getMetadata().getId())
				&& Reflect.findClass("at.hannibal2.skyhanni.SkyHanniMod") != null;
	}

	@Override
	public void load(ModContainer mod, ModEntry entry, Screen host) {
		Class<?> modClass = Reflect.requireClass("at.hannibal2.skyhanni.SkyHanniMod");
		Object skyHanni = Reflect.getStatic(modClass, "INSTANCE");
		Object configManager = Reflect.call(skyHanni, "getConfigManager");
		Object processor = Reflect.call(configManager, "getProcessor");
		Object configObject = Reflect.call(processor, "getConfigObject");
		Map<?, ?> categories = (Map<?, ?>) Reflect.call(processor, "getAllCategories");

		Map<String, String> categoryNames = new HashMap<>();
		for (Map.Entry<?, ?> each : categories.entrySet()) {
			categoryNames.put(String.valueOf(each.getKey()), Texts.of(Reflect.call(each.getValue(), "getDisplayName")));
		}

		for (Object category : categories.values()) {
			String categoryName = Texts.of(Reflect.call(category, "getDisplayName"));
			Object parentId = Reflect.callIfPresent(category, "getParentCategoryId");
			String parentName = parentId == null ? "" : categoryNames.getOrDefault(String.valueOf(parentId), "");
			Map<?, ?> anchors = (Map<?, ?>) Reflect.call(category, "getAccordionAnchors");

			for (Object option : (List<?>) Reflect.call(category, "getOptions")) {
				List<String> accordions = accordionChain(option, anchors);
				String path = Texts.joinPath(parentName, categoryName, String.join(" > ", accordions));
				Setting setting = read(entry, option, configObject, path);
				if (setting == null) continue;
				// Categories are SkyHanni's menu; accordions are the boxes that hold one feature's options
				setting.place(List.of(parentName, categoryName), accordions);
				Field field = Reflect.hasMethod(option, "getField", 0) ? (Field) Reflect.call(option, "getField") : null;
				setting.primary = annotation(field, "FeatureToggle") != null;
				entry.settings.add(setting);
			}
		}

		// SkyHanni's saveNow queues a save of its features file; SkyHanni writes it out itself
		entry.setSaver(() -> Reflect.call(configObject, "saveNow"));
		ModEntry.MenuOpener plain = ModMenuBridge.plainOpener(entry.id);
		entry.setOpener((parent, query) -> {
			// SkyHanni's own "open the config, searching for this" (what /sh <search> does)
			Class<?> guiManager = Reflect.findClass("at.hannibal2.skyhanni.config.ConfigGuiManager");
			if (guiManager != null) {
				Object manager = Reflect.getStatic(guiManager, "INSTANCE");
				Reflect.call(manager, "openConfigGui", query == null ? "" : query);
			} else if (plain != null) {
				plain.open(parent, query);
			} else {
				throw new Reflect.Missing("no way to open SkyHanni's config");
			}
		});
	}

	/** The accordions an option sits in, outermost first; empty when it isn't in one. */
	private static List<String> accordionChain(Object option, Map<?, ?> anchors) {
		java.util.LinkedList<String> chain = new java.util.LinkedList<>();
		Object current = option;
		for (int depth = 0; depth < 8; depth++) {
			Object id = Reflect.callIfPresent(current, "getAccordionId");
			if (!(id instanceof Integer accordionId) || accordionId < 0) break;
			Object anchor = anchors.get(accordionId);
			if (anchor == null || anchor == current) break;
			chain.addFirst(Texts.of(Reflect.call(anchor, "getName")));
			current = anchor;
		}
		return chain;
	}

	private static Setting read(ModEntry entry, Object option, Object configObject, String path) {
		Object editor = Reflect.callIfPresent(option, "getEditor");
		if (editor == null) return null;
		String editorName = editor.getClass().getSimpleName();
		// Accordions are the folders themselves; hidden editors are dev-only options
		if (editorName.contains("Accordion") || editorName.contains("Hidden") || editorName.contains("InfoText")) return null;

		String name = Texts.of(Reflect.call(option, "getName"));
		String description = Texts.of(Reflect.call(option, "getDescription"));
		Field field = Reflect.hasMethod(option, "getField", 0) ? (Field) Reflect.call(option, "getField") : null;
		Type type = (Type) Reflect.callIfPresent(option, "getType");
		Class<?> valueType = type instanceof Class<?> c ? c : null;

		Annotation slider = annotation(field, "ConfigEditorSlider");
		Annotation dropdown = annotation(field, "ConfigEditorDropdown");
		Annotation button = annotation(field, "ConfigEditorButton");

		Setting setting;
		if (annotation(field, "ConfigEditorBoolean") != null) {
			setting = Setting.toggle(entry, name, description, path,
					() -> Boolean.TRUE.equals(Reflect.call(option, "get")),
					on -> set(option, on));
		} else if (slider != null) {
			double min = ((Number) Reflect.annotationValue(slider, "minValue")).doubleValue();
			double max = ((Number) Reflect.annotationValue(slider, "maxValue")).doubleValue();
			double step = ((Number) Reflect.annotationValue(slider, "minStep")).doubleValue();
			boolean integer = valueType != null && Numbers.isInteger(valueType);
			setting = Setting.slider(entry, name, description, path, min, max, step, integer,
					() -> ((Number) Reflect.call(option, "get")).doubleValue(),
					number -> set(option, Numbers.convert(number, valueType != null ? valueType : Reflect.call(option, "get"))));
		} else if (dropdown != null) {
			setting = dropdown(entry, option, dropdown, valueType, name, description, path);
		} else if (annotation(field, "ConfigEditorText") != null && valueType == String.class) {
			setting = Setting.text(entry, name, description, path,
					() -> String.valueOf(Reflect.call(option, "get")),
					text -> {
						set(option, text);
						return true;
					});
		} else if (button != null) {
			int runnableId = ((Number) Reflect.annotationValue(button, "runnableId")).intValue();
			String label = String.valueOf(Reflect.annotationValue(button, "buttonText"));
			setting = Setting.action(entry, name, description, path, label,
					() -> Reflect.call(configObject, "executeRunnable", runnableId));
		} else {
			// Colours, keybinds, draggable lists, position editors
			setting = Setting.link(entry, name, description, path, () -> linkValue(option, field));
		}
		if (editorName.contains("Blocked")) setting.readOnly = true;
		return setting;
	}

	private static Setting dropdown(ModEntry entry, Object option, Annotation dropdown, Class<?> valueType,
									String name, String description, String path) {
		String[] values = (String[]) Reflect.annotationValue(dropdown, "values");
		if (valueType != null && valueType.isEnum()) {
			Object[] constants = valueType.getEnumConstants();
			return Setting.cycle(entry, name, description, path,
					() -> Texts.enumLabel(Reflect.call(option, "get")),
					direction -> {
						Object current = Reflect.call(option, "get");
						int index = current instanceof Enum<?> e ? e.ordinal() : 0;
						set(option, constants[Math.floorMod(index + direction, constants.length)]);
					});
		}
		if (values.length > 0 && valueType != null && Numbers.isInteger(valueType)) {
			// Stored as an index into the listed values
			return Setting.cycle(entry, name, description, path,
					() -> {
						int index = ((Number) Reflect.call(option, "get")).intValue();
						return index >= 0 && index < values.length ? values[index] : Integer.toString(index);
					},
					direction -> {
						int index = ((Number) Reflect.call(option, "get")).intValue();
						set(option, Numbers.convert(Math.floorMod(index + direction, values.length), valueType));
					});
		}
		if (values.length > 0 && valueType == String.class) {
			List<String> list = List.of(values);
			return Setting.cycle(entry, name, description, path,
					() -> String.valueOf(Reflect.call(option, "get")),
					direction -> {
						int index = list.indexOf(String.valueOf(Reflect.call(option, "get")));
						set(option, list.get(Math.floorMod(index + direction, list.size())));
					});
		}
		return Setting.link(entry, name, description, path, () -> String.valueOf(Reflect.call(option, "get")));
	}

	private static void set(Object option, Object value) {
		Object ok = Reflect.call(option, "set", value);
		if (Boolean.FALSE.equals(ok)) throw new IllegalStateException("SkyHanni refused the value " + value);
	}

	private static String linkValue(Object option, Field field) {
		Object value = Reflect.call(option, "get");
		if (value == null) return "";
		if (value instanceof Collection<?> collection) return collection.size() + " entries";
		if (annotation(field, "ConfigEditorKeybind") != null && value instanceof Integer key) return KeyNames.of(key);
		if (annotation(field, "ConfigEditorColour") != null) return "colour";
		String text = Texts.of(value);
		return text.length() > 24 ? "" : text;
	}

	/** Finds an annotation on the field by simple name, since SkyHanni's copy lives in a renamed package. */
	private static Annotation annotation(Field field, String simpleName) {
		if (field == null) return null;
		for (Annotation annotation : field.getAnnotations()) {
			if (annotation.annotationType().getSimpleName().equals(simpleName)) return annotation;
		}
		return null;
	}
}
