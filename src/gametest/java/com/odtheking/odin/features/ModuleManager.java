package com.odtheking.odin.features;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.odtheking.odin.clickgui.settings.RenderableSetting;

/** A stand-in for the in-game test, with the names the real mod uses (from its source). Not the real mod. */
public final class ModuleManager {
	public static final ModuleManager INSTANCE = new ModuleManager();
	public final ModuleConfig config = new ModuleConfig();
	private final Map<String, Module> modules = new LinkedHashMap<>(Map.of("Tick Timers", new Module()));

	public Map<String, Module> getModules() {
		return modules;
	}

	public Set<ModuleConfig> getConfigs() {
		return Set.of(config);
	}

	public static final class ModuleConfig {
		public int saves;

		public void save() {
			saves++;
		}
	}

	public static final class Category {
		public String getName() {
			return "Boss";
		}
	}

	public static final class Module {
		private boolean enabled;
		public int switched;
		private final Map<String, Object> settings = new LinkedHashMap<>();

		Module() {
			settings.put("Size", new NumberSetting());
			settings.put("Style", new SelectorSetting());
			settings.put("Color", new ColorSetting());
		}

		public String getName() {
			return "Tick Timers";
		}

		public String getDescription() {
			return "Displays timers for Necron, Goldor and Storm.";
		}

		public Category getCategory() {
			return new Category();
		}

		public boolean isDevModule() {
			return false;
		}

		public boolean getEnabled() {
			return enabled;
		}

		public void toggle() {
			enabled = !enabled;
			switched++;
		}

		public Map<String, Object> getSettings() {
			return settings;
		}
	}

	public static final class NumberSetting extends RenderableSetting {
		private final double step = 0.1, minimum = 0.5, maximum = 3;
		private Float value = 1f;

		NumberSetting() {
			super("Size", "How big the timers are.");
		}

		public Float getDefault() {
			return 1f;
		}

		public Float getValue() {
			return value;
		}

		public void setValue(Float v) {
			value = v;
		}
	}

	public static final class SelectorSetting extends RenderableSetting {
		private String value = "Bar";

		SelectorSetting() {
			super("Style", "How they look.");
		}

		public List<String> getOptions() {
			return List.of("Bar", "Text", "Both");
		}

		public String getValue() {
			return value;
		}

		public void setValue(String v) {
			value = v;
		}
	}

	public static final class ColorSetting extends RenderableSetting {
		ColorSetting() {
			super("Color", "Color of the timers.");
		}
	}
}
