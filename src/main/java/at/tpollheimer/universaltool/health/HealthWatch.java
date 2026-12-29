package at.tpollheimer.universaltool.health;

/** Decides when the low health warning shows. No Minecraft classes. */
public final class HealthWatch {
	/** It goes away this many percent above the limit, so it doesn't flicker around it. */
	static final int MARGIN = 5;
	/** Dropping below the limit again this soon doesn't ring again. */
	static final long QUIET_MS = 3000;

	private boolean low, ring;
	private boolean rang;
	private long rangAt;
	private int percent = 100;

	/** @param limit warn below this many percent */
	public void update(long ms, float health, float max, int limit) {
		// 0 is dead or not known yet: nothing to warn about any more
		if (!(health > 0) || !(max > 0)) {
			clear();
			return;
		}
		double exact = Math.min(100, health * 100.0 / max);
		percent = Math.max(1, (int) exact);
		boolean was = low;
		low = exact < (low ? Math.min(100, limit + MARGIN) : limit);
		if (low && !was && (!rang || ms - rangAt >= QUIET_MS)) {
			ring = true;
			rang = true;
			rangAt = ms;
		}
	}

	public void clear() {
		low = false;
		ring = false;
		percent = 100;
	}

	public boolean low() {
		return low;
	}

	public int percent() {
		return percent;
	}

	/** True once each time the sound is due. */
	public boolean takeRing() {
		boolean r = ring;
		ring = false;
		return r;
	}
}
