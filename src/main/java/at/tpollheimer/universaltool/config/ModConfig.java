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

	/** Azure app (client) ID for Microsoft sign-in; empty = the built-in one. */
	public String msaClientId = "";
	/** An "Accounts" button on the title screen and the server list. */
	public boolean accountsButtonOnTitle = true;

	/** Settings were taken over from Greenhouse Tool once (they moved here in its 1.20.0). */
	public boolean importedFromGreenhouseTool = false;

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
	}
}
