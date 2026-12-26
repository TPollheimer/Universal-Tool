package at.tpollheimer.universaltool.line;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

class LineFileTest {
	private static List<LineFile.Spot> bundled() throws Exception {
		Path file = Path.of("src/main/resources/assets/universal-tool/cutting-lines.txt");
		if (!Files.exists(file)) file = Path.of("../..").resolve(file);
		LineFile.Result r = LineFile.read(Files.readString(file));
		assertEquals(List.of(), r.problems());
		return r.spots();
	}

	@Test
	void theModsOwnLinesAreInReach() throws Exception {
		List<LineFile.Spot> spots = bundled();
		assertEquals(44, spots.size());
		for (LineFile.Spot s : spots) {
			assertTrue(s.aims().size() >= 2, s.name());
			for (LineFile.Point p : s.aims()) {
				double side = Math.hypot(p.x() - s.at().x(), p.z() - s.at().z());
				assertTrue(side < 8 && p.y() > s.at().y() - 2 && p.y() < s.at().y() + 14, s.name() + " " + p);
			}
		}
	}

	@Test
	void picksTheSpotYouStandAt() throws Exception {
		List<LineFile.Spot> spots = bundled();
		// Where the owner really stood: at the trunk, jumping up it, on the branch, and at his next tree
		assertEquals("Fig 1, trunk", LineFile.at(spots, -545.24, 112, 47.72).name());
		assertEquals("Fig 1, trunk", LineFile.at(spots, -542.48, 119.1, 47.86).name());
		assertEquals("Fig 1, branches", LineFile.at(spots, -540.5, 125, 50.5).name());
		assertEquals("Fig 1, branches", LineFile.at(spots, -539.7, 123.92, 49).name());
		// Where he stands at other figs of his route: warped to the trunk, up at the branches, and between two trees
		assertEquals("Fig 3, trunk", LineFile.at(spots, -558, 112, 67).name());
		assertEquals("Fig 3, branches", LineFile.at(spots, -560, 127, 68).name());
		assertEquals("Fig 7, trunk", LineFile.at(spots, -617.5, 117, 62).name());
		assertEquals("Fig 7, branches", LineFile.at(spots, -618.5, 122.5, 62).name());
		assertEquals("Fig 16, trunk", LineFile.at(spots, -748.5, 119, -15).name());
		assertEquals("Fig 24, branches", LineFile.at(spots, -586.5, 137, -40.5).name());
		assertNull(LineFile.at(spots, -600, 118, 50));
		// The giant mangroves: landing, falling down the trunk, and walking around in the water
		assertEquals("Giant E7, top", LineFile.at(spots, -715.5, 110, -51.5).name());
		assertEquals("Giant E7, trunk", LineFile.at(spots, -715.5, 107.1, -51.5).name());
		assertEquals("Giant E7, trunk", LineFile.at(spots, -715.5, 104.8, -51.5).name());
		assertEquals("Giant E7, roots", LineFile.at(spots, -719.2, 95, -50.6).name());
		assertEquals("Giant E7, roots", LineFile.at(spots, -712.7, 95, -53.2).name());
		assertEquals("Giant E13, top", LineFile.at(spots, -613.5, 110, -56.5).name());
		assertEquals("Giant E13, trunk", LineFile.at(spots, -614, 102, -56.5).name());
		assertEquals("Giant E13, roots", LineFile.at(spots, -608.3, 96.7, -54.8).name());
		assertEquals("Giant E13, roots", LineFile.at(spots, -614.3, 92.9, -60.6).name());
		assertNull(LineFile.at(spots, -642, 104, -66));
	}

	@Test
	void saysWhichLinesItCouldntRead() {
		LineFile.Result r = LineFile.read("aim 1 2 3\nspot 1 2 3 My tree, top\r\n# note\naim 1 x 3\naim 4 5 6\n\naim 4 5\nspot NaN 1 1");
		assertEquals(List.of("line 1", "line 4", "line 7", "line 8"), r.problems());
		assertEquals(List.of(new LineFile.Spot(new LineFile.Point(1, 2, 3), "My tree, top", List.of(new LineFile.Point(4, 5, 6)))), r.spots());
	}

	@Test
	void cutsOffWhatIsBehindYou() {
		float[] a = {0, 0, 0, -1}, b = {2, 4, 0, 1};
		assertTrue(LineFile.cutBehind(a, b));
		assertArrayEquals(new float[] {1.05f, 2.1f, 0, 0.05f}, a, 0.001f);
		assertArrayEquals(new float[] {2, 4, 0, 1}, b);
		assertFalse(LineFile.cutBehind(new float[] {0, 0, 0, -1}, new float[] {0, 0, 0, 0}));
	}
}
