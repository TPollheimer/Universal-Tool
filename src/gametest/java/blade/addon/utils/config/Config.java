package blade.addon.utils.config;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A stand-in for the in-game test, with the names the real mod uses (from its source). Not the real mod. */
public final class Config {
	public static final Manager manager = new Manager();
	public static boolean timer;
	public static int chests = 50;
	public static double range = 3;
	public static When when = When.ALWAYS;
	public static String prefix = "§6[BA]";

	public enum When {
		ALWAYS, IN_BOSS
	}

	public static Screen createScreen(Screen parent) {
		Menu menu = new Menu();
		Category dungeons = new Category("Dungeons");
		Section croesus = new Section("Croesus");
		croesus.children.add(new ConfigInt("Warning at chest", () -> chests, v -> chests = v, 1, 1, 60));
		croesus.children.add(new ConfigOptions<>("Display when", When.values(), () -> when, v -> when = v));
		dungeons.widgets.add(croesus.asConfigSection());
		dungeons.widgets.add(new ConfigBool("Secret spawn timer", () -> timer, v -> timer = v));
		dungeons.widgets.add(new ConfigDouble("Hiding range", () -> range, v -> range = v, 1, 0, 7));
		dungeons.widgets.add(new ConfigString("Message prefix", () -> prefix, v -> prefix = v));
		dungeons.widgets.add(new ConfigColor("Archer color"));
		menu.categories.categories.add(dungeons);
		return menu;
	}

	public static final class Manager {
		public int saves;

		public void save() {
			saves++;
		}
	}

	public static final class Menu extends Screen {
		private final Categories categories = new Categories();

		Menu() {
			super(Component.literal("Blade Addons"));
		}
	}

	public static final class Categories {
		private final ArrayList<Category> categories = new ArrayList<>();
	}

	public static final class Category {
		public final String name;
		public final ArrayList<AbstractWidget> widgets = new ArrayList<>();

		Category(String name) {
			this.name = name;
		}
	}

	private static final class Section {
		private final String name;
		private final List<AbstractWidget> children = new ArrayList<>();

		Section(String name) {
			this.name = name;
		}

		ConfigSection asConfigSection() {
			return new ConfigSection(name, children);
		}
	}

	public abstract static class Widget extends AbstractWidget {
		Widget(String name) {
			super(0, 0, 100, 20, Component.literal(name));
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
		}
	}

	public static final class ConfigSection extends Widget {
		private final List<AbstractWidget> children;

		ConfigSection(String name, List<AbstractWidget> children) {
			super(name);
			this.children = children;
		}

		public List<AbstractWidget> children() {
			return children;
		}
	}

	public static final class ConfigBool extends Widget {
		private final Supplier<Boolean> supplier;
		private final Consumer<Boolean> consumer;

		ConfigBool(String name, Supplier<Boolean> supplier, Consumer<Boolean> consumer) {
			super(name);
			this.supplier = supplier;
			this.consumer = consumer;
		}
	}

	public static final class ConfigInt extends Widget {
		private final int step, min, max;
		private final Supplier<Integer> supplier;
		private final Consumer<Integer> consumer;

		ConfigInt(String name, Supplier<Integer> supplier, Consumer<Integer> consumer, int step, int min, int max) {
			super(name);
			this.supplier = supplier;
			this.consumer = consumer;
			this.step = step;
			this.min = min;
			this.max = max;
		}
	}

	public static final class ConfigDouble extends Widget {
		private final double step, min, max;
		private final Supplier<Double> supplier;
		private final Consumer<Double> consumer;

		ConfigDouble(String name, Supplier<Double> supplier, Consumer<Double> consumer, double step, double min, double max) {
			super(name);
			this.supplier = supplier;
			this.consumer = consumer;
			this.step = step;
			this.min = min;
			this.max = max;
		}
	}

	public static final class ConfigOptions<T> extends Widget {
		private final OptionsList<T> list;
		private final Supplier<T> supplier;

		ConfigOptions(String name, T[] options, Supplier<T> supplier, Consumer<T> consumer) {
			super(name);
			this.list = new OptionsList<>(options, consumer);
			this.supplier = supplier;
		}
	}

	static final class OptionsList<T> {
		private final T[] options;
		private final Consumer<T> consumer;

		OptionsList(T[] options, Consumer<T> consumer) {
			this.options = options;
			this.consumer = consumer;
		}
	}

	public static final class ConfigString extends EditBox {
		ConfigString(String name, Supplier<String> supplier, Consumer<String> consumer) {
			super(Minecraft.getInstance().font, 100, 40, Component.literal(name));
			setMaxLength(100);
			setValue(supplier.get());
			setResponder(text -> consumer.accept(text.replace('&', '§')));
		}
	}

	public static final class ConfigColor extends Widget {
		ConfigColor(String name) {
			super(name);
		}
	}
}
