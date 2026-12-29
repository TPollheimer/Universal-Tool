// From One For All, https://github.com/OFASkyblock/one-for-all (559a939), Copyright (c) 2026 OFASkyblock, MIT license:
// see licenses/one-for-all-MIT.txt. Changed for Universal Tool.
package at.tpollheimer.universaltool.mods;

import net.minecraft.network.chat.Component;

/** Turns the different "text" types the config libraries use into plain strings. */
final class Texts {
	private Texts() {}

	public static String of(Object value) {
		if (value == null) return "";
		if (value instanceof String string) return string;
		if (value instanceof Component component) return component.getString();
		// MoulConfig's StructuredText (getText) and ResourcefulConfig's TranslatableValue (toLocalizedString)
		if (Reflect.hasMethod(value, "getText", 0)) return String.valueOf(Reflect.call(value, "getText"));
		if (Reflect.hasMethod(value, "toLocalizedString", 0)) return String.valueOf(Reflect.call(value, "toLocalizedString"));
		if (Reflect.hasMethod(value, "getString", 0)) return String.valueOf(Reflect.call(value, "getString"));
		return String.valueOf(value);
	}

	/** "SOME_ENUM_NAME" or "someFieldName" to "Some enum name" / "Some field name". */
	public static String pretty(String raw) {
		if (raw == null || raw.isEmpty()) return "";
		String spaced;
		if (raw.equals(raw.toUpperCase(java.util.Locale.ROOT))) {
			spaced = raw.replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
		} else {
			spaced = raw.replace('_', ' ').replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ").toLowerCase(java.util.Locale.ROOT);
		}
		return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
	}

	/** Makes a name that's still written as code readable: "craftHelper" to "Craft helper", "button1" to "Button 1". */
	public static String tidy(String name) {
		if (name == null || !name.matches("[a-z]+[A-Za-z0-9]*")) return name;
		return pretty(name.replaceAll("(?<=[A-Za-z])(?=[0-9])", " "));
	}

	/** An enum's display text: its own toString if it has one, otherwise its name made readable. */
	public static String enumLabel(Object constant) {
		if (constant == null) return "";
		if (!(constant instanceof Enum<?> e)) return of(constant);
		String text = e.toString();
		return text.equals(e.name()) ? pretty(e.name()) : Setting.clean(text);
	}

	public static String joinPath(String... parts) {
		StringBuilder out = new StringBuilder();
		for (String part : parts) {
			if (part == null || part.isBlank()) continue;
			if (out.length() > 0) out.append(" > ");
			out.append(part.trim());
		}
		return out.toString();
	}
}
