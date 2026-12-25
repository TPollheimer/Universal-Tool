package at.tpollheimer.universaltool.record;

import java.io.Closeable;
import java.io.IOException;
import java.io.Writer;
import java.util.Locale;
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
			# M,ms,mana,max
			# R,ms,number,route = a Waypointer route; P,ms,route number,position,x,y,z,name = its waypoints
			""";
	private static final Pattern MANA = Pattern.compile("([\\d,]+)/([\\d,]+)✎");

	private final Writer out;
	private String lastState = "", lastMana = "";
	private double x, y, z;
	private boolean placed;
	private long etherClick = -1, delays;
	private int warps, etherwarps, missed;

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

	/** Keeps only what a server message means, never its text. */
	public void message(long ms, String text) throws IOException {
		Matcher m = MANA.matcher(text.replaceAll("§.", ""));
		if (m.find()) {
			String mana = m.group(1).replace(",", "") + ',' + m.group(2).replace(",", "");
			if (!mana.equals(lastMana)) line('M', ms, mana);
			lastMana = mana;
		}
		String kind = kind(text);
		if (kind != null) line('G', ms, kind);
	}

	public void route(long ms, int number, String name) throws IOException {
		line('R', ms, number + "," + clean(name));
	}

	public void waypoint(long ms, int route, int position, int x, int y, int z, String name) throws IOException {
		line('P', ms, route + "," + position + "," + x + "," + y + "," + z + "," + clean(name));
	}

	/** What a message is about, or null. Player chat has a colon after the name, so it never counts. */
	static String kind(String text) {
		String t = text.replaceAll("§.", "").strip().toUpperCase(Locale.ROOT);
		if (t.contains("NOT ENOUGH MANA") && !t.contains(":")) return "no_mana";
		if (t.contains(":")) return null;
		if (t.startsWith("TREE GIFT")) return "tree_gift";
		if (t.startsWith("THERE ARE BLOCKS IN THE WAY")) return "blocked";
		return null;
	}

	/** Whether a block is part of a tree's trunk or branches (not its leaves). */
	public static boolean isLog(String id) {
		return id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("_stem") || id.endsWith("_hyphae");
	}

	/** "1:05: 12 warps. Etherwarp: 10 worked (0.21 s on average), 2 didn't go through" */
	public String summary(long ms) {
		String s = clock(ms) + ": " + warps + (warps == 1 ? " warp" : " warps");
		if (etherwarps + missed > 0) {
			s += ". Etherwarp: " + etherwarps + " worked";
			if (etherwarps > 0) s += String.format(Locale.ROOT, " (%.2f s on average)", delays / 1000.0 / etherwarps);
			s += ", " + missed + " didn't go through";
		}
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
