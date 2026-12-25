package at.tpollheimer.universaltool.util;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Takes over what moved here from Greenhouse Tool's config folder (its 1.20.0 split these features off): saved
 * accounts (accounts.dat together with its accounts.key, so they still decrypt), mouse backups and custom themes.
 * Copies, never moves, and never overwrites anything that's already here, so running it again changes nothing.
 */
public final class Migration {
	private Migration() {
	}

	/** Copies what's missing here; returns what it did, one line each (for the log). */
	public static List<String> fromGreenhouseTool(Path here, Path greenhouse) {
		List<String> done = new ArrayList<>();
		if (!Files.isDirectory(greenhouse)) return done;
		try {
			Files.createDirectories(here);
			Path dat = greenhouse.resolve("accounts.dat"), key = greenhouse.resolve("accounts.key");
			if (Files.exists(dat) && Files.exists(key) && !Files.exists(here.resolve("accounts.dat")) && !Files.exists(here.resolve("accounts.key"))) {
				Files.copy(key, here.resolve("accounts.key"));
				Files.copy(dat, here.resolve("accounts.dat"));
				done.add("Took your saved accounts over from Greenhouse Tool");
			}
			int backups = copyMissing(greenhouse.resolve("mouse-backups"), here.resolve("mouse-backups"));
			if (backups > 0) done.add("Took " + backups + " mouse backup(s) over from Greenhouse Tool");
			int themes = copyMissing(greenhouse.resolve("themes"), here.resolve("themes"));
			if (themes > 0) done.add("Took " + themes + " theme file(s) over from Greenhouse Tool");
		} catch (IOException e) {
			done.add("Couldn't take everything over from Greenhouse Tool: " + e);
		}
		return done;
	}

	/**
	 * Copies the meme folder with everything in it. Only for the first start: a clip you delete here later shouldn't come
	 * back. Returns how many files it copied; if it throws, it can simply run again.
	 */
	public static int memeFiles(Path here, Path greenhouse) throws IOException {
		Path from = greenhouse.resolve("meme"), to = here.resolve("meme");
		if (!Files.isDirectory(from)) return 0;
		int n = 0;
		try (Stream<Path> files = Files.walk(from, FileVisitOption.FOLLOW_LINKS)) {
			for (Path f : files.filter(Files::isRegularFile).toList()) {
				Path target = to.resolve(from.relativize(f).toString());
				if (Files.exists(target)) continue;
				Files.createDirectories(target.getParent());
				// Under another name first, so a copy that was cut off is never taken for the finished file
				Path part = target.resolveSibling(target.getFileName() + ".part");
				Files.copy(f, part, StandardCopyOption.REPLACE_EXISTING);
				Files.move(part, target);
				n++;
			}
		} catch (UncheckedIOException e) {
			throw e.getCause();
		}
		return n;
	}

	private static int copyMissing(Path from, Path to) throws IOException {
		if (!Files.isDirectory(from)) return 0;
		int n = 0;
		try (Stream<Path> files = Files.list(from)) {
			for (Path f : files.toList()) {
				if (!Files.isRegularFile(f)) continue;
				Path target = to.resolve(f.getFileName().toString());
				if (Files.exists(target)) continue;
				Files.createDirectories(to);
				Files.copy(f, target);
				n++;
			}
		}
		return n;
	}
}
