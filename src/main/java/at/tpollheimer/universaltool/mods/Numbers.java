// From One For All, https://github.com/OFASkyblock/one-for-all (559a939), Copyright (c) 2026 OFASkyblock, MIT license:
// see licenses/one-for-all-MIT.txt. Changed for Universal Tool.
package at.tpollheimer.universaltool.mods;

/** Converting the search's doubles back into whatever number type a setting really holds. */
final class Numbers {
	private Numbers() {}

	/** @param like a value of the target type (the setting's current value), or a Class */
	static Object convert(double value, Object like) {
		Class<?> type = like instanceof Class<?> c ? c : like == null ? Double.class : like.getClass();
		if (type == Integer.class || type == int.class) return (int) Math.round(value);
		if (type == Long.class || type == long.class) return Math.round(value);
		if (type == Float.class || type == float.class) return (float) value;
		if (type == Short.class || type == short.class) return (short) Math.round(value);
		if (type == Byte.class || type == byte.class) return (byte) Math.round(value);
		return value;
	}

	static boolean isInteger(Class<?> type) {
		return type == int.class || type == Integer.class || type == long.class || type == Long.class
				|| type == short.class || type == Short.class || type == byte.class || type == Byte.class;
	}

	static boolean isNumber(Class<?> type) {
		return isInteger(type) || type == float.class || type == Float.class || type == double.class || type == Double.class;
	}

	/** A number the way a player would type it: 1 instead of 1.0, and never 1.0E7. */
	static String plain(Number value) {
		double d = value.doubleValue();
		if (Double.isNaN(d) || Double.isInfinite(d)) return value.toString();
		return new java.math.BigDecimal(value.toString()).stripTrailingZeros().toPlainString();
	}

	/** Parses text as the given number type, null if it isn't one. */
	static Object parse(String text, Class<?> type) {
		try {
			String trimmed = text.trim().replace(",", "");
			if (isInteger(type)) return convert(Long.parseLong(trimmed), type);
			return convert(Double.parseDouble(trimmed), type);
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
