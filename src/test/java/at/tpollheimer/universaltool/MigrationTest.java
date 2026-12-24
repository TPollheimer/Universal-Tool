package at.tpollheimer.universaltool;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import at.tpollheimer.universaltool.config.ModConfig;
import at.tpollheimer.universaltool.util.Migration;

/** The first start takes accounts, mouse backups, themes and settings over from Greenhouse Tool, without overwriting. */
class MigrationTest {
	@Test
	void copiesWhatsMissingOnce(@TempDir Path dir) throws Exception {
		Path gh = dir.resolve("greenhouse-tool"), here = dir.resolve("universal-tool");
		Files.createDirectories(gh.resolve("mouse-backups"));
		Files.createDirectories(gh.resolve("themes"));
		Files.writeString(gh.resolve("accounts.dat"), "secret");
		Files.writeString(gh.resolve("accounts.key"), "key");
		Files.writeString(gh.resolve("mouse-backups").resolve("profiles-20261224-120000.json"), "{}");
		Files.writeString(gh.resolve("themes").resolve("mine.json"), "{}");

		var done = Migration.fromGreenhouseTool(here, gh);
		assertEquals(3, done.size(), done.toString());
		assertEquals("secret", Files.readString(here.resolve("accounts.dat")));
		assertEquals("key", Files.readString(here.resolve("accounts.key")));
		assertTrue(Files.exists(here.resolve("mouse-backups").resolve("profiles-20261224-120000.json")));
		assertTrue(Files.exists(here.resolve("themes").resolve("mine.json")));
		assertTrue(Files.exists(gh.resolve("accounts.dat"))); // copied, not moved

		// Again: nothing to do, and nothing here is overwritten
		Files.writeString(here.resolve("accounts.dat"), "newer");
		assertTrue(Migration.fromGreenhouseTool(here, gh).isEmpty());
		assertEquals("newer", Files.readString(here.resolve("accounts.dat")));
	}

	@Test
	void accountsNeedTheirKey(@TempDir Path dir) throws Exception {
		Path gh = dir.resolve("greenhouse-tool"), here = dir.resolve("universal-tool");
		Files.createDirectories(gh);
		Files.writeString(gh.resolve("accounts.dat"), "secret"); // no key: useless alone
		assertTrue(Migration.fromGreenhouseTool(here, gh).isEmpty());
		assertFalse(Files.exists(here.resolve("accounts.dat")));
		assertTrue(Migration.fromGreenhouseTool(here, dir.resolve("nothing-here")).isEmpty());
	}

	@Test
	void settingsComeOver(@TempDir Path dir) throws Exception {
		Path cfg = dir.resolve("config.json");
		Files.writeString(cfg, "{\"theme\":\"nightlab\",\"etherZoomPercent\":40,\"etherZoomMaxDistance\":57,\"centerCursor\":false,\"keepServerPacks\":false,"
				+ "\"accountsButtonOnTitle\":false,\"plantTimers\":true,\"board\":\"normal\"}");
		ModConfig c = new ModConfig();
		ModConfig.importFromGreenhouseTool(c, cfg);
		assertEquals("nightlab", c.theme);
		assertEquals(40, c.etherZoomPercent);
		assertEquals(57, c.etherZoomMaxDistance);
		assertFalse(c.centerCursor);
		assertFalse(c.keepServerPacks);
		assertFalse(c.accountsButtonOnTitle);
		assertEquals(24, c.etherZoomMinDistance); // not in the file: default kept
		ModConfig d = new ModConfig();
		ModConfig.importFromGreenhouseTool(d, dir.resolve("missing.json"));
		assertEquals("glass", d.theme);
	}
}
