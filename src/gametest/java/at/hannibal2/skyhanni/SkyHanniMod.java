package at.hannibal2.skyhanni;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.Field;
import java.lang.reflect.Type;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A stand-in for the in-game test, with the names the real mod uses (from its source). Not the real mod. */
public final class SkyHanniMod {
	public static final SkyHanniMod INSTANCE = new SkyHanniMod();
	private final ConfigManager configManager = new ConfigManager();

	public ConfigManager getConfigManager() {
		return configManager;
	}

	@Retention(RetentionPolicy.RUNTIME)
	public @interface ConfigEditorBoolean {
	}

	@Retention(RetentionPolicy.RUNTIME)
	public @interface FeatureToggle {
	}

	@Retention(RetentionPolicy.RUNTIME)
	public @interface ConfigEditorColour {
	}

	@Retention(RetentionPolicy.RUNTIME)
	public @interface ConfigEditorSlider {
		float minValue();

		float maxValue();

		float minStep();
	}

	@Retention(RetentionPolicy.RUNTIME)
	public @interface ConfigEditorDropdown {
		String[] values() default {};
	}

	public enum Place {
		TOP_LEFT, TOP_RIGHT
	}

	public static final class Config {
		@ConfigEditorBoolean
		@FeatureToggle
		public boolean title = true;
		@ConfigEditorSlider(minValue = 1, maxValue = 50000000, minStep = 1)
		public int minimumTitle = 5000000;
		@ConfigEditorDropdown
		public Place place = Place.TOP_LEFT;
		@ConfigEditorColour
		public String color = "0:255:1:1:1";
		public int saves;

		public void saveNow() {
			saves++;
		}
	}

	public static final class ConfigManager {
		private final Processor processor = new Processor();

		public Processor getProcessor() {
			return processor;
		}
	}

	public static final class Processor {
		private final Config config = new Config();

		public Config getConfigObject() {
			return config;
		}

		public Map<String, Category> getAllCategories() {
			Map<String, Category> out = new LinkedHashMap<>();
			out.put("misc", new Category("Misc", null, List.of()));
			Option box = new Option(config, null, "Item Warnings", "", -1, new AccordionEditor());
			out.put("tracker", new Category("Tracker", "misc", List.of(box,
					new Option(config, "title", "Title Warning", "Show a title for expensive item pickups.", 7, new Editor()),
					new Option(config, "minimumTitle", "Title Price", "Items above this price will show up as a title.", 7, new Editor()),
					new Option(config, "place", "Place", "Where the title is.", 7, new Editor()),
					new Option(config, "color", "Color", "Of the title.", -1, new Editor()))));
			return out;
		}
	}

	public record Category(String getDisplayName, String getParentCategoryId, List<Option> getOptions) {
		public Map<Integer, Option> getAccordionAnchors() {
			return getOptions.isEmpty() ? Map.of() : Map.of(7, getOptions.getFirst());
		}
	}

	public static class Editor {
	}

	public static final class AccordionEditor extends Editor {
	}

	public record Option(Config config, String field, String getName, String getDescription, int getAccordionId, Editor getEditor) {
		public Field getField() {
			try {
				return field == null ? null : Config.class.getField(field);
			} catch (NoSuchFieldException e) {
				throw new IllegalStateException(e);
			}
		}

		public Type getType() {
			return getField() == null ? null : getField().getType();
		}

		public Object get() {
			try {
				return getField().get(config);
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}

		public boolean set(Object value) {
			try {
				getField().set(config, value);
				return true;
			} catch (IllegalAccessException e) {
				return false;
			}
		}
	}
}
