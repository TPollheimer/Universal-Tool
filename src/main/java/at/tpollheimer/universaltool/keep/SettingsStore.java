package at.tpollheimer.universaltool.keep;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Copies of every mod's settings files (as zips) and putting one back. No Minecraft classes: a copy is put back before
 * the game loads.
 *
 * <p>A zip holds {@code config/...} as it was, and {@code keys.txt}: the key lines of Minecraft's options.txt. Account
 * logins, downloaded data and big files are never in it.
 */
public final class SettingsStore {
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS", Locale.ROOT);
	/** Copies kept per instance, and instances kept in all. */
	static final int KEEP = 8, KEEP_INSTANCES = 10;
	private static final long MAX_FILE = 4L * 1024 * 1024;
	static final String KEYS = "keys.txt", CREATED = "created.txt", CONFIG = "config/";
	/** The group name of the Minecraft keybinds, next to the names in config/. */
	public static final String KEYBINDS = "Minecraft keybinds";

	private static final Set<String> KINDS = Set.of("json", "json5", "jsonc", "toml", "txt", "cfg", "conf", "config", "properties",
			"yml", "yaml", "ini", "snbt", "nbt", "dat", "xml");
	/** Other mods' logins, and files that belong to one version of a pack and would break the next. */
	private static final List<String> NEVER = List.of("account", "token", "session", "credential", "password", "authme", "fabric_loader_dependencies");
	private static final Set<String> NEVER_TOP = Set.of("ias", "ias.json", "yosbr", "defaultoptions", "configureddefaults");

	/** One saved copy. {@code from} is the name of the instance it's from. */
	public record Copy(Path zip, String instance, String from, long time) {
	}

	/** What's in a copy under one name in config/: how many files. */
	public record Group(String name, int files) {
	}

	private final Path store, configDir, options;

	public SettingsStore(Path store, Path configDir, Path options) {
		this.store = store;
		this.configDir = configDir.toAbsolutePath().normalize();
		this.options = options;
	}

	/** Where copies live: in your user folder, so deleting an instance doesn't delete them. */
	public static Path defaultFolder(String os, Map<String, String> env, Path home) {
		String o = os.toLowerCase(Locale.ROOT);
		String base;
		if (o.contains("win")) base = env.get("APPDATA");
		else if (o.contains("mac")) base = home.resolve("Library/Application Support").toString();
		else base = env.get("XDG_DATA_HOME");
		Path root = base != null && !base.isBlank() ? Path.of(base) : o.contains("win") ? home : home.resolve(".local/share");
		return root.resolve("universal-tool").resolve("settings");
	}

	// ---- What counts as settings

	static boolean isSetting(String path) {
		String[] parts = path.toLowerCase(Locale.ROOT).split("/");
		if (NEVER_TOP.contains(parts[0])) return false;
		for (int i = 0; i < parts.length - 1; i++) if (skipFolder(parts[i])) return false;
		// Ours: which copy belongs to this instance isn't a setting
		if (path.equals("universal-tool/" + KeepState.FILE)) return false;
		for (String part : parts) for (String never : NEVER) if (part.contains(never)) return false;
		String name = parts[parts.length - 1];
		int dot = name.lastIndexOf('.');
		return dot > 0 && KINDS.contains(name.substring(dot + 1));
	}

	/** Downloaded data and other mods' own backups: thousands of files that aren't settings. */
	private static boolean skipFolder(String dir) {
		return dir.endsWith("repo") || dir.contains("cache") || dir.equals("backup") || dir.equals("backups") || dir.equals("logs") || dir.equals("log")
				|| dir.equals("temp") || dir.equals("tmp") || dir.equals("recordings") || dir.startsWith(".");
	}

	/** Every settings file, by its path under config/ (with /). */
	Map<String, Path> files() throws IOException {
		Map<String, Path> out = new TreeMap<>();
		if (!Files.isDirectory(configDir)) return out;
		Files.walkFileTree(configDir, Set.of(FileVisitOption.FOLLOW_LINKS), 16, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
				return !dir.equals(configDir) && skipFolder(dir.getFileName().toString().toLowerCase(Locale.ROOT)) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
				String path = configDir.relativize(file).toString().replace('\\', '/');
				if (attrs.isRegularFile() && attrs.size() <= MAX_FILE && isSetting(path)) out.put(path, file);
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFileFailed(Path file, IOException e) {
				return FileVisitResult.CONTINUE;
			}
		});
		return out;
	}

	/** The name in config/ a file belongs to: its folder, or the file without its ending ("skyblocker.json" and "skyblocker/"). */
	static String group(String path) {
		int slash = path.indexOf('/');
		if (slash > 0) return path.substring(0, slash);
		int dot = path.indexOf('.');
		return dot > 0 ? path.substring(0, dot) : path;
	}

	/** One checksum per group, to notice settings that were changed while the game was closed. */
	Map<String, String> checksums() throws IOException {
		Map<String, MessageDigest> sums = new TreeMap<>();
		for (Map.Entry<String, Path> e : files().entrySet()) {
			byte[] bytes;
			try {
				bytes = Files.readAllBytes(e.getValue());
			} catch (IOException gone) {
				continue;
			}
			MessageDigest d = sums.computeIfAbsent(group(e.getKey()), k -> sha());
			d.update(e.getKey().getBytes(StandardCharsets.UTF_8));
			d.update(bytes);
		}
		Map<String, String> out = new TreeMap<>();
		sums.forEach((k, d) -> out.put(k, HexFormat.of().formatHex(d.digest(), 0, 8)));
		return out;
	}

	private static MessageDigest sha() {
		try {
			return MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	// ---- Saving

	/** Saves a copy for this instance and drops its oldest ones. Null if there's nothing to save. */
	public Copy save(String instance, String name) throws IOException {
		Map<String, Path> files = files();
		if (files.isEmpty()) return null;
		Path dir = folder(instance);
		SafeWrite.text(dir.resolve("name.txt"), name);
		Path zip = write(dir, "", files, List.of());
		prune(dir);
		pruneInstances(instance);
		return new Copy(zip, instance, name, Files.getLastModifiedTime(zip).toMillis());
	}

	private Path folder(String instance) throws IOException {
		if (!instance.matches("[a-z0-9-]{1,64}")) throw new IOException("Bad instance id: " + instance);
		Path dir = store.resolve(instance);
		Files.createDirectories(dir);
		// Settings can hold API keys: only you can open the folder (Windows' user folder already is like that)
		try {
			Files.setPosixFilePermissions(store, java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"));
		} catch (UnsupportedOperationException | IOException ignored) {
			// not that kind of file system
		}
		return dir;
	}

	private Path write(Path dir, String suffix, Map<String, Path> files, List<String> created) throws IOException {
		// The names sort by time, so two copies never get the same one
		LocalDateTime time = LocalDateTime.now();
		Path zip = dir.resolve(time.format(STAMP) + suffix + ".zip");
		while (Files.exists(zip)) {
			time = time.plusNanos(1_000_000);
			zip = dir.resolve(time.format(STAMP) + suffix + ".zip");
		}
		// Under another name first, so a game closed halfway never leaves half a copy
		Path part = zip.resolveSibling(zip.getFileName() + ".part");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(part))) {
			for (Map.Entry<String, Path> e : files.entrySet()) {
				byte[] bytes;
				try {
					bytes = Files.readAllBytes(e.getValue());
				} catch (IOException gone) {
					continue; // a mod deleted or locked it just now
				}
				put(out, CONFIG + e.getKey(), bytes);
			}
			String keys = keyLines();
			if (!keys.isEmpty()) put(out, KEYS, keys.getBytes(StandardCharsets.UTF_8));
			if (!created.isEmpty()) put(out, CREATED, String.join("\n", created).getBytes(StandardCharsets.UTF_8));
		}
		Files.move(part, zip, StandardCopyOption.REPLACE_EXISTING);
		return zip;
	}

	private static void put(ZipOutputStream out, String name, byte[] bytes) throws IOException {
		out.putNextEntry(new ZipEntry(name));
		out.write(bytes);
		out.closeEntry();
	}

	private static void prune(Path dir) throws IOException {
		List<Path> zips = zips(dir);
		for (int i = KEEP; i < zips.size(); i++) Files.deleteIfExists(zips.get(i));
	}

	/** Drops the copies of the instances that weren't played for longest. */
	private void pruneInstances(String keep) throws IOException {
		List<Copy> newest = newestPerInstance();
		for (int i = KEEP_INSTANCES; i < newest.size(); i++) {
			if (newest.get(i).instance.equals(keep)) continue;
			Path dir = store.resolve(newest.get(i).instance);
			for (Path zip : zips(dir)) Files.deleteIfExists(zip);
			Files.deleteIfExists(dir.resolve("name.txt"));
			try {
				Files.deleteIfExists(dir);
			} catch (IOException notEmpty) {
				// something of yours is in there: leave it
			}
		}
	}

	/** Newest first (the names start with the time). */
	private static List<Path> zips(Path dir) throws IOException {
		if (!Files.isDirectory(dir)) return List.of();
		try (Stream<Path> s = Files.list(dir)) {
			return s.filter(p -> p.getFileName().toString().endsWith(".zip")).sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed()).toList();
		}
	}

	// ---- Looking

	public List<Copy> copies(String instance) throws IOException {
		Path dir = store.resolve(instance);
		Path nameFile = dir.resolve("name.txt");
		String name = Files.exists(nameFile) ? Files.readString(nameFile).trim() : instance;
		List<Copy> out = new ArrayList<>();
		for (Path zip : zips(dir)) if (!isBefore(zip)) out.add(new Copy(zip, instance, name, Files.getLastModifiedTime(zip).toMillis()));
		return out;
	}

	/** Each instance's newest copy, the one played last first. */
	public List<Copy> newestPerInstance() throws IOException {
		List<Copy> out = new ArrayList<>();
		if (!Files.isDirectory(store)) return out;
		List<Path> dirs;
		try (Stream<Path> s = Files.list(store)) {
			dirs = s.filter(Files::isDirectory).toList();
		}
		for (Path dir : dirs) {
			List<Copy> copies = copies(dir.getFileName().toString());
			if (!copies.isEmpty()) out.add(copies.getFirst());
		}
		out.sort(Comparator.comparingLong(Copy::time).reversed());
		return out;
	}

	/** What's in a copy, by name. */
	public static List<Group> groups(Path zip) throws IOException {
		Map<String, Integer> count = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		boolean keys = false;
		try (ZipFile z = new ZipFile(zip.toFile())) {
			for (ZipEntry e : java.util.Collections.list(z.entries())) {
				if (e.getName().startsWith(CONFIG)) count.merge(group(e.getName().substring(CONFIG.length())), 1, Integer::sum);
				else if (e.getName().equals(KEYS)) keys = true;
			}
		}
		List<Group> out = new ArrayList<>();
		if (keys) out.add(new Group(KEYBINDS, 1));
		count.forEach((k, n) -> out.add(new Group(k, n)));
		return out;
	}

	private static boolean isBefore(Path zip) {
		return zip.getFileName().toString().endsWith("-before.zip");
	}

	// ---- Putting back

	public record Restored(int files, Path before) {
	}

	/**
	 * Puts a copy back, except for the groups in {@code skip}. First saves what's there now, so {@link #undo} can take
	 * it back. Only for when no mod has read its settings yet: a running mod would write its own over them again.
	 */
	public Restored restore(Path zip, Set<String> skip, String instance) throws IOException {
		Map<String, byte[]> wanted = new TreeMap<>();
		byte[] keys = null;
		// Read all of it first: a broken zip must not leave half the settings changed
		try (ZipFile z = new ZipFile(zip.toFile())) {
			for (ZipEntry e : java.util.Collections.list(z.entries())) {
				if (e.isDirectory()) continue;
				if (e.getName().equals(KEYS)) {
					if (!skip.contains(KEYBINDS)) keys = read(z, e);
				} else if (e.getName().startsWith(CONFIG)) {
					String path = e.getName().substring(CONFIG.length());
					if (skip.contains(group(path)) || !inside(path) || !isSetting(path)) continue;
					wanted.put(path, read(z, e));
				}
			}
		}
		List<String> created = new ArrayList<>();
		for (String path : wanted.keySet()) if (!Files.exists(configDir.resolve(path))) created.add(path);
		Path dir = folder(instance);
		Path before = write(dir, "-before", files(), created);
		int n = 0;
		for (Map.Entry<String, byte[]> e : wanted.entrySet()) {
			SafeWrite.bytes(configDir.resolve(e.getKey()), e.getValue());
			n++;
		}
		if (keys != null) mergeKeys(new String(keys, StandardCharsets.UTF_8));
		return new Restored(n, before);
	}

	/** Takes a restore back: the files as they were, and none of those it added. */
	public int undo(Path before) throws IOException {
		int n = 0;
		try (ZipFile z = new ZipFile(before.toFile())) {
			ZipEntry created = z.getEntry(CREATED);
			if (created != null) {
				for (String path : new String(read(z, created), StandardCharsets.UTF_8).split("\n")) {
					if (inside(path) && isSetting(path)) Files.deleteIfExists(configDir.resolve(path));
				}
			}
			for (ZipEntry e : java.util.Collections.list(z.entries())) {
				if (!e.getName().startsWith(CONFIG)) continue;
				String path = e.getName().substring(CONFIG.length());
				if (!inside(path)) continue;
				SafeWrite.bytes(configDir.resolve(path), read(z, e));
				n++;
			}
			ZipEntry keys = z.getEntry(KEYS);
			if (keys != null) mergeKeys(new String(read(z, keys), StandardCharsets.UTF_8));
		}
		return n;
	}

	/** Never outside config/. */
	private boolean inside(String path) {
		if (path.isBlank()) return false;
		Path target = configDir.resolve(path).normalize();
		return target.startsWith(configDir) && !target.equals(configDir);
	}

	private static byte[] read(ZipFile z, ZipEntry e) throws IOException {
		try (InputStream in = z.getInputStream(e)) {
			return in.readAllBytes();
		}
	}

	// ---- Keybinds

	/** "key_key.jump:key.keyboard.space" and so on: only the keys, not your video settings or resource packs. */
	private String keyLines() throws IOException {
		if (options == null || !Files.exists(options)) return "";
		StringBuilder sb = new StringBuilder();
		for (String line : Files.readAllLines(options)) if (line.startsWith("key_") && line.indexOf(':') > 0) sb.append(line).append('\n');
		return sb.toString();
	}

	private void mergeKeys(String keys) throws IOException {
		Map<String, String> wanted = new java.util.LinkedHashMap<>();
		for (String line : keys.split("\\R")) {
			int colon = line.indexOf(':');
			if (line.startsWith("key_") && colon > 0) wanted.put(line.substring(0, colon), line);
		}
		if (options == null || wanted.isEmpty()) return;
		List<String> out = new ArrayList<>();
		if (Files.exists(options)) {
			for (String line : Files.readAllLines(options)) {
				int colon = line.indexOf(':');
				String mine = colon > 0 ? wanted.remove(line.substring(0, colon)) : null;
				out.add(mine != null ? mine : line);
			}
		}
		out.addAll(wanted.values());
		SafeWrite.text(options, String.join("\n", out) + "\n");
	}

	/** Writes next to the file, then swaps it in. */
	private static final class SafeWrite {
		static void text(Path file, String text) throws IOException {
			bytes(file, text.getBytes(StandardCharsets.UTF_8));
		}

		static void bytes(Path file, byte[] bytes) throws IOException {
			// A link stays a link: write to the file it points to
			if (Files.isSymbolicLink(file) && Files.exists(file)) file = file.toRealPath();
			Files.createDirectories(file.toAbsolutePath().getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".ut-tmp");
			try (OutputStream out = Files.newOutputStream(tmp)) {
				out.write(bytes);
			}
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}
