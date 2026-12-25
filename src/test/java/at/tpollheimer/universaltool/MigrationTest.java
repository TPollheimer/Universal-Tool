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
	void memeFilesComeOverWithoutOverwriting(@TempDir Path dir) throws Exception {
		Path gh = dir.resolve("greenhouse-tool"), here = dir.resolve("universal-tool");
		assertEquals(0, Migration.memeFiles(here, gh)); // no Greenhouse Tool
		assertFalse(Files.exists(here));
		Files.createDirectories(gh.resolve("meme/overlay/deeper"));
		Files.createDirectories(gh.resolve("meme/chaos"));
		Files.write(gh.resolve("meme/cat.png"), new byte[] {1, 2, 3});
		String json = "{\"sound\":\"greenhouse_tool:meme.clip1\"}";
		Files.writeString(gh.resolve("meme/overlay/a.json"), json);
		Files.writeString(gh.resolve("meme/overlay/deeper/b.json"), "b");
		Files.writeString(gh.resolve("meme/ending.json"), "theirs");
		Files.createDirectories(here.resolve("meme"));
		Files.writeString(here.resolve("meme/ending.json"), "mine");
		Files.writeString(here.resolve("meme/cat.png.part"), "cut off"); // left from an interrupted copy

		assertEquals(3, Migration.memeFiles(here, gh));
		assertArrayEquals(new byte[] {1, 2, 3}, Files.readAllBytes(here.resolve("meme/cat.png")));
		assertEquals(json, Files.readString(here.resolve("meme/overlay/a.json"))); // sound names stay
		assertEquals("b", Files.readString(here.resolve("meme/overlay/deeper/b.json")));
		assertEquals("mine", Files.readString(here.resolve("meme/ending.json")));
		assertFalse(Files.exists(here.resolve("meme/cat.png.part")));
		assertEquals("theirs", Files.readString(gh.resolve("meme/ending.json"))); // nothing changed over there
		assertTrue(Files.exists(gh.resolve("meme/cat.png")));
		assertEquals(0, Migration.memeFiles(here, gh));
	}

	@Test
	void memeSettingsComeOver(@TempDir Path dir) throws Exception {
		Path cfg = dir.resolve("config.json");
		Files.writeString(cfg, "{\"theme\":\"lab\",\"memeGemstones\":false,\"memeSound\":false,\"memeSpeed\":2.0,\"memeChaos\":1,\"memeDyes\":false,\"memeGlossy\":false,"
				+ "\"memePhoenix\":false,\"memeEnderDragon\":false,\"memeDaedalus\":false,\"memeHideHud\":false,\"memeCatZoom\":true,\"memeEnding\":false,\"memeEndingSpeed\":1.5}");
		ModConfig c = new ModConfig();
		ModConfig.importMemesFromGreenhouseTool(c, cfg);
		assertFalse(c.memeGemstones || c.memeSound || c.memeDyes || c.memeGlossy || c.memePhoenix || c.memeEnderDragon || c.memeDaedalus || c.memeHideHud || c.memeEnding);
		assertTrue(c.memeCatZoom);
		assertEquals(2.0, c.memeSpeed);
		assertEquals(1, c.memeChaos);
		assertEquals(1.5, c.memeEndingSpeed);
		assertEquals("glass", c.theme); // only the memes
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
