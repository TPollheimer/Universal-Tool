package at.tpollheimer.universaltool;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import at.tpollheimer.universaltool.zoom.ZoomMath;

/** Other mods' zoom keys make the etherwarp zoom stand aside. */
class ZoomKeysTest {
	@Test
	void otherZoomMods() {
		assertTrue(ZoomMath.isOtherZoomKey("zoomify.key.zoom"));
		assertTrue(ZoomMath.isOtherZoomKey("key.ok_zoomer.zoom"));
		assertTrue(ZoomMath.isOtherZoomKey("key.logical_zoom.zoom"));
		assertFalse(ZoomMath.isOtherZoomKey("key.universal_tool.zoom"));
		assertFalse(ZoomMath.isOtherZoomKey("key.sneak"));
	}

	@Test
	void onlyBlocksYouCanWarpTo() {
		assertFalse(ZoomMath.shouldZoom(null, 24, 61, false)); // looking at the sky
		assertFalse(ZoomMath.shouldZoom(61.5, 24, 61, false)); // too far to warp
		assertFalse(ZoomMath.shouldZoom(62.0, 24, 61, true)); // out at once past the range
		assertTrue(ZoomMath.shouldZoom(61.0, 24, 61, false));
		assertTrue(ZoomMath.shouldZoom(30.0, 24, 61, false));
		assertFalse(ZoomMath.shouldZoom(20.0, 24, 61, false)); // too close
		assertTrue(ZoomMath.shouldZoom(23.5, 24, 61, true)); // stays in near the edge
		assertFalse(ZoomMath.shouldZoom(22.5, 24, 61, true));
		assertTrue(ZoomMath.shouldZoom(3.0, 0, 61, false)); // "always": any block in reach
	}

	@Test
	void slowerMouseWhileZoomed() {
		assertEquals(1f, ZoomMath.mouseFactor(0, 50), 1e-4);
		assertEquals(0.5f, ZoomMath.mouseFactor(1, 50), 1e-4);
		assertEquals(1f, ZoomMath.mouseFactor(1, 100), 1e-4);
	}

	@Test
	void zoomEasesInAndOut() {
		float p = 0;
		for (int i = 0; i < 5; i++) p = ZoomMath.step(p, true, 0.02f, 0.2f);
		assertEquals(0.5f, p, 1e-4);
		assertEquals(0.85f, ZoomMath.factor(0.5f, 30), 1e-4); // halfway in time = halfway in zoom
		assertEquals(0.7f, ZoomMath.factor(1, 30), 1e-4);
		assertEquals(1f, ZoomMath.factor(0, 30), 1e-4);
		assertTrue(ZoomMath.factor(0.1f, 30) > 0.98f); // slow start
		assertEquals(1f, ZoomMath.step(0, true, 0.001f, 0), 0); // instant
		assertEquals(0f, ZoomMath.step(1, false, 1f, 0.2f), 0);
	}
}
