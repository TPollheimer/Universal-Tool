package com.github.noamm9.features;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** A stand-in for the in-game test, with the names the real mod uses (from its source). Not the real mod. */
public final class FeatureManager {
	public static final FeatureManager INSTANCE = new FeatureManager();
	public final Feature feature = new Feature();

	public Set<Feature> getFeatures() {
		return Set.of(feature);
	}

	public enum CategoryType {
		GENERAL, FLOOR7
	}

	public static final class Feature {
		public boolean enabled;
		public int started;
		private final Set<ConfigHolder> settings = new LinkedHashSet<>(List.of(new ToggleSetting("Only Leader", true, true), new ToggleSetting("Hidden One", true, false),
				new SliderSetting(), new DropdownSetting(), new TextInputSetting()));

		public String getName() {
			return "Party Helper";
		}

		public String getDescription() {
			return null;
		}

		public CategoryType getCategory() {
			return CategoryType.GENERAL;
		}

		public void toggle() {
			enabled = !enabled;
			if (enabled) started++;
		}

		public Set<ConfigHolder> getConfigSettings() {
			return settings;
		}
	}

	public interface Function0 {
		Object invoke();
	}

	public abstract static class ConfigHolder {
		private final String name;
		private final boolean visible;
		private Object value;

		ConfigHolder(String name, Object value, boolean visible) {
			this.name = name;
			this.value = value;
			this.visible = visible;
		}

		public String getName() {
			return name;
		}

		public String getDescription() {
			return "About " + name + ".";
		}

		public String getSection() {
			return name.equals("Delay") ? "Timing" : null;
		}

		public Function0 getVisibility() {
			return () -> visible;
		}

		public Object getValue() {
			return value;
		}

		public void setValue(Object v) {
			value = v;
		}
	}

	public static final class ToggleSetting extends ConfigHolder {
		ToggleSetting(String name, boolean value, boolean visible) {
			super(name, value, visible);
		}
	}

	public static final class SliderSetting extends ConfigHolder {
		SliderSetting() {
			super("Delay", 0.5f, true);
		}

		public Number getMin() {
			return 0f;
		}

		public Number getMax() {
			return 2f;
		}

		public Number getStep() {
			return 0.1f;
		}

		public Number snapToStep(double v) {
			return (float) (Math.round(v / 0.1) * 0.1);
		}
	}

	public static final class DropdownSetting extends ConfigHolder {
		DropdownSetting() {
			super("Mode", 0, true);
		}

		public List<String> getOptions() {
			return List.of("Chat", "Title");
		}
	}

	public static final class TextInputSetting extends ConfigHolder {
		TextInputSetting() {
			super("Message", "§aready", true);
		}
	}
}
