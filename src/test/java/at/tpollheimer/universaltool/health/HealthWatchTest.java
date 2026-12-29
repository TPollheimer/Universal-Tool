package at.tpollheimer.universaltool.health;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HealthWatchTest {
	private final HealthWatch w = new HealthWatch();

	@Test
	void warnsBelowTheLimitWhateverTheMaximumIs() {
		w.update(0, 20, 20, 30);
		assertFalse(w.low());
		w.update(0, 6, 20, 30);
		assertFalse(w.low(), "exactly 30 % isn't below it");
		w.update(0, 5.9f, 20, 30);
		assertTrue(w.low());
		assertEquals(29, w.percent());
		HealthWatch more = new HealthWatch();
		more.update(0, 11, 40, 30);
		assertTrue(more.low());
		assertEquals(27, more.percent());
	}

	@Test
	void doesntFlickerAroundTheLimit() {
		w.update(0, 5, 20, 30);
		w.update(1, 6.5f, 20, 30);
		assertTrue(w.low());
		w.update(2, 7, 20, 30);
		assertFalse(w.low(), "35 % is enough");
		w.update(3, 6.5f, 20, 30);
		assertFalse(w.low());
	}

	@Test
	void ringsOncePerDrop() {
		w.update(0, 5, 20, 30);
		assertTrue(w.takeRing());
		assertFalse(w.takeRing());
		w.update(100, 4, 20, 30);
		assertFalse(w.takeRing(), "still low");
		w.update(200, 20, 20, 30);
		w.update(300, 4, 20, 30);
		assertTrue(w.low());
		assertFalse(w.takeRing(), "too soon after the last one");
		w.update(400, 20, 20, 30);
		w.update(4000, 4, 20, 30);
		assertTrue(w.takeRing());
	}

	@Test
	void quietWhenDeadOrUnknown() {
		w.update(0, 1, 20, 30);
		w.update(1, 0, 20, 30);
		assertFalse(w.low());
		w.update(2, Float.NaN, 20, 30);
		assertFalse(w.low());
		w.update(3, 5, 0, 30);
		assertFalse(w.low());
		w.update(4, 0.01f, 20, 30);
		assertEquals(1, w.percent(), "never shows 0 % while you live");
	}

	@Test
	void goesAwayAtFullHealthEvenWithAHighLimit() {
		w.update(0, 10, 20, 95);
		assertTrue(w.low());
		w.update(1, 20, 20, 95);
		assertFalse(w.low());
	}
}
