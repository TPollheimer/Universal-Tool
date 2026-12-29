package eu.midnightdust.lib.config;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.network.chat.Component;

/** A stand-in for the in-game test, with the names the real mod uses (from its source). Not the real mod. */
public class MidnightConfig {
	protected static final Map<String, EntryInfo> entries = new LinkedHashMap<>();
	public static final Map<String, MidnightConfig> configInstances = new HashMap<>();
	public static int writes;

	public static void write(String modid) {
		writes++;
	}

	protected Component getEnumTranslatableText(Object value, EntryInfo info) {
		return Component.literal(value.toString());
	}

	public static void register(String modid, Class<?> config) throws ReflectiveOperationException {
		configInstances.put(modid, new MidnightConfig());
		for (Field f : config.getFields()) entries.put(modid + ":" + f.getName(), new EntryInfo(f, modid));
	}

	@Retention(RetentionPolicy.RUNTIME)
	public @interface Entry {
		int width() default 400;

		double min() default Double.MIN_NORMAL;

		double max() default Double.MAX_VALUE;

		int selectionMode() default -1;

		boolean isColor() default false;

		int precision() default 100;

		String category() default "default";
	}

	@Retention(RetentionPolicy.RUNTIME)
	public @interface Comment {
		boolean centered() default false;

		String category() default "default";
	}

	public static class EntryInfo {
		public Entry entry;
		public Comment comment;
		public final Field field;
		public final String modid, translationKey;
		Object value;
		boolean conditionsMet = true;

		EntryInfo(Field field, String modid) throws ReflectiveOperationException {
			this.field = field;
			this.modid = modid;
			this.translationKey = modid + ".midnightconfig." + field.getName();
			this.entry = field.getAnnotation(Entry.class);
			this.comment = field.getAnnotation(Comment.class);
			this.value = field.get(null);
			this.conditionsMet = !field.getName().equals("needsAnother");
		}

		public void setValue(Object v) {
			value = v;
		}

		public void updateFieldValue() {
			try {
				field.set(null, value);
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	public enum Side {
		LEFT, RIGHT
	}

	public enum Density {
		NORMAL, CUSTOM
	}

	/** Some settings like Enhanced Storage's. */
	public static final class Storage {
		@Entry(category = "general")
		public static boolean enableOverlay = true;
		@Comment(category = "layout", centered = true)
		public static Object sectionPages;
		@Entry(category = "layout", min = 2, max = 18, precision = 1)
		public static int pageWidth = 9;
		@Entry(category = "layout", min = 0.5, max = 2, precision = 10)
		public static double textSize = 1;
		@Entry(category = "layout")
		public static Side side = Side.LEFT;
		@Entry(category = "layout")
		public static Density layoutDensity = Density.CUSTOM;
		@Entry(category = "layout")
		public static boolean needsAnother = false;
	}
}
