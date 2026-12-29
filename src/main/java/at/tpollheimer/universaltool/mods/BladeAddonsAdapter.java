package at.tpollheimer.universaltool.mods;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

/**
 * blade-addons and its library practical-config (both CC0; written from their source). Its menu is made of widgets that
 * hold a way to read and to write their setting, so the menu is built once, never shown, and its widgets are read.
 */
final class BladeAddonsAdapter implements Adapter {
	private static final String CONFIG = "blade.addon.utils.config.Config";

	@Override
	public String name() {
		return "blade-addons";
	}

	@Override
	public boolean supports(ModContainer mod) {
		return "blade-addons".equals(mod.getMetadata().getId()) && Reflect.findClass(CONFIG) != null;
	}

	@Override
	public void load(ModContainer mod, ModEntry entry, Screen host) {
		Class<?> config = Reflect.requireClass(CONFIG);
		Object menu = callCreate(config, host);
		for (Object category : (List<?>) Reflect.get(Reflect.get(menu, "categories"), "categories")) {
			read(entry, List.of(String.valueOf(Reflect.get(category, "name"))), List.of(), (List<?>) Reflect.get(category, "widgets"));
		}
		entry.setSaver(() -> Reflect.call(Reflect.getStatic(config, "manager"), "save"));
		entry.setOpener((parent, query) -> {
			Screen screen = (Screen) callCreate(config, parent);
			ModList.setScreen(screen);
			if (query != null) Reflect.call(Reflect.get(screen, "search"), "setValue", query);
		});
	}

	private static Object callCreate(Class<?> config, Screen parent) {
		return Reflect.callStatic(config, "createScreen", parent);
	}

	private static void read(ModEntry entry, List<String> page, List<String> group, List<?> widgets) {
		for (Object w : widgets) {
			if (!(w instanceof AbstractWidget widget)) continue;
			String name = widget.getMessage().getString(), kind = w.getClass().getSimpleName();
			if (kind.equals("ConfigSection")) {
				List<String> inner = new ArrayList<>(group);
				inner.add(name);
				read(entry, page, inner, (List<?>) Reflect.call(w, "children"));
			} else if (!name.isBlank()) entry.settings.add(control(entry, w, kind, name).place(page, group));
		}
	}

	@SuppressWarnings("unchecked")
	private static Setting control(ModEntry entry, Object w, String kind, String name) {
		switch (kind) {
			case "ConfigBool" -> {
				Supplier<Boolean> get = (Supplier<Boolean>) Reflect.get(w, "supplier");
				Consumer<Boolean> set = (Consumer<Boolean>) Reflect.get(w, "consumer");
				return Setting.toggle(entry, name, "", "", get::get, set);
			}
			case "ConfigInt", "ConfigDouble", "ConfigFloat" -> {
				Supplier<Number> get = (Supplier<Number>) Reflect.get(w, "supplier");
				Consumer<Object> set = (Consumer<Object>) Reflect.get(w, "consumer");
				Class<?> type = kind.equals("ConfigInt") ? Integer.class : kind.equals("ConfigFloat") ? Float.class : Double.class;
				return Setting.slider(entry, name, "", "", number(w, "min"), number(w, "max"), number(w, "step"), type == Integer.class,
						() -> get.get().doubleValue(), v -> set.accept(Numbers.convert(v, type)));
			}
			case "ConfigOptions" -> {
				Object list = Reflect.get(w, "list");
				Object[] all = (Object[]) Reflect.get(list, "options");
				Supplier<Object> get = (Supplier<Object>) Reflect.get(w, "supplier");
				Consumer<Object> set = (Consumer<Object>) Reflect.get(list, "consumer");
				return Setting.cycle(entry, name, "", "", () -> Texts.enumLabel(get.get()),
						way -> set.accept(all[Math.floorMod(List.of(all).indexOf(get.get()) + way, all.length)]));
			}
			case "ConfigString" -> {
				// A text box: setting its text is what typing does, up to its longest text
				EditBox box = (EditBox) w;
				return Setting.text(entry, name, "", "", box::getValue, text -> {
					String before = box.getValue();
					box.setValue(text);
					if (box.getValue().equals(text)) return true;
					box.setValue(before);
					return false;
				});
			}
			default -> {
				return Setting.link(entry, name, "", "", () -> "");
			}
		}
	}

	private static double number(Object w, String field) {
		return ((Number) Reflect.get(w, field)).doubleValue();
	}
}
