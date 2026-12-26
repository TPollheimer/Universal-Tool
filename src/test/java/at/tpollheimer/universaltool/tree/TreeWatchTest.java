package at.tpollheimer.universaltool.tree;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import at.tpollheimer.universaltool.tree.TreeWatch.Pos;
import at.tpollheimer.universaltool.tree.TreeWatch.Status;

/** A small mangrove: 50 logs of roots (y 0 and 1), a trunk of 8 (y 2 to 9) and 50 logs of top (y 10 and 11). */
class TreeWatchTest {
	private final Set<Pos> world = new HashSet<>();
	private final TreeWatch watch = new TreeWatch();
	private long ms = 1_000_000;
	private double x = 0.5;
	private boolean mangrove = true;

	private void tree(int at) {
		for (int y : new int[] {0, 1, 10, 11}) for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) world.add(new Pos(at + i, y, j));
		for (int y = 2; y < 10; y++) world.add(new Pos(at, y, 0));
	}

	/** Like the server: the message, and then a log a tick, the nearest first. */
	private void hit(Pos at, int logs, int fall, boolean halved) {
		watch.hit(ms, logs, halved);
		List<Pos> wave = world.stream().filter(p -> Math.abs(p.x() - at.x()) < 10).sorted(Comparator.comparingInt((Pos p) -> Math.abs(p.x() - at.x()) + Math.abs(p.y() - at.y()) + Math.abs(p.z() - at.z()))).limit(fall).toList();
		assertEquals(at, wave.get(0));
		for (int i = 0; i < wave.size(); i++) {
			fall(wave.get(i));
			ms += 50;
		}
	}

	private void fall(Pos p) {
		world.remove(p);
		watch.gone(ms + 5, p, mangrove, x, 0.5, world::contains);
	}

	private Pos highestTrunk() {
		return world.stream().filter(p -> p.x() == 0 && p.z() == 0 && p.y() < 10).max(Comparator.comparingInt(Pos::y)).orElseThrow();
	}

	private Status now() {
		return watch.status(ms, x, 0.5);
	}

	@Test
	void countsAndSaysWhenTheHitsAreEnough() {
		tree(0);
		assertEquals(-1, now().percent());
		hit(new Pos(0, 11, 0), 18, 18, false);
		assertEquals(16, now().percent()); // 18 of 108
		assertFalse(now().leave());
		// 58 are left; 80 more on their way are enough, before they've fallen
		hit(new Pos(1, 11, 2), 32, 32, false);
		hit(highestTrunk(), 80, 1, false);
		assertTrue(now().percent() < 50);
		assertTrue(now().leave());
		// They don't come: take it back
		ms += 1100;
		assertFalse(now().leave());
	}

	@Test
	void aWaveCantCrossAGap() {
		tree(0);
		hit(new Pos(0, 5, 0), 1, 1, false);
		hit(new Pos(0, 11, 0), 200, 1, false);
		// Only the top and the trunk down to the gap can still fall: 50 + 4, and 1 is gone
		assertFalse(now().leave());
	}

	@Test
	void saysWhatWasLeftBehind() {
		tree(0);
		hit(new Pos(0, 11, 0), 1, 1, false);
		for (Pos p : List.copyOf(world)) if (p.y() >= 10 && !p.equals(new Pos(2, 10, 2))) fall(p);
		hit(new Pos(0, 8, 0), 9, 1, true);
		assertNull(now().part()); // the top may still be falling
		ms += 700;
		assertEquals("Top", now().part());
		assertEquals(1, now().partLogs());
		fall(world.stream().filter(p -> p.y() >= 10).findFirst().orElseThrow());
		ms += 700;
		assertNull(now().part());
		// One log of the trunk is forgotten, and the roots count half
		for (int y = 2; y <= 8; y++) if (y != 4 && world.contains(new Pos(0, y, 0))) fall(new Pos(0, y, 0));
		if (world.contains(new Pos(0, 9, 0))) fall(new Pos(0, 9, 0));
		ms += 700;
		hit(new Pos(0, 1, 0), 9, 3, true);
		assertEquals("Trunk", now().part());
		assertEquals(1, now().partLogs());
	}

	@Test
	void callsYouBackToATreeThatStoppedTooEarly() {
		tree(0);
		tree(40);
		hit(new Pos(0, 11, 0), 90, 88, false); // 81 %
		assertNull(now().back());
		x = 40.5;
		assertNull(now().back()); // still falling
		ms += 1100;
		assertEquals(new Pos(0, 11, 0), now().back());
		assertEquals(81, now().backPercent());
		// Also after the first hit at the next tree
		hit(new Pos(40, 11, 0), 18, 4, false);
		assertEquals(new Pos(0, 11, 0), now().back());
		assertEquals(3, now().percent());
		// Back there it counts that tree again, and once it's down there's nothing left to say
		x = 0.5;
		assertNull(now().back());
		hit(world.stream().filter(p -> p.x() < 10).findFirst().orElseThrow(), 18, 20, false);
		x = 40.5;
		ms += 1100;
		assertNull(now().back());
	}

	@Test
	void keepsQuietAboutTreesThatFellOrGrowBack() {
		tree(0);
		hit(new Pos(0, 11, 0), 108, 108, false);
		assertEquals(-1, now().percent());
		x = 60;
		ms += 1100;
		assertNull(now().back());

		x = 0.5;
		tree(0);
		hit(new Pos(0, 11, 0), 90, 88, false);
		x = 60;
		ms += 1100;
		assertNotNull(now().back());
		ms += 12_000;
		assertNull(now().back());
	}

	@Test
	void figsGoTrunkFirst() {
		mangrove = false;
		tree(0);
		for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) for (int y = 0; y < 2; y++) if (i != 0 || j != 0) world.remove(new Pos(i, y, j)); // no roots
		hit(new Pos(0, 5, 0), 1, 1, false);
		for (int y = 0; y < 10; y++) if (y != 3 && y != 5) fall(new Pos(0, y, 0));
		ms += 700;
		assertNull(now().part()); // nothing was halved yet
		hit(new Pos(2, 11, 2), 10, 1, true);
		assertEquals("Trunk", now().part());
		assertEquals(1, now().partLogs());
		fall(new Pos(0, 3, 0));
		ms += 700;
		assertNull(now().part()); // the top still stands, and that's right
	}

	@Test
	void aGiftMeansTheTreeFellOutOfSight() {
		for (int gifts = 0; gifts < 2; gifts++) {
			watch.clear();
			world.clear();
			x = 0.5;
			tree(0);
			hit(new Pos(0, 11, 0), 90, 88, false);
			x = 60;
			if (gifts > 0) watch.gift(ms + 200);
			ms += 1100;
			assertEquals(gifts > 0, now().back() == null);
		}
	}

	@Test
	void theGiftOfTheNextTreeIsntForTheOneYouLeft() {
		tree(0);
		tree(40);
		hit(new Pos(0, 11, 0), 90, 88, false);
		x = 40.5;
		hit(new Pos(40, 11, 0), 108, 108, false);
		watch.gift(ms);
		ms += 1100;
		assertEquals(new Pos(0, 11, 0), now().back());
	}

	@Test
	void leavesBuildingsAndSingleLogsAlone() {
		for (int i = 0; i < 20; i++) world.add(new Pos(i, 0, 0));
		assertNull(TreeWatch.tree(new Pos(0, 0, 0), world::contains));
		for (int i = 0; i < 40; i++) for (int j = 0; j < 40; j++) world.add(new Pos(i, 0, j));
		assertNull(TreeWatch.tree(new Pos(0, 0, 0), world::contains));
	}
}
