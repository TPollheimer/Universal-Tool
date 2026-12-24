package at.tpollheimer.universaltool.mouse;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Path;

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

	private static MouseService.State settled() throws InterruptedException {
		for (int i = 0; i < 500 && MouseService.state() == MouseService.State.WORKING; i++) Thread.sleep(10);
		return MouseService.state();
	}
}
