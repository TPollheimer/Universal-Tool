package at.tpollheimer.universaltool.keep;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The settings saver. Saves every mod's settings when the game closes, outside the instance, and notices a new or updated
 * modpack: then it asks before it saves or changes anything. No Minecraft classes, because it starts before the game.
 */
public final class Keeper {
	static final Logger LOG = LoggerFactory.getLogger("Universal Tool");
	/** This many mods' settings changed while the game was closed: a pack update, not one file edited by hand. */
	static final int CHANGED_MODS = 2;
	/** Mods may still write for a moment after the game closed. */
	private static final long LATE_WRITES = 60_000;

	private final Path stateFile, gameDir;
	private final SettingsStore store;
	private final KeepState state;
	/** What the start did, to be shown once. */
	private String news;

	public Keeper(Path storeFolder, Path gameDir, Path configDir) {
		this.gameDir = gameDir.toAbsolutePath().normalize();
		this.stateFile = configDir.resolve("universal-tool").resolve(KeepState.FILE);
		this.store = new SettingsStore(storeFolder, configDir, gameDir.resolve("options.txt"));
		this.state = KeepState.load(stateFile);
	}

	/** Before any mod has read its settings: puts a copy back if you asked for it, and looks whether the pack is new. */
	public void start() {
		try {
			boolean fresh = state.id == null;
			boolean moved = !fresh && !gameDir.toString().equals(state.gameDir);
			if (fresh || moved) {
				state.id = UUID.randomUUID().toString().substring(0, 13);
				state.gameDir = gameDir.toString();
				// A duplicated or moved instance has its settings already
				if (fresh && !offers().isEmpty()) state.question = "new";
			}
			if (state.undo) takeBack();
			else if (state.restore != null) putBack();
			else if (!fresh && state.question == null && state.on) {
				if (!state.running && changedOutside() >= CHANGED_MODS) state.question = "changed";
				// Also catches what mods wrote after the last copy, and a crash
				else if (!store.checksums().equals(state.sums)) saveCopy();
			}
			state.running = true;
			state.save(stateFile);
		} catch (IOException | RuntimeException e) {
			LOG.error("The settings saver couldn't start", e);
		}
	}

	/** The game closes: save. Not while the question is open, or a new pack's settings would take the place of yours. */
	public void stop() {
		try {
			if (state.on && state.question == null && state.restore == null && !state.undo) saveCopy();
			state.running = false;
			state.stopped = System.currentTimeMillis();
			state.save(stateFile);
		} catch (IOException | RuntimeException e) {
			LOG.error("Couldn't save a copy of your settings", e);
		}
	}

	private SettingsStore.Copy saveCopy() throws IOException {
		Map<String, String> now = store.checksums();
		List<SettingsStore.Copy> mine = store.copies(state.id);
		if (now.equals(state.sums) && !mine.isEmpty()) return mine.getFirst();
		SettingsStore.Copy copy = store.save(state.id, instanceName(gameDir));
		state.sums = now;
		return copy;
	}

	/** How many mods' settings are different from the last clean end, not counting what was written right after it. */
	private int changedOutside() throws IOException {
		if (state.sums.isEmpty()) return 0;
		Map<String, String> now = store.checksums();
		Set<String> late = new java.util.HashSet<>();
		for (Map.Entry<String, Path> e : store.files().entrySet()) {
			long at = Files.getLastModifiedTime(e.getValue()).toMillis();
			if (at >= state.stopped - LATE_WRITES && at <= state.stopped + LATE_WRITES) late.add(SettingsStore.group(e.getKey()));
		}
		int n = 0;
		for (Map.Entry<String, String> e : state.sums.entrySet()) {
			String sum = now.get(e.getKey());
			if (sum != null && !sum.equals(e.getValue()) && !late.contains(e.getKey())) n++;
		}
		return n;
	}

	private void putBack() throws IOException {
		Path zip = Path.of(state.restore);
		Set<String> skip = Set.copyOf(state.skip);
		// Whatever happens, don't try again at every start
		state.restore = null;
		state.skip = List.of();
		state.save(stateFile);
		try {
			SettingsStore.Restored done = store.restore(zip, skip, state.id);
			state.before = done.before().toString();
			state.restoredFiles = done.files();
			state.restoredAt = System.currentTimeMillis();
			state.question = null;
			news = "Your settings are back: " + done.files() + " files.";
			LOG.info("Put {} settings files back from {}", done.files(), zip.getFileName());
		} catch (IOException | RuntimeException e) {
			news = "Couldn't bring your settings back: " + e.getMessage();
			LOG.error("Couldn't put the settings back from {}", zip, e);
		}
	}

	private void takeBack() throws IOException {
		state.undo = false;
		state.save(stateFile);
		if (state.before == null) return;
		try {
			int n = store.undo(Path.of(state.before));
			state.before = null;
			state.question = null;
			news = "Undone: " + n + " settings files are as they were before.";
		} catch (IOException | RuntimeException e) {
			news = "Couldn't undo it: " + e.getMessage();
			LOG.error("Couldn't undo the restore", e);
		}
	}

	// ---- For the screens

	public boolean on() {
		return state.on;
	}

	public void setOn(boolean on) {
		state.on = on;
		persist();
	}

	/** "new", "changed" or null. */
	public String question() {
		return state.question;
	}

	/** Shown once after a start that changed something. */
	public String takeNews() {
		String n = news;
		news = null;
		return n;
	}

	/** The copies to choose from: for a new pack each instance's newest, otherwise this one's own first. */
	public List<SettingsStore.Copy> offers() {
		try {
			List<SettingsStore.Copy> out = new java.util.ArrayList<>(state.id == null ? List.of() : store.copies(state.id));
			for (SettingsStore.Copy c : store.newestPerInstance()) if (!c.instance().equals(state.id)) out.add(c);
			return out;
		} catch (IOException e) {
			LOG.warn("Couldn't list the saved settings", e);
			return List.of();
		}
	}

	/** Bring this copy back at the next start. */
	public void bringBack(SettingsStore.Copy copy, Set<String> skip) {
		state.restore = copy.zip().toString();
		state.skip = List.copyOf(skip);
		state.undo = false;
		persist();
	}

	/** Keep what the pack came with. The old copies stay. */
	public void keepPack() {
		state.question = null;
		persist();
	}

	public boolean waiting() {
		return state.restore != null || state.undo;
	}

	public void cancel() {
		state.restore = null;
		state.undo = false;
		persist();
	}

	public boolean canUndo() {
		return state.before != null && Files.exists(Path.of(state.before));
	}

	public void undoAtNextStart() {
		state.undo = true;
		state.restore = null;
		persist();
	}

	/** Saves right now; mods that hold unsaved changes aren't asked. Null if it didn't work. */
	public SettingsStore.Copy saveNow() {
		if (state.question != null || waiting()) return null;
		try {
			SettingsStore.Copy c = saveCopy();
			state.save(stateFile);
			return c;
		} catch (IOException | RuntimeException e) {
			LOG.error("Couldn't save a copy of your settings", e);
			return null;
		}
	}

	private void persist() {
		try {
			state.save(stateFile);
		} catch (IOException e) {
			LOG.error("Couldn't write {}", stateFile, e);
		}
	}

	/** Prism and others call the game's folder "minecraft": then the folder around it has the instance's name. */
	static String instanceName(Path gameDir) {
		Path name = gameDir.getFileName(), parent = gameDir.getParent();
		if (name == null) return "Minecraft";
		String n = name.toString();
		if (!n.equals("minecraft") && !n.equals(".minecraft")) return n;
		if (parent == null || parent.getFileName() == null || parent.equals(Path.of(System.getProperty("user.home", "/"))) || parent.getFileName().toString().equals("Roaming")) return "Minecraft";
		return parent.getFileName().toString();
	}
}
