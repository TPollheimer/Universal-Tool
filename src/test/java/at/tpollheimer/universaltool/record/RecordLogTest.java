package at.tpollheimer.universaltool.record;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringWriter;
import java.util.List;

import org.junit.jupiter.api.Test;

class RecordLogTest {
	private final StringWriter out = new StringWriter();

	private List<String> lines() {
		return out.toString().lines().filter(l -> !l.startsWith("#")).toList();
	}

	@Test
	void writesOnlyWhatChanged() throws Exception {
		RecordLog log = new RecordLog(out, "test");
		log.state(0, 1.234, 70, -3.5, 90, 10.004f, "WK", new int[] {5, 6, -7});
		log.state(50, 1.234, 70, -3.5, 90, 10.004f, "WK", new int[] {5, 6, -7});
		log.state(100, 1.5, 70, -3.5, 90, 10, "", null);
		assertEquals(List.of("T,0,1.23,70,-3.5,90,10,WK,5,6,-7", "T,100,1.5,70,-3.5,90,10,,,,"), lines());
	}

	@Test
	void countsWarpsAndMisses() throws Exception {
		RecordLog log = new RecordLog(out, "test");
		log.state(0, 0, 70, 0, 0, 0, "", null);
		log.click(100, false, 0, 0, true);
		log.click(150, false, 0, 0, true); // clicked twice: still one try
		log.state(300, 30, 75, 0, 0, 0, "", null);
		log.click(1000, false, 0, 0, true);
		log.state(2000, 30.5, 75, 0, 0, 0, "", null);
		log.state(2600, 31, 75, 0, 0, 0, "", null);
		log.state(2650, 31, 72, 0, 0, 0, "", null); // falling isn't warping
		log.click(3000, true, 0, 0, false);
		assertTrue(lines().contains("W,300,0,70,0,30,75,0"));
		assertEquals("0:05: 1 warp. Etherwarp: 1 worked (0.20 s on average), 1 didn't go through", log.summary(5000));
	}

	@Test
	void keepsWhatMessagesMeanButNeverTheirText() throws Exception {
		RecordLog log = new RecordLog(out, "test");
		log.message(1, "§c2,100/2,100❤     §b1,234/2,000✎ Mana");
		log.message(2, "§c2,000/2,100❤     §b1,234/2,000✎ Mana");
		log.message(3, "                §a§lTREE GIFT");
		log.message(4, "§cThere are blocks in the way!");
		log.message(5, "§c§lNOT ENOUGH MANA");
		log.message(6, "[MVP+] Someone: secret tree gift, not enough mana");
		log.message(7, "From Friend: hello");
		assertEquals(List.of("M,1,1234,2000", "G,3,tree_gift", "G,4,blocked", "G,5,no_mana"), lines());
		assertFalse(out.toString().contains("Someone"));
		assertNull(RecordLog.kind("Party > Someone: TREE GIFT"));
	}

	@Test
	void commasInNamesDontBreakLines() throws Exception {
		RecordLog log = new RecordLog(out, "test");
		log.route(0, 0, "fig, fast\nroute");
		log.waypoint(0, 0, 3, 1, 2, 3, null);
		assertEquals(List.of("R,0,0,fig  fast route", "P,0,0,3,1,2,3,"), lines());
	}

	@Test
	void logs() {
		assertTrue(RecordLog.isLog("stripped_spruce_wood"));
		assertTrue(RecordLog.isLog("mangrove_log"));
		assertFalse(RecordLog.isLog("mangrove_leaves"));
	}
}
