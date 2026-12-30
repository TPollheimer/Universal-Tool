package at.tpollheimer.universaltool.mods;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * One setting of one mod. The readers build it with lambdas that read and write the real setting in the other mod, so
 * nothing here holds a copy of the value. After One For All's class of the same name (MIT, see licenses/), much smaller.
 */
public final class Setting {
	public enum Kind {
		TOGGLE, CYCLE, SLIDER, TEXT,
		/** Colours, keys, lists, buttons and HUD positions: opens the mod's own menu. */
		LINK
	}

	public final ModEntry mod;
	public final Kind kind;
	public final String name, description;
	/** Where it is in the mod's own menu: its pages, then the box or feature it belongs to. */
	private List<String> category = List.of(), group = List.of();
	private String search;

	private BooleanSupplier boolGet;
	private Consumer<Boolean> boolSet;
	private Supplier<String> textGet;
	private IntConsumer cycler;
	private DoubleSupplier numberGet;
	private DoubleConsumer numberSet;
	private Predicate<String> textSet;

	public double min, max, step;
	public boolean integer;
	/** The mod has it locked. */
	public boolean readOnly;
	/** The mod has no description, this one is a stand-in: not searched. */
	boolean placeholder;
	/** A feature's main switch. Set by the readers. */
	boolean primary;
	Setting parent;
	/** What went wrong last, for the tooltip. */
	public String error;

	private Setting(ModEntry mod, Kind kind, String name, String description, String path) {
		this.mod = mod;
		this.kind = kind;
		this.name = clean(name);
		this.description = clean(description);
		place(path == null ? List.of() : List.of(path.split(" > ")), List.of());
	}

	Setting place(List<String> category, List<String> group) {
		this.category = tidy(category);
		this.group = tidy(group);
		search = null;
		return this;
	}

	private static List<String> tidy(List<String> parts) {
		List<String> out = new ArrayList<>();
		for (String p : parts) if (!clean(p).isEmpty()) out.add(clean(p));
		return List.copyOf(out);
	}

	/** Without Minecraft's colour codes. */
	static String clean(String text) {
		return text == null ? "" : text.replaceAll("§.", "").trim();
	}

	// ---- Made by the readers

	static Setting toggle(ModEntry mod, String name, String description, String path, BooleanSupplier get, Consumer<Boolean> set) {
		Setting s = new Setting(mod, Kind.TOGGLE, name, description, path);
		s.boolGet = get;
		s.boolSet = set;
		return s;
	}

	/** @param cycle called with 1 for the next choice, -1 for the one before */
	static Setting cycle(ModEntry mod, String name, String description, String path, Supplier<String> label, IntConsumer cycle) {
		Setting s = new Setting(mod, Kind.CYCLE, name, description, path);
		s.textGet = label;
		s.cycler = cycle;
		return s;
	}

	static Setting slider(ModEntry mod, String name, String description, String path, double min, double max, double step, boolean integer, DoubleSupplier get, DoubleConsumer set) {
		Setting s = new Setting(mod, Kind.SLIDER, name, description, path);
		s.min = min;
		s.max = max;
		s.step = step > 0 ? step : integer ? 1 : (max - min) / 100;
		s.integer = integer;
		s.numberGet = get;
		s.numberSet = set;
		return s;
	}

	/** @param set false if the mod refuses the text */
	static Setting text(ModEntry mod, String name, String description, String path, Supplier<String> get, Predicate<String> set) {
		Setting s = new Setting(mod, Kind.TEXT, name, description, path);
		s.textGet = get;
		s.textSet = set;
		return s;
	}

	/** A button in the mod's menu. It can do anything (reset, clear, delete), so it's only pressed there. */
	static Setting action(ModEntry mod, String name, String description, String path, String label, Runnable run) {
		return link(mod, name, description, path, () -> "");
	}

	static Setting link(ModEntry mod, String name, String description, String path, Supplier<String> value) {
		Setting s = new Setting(mod, Kind.LINK, name, description, path);
		s.textGet = value;
		return s;
	}

	// ---- Names and searching

	/** "Enabled" says nothing on its own: then the feature's name. */
	public String title() {
		return name.equals("Enabled") && !group.isEmpty() ? group.getLast() : name;
	}

	/** Its place in the mod's own menu, like "Dungeons › Croesus". */
	public String path() {
		List<String> parts = new ArrayList<>(category);
		for (String g : group) if (parts.isEmpty() || !parts.getLast().equals(g)) parts.add(g);
		if (!parts.isEmpty() && parts.getLast().equals(title())) parts.removeLast();
		return String.join(" › ", parts);
	}

	private String search() {
		if (search == null) search = (title() + "\n" + name + "\n" + String.join("\n", category) + "\n" + String.join("\n", group) + "\n" + mod.name + (placeholder ? "" : "\n" + description)).toLowerCase(Locale.ROOT);
		return search;
	}

	WordSearch.Doc doc() {
		return new WordSearch.Doc(title(), mod.name + " " + path(), placeholder ? "" : description);
	}

	/** How well it fits, lower is better, or -1 if a word is missing. Words count in the name first, then its place, then the description. */
	int rank(String query, String[] words) {
		String all = search();
		for (String w : words) if (!all.contains(w)) return -1;
		String t = title().toLowerCase(Locale.ROOT);
		if (t.equals(query)) return 0;
		if (t.startsWith(query)) return 1;
		if (all(t, words)) return 2;
		String place = (mod.name + " " + path() + " " + t).toLowerCase(Locale.ROOT);
		return all(place, words) ? 3 : 4;
	}

	private static boolean all(String text, String[] words) {
		for (String w : words) if (!text.contains(w)) return false;
		return true;
	}

	// ---- The value

	public boolean on() {
		return read(boolGet::getAsBoolean, false);
	}

	public double number() {
		return read(numberGet::getAsDouble, Double.NaN);
	}

	/** The value as text. */
	public String value() {
		return switch (kind) {
			case TOGGLE -> on() ? "On" : "Off";
			case SLIDER -> format(number());
			default -> clean(read(() -> String.valueOf(textGet.get()), "?"));
		};
	}

	private static String format(double v) {
		if (Double.isNaN(v)) return "?";
		if (v == Math.rint(v) && Math.abs(v) < 1e15) return Math.abs(v) < 10_000 ? Long.toString((long) v) : String.format(Locale.ROOT, "%,d", (long) v);
		return new java.math.BigDecimal(v).setScale(3, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
	}

	/** A text exactly as the mod has it, with its colour codes: what's edited. */
	public String raw() {
		return kind == Kind.TEXT ? read(() -> String.valueOf(textGet.get()), "") : value();
	}

	// ---- Changing it. Each returns how to take it back, or null if nothing changed

	public Runnable toggle() {
		boolean before = on();
		return write(() -> boolSet.accept(!before)) && on() != before ? () -> write(() -> boolSet.accept(before)) : null;
	}

	public Runnable cycle(int direction) {
		String before = value();
		return write(() -> cycler.accept(direction)) && !value().equals(before) ? () -> write(() -> cycler.accept(-direction)) : null;
	}

	/** One click on + or −: a step, or bigger ones when the range is huge. */
	public Runnable nudge(int direction) {
		double steps = (max - min) / step;
		double by = (steps <= 100 ? 1 : Math.round(steps / 40)) * step;
		double from = min + Math.round((number() - min) / step) * step;
		return number(from + direction * by);
	}

	private Runnable number(double value) {
		double before = number();
		double v = Math.max(min, Math.min(max, integer ? Math.round(value) : value));
		return !Double.isNaN(before) && write(() -> numberSet.accept(v)) && number() != before ? () -> write(() -> numberSet.accept(before)) : null;
	}

	/** Typed text or a typed number ("1.5m" and "20k" work too). */
	public Runnable type(String text) {
		if (kind == Kind.SLIDER) {
			double v = parse(text);
			if (Double.isNaN(v) || v < min || v > max) {
				error = "A number from " + format(min) + " to " + format(max);
				return null;
			}
			return number(v);
		}
		String before = read(() -> String.valueOf(textGet.get()), null);
		if (before == null || before.equals(text)) return null;
		boolean[] ok = {false};
		if (write(() -> ok[0] = textSet.test(text)) && !ok[0]) error = mod.name + " doesn't take \"" + text + "\"";
		return ok[0] ? () -> write(() -> textSet.test(before)) : null;
	}

	static double parse(String text) {
		String t = text.trim().toLowerCase(Locale.ROOT).replace(" ", "");
		double times = t.endsWith("k") ? 1e3 : t.endsWith("m") ? 1e6 : t.endsWith("b") ? 1e9 : 1;
		if (times != 1) t = t.substring(0, t.length() - 1);
		// "1,500,000" is a number, "1,5" as well
		t = t.matches("-?\\d{1,3}(,\\d{3})+(\\.\\d+)?") ? t.replace(",", "") : t.replace(',', '.');
		if (!t.matches("-?(\\d+\\.?\\d*|\\.\\d+)")) return Double.NaN;
		return Double.parseDouble(t) * times;
	}

	private <T> T read(Supplier<T> get, T otherwise) {
		try {
			return get.get();
		} catch (Exception | LinkageError e) {
			if (error == null) {
				error = "Couldn't read it: " + describe(e);
				ModList.LOG.warn("Couldn't read {} / {}", mod.name, name, e);
			}
			return otherwise;
		}
	}

	private boolean write(Runnable set) {
		if (readOnly) return false;
		try {
			set.run();
			error = null;
			mod.changed = true;
			return true;
		} catch (Exception | LinkageError e) {
			error = "Couldn't change it: " + describe(e);
			ModList.LOG.warn("Couldn't change {} / {}", mod.name, name, e);
			return false;
		}
	}

	static String describe(Throwable t) {
		return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
	}
}
