package at.tpollheimer.universaltool.mouse;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Connecting again after something went wrong. */
class MouseServiceTest {
	private static final class Flaky implements AimoDevice {
		final FakeAimo mouse = new FakeAimo();
		boolean broken;
		int closed;

		private void check() throws IOException {
			if (broken) throw new IOException("the mouse didn't answer");
		}

		@Override
		public String node() {
			return "test";
		}

		@Override
		public AimoSettings readSettings(int p) throws IOException {
			check();
			return mouse.readSettings(p);
		}

		@Override
		public AimoButtons readButtons(int p) throws IOException {
			check();
			return mouse.readButtons(p);
		}

		@Override
		public void writeSettings(int p, byte[] r) throws IOException {
			check();
			mouse.writeSettings(p, r);
		}

		@Override
		public void writeButtons(int p, byte[] r) throws IOException {
			check();
			mouse.writeButtons(p, r);
		}

		@Override
		public int activeProfile() throws IOException {
			check();
			return mouse.activeProfile();
		}

		@Override
		public void setActiveProfile(int p) throws IOException {
			check();
			mouse.setActiveProfile(p);
		}

		@Override
		public void close() {
			closed++;
		}
	}

	@AfterEach
	void reset() {
		MouseService.useDriverForTest(null);
		MouseService.foundForTest(null);
	}

	@Test
	void aFailedFirstReadCanBeTriedAgain(@TempDir Path dir) throws Exception {
		Flaky mouse = new Flaky();
		mouse.broken = true;
		MouseService.useDriverForTest(() -> new AimoDriver(mouse, dir));
		MouseService.connect();
		// PROBLEM is the page with "Try again"
		assertEquals(MouseService.State.PROBLEM, settled());
		assertEquals(MouseProblem.Kind.FAILED, MouseService.problem());
		assertEquals(1, mouse.closed); // not left open
		mouse.broken = false;
		MouseService.connect();
		assertEquals(MouseService.State.READY, settled());
		assertNotNull(MouseService.profile(4));
	}

	@Test
	void afterAFailureTheNextScreenConnectsAgain(@TempDir Path dir) throws Exception {
		Flaky mouse = new Flaky();
		MouseService.useDriverForTest(() -> new AimoDriver(mouse, dir));
		MouseService.connect();
		assertEquals(MouseService.State.READY, settled());
		MouseService.refresh();
		assertEquals(MouseService.State.READY, MouseService.state()); // nothing wrong: stays connected
		mouse.broken = true; // unplugged
		MouseService.setActive(2);
		assertEquals(MouseService.State.READY, settled()); // unsaved changes stay on the screen
		MouseService.refresh();
		assertEquals(MouseService.State.IDLE, MouseService.state());
	}

	private static MouseFinder.Found mouse(String name, int vendor, int product) {
		return new MouseFinder.Found(name, vendor, product, List.of());
	}

	private static final MouseFinder.Found AIMO = mouse("ROCCAT Kone Aimo 16K", 0x1E7D, 0x2E2C), AIR = mouse("Turtle Beach Kone II Air", 0x10F5, 0x5019);

	@Test
	void disconnectShowsTheListAndStaysDisconnected(@TempDir Path dir) throws Exception {
		Flaky mouse = new Flaky();
		MouseService.foundForTest(() -> List.of(AIMO, AIR));
		MouseService.useDriverForTest(() -> new AimoDriver(mouse, dir));
		MouseService.connect();
		assertEquals(MouseService.State.READY, settled());
		MouseService.disconnect();
		assertEquals(MouseService.State.CHOOSE, settled());
		assertEquals(1, mouse.closed);
		assertNull(MouseService.mouseName());
		assertNull(MouseService.profile(0));
		assertEquals(List.of(AIMO, AIR), MouseService.found());
		assertEquals(List.of(AIR), MouseService.unsupported());
		MouseService.scan();
		assertEquals(MouseService.State.CHOOSE, settled()); // you disconnected it: it stays that way
		MouseService.connectTo(AIMO);
		assertEquals(MouseService.State.READY, settled());
	}

	@Test
	void unpluggedAndPluggedInAgain(@TempDir Path dir) throws Exception {
		Flaky mouse = new Flaky();
		List<MouseFinder.Found> plugged = new ArrayList<>(List.of(AIMO));
		MouseService.foundForTest(() -> List.copyOf(plugged));
		MouseService.useDriverForTest(() -> new AimoDriver(mouse, dir));
		MouseService.connect();
		assertEquals(MouseService.State.READY, settled());
		plugged.remove(AIMO);
		MouseService.scan();
		assertEquals(MouseService.State.READY, settled()); // once: may just be restarting
		MouseService.scan();
		assertEquals(MouseService.State.CHOOSE, settled());
		assertTrue(MouseService.message().contains("unplugged"));
		assertEquals(1, mouse.closed);
		plugged.add(AIR); // another one, without a driver: listed, not connected
		MouseService.scan();
		assertEquals(MouseService.State.CHOOSE, settled());
		plugged.add(AIMO);
		MouseService.scan();
		assertEquals(MouseService.State.READY, settled()); // back: connected by itself
	}

	@Test
	void aNewMouseIsAnnouncedWithoutSwitching(@TempDir Path dir) throws Exception {
		List<MouseFinder.Found> plugged = new ArrayList<>(List.of(AIMO));
		MouseService.foundForTest(() -> List.copyOf(plugged));
		MouseService.useDriverForTest(() -> new AimoDriver(new FakeAimo(), dir));
		MouseService.connect();
		assertEquals(MouseService.State.READY, settled());
		plugged.add(AIR);
		MouseService.scan();
		assertEquals("ROCCAT Kone Aimo", MouseService.mouseName());
		assertTrue(MouseService.message().contains("Turtle Beach Kone II Air"), MouseService.message());
	}

	private static MouseService.State settled() throws InterruptedException {
		for (int i = 0; i < 500 && MouseService.state() == MouseService.State.WORKING; i++) Thread.sleep(10);
		return MouseService.state();
	}
}
