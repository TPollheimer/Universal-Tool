package com.teamresourceful.resourcefulconfig.common.config;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.teamresourceful.resourcefulconfig.api.types.elements.ResourcefulConfigEntryElement;
import com.teamresourceful.resourcefulconfig.api.types.options.Option;

/** A stand-in for the in-game test, with the names the real mod uses (from its source). Not the real mod. */
public final class Configurations {
	public static final Configurations INSTANCE = new Configurations();
	public final Config config = new Config("SkyOcean", Map.of("mining", new Config("Mining", Map.of(), List.of(
			new Entry("petDropTitle", Type.BOOLEAN, true), new Entry("cooldown", Type.INTEGER, 30)))), List.of());

	public Set<String> getConfigsForMod(String mod) {
		return mod.equals("skyocean") ? Set.of("skyocean:config") : Set.of();
	}

	public Config getConfig(String id) {
		return config;
	}

	@Retention(RetentionPolicy.RUNTIME)
	public @interface Range {
		double min();

		double max();
	}

	@Range(min = 0, max = 60)
	private static final class Ranged {
	}

	public enum Type {
		BOOLEAN, INTEGER
	}

	public static final class Config {
		private final String title;
		private final Map<String, Config> categories;
		private final List<Entry> elements;
		public int saves;

		Config(String title, Map<String, Config> categories, List<Entry> elements) {
			this.title = title;
			this.categories = categories;
			this.elements = elements;
		}

		public String id() {
			return title;
		}

		public List<Entry> elements() {
			return elements;
		}

		public Map<String, Config> categories() {
			return categories;
		}

		public void save() {
			saves++;
		}
	}

	public static final class Entry implements ResourcefulConfigEntryElement {
		private final String id;
		private final Type type;
		private Object value;

		Entry(String id, Type type, Object value) {
			this.id = id;
			this.type = type;
			this.value = value;
		}

		public String id() {
			return id;
		}

		public boolean isHidden() {
			return false;
		}

		public Entry entry() {
			return this;
		}

		public Type type() {
			return type;
		}

		public Entry options() {
			return this;
		}

		public String title() {
			return "";
		}

		public String comment() {
			return "";
		}

		public boolean hasOption(Option o) {
			return o == Option.RANGE && type == Type.INTEGER;
		}

		public Range getOption(Option o) {
			return Ranged.class.getAnnotation(Range.class);
		}

		public boolean getBoolean() {
			return (Boolean) value;
		}

		public boolean setBoolean(boolean v) {
			value = v;
			return true;
		}

		public int getInt() {
			return (Integer) value;
		}

		public boolean setInt(int v) {
			if (v < 0 || v > 60) return false;
			value = v;
			return true;
		}
	}
}
