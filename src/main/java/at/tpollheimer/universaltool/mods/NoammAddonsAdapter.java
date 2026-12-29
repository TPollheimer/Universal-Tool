package at.tpollheimer.universaltool.mods;

import java.util.Collection;
import java.util.List;

import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.screens.Screen;

/**
 * NoammAddons (GPL-3.0; written from its source), only its "legit" build. The "cheat" build has features that play for
 * you, which Hypixel bans: those are never switched on from here, so that build only gets a button for its own menu.
 */
final class NoammAddonsAdapter implements Adapter {
	private static final String PKG = "com.github.noamm9.", MOD = PKG + "NoammAddons", FEATURES = PKG + "features.FeatureManager",
			CONFIG = PKG + "config.ConfigManager", GUI = PKG + "ui.clickgui.ClickGuiScreen";

	@Override
	public String name() {
		return "NoammAddons";
	}

	@Override
	public boolean supports(ModContainer mod) {
		return "noammaddons".equals(mod.getMetadata().getId()) && Reflect.findClass(FEATURES) != null;
	}

	@Override
	public void load(ModContainer mod, ModEntry entry, Screen host) {
		entry.setOpener((parent, query) -> {
			try {
				Object gui = Reflect.requireClass(GUI).getConstructor().newInstance();
				if (query != null) Reflect.call(gui, "setSearchQuery", query);
				ModList.setScreen((Screen) gui);
			} catch (ReflectiveOperationException e) {
				throw new Reflect.Missing("its menu can't be opened", e);
			}
		});
		// Unknown counts as the cheat build
		if (!Boolean.FALSE.equals(Reflect.getStatic(Reflect.requireClass(MOD), "isCheat"))) {
			entry.settings.add(Setting.link(entry, entry.name + " settings", "This is the \"cheat\" build. It has features that play for you, and Hypixel bans for those, so its settings can't be changed from here. The \"legit\" build's can.", "", () -> ""));
			return;
		}
		Object features = Reflect.getStatic(Reflect.requireClass(FEATURES), "INSTANCE");
		for (Object feature : (Collection<?>) Reflect.call(features, "getFeatures")) read(entry, feature);
		entry.setSaver(() -> Reflect.call(Reflect.getStatic(Reflect.requireClass(CONFIG), "INSTANCE"), "save"));
	}

	private static void read(ModEntry entry, Object feature) {
		String name = String.valueOf(Reflect.call(feature, "getName"));
		String page = Texts.pretty(((Enum<?>) Reflect.call(feature, "getCategory")).name());
		Setting on = Setting.toggle(entry, name, text(Reflect.call(feature, "getDescription")), "", () -> Boolean.TRUE.equals(Reflect.get(feature, "enabled")), v -> {
			// Its own switch also starts and stops the feature
			if (v != Boolean.TRUE.equals(Reflect.get(feature, "enabled"))) Reflect.call(feature, "toggle");
		});
		on.primary = true;
		entry.settings.add(on.place(List.of(page), List.of(name)));
		String section = "";
		for (Object s : (Collection<?>) Reflect.call(feature, "getConfigSettings")) {
			if (Reflect.call(s, "getSection") instanceof String next) section = next;
			// Hidden in its own menu too, until another setting is on
			if (!Boolean.TRUE.equals(Reflect.call(Reflect.call(s, "getVisibility"), "invoke"))) continue;
			entry.settings.add(control(entry, s).place(List.of(page), List.of(name, section)));
		}
	}

	private static Setting control(ModEntry entry, Object s) {
		String name = String.valueOf(Reflect.call(s, "getName")), about = text(Reflect.call(s, "getDescription"));
		switch (s.getClass().getSimpleName()) {
			case "ToggleSetting" -> {
				return Setting.toggle(entry, name, about, "", () -> Boolean.TRUE.equals(Reflect.call(s, "getValue")), v -> Reflect.call(s, "setValue", v));
			}
			case "SliderSetting" -> {
				Number min = (Number) Reflect.call(s, "getMin"), step = (Number) Reflect.call(s, "getStep");
				boolean whole = Numbers.isInteger(min.getClass()) && Numbers.isInteger(step.getClass());
				return Setting.slider(entry, name, about, "", min.doubleValue(), ((Number) Reflect.call(s, "getMax")).doubleValue(), step.doubleValue(), whole,
						() -> ((Number) Reflect.call(s, "getValue")).doubleValue(), v -> Reflect.call(s, "setValue", Reflect.call(s, "snapToStep", v)));
			}
			case "DropdownSetting" -> {
				List<?> all = (List<?>) Reflect.call(s, "getOptions");
				return Setting.cycle(entry, name, about, "", () -> String.valueOf(all.get((Integer) Reflect.call(s, "getValue"))),
						way -> Reflect.call(s, "setValue", Math.floorMod((Integer) Reflect.call(s, "getValue") + way, all.size())));
			}
			case "TextInputSetting" -> {
				return Setting.text(entry, name, about, "", () -> String.valueOf(Reflect.call(s, "getValue")), text -> {
					Reflect.call(s, "setValue", text);
					return true;
				});
			}
			default -> {
				return Setting.link(entry, name, about, "", () -> "");
			}
		}
	}

	private static String text(Object o) {
		return o == null ? "" : o.toString();
	}
}
