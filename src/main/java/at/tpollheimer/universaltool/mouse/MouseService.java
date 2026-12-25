package at.tpollheimer.universaltool.mouse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import at.tpollheimer.universaltool.UniversalTool;
import at.tpollheimer.universaltool.util.SafeFiles;

/**
 * Talks to the mouse for the Mouse screen, off the game thread (the mouse takes up to a second per write). Before the
 * first write ever, every profile is backed up; after each write it's read back and compared, so a change that didn't
 * stick is reported. Which mouse it is and how it's done is up to the {@link MouseDriver}.
 */
public final class MouseService {
	public enum State {
		IDLE, WORKING,
		/** Not connected: pick one of {@link MouseService#found()}. */
		CHOOSE, READY, PROBLEM
	}

	/** One profile as read from a Kone Aimo. */
	public record Profile(AimoSettings settings, AimoButtons buttons) {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final HexFormat HEX = HexFormat.of();
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Universal Tool mouse");
		t.setDaemon(true);
		return t;
	});

	private static volatile State state = State.IDLE;
	private static volatile String message = "";
	private static volatile MouseProblem.Kind problem;
	private static volatile MouseProfile[] profiles = {};
	private static volatile int active = -1;
	/** Every mouse plugged in, supported or not, the most likely ones first. */
	private static volatile List<MouseFinder.Found> found = List.of();
	/** The USB id to connect again when it comes back, null after "Disconnect". */
	private static volatile String wanted;
	/** You disconnected yourself: nothing connects until you pick a mouse. */
	private static volatile boolean manual;
	private static final long SCAN_EVERY_MS = 1500;
	private static volatile boolean scanning;
	private static volatile long lastScan;
	/** Looks in a row in which the connected mouse was missing. */
	private static int missing;
	private static volatile MouseDriver driver;
	/** The last job failed: the mouse may be unplugged. */
	private static volatile boolean failed;
	private static Supplier<MouseDriver> testDriver;
	private static MouseFinder.Found testUnsupported;
	private static Supplier<List<MouseFinder.Found>> testFound;

	private MouseService() {
	}

	public static State state() {
		return state;
	}

	/** What just happened or went wrong, for the screen. */
	public static String message() {
		return message;
	}

	public static MouseProblem.Kind problem() {
		return problem;
	}

	public static List<MouseFinder.Found> found() {
		return found;
	}

	/** The ones the mod can't change (yet). */
	public static List<MouseFinder.Found> unsupported() {
		return found.stream().filter(f -> !f.supported()).toList();
	}

	/** The opened mouse's name, or null. */
	public static String mouseName() {
		MouseDriver d = driver;
		return d == null ? null : d.name();
	}

	/** A profile as last read, or null. Shared: change a {@link MouseProfile#copy()}. */
	public static MouseProfile profile(int p) {
		MouseProfile[] all = profiles;
		return p >= 0 && p < all.length ? all[p] : null;
	}

	public static int activeProfile() {
		return active;
	}

	/** For the in-game test: a stand-in Kone Aimo instead of the real mouse (a supplier giving null: no permission). */
	public static void useForTest(Supplier<AimoDevice> device) {
		useDriverForTest(device == null ? null : () -> {
			AimoDevice dev = device.get();
			return dev == null ? null : new AimoDriver(dev, backupDir());
		});
	}

	/** For the tests: any stand-in mouse (null: back to normal). */
	public static void useDriverForTest(Supplier<MouseDriver> supplier) {
		testDriver = supplier;
		state = State.IDLE;
	}

	/** For the in-game test: as if only this unsupported mouse were plugged in (null: back to normal). */
	public static void unsupportedForTest(MouseFinder.Found found) {
		testUnsupported = found;
		state = State.IDLE;
	}

	/** For the tests: these mice are plugged in (null: back to looking for real ones). */
	public static void foundForTest(Supplier<List<MouseFinder.Found>> supplier) {
		testFound = supplier;
		found = List.of();
		wanted = null;
		manual = false;
		missing = 0;
		state = State.IDLE;
	}

	private static List<MouseFinder.Found> look() {
		if (testFound != null) return testFound.get();
		return testUnsupported != null ? List.of(testUnsupported) : MouseFinder.find();
	}

	/** When the screen opens: if the last thing went wrong (unplugged?), it connects again. */
	public static void refresh() {
		if (failed && state == State.READY) state = State.IDLE;
	}

	/** Opens the first mouse the mod can change and reads every profile (backing them up first if there's no backup yet). */
	public static void connect() {
		connect(null);
	}

	/** The same for the mouse you picked. */
	public static void connectTo(MouseFinder.Found mouse) {
		connect(mouse.usbId());
	}

	/** After a problem: the same mouse again. */
	public static void tryAgain() {
		connect(wanted);
	}

	/** Lets go of the mouse and shows the list. Nothing connects by itself until you pick a mouse. */
	public static void disconnect() {
		if (state == State.WORKING) return;
		wanted = null;
		manual = true;
		run("Disconnecting…", State.CHOOSE, () -> {
			String name = mouseName();
			letGo();
			found = look();
			return name == null ? "" : "Disconnected from " + name;
		});
	}

	private static void letGo() {
		MouseDriver d = driver;
		driver = null;
		profiles = new MouseProfile[0];
		active = -1;
		missing = 0;
		if (d != null) d.close();
	}

	/** While the screen is open, every frame: looks for new and unplugged mice every 1.5 s, off the game thread. */
	public static void watch() {
		long now = System.currentTimeMillis();
		if (scanning || state == State.WORKING || now - lastScan < SCAN_EVERY_MS) return;
		if (testFound == null && (testDriver != null || testUnsupported != null)) return;
		scanning = true;
		WORKER.execute(() -> {
			try {
				scan();
			} catch (RuntimeException e) {
				UniversalTool.LOGGER.warn("Couldn't look for mice: {}", e.toString());
			} finally {
				lastScan = System.currentTimeMillis();
				scanning = false;
			}
		});
	}

	/** One look (on the worker thread, or directly in tests): what's new, and is the connected mouse still there? */
	static void scan() {
		List<MouseFinder.Found> before = found, now = look();
		synchronized (MouseService.class) {
			if (state == State.WORKING) return; // something was just clicked: next time
			found = now;
			List<MouseFinder.Found> added = now.stream().filter(f -> before.stream().noneMatch(b -> b.usbId().equals(f.usbId()))).toList();
			MouseDriver d = driver;
			if (d != null) {
				if (now.stream().anyMatch(f -> f.usbId().equals(d.usbId()))) {
					missing = 0;
					if (!added.isEmpty() && !before.isEmpty()) message = "New mouse found: " + added.getFirst().name() + ". \"Disconnect\" shows all of them";
				} else if (++missing >= 2) { // once may be the mouse restarting
					String name = d.name();
					letGo();
					message = name + " was unplugged";
					state = State.CHOOSE;
				}
				return;
			}
			boolean waiting = state == State.CHOOSE || state == State.PROBLEM && (problem == MouseProblem.Kind.NOT_FOUND || problem == MouseProblem.Kind.NOT_SUPPORTED);
			if (!waiting || added.isEmpty()) return;
			if (state == State.PROBLEM) {
				message = "";
				state = State.CHOOSE;
			}
			if (manual) return;
			// Connect what was just plugged in: the mouse from before, or the only one it could be
			List<MouseFinder.Found> can = added.stream().filter(MouseFinder.Found::supported).toList();
			if (can.stream().anyMatch(f -> f.usbId().equals(wanted))) connect(wanted);
			else if (can.size() == 1) connectTo(can.getFirst());
		}
	}

	private static void connect(String usbId) {
		if (state == State.WORKING) return;
		manual = false;
		if (usbId != null) wanted = usbId;
		// Forget the last connection's profiles first: if this one fails, nothing stale is shown or saved
		profiles = new MouseProfile[0];
		active = -1;
		run("Reading the mouse…", () -> {
			letGo();
			found = look();
			MouseDriver dev;
			try {
				if (testUnsupported != null) throw new MouseProblem(MouseProblem.Kind.NOT_FOUND, "test");
				dev = testDriver != null ? testDriver.get() : usbId == null ? MouseDrivers.open(backupDir())
						: MouseDrivers.open(backupDir(), Integer.parseInt(usbId.substring(0, 4), 16), Integer.parseInt(usbId.substring(5), 16));
			} catch (MouseProblem e) {
				if (e.kind != MouseProblem.Kind.NOT_FOUND) throw e;
				// Nothing with a driver: is another mouse plugged in? Name it
				List<MouseFinder.Found> others = unsupported();
				if (others.isEmpty()) throw e;
				throw new MouseProblem(MouseProblem.Kind.NOT_SUPPORTED, "Found " + others.getFirst().name() + " (USB " + others.getFirst().usbId() + "): not supported yet");
			}
			if (dev == null) throw new MouseProblem(MouseProblem.Kind.NO_PERMISSION, "No permission to open /dev/hidraw-test");
			driver = dev;
			wanted = dev.usbId();
			Path made;
			try {
				made = dev.ensureBackup();
				reload();
			} catch (IOException | RuntimeException e) {
				// Not usable: let go of it, so the screen offers "Try again"
				letGo();
				throw e;
			}
			return made != null ? "Connected. Backed up " + dev.caps().everything() + " first: " + made.getFileName() : "Connected (" + dev.node() + ")";
		});
	}

	/** Saves a profile's changes (only what changed), then reads them back. */
	public static void save(int p, MouseProfile changed) {
		run("Saving to the mouse…", () -> {
			String result = driver.save(p, changed, profiles[p]);
			reload();
			return result;
		});
	}

	public static void setActive(int p) {
		run("Switching profile…", () -> {
			driver.setActiveProfile(p);
			active = driver.activeProfile();
			return active == p ? "Profile " + (p + 1) + " is in use now" : "The mouse stayed on profile " + (active + 1);
		});
	}

	public static void backupNow() {
		run("Backing up…", () -> "Backed up " + driver.caps().everything() + ": " + driver.backup().getFileName());
	}

	/** Writes the newest backup back into every profile. */
	public static void restoreLatest() {
		run("Restoring the backup…", () -> {
			Path latest = driver.restoreLatest();
			if (latest == null) return "There's no backup yet";
			reload();
			return "Restored " + latest.getFileName();
		});
	}

	public static Path backupDir() {
		return UniversalTool.configDir().resolve("mouse-backups");
	}

	private static void reload() throws IOException {
		MouseProfile[] fresh = new MouseProfile[driver.caps().profiles()];
		for (int p = 0; p < fresh.length; p++) fresh[p] = driver.read(p);
		profiles = fresh;
		active = driver.activeProfile();
	}

	private interface Job {
		String run() throws Exception;
	}

	private static void run(String working, Job job) {
		run(working, State.READY, job);
	}

	private static synchronized void run(String working, State after, Job job) {
		state = State.WORKING;
		message = working;
		WORKER.execute(() -> {
			try {
				message = job.run();
				failed = false;
				problem = null;
				state = after;
			} catch (MouseProblem e) {
				problem = e.kind;
				message = e.getMessage();
				state = State.PROBLEM;
			} catch (Exception e) {
				UniversalTool.LOGGER.warn("Mouse: {}", e.toString());
				message = "Didn't work: " + e.getMessage();
				failed = true;
				if (driver == null) problem = MouseProblem.Kind.FAILED;
				state = driver == null ? State.PROBLEM : State.READY;
			}
		});
	}

	/**
	 * The Kone Aimo's saving, checking and backups, without threads (the unit tests use it directly). {@link AimoDriver}
	 * puts it behind the general interface. Backups are the same JSON as phiph-s/roccat-kone-aimo-linux's tools/backup.py.
	 */
	public static final class Session {
		final AimoDevice dev;
		private final Path backups;

		public Session(AimoDevice dev, Path backups) {
			this.dev = dev;
			this.backups = backups;
		}

		public Profile load(int p) throws IOException {
			return new Profile(dev.readSettings(p), dev.readButtons(p));
		}

		/**
		 * Writes what changed and checks it by reading it back. Returns what to tell the player. Refuses a button
		 * layout with a disabled scroll-wheel slot (the wheel would stop working).
		 */
		public String save(int p, AimoSettings settings, AimoButtons buttons, Profile before) throws IOException {
			for (int s = 0; s < 2 * AimoButtons.SLOTS; s++) {
				if (AimoButtons.isWheel(s % AimoButtons.SLOTS) && buttons.action(s) == 0) throw new IOException("a scroll-wheel slot is disabled: not saved");
			}
			byte[] newSettings = settings.finish();
			byte[] newButtons = buttons.forProfile(p);
			newSettings[2] = (byte) p;
			newSettings = new AimoSettings(newSettings).finish();
			boolean settingsChanged = before == null || !Arrays.equals(newSettings, before.settings().finish());
			boolean buttonsChanged = before == null || !Arrays.equals(newButtons, before.buttons().forProfile(p));
			if (!settingsChanged && !buttonsChanged) return "Nothing changed";
			if (settingsChanged) dev.writeSettings(p, newSettings);
			if (buttonsChanged) dev.writeButtons(p, newButtons);
			// Read back: did the mouse keep it?
			Profile now = load(p);
			if (settingsChanged && !Arrays.equals(now.settings().raw(), newSettings)) return "Saved, but the mouse's settings read back different. Check them, or restore the backup";
			if (buttonsChanged && !Arrays.equals(now.buttons().raw(), newButtons)) return "Saved, but the buttons read back different. Check them, or restore the backup";
			return "Saved to profile " + (p + 1) + " ✔ (read back and checked)";
		}

		/** Backs every profile up if no backup exists yet; the file made, or null. */
		public Path ensureBackup() throws IOException {
			return latestBackup() == null ? backup() : null;
		}

		public Path backup() throws IOException {
			JsonObject out = new JsonObject();
			out.addProperty("device", "1e7d:2e2c");
			out.addProperty("created", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
			out.addProperty("active_profile", dev.activeProfile());
			JsonObject ps = new JsonObject();
			for (int p = 0; p < AimoDevice.PROFILES; p++) {
				Profile pr = load(p);
				JsonObject o = new JsonObject();
				o.addProperty("report6", HEX.formatHex(pr.settings().raw()));
				o.addProperty("report7", HEX.formatHex(pr.buttons().raw()));
				ps.add(String.valueOf(p), o);
			}
			out.add("profiles", ps);
			Files.createDirectories(backups);
			Path file = backups.resolve("profiles-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".json");
			SafeFiles.write(file, GSON.toJson(out));
			return file;
		}

		public Path latestBackup() throws IOException {
			if (!Files.isDirectory(backups)) return null;
			try (Stream<Path> files = Files.list(backups)) {
				List<Path> list = files.filter(f -> f.getFileName().toString().matches("profiles-\\d{8}-\\d{6}\\.json")).sorted().toList();
				return list.isEmpty() ? null : list.getLast();
			}
		}

		/** Writes a backup back into all 5 profiles (each report checked before anything is written). */
		public void restore(Path file) throws IOException {
			JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			JsonObject ps = root.getAsJsonObject("profiles");
			byte[][] s = new byte[AimoDevice.PROFILES][], b = new byte[AimoDevice.PROFILES][];
			for (int p = 0; p < AimoDevice.PROFILES; p++) {
				JsonObject o = ps.getAsJsonObject(String.valueOf(p));
				if (o == null) throw new IOException("profile " + (p + 1) + " missing in the backup");
				s[p] = HEX.parseHex(o.get("report6").getAsString());
				b[p] = HEX.parseHex(o.get("report7").getAsString());
				if (s[p].length != AimoSettings.LENGTH || s[p][0] != 6 || !new AimoSettings(s[p]).checksumOk()) throw new IOException("profile " + (p + 1) + "'s settings in the backup are damaged");
				if (b[p].length != AimoButtons.LENGTH || b[p][0] != 7) throw new IOException("profile " + (p + 1) + "'s buttons in the backup are damaged");
				s[p][2] = (byte) p;
				s[p] = new AimoSettings(s[p]).finish();
				b[p][2] = (byte) p;
			}
			for (int p = 0; p < AimoDevice.PROFILES; p++) {
				dev.writeSettings(p, s[p]);
				dev.writeButtons(p, b[p]);
			}
			if (root.has("active_profile")) dev.setActiveProfile(root.get("active_profile").getAsInt());
		}
	}
}
