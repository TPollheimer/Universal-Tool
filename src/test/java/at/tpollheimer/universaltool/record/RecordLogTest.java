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
		log.message(1, "§c2,100/2,100❤     §b1,234/2,000✎ Mana", () -> "");
		log.message(2, "§c2,000/2,100❤     §b1,234/2,000✎ Mana", () -> "");
		log.message(3, "                §a§lTREE GIFT", () -> "");
		log.message(4, "§cThere are blocks in the way!", () -> "");
		log.message(5, "§c§lNOT ENOUGH MANA", () -> "");
		log.message(6, "[MVP+] Someone: secret tree gift, not enough mana", () -> "");
		log.message(7, "From Friend: hello", () -> "");
		assertEquals(List.of("M,1,1234,2000", "G,3,tree_gift", "G,4,blocked", "G,5,no_mana"), lines());
		assertFalse(out.toString().contains("Someone"));
		assertNull(RecordLog.kind("Party > Someone: TREE GIFT"));
	}

	@Test
	void readsTheOwnersFigTreeGift() throws Exception {
		RecordLog log = new RecordLog(out, "test");
		log.message(4, "Fig Tree Gift You helped cut 100%", () -> "");
		log.message(5, "§a§lFig Tree Gift\n§7You helped cut §a100.0% §7and gained §a4 rewards§7! §8(106)", () -> "§6Rewards\n§a+1,200 Foraging XP\n\n§fFig Log x64");
		assertEquals(List.of("G,4,tree_gift", "G,4,cut,100", "G,5,tree_gift", "G,5,cut,100.0", "G,5,rewards,4", "H,5,Rewards", "H,5,+1 200 Foraging XP", "H,5,Fig Log x64"), lines());
		assertEquals("0:10: 0 warps. 1 tree gift with 4 rewards", log.summary(10_000));
	}

	@Test
	void readsAGiftSentLineByLine() throws Exception {
		RecordLog log = new RecordLog(out, "test");
		log.message(5, "             §2§lFIG TREE GIFT", () -> "");
		log.message(5, "      §7You helped cut §a42.5%§7 of this tree", () -> "");
		log.message(5, "      §7and gained §a1 reward§7!", () -> "Fig Log");
		log.message(6, "Someone: You helped cut 50% and gained 9 rewards!", () -> "secret");
		assertEquals(List.of("G,5,tree_gift", "G,5,cut,42.5", "G,5,rewards,1", "H,5,Fig Log"), lines());
	}

	@Test
	void countsTheOwnersSweepLines() throws Exception {
		RecordLog log = new RecordLog(out, "test");
		log.message(1, "§2Sweep§7: §a895.86 §7-> §a20.0 logs", () -> "");
		log.message(2, "§2Sweep§7: §a806.42§7, 20.0 logs §7(§c-50%§7) -> §a10.0 logs\n  §6Pro tip: §cCut the trunk first!!", () -> "");
		log.message(3, "Sweep: 1,006.4 ➜ 20 logs", () -> "");
		log.message(4, "[Sacks] +924 items, -960 items. (Last 6s.)", () -> "");
		log.message(5, "Someone: Sweep: 5 -> 9 logs", () -> "");
		assertEquals(List.of("S,1,895.86,20.0,0", "S,2,806.42,10.0,50", "S,3,1006.4,20,0"), lines());
		assertEquals("0:10: 0 warps. 3 hits, 1 with fewer logs (wrong order)", log.summary(10_000));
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
		assertTrue(RecordLog.isLog("muddy_mangrove_roots"));
		assertFalse(RecordLog.isLog("mangrove_leaves"));
		assertFalse(RecordLog.isLog("big_dripleaf_stem"));
	}

	@Test
	void readsHitsForTheTreeHelper() {
		assertTrue(RecordLog.isTreeGift("§aFig Tree Gift\nYou helped cut §e100.0% §7and gained §a4 rewards!"));
		assertFalse(RecordLog.isTreeGift("Somebody: You helped cut 100.0% and gained 4 rewards!"));
		assertEquals(java.util.List.of(new RecordLog.Hit("806.42", "10.0", "50")), RecordLog.hits("§2Sweep: §a806.42§7, 20.0 logs §c(-50%) §7-> 10.0 logs"));
		assertEquals("0", RecordLog.hits("Sweep: 845.52 -> 18.0 logs").get(0).penalty());
		assertEquals(java.util.List.of(), RecordLog.hits("Somebody: Sweep: 845.52 -> 18.0 logs"));
	}
}
