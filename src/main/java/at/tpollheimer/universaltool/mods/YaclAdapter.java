// From One For All, https://github.com/OFASkyblock/one-for-all (559a939), Copyright (c) 2026 OFASkyblock, MIT license:
// see licenses/one-for-all-MIT.txt. Changed for Universal Tool.
package at.tpollheimer.universaltool.mods;

import java.util.Collection;
import java.util.function.Function;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.screens.Screen;

/**
 * YetAnotherConfigLib (Skyblocker, and any other mod built on it).
 *
 * YACL has no registry of configs: a mod builds its options in code when its screen is opened.
 * So this asks the mod for its Mod Menu screen, takes the finished YetAnotherConfigLib object out
 * of it (YACLScreen.config is public) and walks categories, groups and options. Writes go through
 * Option.requestSet + applyValue, the same path YACL's own Save button takes, and saving calls the
 * mod's own save function.
 */
final class YaclAdapter implements Adapter {
	private static final String YACL_MOD = "yet_another_config_lib_v3";
	private static final String PKG = "dev.isxander.yacl3.";
	private static final String SCREEN = PKG + "gui.YACLScreen";

	@Override
	public String name() {
		return "YACL";
	}

	@Override
	public boolean supports(ModContainer mod) {
		boolean usesYacl = mod.getMetadata().getDependencies().stream().anyMatch(d -> YACL_MOD.equals(d.getModId()));
		return usesYacl && builder(mod.getMetadata().getId()) != null;
	}

	/**
	 * How to build a mod's menu. Skyblocker is asked directly, so it works without Mod Menu
	 * installed; anything else goes through its Mod Menu factory.
	 */
	private static Function<Screen, Screen> builder(String modId) {
		if (Skyblocker.isSkyblocker(modId)) {
			return parent -> Skyblocker.createGui(parent, null);
		}
		return ModMenuBridge.factory(modId);
	}

	@Override
	public void load(ModContainer mod, ModEntry entry, Screen host) {
		String modId = mod.getMetadata().getId();
		Function<Screen, Screen> factory = builder(modId);
		if (factory == null) {
			throw new Reflect.Missing("no way to build its menu");
		}
		Screen screen;
		// Skyblocker builds its menu through Dandelion, which draws it with MoulConfig unless the
		// player picked YACL. For reading, ask for the YACL version for a moment, then put the
		// player's choice back before anything can save it.
		Runnable restore = Skyblocker.forceYaclBackend(modId);
		try {
			screen = factory.apply(host);
		} finally {
			restore.run();
		}
		if (!Reflect.isA(screen, SCREEN)) {
			throw new Reflect.Missing("its menu is " + (screen == null ? "null" : screen.getClass().getName()) + ", not a YACL screen");
		}
		Object config = Reflect.get(screen, "config");
		readConfig(entry, config);

		Runnable save = (Runnable) Reflect.call(config, "saveFunction");
		entry.setSaver(save);
		entry.setOpener((parent, query) -> {
			// Opens the menu the player normally sees (MoulConfig or YACL), searching where it can
			Screen own = Skyblocker.isSkyblocker(modId) ? Skyblocker.createGui(parent, query) : factory.apply(parent);
			ModList.setScreen(own);
			// The tabs only exist once the screen is shown, so search after setScreen
			if (query != null && !query.isBlank() && Reflect.hasMethod(own, "updateGlobalSearch", 1)) {
				Reflect.call(own, "updateGlobalSearch", query);
			}
		});
	}

	/** Walks a built YetAnotherConfigLib object (categories, groups, options) into hub settings. */
	static void readConfig(ModEntry entry, Object config) {
		for (Object category : (Collection<?>) Reflect.call(config, "categories")) {
			String categoryName = Texts.of(Reflect.call(category, "name"));
			for (Object group : (Collection<?>) Reflect.call(category, "groups")) {
				boolean root = Boolean.TRUE.equals(Reflect.callIfPresent(group, "isRoot"));
				String groupName = root ? "" : Texts.of(Reflect.call(group, "name"));
				String path = Texts.joinPath(categoryName, groupName);
				if (Reflect.isA(group, PKG + "api.ListOption")) {
					// A list of values (like a list of item names): YACL's own editor does that better
					entry.settings.add(Setting.link(entry, groupName, description(group), categoryName,
							() -> sizeOf(Reflect.call(group, "pendingValue")) + " entries").place(java.util.List.of(categoryName), java.util.List.of()));
					continue;
				}
				for (Object option : (Collection<?>) Reflect.call(group, "options")) {
					Setting setting;
					try {
						setting = read(entry, option, path);
					} catch (RuntimeException e) {
						// One odd option shouldn't cost the player the whole mod
						String name = name(option);
						ModList.LOG.warn("{}: couldn't read the option \"{}\"", entry.name, name, e);
						if (name.isEmpty()) continue;
						setting = Setting.link(entry, name, "This one can only be changed in the mod's own menu.", path, () -> "");
					}
					if (setting == null) continue;
					// A YACL group is sometimes one feature, sometimes a bucket of unrelated ones;
					// the featurizer decides that from whether the group has a main switch
					setting.place(java.util.List.of(categoryName), java.util.List.of(groupName));
					entry.settings.add(setting);
				}
			}
		}
	}

	private static String sizeOf(Object list) {
		return list instanceof Collection<?> c ? Integer.toString(c.size()) : "?";
	}

	private static String name(Object option) {
		try {
			return Texts.of(Reflect.call(option, "name"));
		} catch (RuntimeException e) {
			return "";
		}
	}

	private static String description(Object optionOrGroup) {
		Object description = Reflect.callIfPresent(optionOrGroup, "description");
		if (description == null) return "";
		Object text = Reflect.callIfPresent(description, "text");
		return Texts.of(text);
	}

	private static Setting read(ModEntry entry, Object option, String path) {
		Object controller = Reflect.call(option, "controller");
		String controllerName = controller.getClass().getSimpleName();
		if (controllerName.contains("Label")) return null; // just a line of text in YACL's menu
		if (Reflect.isA(option, PKG + "api.ButtonOption")) {
			// Runs something instead of holding a value: YACL throws if you ask a button for one
			Setting button = Setting.link(entry, Texts.of(Reflect.call(option, "name")), description(option), path,
					() -> Texts.of(Reflect.callIfPresent(controller, "formatValue")));
			if (Boolean.FALSE.equals(Reflect.callIfPresent(option, "available"))) button.readOnly = true;
			return button;
		}
		// Re-read from the mod: drops anything the temporary backend switch left in the pending value
		Reflect.callIfPresent(option, "forgetPendingValue");
		String name = Texts.of(Reflect.call(option, "name"));
		String description = description(option);
		Object value = Reflect.call(option, "pendingValue");

		Setting setting;
		if (Reflect.isA(controller, PKG + "gui.controllers.cycling.ICyclingController")) {
			setting = Setting.cycle(entry, name, description, path,
					() -> Texts.of(Reflect.call(controller, "formatValue")),
					direction -> {
						int length = (Integer) Reflect.call(controller, "getCycleLength");
						int current = (Integer) Reflect.call(controller, "getPendingValue");
						Reflect.call(controller, "setPendingValue", Math.floorMod(current + direction, length));
						apply(option);
					});
		} else if (value instanceof Number && Reflect.isA(controller, PKG + "gui.controllers.string.IStringController")) {
			// A box to type a number in. YACL calls these sliders too, but without a limit they'd
			// run from 0 to 3e38, and one drag would write nonsense into the mod's config
			double min = ((Number) Reflect.call(controller, "min")).doubleValue();
			double max = ((Number) Reflect.call(controller, "max")).doubleValue();
			setting = Setting.text(entry, name, description, path,
					() -> Numbers.plain((Number) Reflect.call(option, "pendingValue")),
					text -> {
						Object number = Numbers.parse(text, value.getClass());
						// Checked before it's squeezed into an int, where a huge number would wrap around
						Object typed = Numbers.parse(text, Double.class);
						if (number == null || typed == null) return false;
						double d = (Double) typed;
						if (!(d >= min && d <= max) || Double.isInfinite(d)) return false;
						Reflect.call(option, "requestSet", number);
						apply(option);
						return true;
					});
		} else if (Reflect.isA(controller, PKG + "gui.controllers.slider.ISliderController")) {
			double min = ((Number) Reflect.call(controller, "min")).doubleValue();
			double max = ((Number) Reflect.call(controller, "max")).doubleValue();
			double interval = ((Number) Reflect.call(controller, "interval")).doubleValue();
			boolean integer = value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte;
			setting = Setting.slider(entry, name, description, path, min, max, interval, integer,
					() -> ((Number) Reflect.call(option, "pendingValue")).doubleValue(),
					number -> {
						Object current = Reflect.call(option, "pendingValue");
						Reflect.call(option, "requestSet", Numbers.convert(number, current));
						apply(option);
					});
		} else if (value instanceof Boolean) {
			setting = Setting.toggle(entry, name, description, path,
					() -> (Boolean) Reflect.call(option, "pendingValue"),
					on -> {
						Reflect.call(option, "requestSet", on);
						apply(option);
					});
		} else if (controllerName.contains("EnumDropdown") && Reflect.hasMethod(controller, "getAllowedValues", 0)) {
			// An enum shown as a dropdown: stepping through the allowed values is easier than typing one
			setting = Setting.cycle(entry, name, description, path,
					() -> Texts.of(Reflect.call(controller, "formatValue")),
					direction -> {
						java.util.List<?> allowed = (java.util.List<?>) Reflect.call(controller, "getAllowedValues");
						if (allowed.isEmpty()) return;
						int current = allowed.indexOf(Reflect.call(controller, "getString"));
						Object next = allowed.get(Math.floorMod(current + direction, allowed.size()));
						Reflect.call(controller, "setFromString", String.valueOf(next));
						apply(option);
					});
		} else if (Reflect.isA(controller, PKG + "gui.controllers.string.IStringController")
				&& !controllerName.contains("Color") && !controllerName.contains("Item")) {
			setting = Setting.text(entry, name, description, path,
					() -> (String) Reflect.call(controller, "getString"),
					text -> {
						Object valid = Reflect.callIfPresent(controller, "isInputValid", text);
						if (Boolean.FALSE.equals(valid)) return false;
						Reflect.call(controller, "setFromString", text);
						apply(option);
						return true;
					});
		} else {
			// Buttons, colours, items, keybinds and anything newer than this adapter
			setting = Setting.link(entry, name, description, path, () -> Texts.of(Reflect.callIfPresent(controller, "formatValue")));
		}
		Object available = Reflect.callIfPresent(option, "available");
		if (Boolean.FALSE.equals(available)) setting.readOnly = true;
		return setting;
	}

	private static void apply(Object option) {
		Reflect.call(option, "applyValue");
	}
}
