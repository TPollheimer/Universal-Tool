package at.tpollheimer.universaltool.tree;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Follows the tree (mangrove or fig) you're cutting: how many of its logs are gone, how many your hits will still take, what was left
 * behind, and whether a tree you left stopped falling too early. It only counts. No Minecraft classes.
 *
 * <p>How Hypixel's trees fall (measured in recordings): each hit starts a wave at the log you hit that takes one log per
 * game tick, spreading to the logs that touch it. Once 85 % are gone, the rest falls at once. Mangroves
 * go top, trunk, roots; figs go trunk, top. A hit counts half while anything of the part before still stands.
 */
public final class TreeWatch {
	/** The rest of a tree falls by itself once this many percent are gone. */
	public static final int FALLS = 85;
	/** "You can leave" waits for a little more than that, because the waves are only a good guess. */
	private static final double LEAVE = 0.86;
	/** Bigger than any tree on Galatea (357), and smaller than a building. */
	private static final int BIGGEST = 700, SMALLEST = 40;
	/** The first log goes this soon after the message about the hit. */
	private static final long HIT_MS = 150;
	private static final long TICK_MS = 50;
	/** Nothing fell for this long: it stopped. */
	private static final long STOPPED_MS = 1000, LEFT_BEHIND_MS = 700;
	private static final double AWAY = 10;
	/** A tree gift comes this close to the moment its tree falls. */
	private static final long GIFT_MS = 300;
	private static final long REMIND_MS = 12_000, FORGET_MS = 30_000;

	public record Pos(int x, int y, int z) {
	}

	/**
	 * @param percent   how much of the tree is gone, or -1 when there's no tree to count
	 * @param leave     your hits so far should be enough
	 * @param part      "Top" or "Trunk" when something of it was left behind, else null
	 * @param partLogs  how many logs of it
	 * @param back      a log of the tree you left that still stands, else null
	 * @param backPercent how much of that tree is gone
	 */
	public record Status(int percent, boolean leave, String part, int partLogs, Pos back, int backPercent) {
	}

	private static final class Wave {
		final int start, logs;
		final long ms;

		Wave(int start, int logs, long ms) {
			this.start = start;
			this.logs = logs;
			this.ms = ms;
		}
	}

	private static final class Tree {
		final List<Pos> logs;
		final Map<Pos, Integer> index = new HashMap<>();
		final int[][] near;
		/** Mangroves are cut from the top, figs from the trunk. */
		final boolean topFirst;
		/** When each log went, -1 while it stands. */
		final long[] goneAt;
		/** The top starts at this height, the roots end at this one. Between them is the trunk. */
		int top, roots;
		int gone;
		long lastFall, lastHit;
		Pos hit;
		boolean halved, enough;
		final List<Wave> waves = new ArrayList<>();

		Tree(Set<Pos> all, boolean topFirst) {
			this.topFirst = topFirst;
			logs = List.copyOf(all);
			for (int i = 0; i < logs.size(); i++) index.put(logs.get(i), i);
			goneAt = new long[logs.size()];
			java.util.Arrays.fill(goneAt, -1);
			near = new int[logs.size()][];
			for (int i = 0; i < near.length; i++) near[i] = around(logs.get(i)).stream().map(index::get).filter(n -> n != null).mapToInt(n -> n).toArray();
			parts();
		}

		/** The trunk is the narrow part in the middle: go up and down from there until it gets wide. */
		private void parts() {
			int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
			Map<Integer, Integer> wide = new HashMap<>();
			for (Pos p : logs) {
				lo = Math.min(lo, p.y);
				hi = Math.max(hi, p.y);
				wide.merge(p.y, 1, Integer::sum);
			}
			double limit = Math.max(5, 0.035 * logs.size());
			int middle = lo;
			double from = topFirst ? 0.35 : 0.2, to = topFirst ? 0.9 : 0.7;
			for (int y = (int) Math.ceil(lo + (hi - lo) * from); y <= lo + (hi - lo) * to; y++) {
				if (middle == lo || wide.getOrDefault(y, 0) < wide.getOrDefault(middle, 0)) middle = y;
			}
			top = middle;
			while (top < hi && wide.getOrDefault(top, 0) < limit) top++;
			roots = middle;
			while (roots > lo && wide.getOrDefault(roots, 0) < limit) roots--;
			// A fig has no roots, and its trunk ends one layer sooner (fits its halved hits best)
			if (!topFirst) {
				roots = lo - 1;
				top--;
			}
		}

		double share() {
			return (double) gone / logs.size();
		}

		boolean fallen() {
			return share() > 0.97;
		}

		/** Logs that are gone, plus those the waves on their way will still take. */
		int expected(long ms) {
			waves.removeIf(w -> ms - w.ms > (w.logs + 2) * TICK_MS);
			boolean[] taken = new boolean[logs.size()];
			int more = 0;
			for (Wave w : waves) {
				int left = w.logs - (int) ((ms - w.ms) / TICK_MS) - 1;
				boolean[] seen = new boolean[logs.size()];
				ArrayDeque<Integer> next = new ArrayDeque<>();
				next.add(w.start);
				seen[w.start] = true;
				while (left > 0 && !next.isEmpty()) {
					int i = next.poll();
					if (goneAt[i] < 0 && !taken[i]) {
						taken[i] = true;
						more++;
						left--;
					}
					// A wave can't cross what was gone before it came
					for (int n : near[i]) {
						if (seen[n] || goneAt[n] >= 0 && goneAt[n] < w.ms - 10) continue;
						seen[n] = true;
						next.add(n);
					}
				}
			}
			return gone + more;
		}

		double distance(double x, double z) {
			double best = Double.MAX_VALUE;
			for (Pos p : logs) best = Math.min(best, Math.hypot(p.x + 0.5 - x, p.z + 0.5 - z));
			return best;
		}
	}

	private Tree now, before;
	private long hitMs = -1;
	private int hitLogs;
	private boolean hitHalved;
	private long giftMs = -1;
	/** Gifts that just came, minus trees seen falling around then. */
	private int openGifts;
	private final List<Long> fell = new ArrayList<>();

	/** A message told about a hit. Which log it was shows a moment later, when that log goes. */
	public void hit(long ms, double logs, boolean halved) {
		hitMs = ms;
		hitLogs = (int) logs;
		hitHalved = halved;
	}

	/**
	 * A log went.
	 *
	 * @param topFirst  true for a mangrove, false for a fig
	 * @param x         where you are, like z
	 * @param sameTree whether there's a log of the same kind of tree at a place
	 */
	public void gone(long ms, Pos p, boolean topFirst, double x, double z, Predicate<Pos> sameTree) {
		Tree t = has(now, p) ? now : has(before, p) ? before : null;
		boolean isHit = hitMs >= 0 && ms - hitMs <= HIT_MS;
		// The tree you came from may still be falling when you hit the next one
		if (isHit && t != null && t.distance(x, z) > AWAY) isHit = false;
		if (isHit && (t == null || t.fallen())) {
			Set<Pos> all = tree(p, sameTree);
			t = all == null ? null : new Tree(all, topFirst);
			if (t != null) {
				if (now != null && !now.fallen()) before = now;
				now = t;
			}
		} else if (isHit && t == before) {
			before = now;
			now = t;
		}
		if (t == null) {
			if (isHit) hitMs = -1;
			return;
		}
		int i = t.index.get(p);
		if (t.goneAt[i] < 0) {
			t.goneAt[i] = ms;
			boolean stood = !t.fallen();
			t.gone++;
			t.lastFall = ms;
			if (stood && t.fallen()) fell.add(ms);
		}
		if (isHit) {
			t.waves.add(new Wave(i, hitLogs, ms));
			t.hit = p;
			t.halved = hitHalved;
			t.lastHit = ms;
			hitMs = -1;
		}
	}

	/** You got a tree gift: one of your trees fell. */
	public void gift(long ms) {
		giftMs = ms;
		openGifts++;
	}

	/** A gift without a tree that fell in sight is for the one you left: it fell where you can't see it. */
	private void openGift(long ms) {
		if (openGifts == 0 || ms - giftMs <= GIFT_MS) return;
		openGifts -= (int) fell.stream().filter(t -> Math.abs(giftMs - t) <= GIFT_MS).count();
		if (openGifts > 0 && before != null) {
			before = null;
			openGifts--;
		}
		if (openGifts > 0) now = null;
		fell.clear();
		openGifts = 0;
	}

	/** A log is there again. */
	public void grown(Pos p) {
		for (Tree t : new Tree[] {now, before}) {
			if (!has(t, p)) continue;
			int i = t.index.get(p);
			if (t.goneAt[i] < 0) continue;
			t.goneAt[i] = -1;
			t.gone--;
			// It's growing back: there's nothing to go back for
			if (t == before) before = null;
		}
	}

	/** Forgets everything (another world, or the tree is out of sight). */
	public void clear() {
		now = before = null;
		hitMs = -1;
		openGifts = 0;
		fell.clear();
	}

	public Status status(long ms, double x, double z) {
		openGift(ms);
		if (now != null && ms - Math.max(now.lastFall, now.lastHit) > FORGET_MS) now = null;
		if (before != null && (before.fallen() || ms - before.lastFall > FORGET_MS)) before = null;
		int percent = -1, partLogs = 0;
		boolean leave = false;
		String part = null;
		Tree left = before;
		if (now != null) {
			boolean away = now.distance(x, z) > AWAY;
			if (away && !now.fallen()) left = now;
			boolean stopped = ms - now.lastFall > STOPPED_MS;
			if (!away && !now.fallen()) {
				percent = (int) (now.share() * 100);
				if (stopped) now.enough = false;
				else if (now.expected(ms) >= LEAVE * now.logs.size()) now.enough = true;
				leave = now.enough;
				if (!leave && now.halved && now.hit != null) {
					if (now.topFirst && now.hit.y < now.top && (partLogs = leftBehind(now, ms, now.top, Integer.MAX_VALUE)) > 0) part = "Top";
					else if ((now.topFirst ? now.hit.y <= now.roots : now.hit.y >= now.top) && (partLogs = leftBehind(now, ms, now.roots + 1, now.top - 1)) > 0) part = "Trunk";
				}
			}
		}
		Pos back = null;
		int backPercent = 0;
		// Not for a tree you only touched on the way
		if (left != null && !left.fallen() && left.share() > 0.6 && ms - left.lastFall > STOPPED_MS && ms - left.lastFall < REMIND_MS && left.distance(x, z) > AWAY) {
			back = left.hit;
			backPercent = (int) (left.share() * 100);
		}
		return new Status(percent, leave, part, part == null ? 0 : partLogs, back, backPercent);
	}

	/** Logs that stand between these heights, or 0 while some of them are still falling. */
	private static int leftBehind(Tree t, long ms, int from, int to) {
		int n = 0;
		for (int i = 0; i < t.goneAt.length; i++) {
			int y = t.logs.get(i).y;
			if (y < from || y > to) continue;
			if (t.goneAt[i] < 0) n++;
			else if (ms - t.goneAt[i] < LEFT_BEHIND_MS) return 0;
		}
		return n;
	}

	private static boolean has(Tree t, Pos p) {
		return t != null && t.index.containsKey(p);
	}

	/** All logs that touch each other, starting at one, or null if that can't be a tree. */
	static Set<Pos> tree(Pos start, Predicate<Pos> sameTree) {
		Set<Pos> all = new HashSet<>();
		ArrayDeque<Pos> next = new ArrayDeque<>();
		all.add(start);
		next.add(start);
		while (!next.isEmpty()) {
			for (Pos p : around(next.poll())) {
				if (all.contains(p) || !sameTree.test(p)) continue;
				if (all.size() >= BIGGEST) return null;
				all.add(p);
				next.add(p);
			}
		}
		return all.size() < SMALLEST ? null : all;
	}

	private static List<Pos> around(Pos p) {
		List<Pos> out = new ArrayList<>(26);
		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) if (x != 0 || y != 0 || z != 0) out.add(new Pos(p.x + x, p.y + y, p.z + z));
			}
		}
		return out;
	}
}
