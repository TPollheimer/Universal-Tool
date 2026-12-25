package at.tpollheimer.universaltool.record;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A stand-in with the same method names as Waypointer's public API (version 2). */
class WaypointerTest {
	public record Snapshot(int x, int y, int z, String name, int color) {
	}

	public record Group(String id, String name, List<Snapshot> waypoints) {
	}

	public interface Api {
		List<Group> activeGroups();
	}

	private static final class Hidden implements Api {
		@Override
		public List<Group> activeGroups() {
			return List.of(new Group("a", "Fig", List.of(new Snapshot(1, 2, 3, "one", 0), new Snapshot(-4, 5, 6, "", 0))));
		}
	}

	@AfterEach
	void forget() {
		Waypointer.ready(null);
	}

	@Test
	void readsTheRoute() throws Exception {
		assertTrue(Waypointer.routes().isEmpty());
		Waypointer.ready(new Hidden());
		assertEquals(List.of(new Waypointer.Route("Fig", List.of(new Waypointer.Point(1, 2, 3, "one"), new Waypointer.Point(-4, 5, 6, "")))), Waypointer.routes());
	}
}
