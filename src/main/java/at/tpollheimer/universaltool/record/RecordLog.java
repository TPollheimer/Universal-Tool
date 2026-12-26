package at.tpollheimer.universaltool.record;

import java.io.Closeable;
import java.io.IOException;
import java.io.Writer;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One recording as text: a line per thing that happened, starting with its letter and the milliseconds since the start.
 * No Minecraft classes, so unit tests can load it. Names, chat and the server's address never get in here.
 */
public final class RecordLog implements Closeable {
	/** A recording stops by itself after this, so a forgotten one doesn't fill the disk (about 2 MB). */
	public static final long MAX_MS = 10 * 60_000;
	/** A jump this far within one tick is a warp: running and falling are slower. */
	private static final double WARP_BLOCKS = 4;
	/** An etherwarp click that moved you nowhere within this time didn't go through. */
	private static final long MISSED_MS = 1500;

	private static final String LEGEND = """
			# T,ms,x,y,z,yaw,pitch,keys,aimX,aimY,aimZ = where you are and look, only when something changed (at most 20 a second)
			#   keys: W A S D, J jump, K sneak, P sprint, L left mouse, R right mouse, M a menu is open
			# C,ms,L or R,yaw,pitch,1 if etherwarp was ready = a click
			# I,ms,slot,item = the item in your hand changed
			# W,ms,x,y,z,x,y,z = a warp, from and to
			# B,ms,x,y,z,before,after = a log near you changed
			# G,ms,what = tree_gift, no_mana or blocked
			# G,ms,cut,percent = your share of the tree; G,ms,rewards,number = how many rewards you got
			# S,ms,sweep,logs,percent = one hit: how many logs it cut, and the penalty for the wrong order (0 or 50)
			# H,ms,text = one line of what a tree gift lists when you point at it (your rewards)
			# M,ms,mana,max
			# R,ms,number,route = a Waypointer route; P,ms,route number,position,x,y,z,name = its waypoints
			""";
	private static final Pattern SWEEP = Pattern.compile("^SWEEP: ([\\d,.]*\\d).*?([\\d.]+) LOGS$");
	private static final Pattern PENALTY = Pattern.compile("\\(-(\\d+)%\\)");
	private static final Pattern CUT = Pattern.compile("YOU HELPED CUT ([\\d.]+)%");
	private static final Pattern REWARDS = Pattern.compile("GAINED ([\\d,]+) REWARDS?");
	private static final Pattern MANA = Pattern.compile("([\\d,]+)/([\\d,]+)✎");

	private final Writer out;
	private String lastState = "", lastMana = "";
	private double x, y, z;
	private boolean placed;
	private long etherClick = -1, delays;
	private int warps, etherwarps, missed, gifts, rewards, hits, halved;

	public RecordLog(Writer out, String versions) throws IOException {
		this.out = out;
		out.write("# Universal Tool recording 1, " + versions + "\n" + LEGEND);
	}

	/** Once per tick. */
	public void state(long ms, double x, double y, double z, float yaw, float pitch, String keys, int[] aim) throws IOException {
		if (placed) {
			double dx = x - this.x, dy = y - this.y, dz = z - this.z;
			if (dx * dx + dy * dy + dz * dz > WARP_BLOCKS * WARP_BLOCKS) warp(ms, x, y, z);
		}
		if (etherClick >= 0 && ms - etherClick > MISSED_MS) {
			missed++;
			etherClick = -1;
		}
		this.x = x;
		this.y = y;
		this.z = z;
		placed = true;
		String s = n(x) + ',' + n(y) + ',' + n(z) + ',' + n(yaw) + ',' + n(pitch) + ',' + keys + ',' + (aim == null ? ",," : aim[0] + "," + aim[1] + "," + aim[2]);
		if (s.equals(lastState)) return;
		lastState = s;
		line('T', ms, s);
	}

	private void warp(long ms, double x, double y, double z) throws IOException {
		warps++;
		if (etherClick >= 0) {
			etherwarps++;
			delays += ms - etherClick;
			etherClick = -1;
		}
		line('W', ms, n(this.x) + ',' + n(this.y) + ',' + n(this.z) + ',' + n(x) + ',' + n(y) + ',' + n(z));
	}

	public void click(long ms, boolean left, float yaw, float pitch, boolean etherReady) throws IOException {
		// Clicking again before the first one had an answer is the same try
		if (!left && etherReady && etherClick < 0) etherClick = ms;
		line('C', ms, (left ? "L," : "R,") + n(yaw) + ',' + n(pitch) + ',' + (etherReady ? 1 : 0));
	}

	public void item(long ms, int slot, String id) throws IOException {
		line('I', ms, slot + "," + clean(id));
	}

	public void block(long ms, int x, int y, int z, String before, String after) throws IOException {
		line('B', ms, x + "," + y + "," + z + "," + before + "," + after);
	}

	/**
	 * Keeps only what a server message means, never its text. Only a tree gift's hover text is kept: it lists the rewards.
	 *
	 * @param hover asked for only when it's needed
	 */
	public void message(long ms, String text, Supplier<String> hover) throws IOException {
		Matcher m = MANA.matcher(text.replaceAll("§.", ""));
		if (m.find()) {
			String mana = m.group(1).replace(",", "") + ',' + m.group(2).replace(",", "");
			if (!mana.equals(lastMana)) line('M', ms, mana);
			lastMana = mana;
		}
		String kind = kind(text);
		if (kind != null) line('G', ms, kind);
		String t = plain(text);
		if (t.startsWith("SWEEP: ")) {
			for (String s : t.split("\n")) sweep(ms, s.strip());
			return;
		}
		if (t.contains(":")) return;
		Matcher cut = CUT.matcher(t), got = REWARDS.matcher(t);
		boolean isCut = cut.find(), isGot = got.find();
		if (isCut) {
			line('G', ms, "cut," + cut.group(1));
		}
		if (isGot) {
			String number = got.group(1).replace(",", "");
			gifts++; // not at "cut": Hypixel says that twice
			rewards += Integer.parseInt(number);
			line('G', ms, "rewards," + number);
		}
		if (!isCut && !isGot && !"tree_gift".equals(kind)) return;
		for (String s : hover.get().replaceAll("§.", "").split("\n")) if (!s.isBlank()) line('H', ms, clean(s.strip()));
	}

	/** "Sweep: 806.42 -> 20.0 logs" or "Sweep: 806.42, 20.0 logs (-50%) -> 10.0 logs", whatever the arrow looks like. */
	private void sweep(long ms, String t) throws IOException {
		Hit hit = hit(t);
		if (hit == null) return;
		hits++;
		if (!hit.penalty().equals("0")) halved++;
		line('S', ms, hit.sweep() + "," + hit.logs() + "," + hit.penalty());
	}

	/** One hit as the chat tells it. */
	public record Hit(String sweep, String logs, String penalty) {
	}

	/** Reads one line about a hit, or null. */
	static Hit hit(String line) {
		Matcher m = SWEEP.matcher(line);
		if (!m.find()) return null;
		Matcher p = PENALTY.matcher(line);
		return new Hit(m.group(1).replace(",", ""), m.group(2), p.find() ? p.group(1) : "0");
	}

	/** Whether you got a tree gift ("You helped cut 100.0% and gained 4 rewards!"). */
	public static boolean isTreeGift(String message) {
		String t = plain(message);
		return !t.contains(":") && CUT.matcher(t).find() && REWARDS.matcher(t).find();
	}

	/** The hits a message tells about, mostly none or one. */
	public static java.util.List<Hit> hits(String message) {
		String t = plain(message);
		if (!t.startsWith("SWEEP: ")) return java.util.List.of();
		return t.lines().map(s -> hit(s.strip())).filter(java.util.Objects::nonNull).toList();
	}

	public void route(long ms, int number, String name) throws IOException {
		line('R', ms, number + "," + clean(name));
	}

	public void waypoint(long ms, int route, int position, int x, int y, int z, String name) throws IOException {
		line('P', ms, route + "," + position + "," + x + "," + y + "," + z + "," + clean(name));
	}

	/** What a message is about, or null. Player chat has a colon after the name, so it never counts. */
	static String kind(String text) {
		String t = plain(text);
		if (t.contains("NOT ENOUGH MANA") && !t.contains(":")) return "no_mana";
		if (t.contains(":")) return null;
		if (t.contains("TREE GIFT")) return "tree_gift"; // "Fig Tree Gift"
		if (t.startsWith("THERE ARE BLOCKS IN THE WAY")) return "blocked";
		return null;
	}

	private static String plain(String text) {
		return text.replaceAll("§.", "").strip().toUpperCase(Locale.ROOT);
	}

	/** Whether a block is part of a tree's trunk, branches or roots (not its leaves). */
	public static boolean isLog(String id) {
		if (id.contains("dripleaf")) return false; // its stem grows all over Galatea
		return id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("_stem") || id.endsWith("_hyphae") || id.endsWith("mangrove_roots");
	}

	/** "1:05: 12 warps. Etherwarp: 10 worked (0.21 s on average), 2 didn't go through" */
	public String summary(long ms) {
		String s = clock(ms) + ": " + warps + (warps == 1 ? " warp" : " warps");
		if (etherwarps + missed > 0) {
			s += ". Etherwarp: " + etherwarps + " worked";
			if (etherwarps > 0) s += String.format(Locale.ROOT, " (%.2f s on average)", delays / 1000.0 / etherwarps);
			s += ", " + missed + " didn't go through";
		}
		if (hits > 0) s += ". " + hits + (hits == 1 ? " hit, " : " hits, ") + halved + " with fewer logs (wrong order)";
		if (gifts > 0) s += ". " + gifts + (gifts == 1 ? " tree gift with " : " tree gifts with ") + rewards + (rewards == 1 ? " reward" : " rewards");
		return s;
	}

	public static String clock(long ms) {
		return String.format(Locale.ROOT, "%d:%02d", ms / 60_000, ms / 1000 % 60);
	}

	private void line(char type, long ms, String rest) throws IOException {
		out.write(type + "," + ms + "," + rest + "\n");
	}

	private static String clean(String s) {
		return s == null ? "" : s.replaceAll("[,\\r\\n]", " ");
	}

	private static String n(double v) {
		double r = Math.round(v * 100) / 100.0;
		return r == Math.rint(r) ? Long.toString((long) r) : Double.toString(r);
	}

	@Override
	public void close() throws IOException {
		out.close();
	}
}
