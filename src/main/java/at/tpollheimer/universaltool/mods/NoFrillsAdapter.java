package at.tpollheimer.universaltool.mods;

import java.util.List;

import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.screens.Screen;

/**
 * NoFrills (GPL-3.0; written from its source). Its menu builds a list of categories with modules, each switched on and
 * off as a whole. A module's own options are listed too, but its widgets don't say which setting they change, so those
 * open NoFrills' menu.
 */
final class NoFrillsAdapter implements Adapter {
	private static final String GUI = "nofrills.hud.clickgui.ClickGui", CONFIG = "nofrills.config.Config";

	@Override
	public String name() {
		return "NoFrills";
	}

	@Override
	public boolean supports(ModContainer mod) {
		return "nofrills".equals(mod.getMetadata().getId()) && Reflect.findClass(GUI) != null;
	}

	@Override
	public void load(ModContainer mod, ModEntry entry, Screen host) {
		for (Object category : (List<?>) Reflect.callStatic(Reflect.requireClass(GUI), "buildCategories")) {
			String page = String.valueOf(Reflect.get(category, "title"));
			for (Object module : (List<?>) Reflect.get(category, "features")) readModule(entry, page, module);
		}
		entry.setSaver(() -> Reflect.callStatic(Reflect.requireClass(CONFIG), "save"));
		entry.setOpener((parent, query) -> {
			try {
				Screen gui = (Screen) Reflect.requireClass(GUI).getConstructor().newInstance();
				ModList.setScreen(gui);
				// The search box only exists once the menu is shown
				if (query != null) Reflect.call(Reflect.get(gui, "searchBox"), "setValue", query);
			} catch (ReflectiveOperationException e) {
				throw new Reflect.Missing("its menu can't be opened", e);
			}
		});
	}

	private static void readModule(ModEntry entry, String page, Object module) {
		String name = Texts.of(Reflect.get(module, "activeText"));
		Object feature = Reflect.get(module, "feature"), element = Reflect.get(module, "element");
		String about = String.valueOf(Reflect.call(Reflect.get(module, "label"), "getTooltip"));
		Setting on = Setting.toggle(entry, "Enabled", about, "",
				() -> Boolean.TRUE.equals(element != null ? Reflect.call(element, "isAdded") : Reflect.call(feature, "isActive")),
				v -> {
					// What its own menu does on a click: a HUD element also needs its feature on
					if (element == null) Reflect.call(feature, "setActive", v);
					else {
						if (v && !Boolean.TRUE.equals(Reflect.call(feature, "isActive"))) Reflect.call(feature, "setActive", true);
						Reflect.call(Reflect.get(element, "added"), "set", v);
					}
				});
		on.primary = true;
		entry.settings.add(on.place(List.of(page), List.of(name)));
		Object options = Reflect.get(module, "options");
		if (options == null) return;
		for (Object row : (List<?>) Reflect.get(options, "settings")) {
			String kind = row.getClass().getSimpleName();
			if (kind.equals("Separator") || kind.equals("Description")) continue;
			Object label = null;
			for (Object child : (List<?>) Reflect.call(row, "children")) {
				if (label == null && Reflect.isASimple(child, "PlainLabel")) label = child;
			}
			if (label == null) continue;
			entry.settings.add(Setting.link(entry, String.valueOf(Reflect.call(label, "getText")), String.valueOf(Reflect.call(label, "getTooltip")), "", () -> "")
					.place(List.of(page), List.of(name)));
		}
	}
}
