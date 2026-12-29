package net.sbo.mod.settings;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** A stand-in for the in-game test, with the names the real mod uses (from its source). Not the real mod. */
public final class Settings {
	public static final Settings INSTANCE = new Settings();
	private final List<Object> elements = new ArrayList<>();
	public final BooleanEntry announcer = new BooleanEntry("Loot Announcer Screen", "Shows a title for rare Diana drops.", null);
	public final BooleanEntry risky = new BooleanEntry("Risky Thing", "Does something.", "This could get you banned.");
	public int saves;

	public Collection<Category> getChildren() {
		return List.of(new Category());
	}

	public void save(boolean autosave) {
		saves++;
	}

	public static final class Category {
		private final List<Object> elements = List.of(INSTANCE.announcer, INSTANCE.risky);

		public String getSection() {
			return "Diana";
		}

		public String getName() {
			return "Drops";
		}

		public Collection<Category> getChildren() {
			return List.of();
		}
	}

	public abstract static class ConfigEntry {
		private final String name, description, warning;

		ConfigEntry(String name, String description, String warning) {
			this.name = name;
			this.description = description;
			this.warning = warning;
		}

		public String getName() {
			return name;
		}

		public String getDescription() {
			return description;
		}

		public String getWarning() {
			return warning;
		}

		public String getRisk() {
			return null;
		}

		public String getUnder() {
			return null;
		}

		public List<Object> getRequirements() {
			return List.of();
		}
	}

	public static final class BooleanEntry extends ConfigEntry {
		private Boolean value = false;

		BooleanEntry(String name, String description, String warning) {
			super(name, description, warning);
		}

		public Boolean getValue() {
			return value;
		}

		public void set(Object v) {
			value = (Boolean) v;
		}
	}
}
