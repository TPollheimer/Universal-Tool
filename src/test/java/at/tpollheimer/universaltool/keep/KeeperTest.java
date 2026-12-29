package at.tpollheimer.universaltool.keep;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The settings saver: what's saved, noticing a new or updated pack, bringing settings back and undoing that. */
class KeeperTest {
	@TempDir
	Path tmp;
	private Path store;

	@BeforeEach
	void folders() {
		store = tmp.resolve("store");
	}

	private Path instance(String name) {
		return tmp.resolve("instances").resolve(name).resolve("minecraft");
	}

	private Keeper keeper(String instance) {
		return new Keeper(store, instance(instance), instance(instance).resolve("config"));
	}

	private void write(String instance, String path, String text) throws IOException {
		Path f = instance(instance).resolve(path);
		Files.createDirectories(f.getParent());
		Files.writeString(f, text);
	}

	private String read(String instance, String path) throws IOException {
		return Files.readString(instance(instance).resolve(path));
	}

	/** Played once with the owner's settings, closed cleanly. */
	private void playedOld() throws IOException {
		write("Zane 9.00", "config/skyblocker.json", "mine");
		write("Zane 9.00", "config/skyhanni/config.json", "mine too");
		write("Zane 9.00", "config/odin/odin-config.json", "odin mine");
		write("Zane 9.00", "options.txt", "version:4500\nguiScale:3\nkey_key.jump:key.keyboard.j\nkey_key.zoom:key.keyboard.c\n");
		Keeper k = keeper("Zane 9.00");
		k.start();
		assertNull(k.question());
		k.stop();
	}

	private void newPack() throws IOException {
		write("Zane 10.00", "config/skyblocker.json", "pack");
		write("Zane 10.00", "config/skyhanni/config.json", "pack");
		write("Zane 10.00", "config/newmod.json", "pack");
		write("Zane 10.00", "options.txt", "version:4600\nguiScale:2\nkey_key.jump:key.keyboard.space\nresourcePacks:[\"vanilla\"]\n");
	}

	@Test
	void bringsSettingsBackIntoANewPackAfterTheOldOneIsDeleted() throws IOException {
		playedOld();
		try (var s = Files.walk(instance("Zane 9.00").getParent())) {
			for (Path p : s.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(p);
		}
		newPack();
		Keeper k = keeper("Zane 10.00");
		k.start();
		assertEquals("new", k.question());
		List<SettingsStore.Copy> offers = k.offers();
		assertEquals(1, offers.size());
		assertEquals("Zane 9.00", offers.getFirst().from());
		k.bringBack(offers.getFirst(), Set.of());
		assertEquals("pack", read("Zane 10.00", "config/skyblocker.json"), "nothing changes while the game runs");
		// Running mods write their settings over everything when the game closes
		k.stop();

		k = keeper("Zane 10.00");
		k.start();
		assertNull(k.question());
		assertTrue(k.takeNews().contains("back"));
		assertEquals("mine", read("Zane 10.00", "config/skyblocker.json"));
		assertEquals("mine too", read("Zane 10.00", "config/skyhanni/config.json"));
		assertEquals("odin mine", read("Zane 10.00", "config/odin/odin-config.json"));
		assertEquals("pack", read("Zane 10.00", "config/newmod.json"), "a mod you had no settings for keeps the pack's");
		assertEquals("version:4600\nguiScale:2\nkey_key.jump:key.keyboard.j\nresourcePacks:[\"vanilla\"]\nkey_key.zoom:key.keyboard.c\n",
				read("Zane 10.00", "options.txt"), "only keybinds come back");

		assertTrue(k.canUndo());
		k.undoAtNextStart();
		k.stop();
		k = keeper("Zane 10.00");
		k.start();
		assertEquals("pack", read("Zane 10.00", "config/skyblocker.json"));
		assertFalse(Files.exists(instance("Zane 10.00").resolve("config/odin/odin-config.json")), "what the restore added is gone again");
		assertTrue(read("Zane 10.00", "options.txt").contains("key_key.jump:key.keyboard.space"));
		assertFalse(k.canUndo());
	}

	@Test
	void leavesOutWhatYouTurnOff() throws IOException {
		playedOld();
		newPack();
		Keeper k = keeper("Zane 10.00");
		k.start();
		k.bringBack(k.offers().getFirst(), Set.of("skyhanni", SettingsStore.KEYBINDS));
		k.stop();
		keeper("Zane 10.00").start();
		assertEquals("mine", read("Zane 10.00", "config/skyblocker.json"));
		assertEquals("pack", read("Zane 10.00", "config/skyhanni/config.json"));
		assertTrue(read("Zane 10.00", "options.txt").contains("key_key.jump:key.keyboard.space"));
	}

	@Test
	void savesNothingUntilTheQuestionIsAnswered() throws IOException {
		playedOld();
		newPack();
		Keeper k = keeper("Zane 10.00");
		k.start();
		k.stop();
		assertNull(k.saveNow());
		k = keeper("Zane 10.00");
		k.start();
		assertEquals("new", k.question(), "asks again");
		assertEquals(1, k.offers().size(), "the pack's settings weren't saved over yours");
		k.keepPack();
		k.stop();
		k = keeper("Zane 10.00");
		k.start();
		assertNull(k.question());
		assertEquals(2, k.offers().size(), "both kept, this instance's first");
		assertEquals("Zane 10.00", k.offers().getFirst().from());
	}

	@Test
	void noticesAnUpdateInTheSameInstance() throws IOException {
		playedOld();
		String[] files = {"config/skyblocker.json", "config/skyhanni/config.json"};
		for (String f : files) {
			write("Zane 9.00", f, "pack 9.50");
			Files.setLastModifiedTime(instance("Zane 9.00").resolve(f), FileTime.fromMillis(System.currentTimeMillis() + 3_600_000));
		}
		Keeper k = keeper("Zane 9.00");
		k.start();
		assertEquals("changed", k.question());
		k.bringBack(k.offers().getFirst(), Set.of());
		k.stop();
		keeper("Zane 9.00").start();
		assertEquals("mine", read("Zane 9.00", "config/skyblocker.json"));
	}

	@Test
	void oneFileEditedByHandOrWrittenLateIsNoUpdate() throws IOException {
		playedOld();
		// Two mods that write right after the game closed
		write("Zane 9.00", "config/skyhanni/config.json", "late");
		write("Zane 9.00", "config/odin/odin-config.json", "late");
		// And one edited an hour later
		write("Zane 9.00", "config/skyblocker.json", "by hand");
		Files.setLastModifiedTime(instance("Zane 9.00").resolve("config/skyblocker.json"), FileTime.fromMillis(System.currentTimeMillis() + 3_600_000));
		Keeper k = keeper("Zane 9.00");
		k.start();
		assertNull(k.question());
		assertEquals(2, k.offers().size(), "saved as a new copy");
	}

	@Test
	void aCrashIsNoUpdate() throws IOException {
		playedOld();
		keeper("Zane 9.00").start();
		for (String f : List.of("config/skyblocker.json", "config/skyhanni/config.json")) {
			write("Zane 9.00", f, "changed in game");
			Files.setLastModifiedTime(instance("Zane 9.00").resolve(f), FileTime.fromMillis(System.currentTimeMillis() + 3_600_000));
		}
		Keeper k = keeper("Zane 9.00");
		k.start();
		assertNull(k.question());
	}

	@Test
	void aDuplicatedInstanceKeepsItsSettingsAndGetsItsOwnCopies() throws IOException {
		playedOld();
		for (String f : List.of("config/skyblocker.json", "config/skyhanni/config.json", "config/universal-tool/keep.json")) write("Copy", f, read("Zane 9.00", f));
		Keeper k = keeper("Copy");
		k.start();
		assertNull(k.question());
		k.stop();
		assertEquals(Set.of("Copy", "Zane 9.00"), new java.util.HashSet<>(k.offers().stream().map(SettingsStore.Copy::from).toList()));
	}

	@Test
	void neverSavesLoginsOrDownloadedData() {
		for (String path : List.of("universal-tool/accounts.dat", "universal-tool/accounts.key", "greenhouse-tool/accounts.dat", "universal-tool/keep.json",
				"ias.json", "ias/accounts.json", "somemod/access_token.json", "skyhanni/repo/constants/a.json", "skyblocker/item-repo/items/A.json",
				"skyblocker/cache/x.json", "universal-tool/recordings/a.txt", "universal-tool/meme/cat.png", "fabric_loader_dependencies.json")) {
			assertFalse(SettingsStore.isSetting(path), path);
		}
		for (String path : List.of("skyblocker.json", "skyhanni/config.json", "NoFrills/Configuration.json", "odin/odin-config.json", "sbo/config.jsonc",
				"skyocean/config.jsonc", "universal-tool/config.json", "universal-tool/mouse-backups/a.json", "sodium-options.json", "mod/dungeon-secrets.json")) {
			assertTrue(SettingsStore.isSetting(path), path);
		}
	}

	@Test
	void keepsOnlyTheLastCopies() throws IOException {
		playedOld();
		for (int i = 0; i < 12; i++) {
			Keeper k = keeper("Zane 9.00");
			k.start();
			write("Zane 9.00", "config/skyblocker.json", "session " + i);
			k.stop();
		}
		Keeper k = keeper("Zane 9.00");
		assertEquals(SettingsStore.KEEP, k.offers().size());
		try (var zip = new java.util.zip.ZipFile(k.offers().getFirst().zip().toFile())) {
			assertEquals("session 11", new String(zip.getInputStream(zip.getEntry("config/skyblocker.json")).readAllBytes()), "the newest one is kept, and first");
		}
		int before = k.offers().size();
		k.start();
		k.stop();
		assertEquals(before, k.offers().size(), "no new copy when nothing changed");
	}

	@Test
	void aBrokenCopyChangesNothing() throws IOException {
		playedOld();
		newPack();
		Keeper k = keeper("Zane 10.00");
		k.start();
		SettingsStore.Copy copy = k.offers().getFirst();
		k.bringBack(copy, Set.of());
		k.stop();
		Files.writeString(copy.zip(), "not a zip");
		k = keeper("Zane 10.00");
		k.start();
		assertTrue(k.takeNews().startsWith("Couldn't"));
		assertEquals("pack", read("Zane 10.00", "config/skyblocker.json"));
		assertFalse(k.waiting());
	}

	@Test
	void aCopyCantWriteOutsideTheConfigFolder() throws IOException {
		newPack();
		Path zip = tmp.resolve("evil.zip");
		try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(zip))) {
			for (String name : List.of("config/../../../evil.json", "config/good.json")) {
				out.putNextEntry(new java.util.zip.ZipEntry(name));
				out.write('x');
				out.closeEntry();
			}
		}
		Path game = instance("Zane 10.00");
		SettingsStore s = new SettingsStore(store, game.resolve("config"), game.resolve("options.txt"));
		assertEquals(1, s.restore(zip, Set.of(), "abc").files());
		assertFalse(Files.exists(tmp.resolve("instances/evil.json")));
		assertFalse(Files.exists(tmp.resolve("evil.json")));
	}

	@Test
	void foldersPerSystemAndInstanceNames() {
		Path home = Path.of("home");
		assertEquals(home.resolve(".local/share/universal-tool/settings"), SettingsStore.defaultFolder("Linux", Map.of(), home));
		assertEquals(Path.of("data/universal-tool/settings"), SettingsStore.defaultFolder("Linux", Map.of("XDG_DATA_HOME", "data"), home));
		assertEquals(Path.of("roaming/universal-tool/settings"), SettingsStore.defaultFolder("Windows 11", Map.of("APPDATA", "roaming"), home));
		assertEquals(home.resolve("Library/Application Support/universal-tool/settings"), SettingsStore.defaultFolder("Mac OS X", Map.of(), home));
		assertEquals("Zane 9.00", Keeper.instanceName(Path.of("prism/instances/Zane 9.00/minecraft")));
		assertEquals("my-profile", Keeper.instanceName(Path.of("modrinth/profiles/my-profile")));
		assertEquals("Minecraft", Keeper.instanceName(Path.of(System.getProperty("user.home"), ".minecraft")));
	}
}
