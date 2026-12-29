package at.tpollheimer.universaltool.keep;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import at.tpollheimer.universaltool.util.SafeFiles;

/** What the settings saver remembers about this instance, in config/universal-tool/keep.json. Never part of a copy. */
final class KeepState {
	static final String FILE = "keep.json";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Save copies at all. */
	boolean on = true;
	/** This instance's folder among the copies, and where the instance is: a duplicated instance gets its own. */
	String id, gameDir;
	/** The question is still open: "new" (no settings saved from here yet) or "changed" (files changed while it was closed). Null: none. */
	String question;
	/** The game is running, or crashed. */
	boolean running;
	/** The checksums at the last clean end, and when that was. */
	Map<String, String> sums = new TreeMap<>();
	long stopped;
	/** The copy to put back at the next start, and what to leave out. */
	String restore;
	List<String> skip = List.of();
	/** Take the last restore back at the next start. */
	boolean undo;
	/** What the last restore replaced, how many files it brought and when. */
	String before;
	int restoredFiles;
	long restoredAt;

	static KeepState load(Path file) {
		if (Files.exists(file)) {
			try {
				KeepState s = GSON.fromJson(Files.readString(file), KeepState.class);
				if (s != null) {
					if (s.sums == null) s.sums = new TreeMap<>();
					if (s.skip == null) s.skip = List.of();
					return s;
				}
			} catch (IOException | RuntimeException e) {
				Keeper.LOG.warn("Couldn't read {}, starting over", file, e);
			}
		}
		return new KeepState();
	}

	void save(Path file) throws IOException {
		SafeFiles.write(file, GSON.toJson(this));
	}
}
