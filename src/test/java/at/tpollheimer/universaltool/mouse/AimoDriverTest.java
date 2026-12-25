package at.tpollheimer.universaltool.mouse;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The Kone Aimo behind the general interface does exactly what it did before: same bytes, same calls, same order. */
class AimoDriverTest {
	/** Writes down every call that reaches the mouse. */
	private static final class Recorder implements AimoDevice {
		final FakeAimo mouse = new FakeAimo();
		final List<String> calls = new ArrayList<>();

		@Override
		public String node() {
			return mouse.node();
		}

		@Override
		public AimoSettings readSettings(int p) {
			calls.add("readSettings " + p);
			return mouse.readSettings(p);
		}

		@Override
		public AimoButtons readButtons(int p) {
			calls.add("readButtons " + p);
			return mouse.readButtons(p);
		}

		@Override
		public void writeSettings(int p, byte[] r) throws IOException {
			calls.add("writeSettings " + p + " " + HexFormat.of().formatHex(r));
			mouse.writeSettings(p, r);
		}

		@Override
		public void writeButtons(int p, byte[] r) throws IOException {
			calls.add("writeButtons " + p + " " + HexFormat.of().formatHex(r));
			mouse.writeButtons(p, r);
		}

		@Override
		public int activeProfile() {
			calls.add("activeProfile");
			return mouse.activeProfile();
		}

		@Override
		public void setActiveProfile(int p) {
			calls.add("setActiveProfile " + p);
			mouse.setActiveProfile(p);
		}

		@Override
		public void close() {
			calls.add("close");
		}
	}

	@Test
	void capsAreTheKoneAimos() {
		MouseCaps c = AimoDriver.CAPS;
		assertEquals(5, c.profiles());
		assertEquals(5, c.dpi().stages());
		assertEquals(100, c.dpi().min());
		assertEquals(16000, c.dpi().max());
		assertEquals(List.of(125, 250, 500, 1000), c.pollingHz());
		// Same order as before, since the screen draws them in this order
		assertEquals(List.of("Off", "Static", "Blinking", "Breathing", "Heartbeat", "Wave"), List.copyOf(c.lighting().effects().values()));
		assertEquals(List.of("Wheel", "Left side", "Right side", "Underglow"), c.lighting().zones());
		assertEquals(List.copyOf(AimoButtons.ACTIONS.keySet()), List.copyOf(c.buttons().actions().keySet()));
		assertEquals(12, c.buttons().names().size());
		assertEquals("all 5 profiles", c.everything());
	}

	/** Random edits, once the way the old screen made them on the reports and once through the interface. */
	@Test
	void editsGiveTheSameBytesAsBefore(@TempDir Path dir) throws Exception {
		Random rnd = new Random(42);
		List<Integer> actions = List.copyOf(AimoButtons.ACTIONS.keySet());
		List<Integer> effects = List.copyOf(AimoSettings.EFFECTS.keySet());
		List<String> zones = List.copyOf(AimoSettings.ZONES.keySet());
		for (int round = 0; round < 200; round++) {
			Recorder a = new Recorder(), b = new Recorder();
			// Bytes the mod doesn't know, and X and Y that differ, as a real mouse may have them
			for (Recorder r : List.of(a, b)) {
				byte[] raw = r.mouse.readSettings(1).raw();
				Random noise = new Random(round);
				for (int i = 6; i < 26; i += 2) raw[i] = (byte) (2 + noise.nextInt(200));
				for (int i = 40; i < 60; i++) raw[i] = (byte) noise.nextInt();
				r.mouse.writeSettings(1, new AimoSettings(raw).finish());
			}
			Path da = Files.createDirectory(dir.resolve("a" + round)), db = Files.createDirectory(dir.resolve("b" + round));
			MouseService.Session old = new MouseService.Session(a, da);
			MouseDriver now = new AimoDriver(b, db);
			assertNotNull(old.ensureBackup());
			assertNotNull(now.ensureBackup());

			MouseService.Profile was = old.load(1);
			AimoSettings s = new AimoSettings(was.settings().raw());
			AimoButtons bt = new AimoButtons(was.buttons().raw());
			MouseProfile before = now.read(1), edit = before.copy();
			assertTrue(edit.sameAs(before));

			for (int n = rnd.nextInt(6); n >= 0; n--) {
				int v = rnd.nextInt(300), stage = rnd.nextInt(5), slot = rnd.nextInt(24);
				switch (rnd.nextInt(8)) {
					case 0 -> {
						int dpi = rnd.nextInt(17000);
						int[] x = s.dpi(true), y = s.dpi(false);
						x[stage] = dpi;
						y[stage] = dpi;
						s.setDpi(x, true, false);
						s.setDpi(y, false, true);
						edit.setDpi(stage, dpi);
					}
					case 1 -> {
						s.setActiveStage(stage);
						edit.setActiveStage(stage);
					}
					case 2 -> {
						int hz = AimoSettings.POLLING_HZ[rnd.nextInt(4)];
						s.setPollingHz(hz);
						edit.setPollingHz(hz);
					}
					case 3 -> {
						int e = effects.get(rnd.nextInt(effects.size()));
						s.setEffect(e);
						edit.setEffect(e);
					}
					case 4 -> {
						s.setEffectSpeed(v);
						edit.setEffectSpeed(v);
					}
					case 5 -> {
						s.setBrightness(v);
						edit.setBrightness(v);
					}
					case 6 -> {
						String z = zones.get(rnd.nextInt(zones.size()));
						int rgb = rnd.nextInt(0x1000000);
						s.setColor(z, rgb);
						edit.setColor(z, rgb);
						assertEquals(rgb, edit.color(z));
					}
					default -> {
						int act = actions.get(1 + rnd.nextInt(actions.size() - 1));
						bt.setAction(slot, act, 3, 0x3B);
						edit.setAction(slot, act, 3, 0x3B);
						assertEquals(bt.describe(slot), edit.describe(slot));
					}
				}
			}
			assertEquals(bt.hasLeftClick(), edit.hasLeftClick());
			assertEquals(old.save(1, s, bt, was), now.save(1, edit, before));
			old.restore(old.latestBackup());
			assertNotNull(now.restoreLatest());
			assertEquals(a.calls, b.calls);
		}
	}

	@Test
	void changingTheCopyLeavesTheReadProfileAlone(@TempDir Path dir) throws Exception {
		MouseProfile read = new AimoDriver(new FakeAimo(), dir).read(0), edit = read.copy();
		edit.setDpi(2, 5000);
		assertEquals(1200, read.dpi(2));
		assertFalse(edit.sameAs(read));
		edit.setDpi(2, 1200);
		assertTrue(edit.sameAs(read));
	}

	@Test
	void theWheelStaysProtected(@TempDir Path dir) throws Exception {
		MouseProfile p = new AimoDriver(new FakeAimo(), dir).read(0);
		MouseCaps.Buttons c = p.caps().buttons();
		int n = c.names().size();
		for (int slot = 0; slot < 2 * n; slot++) {
			int s = slot;
			if (c.neverDisabled().contains(slot % n)) assertThrows(IllegalArgumentException.class, () -> p.setAction(s, c.disabled(), 0, 0));
			else assertDoesNotThrow(() -> p.setAction(s, c.disabled(), 0, 0));
		}
	}

	@Test
	void everyActionIsInExactlyOneGroup() {
		MouseCaps.Buttons b = AimoDriver.CAPS.buttons();
		List<Integer> grouped = new ArrayList<>();
		for (MouseCaps.Group g : b.groups()) grouped.addAll(g.codes());
		grouped.add(b.shortcut()); // has its own place on the screen
		assertEquals(b.actions().size(), grouped.size());
		assertEquals(b.actions().keySet(), new java.util.HashSet<>(grouped));
	}

	/** Buttons 8 and 9 have a Swarm macro (48), the wheel tilt an unknown code (195), like the owner's profile 1. */
	@Test
	void swarmsOwnActionsAreKept(@TempDir Path dir) throws Exception {
		FakeAimo mouse = new FakeAimo();
		byte[] r = mouse.readButtons(0).raw();
		r[3 + 3 * 7] = 48;
		r[4 + 3 * 7] = 0x12;
		r[5 + 3 * 7] = 0x34;
		r[3 + 3 * 3] = (byte) 195;
		mouse.writeButtons(0, r);
		AimoDriver d = new AimoDriver(mouse, dir);
		MouseProfile before = d.read(0), p = before.copy();
		assertEquals("Macro (from Swarm)", p.describe(7));
		assertEquals("Unknown (195)", p.describe(3));
		assertThrows(IllegalArgumentException.class, () -> p.setAction(8, 48, 0, 0)); // can't be made here
		p.setAction(10, 5, 1, 0x13); // another button changes: Ctrl + P
		assertTrue(d.save(0, p, before).contains("✔"));
		byte[] now = mouse.readButtons(0).raw();
		for (int i = 0; i < now.length; i++) if (i < 3 + 3 * 10 || i > 5 + 3 * 10) assertEquals(r[i], now[i], "byte " + i);
		assertArrayEquals(new int[] {1, 0x13}, d.read(0).shortcut(10));
	}

	@Test
	void keySetups(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("sub/key-setups.json");
		KeySetups s = new KeySetups(file);
		assertEquals(List.of(), s.all());
		s.save("  Pets ", 1, 0x13);
		assertEquals("Ctrl + P", s.all().getFirst().keys());
		assertEquals("F5", s.save(" ", 0, 62).name()); // no name: the key
		assertEquals("Pets", new KeySetups(file).nameOf(1, 0x13)); // still there next time
		assertNull(s.nameOf(0, 0x13));
		s.save("PETS", 2, 0x13); // same name: replaced
		assertEquals(2, s.all().size());
		assertThrows(IOException.class, () -> s.save("bad", 0, 0));
		assertEquals(KeySetups.MAX_NAME, s.save("x".repeat(99), 0, 5).name().length());
		for (KeySetups.Setup x : s.all()) s.remove(x);
		assertEquals(List.of(), new KeySetups(file).all());
		Files.writeString(file, "[{\"name\":\"ok\",\"modifiers\":0,\"key\":4},{\"name\":\"no key\"}]");
		assertEquals(1, new KeySetups(file).all().size());
		Files.writeString(file, "garbage");
		assertEquals(List.of(), new KeySetups(file).all());
	}

	@Test
	void restoreWithoutABackupWritesNothing(@TempDir Path dir) throws Exception {
		Recorder r = new Recorder();
		assertNull(new AimoDriver(r, dir).restoreLatest());
		assertEquals(List.of(), r.calls);
	}

	@Test
	void onlyTheKoneAimoHasADriver() {
		assertTrue(MouseDrivers.supports(0x1E7D, 0x2E2C));
		assertFalse(MouseDrivers.supports(0x1E7D, 0x2C00)); // same vendor, other model
		assertFalse(MouseDrivers.supports(0x046D, 0x2E2C)); // same product id, other vendor
	}
}
