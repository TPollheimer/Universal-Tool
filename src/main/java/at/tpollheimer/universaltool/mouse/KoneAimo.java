package at.tpollheimer.universaltool.mouse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * The ROCCAT Kone Aimo (Remastered / 16K, USB 1e7d:2e2c): HID feature reports on its control interface, sent through
 * {@link HidSystem}. Only the settings (report 6) and button (report 7) reports are ever written, never firmware.
 * Protocol from phiph-s/roccat-kone-aimo-linux (GPL-3.0).
 * <p>
 * Calls block (the mouse needs up to a second after a write): use from a background thread only.
 */
public final class KoneAimo implements AimoDevice {
	public static final int VID = 0x1E7D, PID = 0x2E2C;
	static final int REPORT_STATUS = 0x04, REPORT_PROFILE = 0x05, REPORT_SETTINGS = 0x06, REPORT_BUTTONS = 0x07, REPORT_ACTIVATE = 0x0E;
	static final int SELECT_SETTINGS = 0x80, SELECT_BUTTONS = 0x90;

	private final String node;
	private final HidDevice hid;

	private KoneAimo(String node, HidDevice hid) {
		this.node = node;
		this.hid = hid;
	}

	/** Finds and opens the mouse. */
	public static KoneAimo open() throws MouseProblem {
		HidSystem system = HidSystem.current();
		if (system == null) throw new MouseProblem(MouseProblem.Kind.NO_SYSTEM, "Not on this system");
		String node = system instanceof LinuxHid ? findNode() : findNode(system.list());
		if (node == null) throw new MouseProblem(MouseProblem.Kind.NOT_FOUND, "No ROCCAT Kone Aimo (1e7d:2e2c) plugged in");
		return new KoneAimo(node, system.open(node));
	}

	/**
	 * The control interface on Windows and macOS (which doesn't tell the length for sure), or null. Windows splits an interface into parts; only the one whose
	 * feature reports are long enough for the settings is right.
	 */
	static String findNode(List<HidSystem.Raw> all) {
		for (HidSystem.Raw r : all) {
			if (r.vendor() == VID && r.product() == PID && r.number() == 0 && (r.featureLength() < 0 || r.featureLength() >= AimoSettings.LENGTH)) return r.node();
		}
		return null;
	}

	/** /dev/hidrawN of the mouse's control interface (interface 0), or null. */
	static String findNode() {
		String id = String.format("HID_ID=0003:0000%04X:0000%04X", VID, PID);
		List<String> found = new ArrayList<>();
		try (Stream<Path> dirs = Files.list(Path.of("/sys/class/hidraw"))) {
			for (Path p : dirs.sorted().toList()) {
				try {
					String uevent = Files.readString(p.resolve("device/uevent"));
					String real = p.resolve("device").toRealPath().toString() + "/";
					if (uevent.contains(id) && real.contains(":1.0/")) found.add("/dev/" + p.getFileName());
				} catch (IOException ignored) {
				}
			}
		} catch (IOException e) {
			return null;
		}
		return found.isEmpty() ? null : found.getFirst();
	}

	/** See {@link LinuxHid#selfTest}. */
	public static int selfTest() throws Throwable {
		return LinuxHid.selfTest();
	}

	public static long ioc(int nr, int size) {
		return LinuxHid.ioc(nr, size);
	}

	@Override
	public String node() {
		return node;
	}

	/** The mouse is busy (status 3) for a moment after a select or a write. */
	void waitReady() throws IOException {
		long end = System.nanoTime() + 1_000_000_000L;
		while (System.nanoTime() < end) {
			if ((hid.getFeature(REPORT_STATUS, 3)[1] & 0xFF) != 3) return;
			try {
				Thread.sleep(100);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return;
			}
		}
	}

	private void select(int profile, int what) throws IOException {
		hid.setFeature(new byte[] {REPORT_STATUS, (byte) profile, (byte) what});
		waitReady();
	}

	@Override
	public AimoSettings readSettings(int profile) throws IOException {
		select(profile, SELECT_SETTINGS);
		return new AimoSettings(hid.getFeature(REPORT_SETTINGS, AimoSettings.LENGTH));
	}

	@Override
	public AimoButtons readButtons(int profile) throws IOException {
		select(profile, SELECT_BUTTONS);
		return new AimoButtons(hid.getFeature(REPORT_BUTTONS, AimoButtons.LENGTH));
	}

	/** Writes a finished report 6 (checksum included) into its profile and makes the mouse use it. */
	@Override
	public void writeSettings(int profile, byte[] report) throws IOException {
		if (report.length != AimoSettings.LENGTH || report[0] != REPORT_SETTINGS || (report[2] & 0xFF) != profile) throw new IOException("Not a settings report for profile " + profile);
		if (AimoSettings.checksum(report) != ((report[124] & 0xFF) | (report[125] & 0xFF) << 8)) throw new IOException("Bad checksum: not written");
		select(profile, SELECT_SETTINGS);
		hid.setFeature(report);
		waitReady();
		hid.setFeature(new byte[] {REPORT_ACTIVATE, REPORT_SETTINGS, 0x01, 0x00, 0x00, (byte) 0xFF});
		waitReady();
	}

	/** Writes a report 7 into a profile and makes the mouse use it. */
	@Override
	public void writeButtons(int profile, byte[] report) throws IOException {
		if (report.length != AimoButtons.LENGTH || report[0] != REPORT_BUTTONS || (report[2] & 0xFF) != profile) throw new IOException("Not a buttons report for profile " + profile);
		select(profile, SELECT_BUTTONS);
		hid.setFeature(report);
		waitReady();
		hid.setFeature(new byte[] {REPORT_ACTIVATE, REPORT_BUTTONS, 0x01, 0x00, 0x00, (byte) 0xFF});
		waitReady();
	}

	@Override
	public int activeProfile() throws IOException {
		return hid.getFeature(REPORT_PROFILE, 3)[2] & 0xFF;
	}

	@Override
	public void setActiveProfile(int profile) throws IOException {
		hid.setFeature(new byte[] {REPORT_PROFILE, 0x03, (byte) profile});
		waitReady();
	}

	@Override
	public void close() {
		hid.close();
	}
}
