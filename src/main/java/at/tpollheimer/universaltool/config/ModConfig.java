package at.tpollheimer.universaltool.config;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import at.tpollheimer.universaltool.UniversalTool;

/** Settings saved in config/universal-tool/config.json. */
public final class ModConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ModConfig instance = new ModConfig();

	/** Look of the mod's windows (glass, ledger, nightlab or your own). */
	public String theme = "glass";

	/** Keep server resource packs loaded between servers instead of reloading them each time. */
	public boolean keepServerPacks = true;

	/** Menus open with the cursor in the middle, even if you were still moving the mouse. */
	public boolean centerCursor = true;

	/** Etherwarp zoom: narrow the view while etherwarp is ready (sneaking with an Aspect of the Void / End with Ether Transmission). */
	public boolean etherZoom = true;
	/** How far it zooms in, percent of the normal field of view taken away. */
	public int etherZoomPercent = 60;
	/** Mouse speed while zoomed, percent of normal. */
	public int etherZoomMouse = 50;
	/** Only for blocks at least this far away. */
	public int etherZoomMinDistance = 24;
	/** No zoom past this: the farthest etherwarp reaches (57 + Tuned Transmission's 4). */
	public int etherZoomMaxDistance = 61;
	/** Seconds the zoom takes in and out. */
	public double etherZoomTime = 0.1;

	/** Meme: the gemstone cat and the drop montage. */
	public boolean memeGemstones = true;
	public boolean memeSound = true;
	/** Speeds up the whole meme (cat and chaos): 1, 1.5, 2 or 3. */
	public double memeSpeed = 1.0;
	/** 1 = some chaos, 2 = more, 3 = MAXIMUM (all overlays at once, everything everywhere, sounds on top of each other). */
	public int memeChaos = 3;
	/** Which drops start the montage. */
	public boolean memeGlossy = true, memeDyes = true, memePhoenix = true, memeEnderDragon = true, memeDaedalus = true;
	/** All other HUDs (hotbar, chat, scoreboard, other mods) are hidden while the montage plays. */
	public boolean memeHideHud = true;
	/** The cat zooms into the camera when its 3 seconds are up. */
	public boolean memeCatZoom = false;
	/** The ending clip after the chaos, on its own switch and speed. */
	public boolean memeEnding = true;
	public double memeEndingSpeed = 1.0;

	/** Azure app (client) ID for Microsoft sign-in; empty = the built-in one. */
	public String msaClientId = "";
	/** The big low health warning: below how many percent, with a sound and red edges. */
	public boolean lowHealth = true;
	public int lowHealthPercent = 30;
	public boolean lowHealthSound = true, lowHealthEdges = true;
	/** The cutting line: where to aim at a tree. Off until you turn it on: Hypixel's rules don't mention lines in the world. */
	public boolean cuttingLine = false;
	/** The tree helper: counts the logs of the mangrove or fig you're cutting. Off until you turn it on, for the same reason. */
	public boolean treeHelper = false;
	/** Its parts: the percentage (Hypixel shows the same, so off), "next tree", what you left behind, and "go back" with its sound. */
	public boolean treePercent = false, treeNext = true, treeLeftBehind = true, treeGoBack = true, treeSound = true;
	/** "Go back" only when the tree is big and close enough to be worth the time. */
	public boolean treeOnlyWorth = true;

	/** An "Accounts" button on the title screen and the server list. */
	public boolean accountsButtonOnTitle = true;

	/** Settings were taken over from Greenhouse Tool once (they moved here in its 1.20.0). */
	public boolean importedFromGreenhouseTool = false;
	/** The same for the memes, which moved here later (in 1.1.0): their settings, and the files in meme/. */
	public boolean importedMemeSettings = false, importedMemeFiles = false;

	public static ModConfig get() {
		return instance;
	}

	private static Path file() {
		return UniversalTool.configDir().resolve("config.json");
	}

	public static void load() {
		Path file = file();
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				ModConfig loaded = GSON.fromJson(reader, ModConfig.class);
				if (loaded != null) instance = loaded;
			} catch (Exception e) {
				UniversalTool.LOGGER.warn("Could not read {}, using defaults", file, e);
			}
		}
		if (!instance.importedFromGreenhouseTool) {
			importFromGreenhouseTool(instance, UniversalTool.configDir().resolveSibling("greenhouse-tool").resolve("config.json"));
			instance.importedFromGreenhouseTool = true;
		}
		if (!instance.importedMemeSettings) {
			importMemesFromGreenhouseTool(instance, UniversalTool.configDir().resolveSibling("greenhouse-tool").resolve("config.json"));
			instance.importedMemeSettings = true;
		}
		instance.clamp();
		save();
	}

	/** Takes the settings that moved here from Greenhouse Tool's config, if there is one (each key only if present). */
	public static void importFromGreenhouseTool(ModConfig into, Path greenhouseConfig) {
		if (!Files.exists(greenhouseConfig)) return;
		try {
			JsonObject o = JsonParser.parseString(Files.readString(greenhouseConfig)).getAsJsonObject();
			if (o.has("theme")) into.theme = o.get("theme").getAsString();
			if (o.has("keepServerPacks")) into.keepServerPacks = o.get("keepServerPacks").getAsBoolean();
			if (o.has("centerCursor")) into.centerCursor = o.get("centerCursor").getAsBoolean();
			if (o.has("etherZoom")) into.etherZoom = o.get("etherZoom").getAsBoolean();
			if (o.has("etherZoomPercent")) into.etherZoomPercent = o.get("etherZoomPercent").getAsInt();
			if (o.has("etherZoomMouse")) into.etherZoomMouse = o.get("etherZoomMouse").getAsInt();
			if (o.has("etherZoomMinDistance")) into.etherZoomMinDistance = o.get("etherZoomMinDistance").getAsInt();
			if (o.has("etherZoomMaxDistance")) into.etherZoomMaxDistance = o.get("etherZoomMaxDistance").getAsInt();
			if (o.has("etherZoomTime")) into.etherZoomTime = o.get("etherZoomTime").getAsDouble();
			if (o.has("msaClientId")) into.msaClientId = o.get("msaClientId").getAsString();
			if (o.has("accountsButtonOnTitle")) into.accountsButtonOnTitle = o.get("accountsButtonOnTitle").getAsBoolean();
		} catch (Exception e) {
			UniversalTool.LOGGER.warn("Couldn't take settings over from Greenhouse Tool: {}", e.toString());
		}
	}

	/** The meme settings, the same way. */
	public static void importMemesFromGreenhouseTool(ModConfig into, Path greenhouseConfig) {
		if (!Files.exists(greenhouseConfig)) return;
		try {
			JsonObject o = JsonParser.parseString(Files.readString(greenhouseConfig)).getAsJsonObject();
			if (o.has("memeGemstones")) into.memeGemstones = o.get("memeGemstones").getAsBoolean();
			if (o.has("memeSound")) into.memeSound = o.get("memeSound").getAsBoolean();
			if (o.has("memeSpeed")) into.memeSpeed = o.get("memeSpeed").getAsDouble();
			if (o.has("memeChaos")) into.memeChaos = o.get("memeChaos").getAsInt();
			if (o.has("memeDyes")) into.memeDyes = o.get("memeDyes").getAsBoolean();
			if (o.has("memeGlossy")) into.memeGlossy = o.get("memeGlossy").getAsBoolean();
			if (o.has("memePhoenix")) into.memePhoenix = o.get("memePhoenix").getAsBoolean();
			if (o.has("memeEnderDragon")) into.memeEnderDragon = o.get("memeEnderDragon").getAsBoolean();
			if (o.has("memeDaedalus")) into.memeDaedalus = o.get("memeDaedalus").getAsBoolean();
			if (o.has("memeHideHud")) into.memeHideHud = o.get("memeHideHud").getAsBoolean();
			if (o.has("memeCatZoom")) into.memeCatZoom = o.get("memeCatZoom").getAsBoolean();
			if (o.has("memeEnding")) into.memeEnding = o.get("memeEnding").getAsBoolean();
			if (o.has("memeEndingSpeed")) into.memeEndingSpeed = o.get("memeEndingSpeed").getAsDouble();
		} catch (Exception e) {
			UniversalTool.LOGGER.warn("Couldn't take the meme settings over from Greenhouse Tool: {}", e.toString());
		}
	}

	public static void save() {
		try {
			at.tpollheimer.universaltool.util.SafeFiles.write(file(), GSON.toJson(instance));
		} catch (Exception e) {
			UniversalTool.LOGGER.warn("Could not save config", e);
		}
	}

	private void clamp() {
		if (theme == null) theme = "glass";
		if (msaClientId == null) msaClientId = "";
		etherZoomPercent = Math.max(5, Math.min(90, etherZoomPercent));
		etherZoomMouse = Math.max(5, Math.min(100, etherZoomMouse));
		etherZoomMinDistance = Math.max(0, Math.min(50, etherZoomMinDistance));
		etherZoomMaxDistance = Math.max(etherZoomMinDistance + 1, Math.min(61, etherZoomMaxDistance));
		etherZoomTime = Math.max(0, Math.min(1, etherZoomTime));
		lowHealthPercent = Math.max(5, Math.min(95, lowHealthPercent));
		memeChaos = Math.max(1, Math.min(3, memeChaos));
		memeSpeed = Math.max(0.5, Math.min(4, memeSpeed));
		memeEndingSpeed = Math.max(0.5, Math.min(4, memeEndingSpeed));
	}
}
