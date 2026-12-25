package at.tpollheimer.universaltool.gametest;

import java.nio.file.Path;
import java.util.List;

import at.tpollheimer.universaltool.mouse.MouseCaps;
import at.tpollheimer.universaltool.mouse.MouseDriver;
import at.tpollheimer.universaltool.mouse.MouseProfile;

/** A made-up simple mouse (no profiles, 2 DPI stages, 2 polling rates, nothing else): the screen may only draw that. */
final class SmallMouse implements MouseDriver {
	static final MouseCaps CAPS = new MouseCaps(1, new MouseCaps.Dpi(2, 200, 8000, 50, List.of(400, 800), false), List.of(500, 1000), null, null);

	private record Profile(int[] dpi, int[] other) implements MouseProfile {
		@Override
		public MouseCaps caps() {
			return CAPS;
		}

		@Override
		public MouseProfile copy() {
			return new Profile(dpi.clone(), other.clone());
		}

		@Override
		public boolean sameAs(MouseProfile o) {
			return o instanceof Profile p && java.util.Arrays.equals(dpi, p.dpi) && java.util.Arrays.equals(other, p.other);
		}

		@Override
		public int dpi(int stage) {
			return dpi[stage];
		}

		@Override
		public void setDpi(int stage, int v) {
			dpi[stage] = v;
		}

		@Override
		public int activeStage() {
			return other[0];
		}

		@Override
		public void setActiveStage(int stage) {
			other[0] = stage;
		}

		@Override
		public int pollingHz() {
			return other[1];
		}

		@Override
		public void setPollingHz(int hz) {
			other[1] = hz;
		}
	}

	private MouseProfile stored = new Profile(new int[] {800, 1600}, new int[] {0, 1000});

	@Override
	public String name() {
		return "Test mouse";
	}

	@Override
	public String usbId() {
		return "0000:0001";
	}

	@Override
	public String node() {
		return "test";
	}

	@Override
	public MouseCaps caps() {
		return CAPS;
	}

	@Override
	public MouseProfile read(int profile) {
		return stored.copy();
	}

	@Override
	public String save(int profile, MouseProfile changed, MouseProfile before) {
		stored = changed.copy();
		return "Saved ✔";
	}

	@Override
	public int activeProfile() {
		return 0;
	}

	@Override
	public void setActiveProfile(int profile) {
	}

	@Override
	public Path ensureBackup() {
		return null;
	}

	@Override
	public Path backup() {
		return Path.of("test.json");
	}

	@Override
	public Path restoreLatest() {
		return null;
	}

	@Override
	public void close() {
	}
}
