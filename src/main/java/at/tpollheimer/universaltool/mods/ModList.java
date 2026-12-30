package at.tpollheimer.universaltool.mods;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.screens.Screen;

import at.tpollheimer.universaltool.UniversalTool;
import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.ui.SettingsScreen;

/**
 * Finds every installed mod with settings and has the right reader read it. Most readers are from One For All (MIT, see
 * licenses/). A mod none of them can read is still listed, with a button that opens its own menu.
 */
public final class ModList {
	static final Logger LOG = LoggerFactory.getLogger("Universal Tool");
	/** Most specific first. */
	private static final List<Adapter> READERS = List.of(new MoulConfigAdapter(), new SboAdapter(), new ButcherAdapter(), new OdinAdapter(),
			new NoFrillsAdapter(), new NoammAddonsAdapter(), new BladeAddonsAdapter(), new MidnightLibAdapter(), new ResourcefulConfigAdapter(), new YaclAdapter());
	/** Libraries whose menu is a demo or only for developers. */
	private static final Set<String> LIBRARIES = Set.of("yet_another_config_lib_v3", "resourcefulconfig", "resourcefulconfigkt", "resourcefullib",
			"moulconfig", "owo", "owo-lib", "cloth-config", "midnightlib", "fabric-api", "modmenu-badges-lib");

	/** Mods with settings but without a menu that can be opened from here: where to find it. */
	private static final Map<String, String> ELSEWHERE = Map.of(
			"sodium", "Esc → Options → Video Settings",
			"waypointer", "Type /wp",
			"catharsis", "Esc → Options → Resource Packs");

	private ModList() {
	}

	/** Reads all mods again. {@code host} is handed to mods whose menu needs a screen before it. */
	public static List<ModEntry> read(Screen host) {
		long start = System.nanoTime();
		List<ModEntry> out = new ArrayList<>();
		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			String id = mod.getMetadata().getId();
			// Libraries inside another mod have nothing of their own to set
			if ("builtin".equals(mod.getMetadata().getType()) || LIBRARIES.contains(id) || mod.getContainingMod().isPresent()) continue;
			ModEntry entry = id.equals(UniversalTool.MOD_ID) ? own(host) : read(mod, host);
			if (!entry.settings.isEmpty()) out.add(entry);
		}
		out.sort(Comparator.comparing(e -> e.name.toLowerCase(Locale.ROOT)));
		LOG.info("Read {} settings of {} mods in {} ms", out.stream().mapToInt(e -> e.settings.size()).sum(), out.size(), (System.nanoTime() - start) / 1_000_000);
		return out;
	}

	private static ModEntry read(ModContainer mod, Screen host) {
		ModEntry entry = new ModEntry(mod.getMetadata().getId(), mod.getMetadata().getName());
		for (Adapter reader : READERS) {
			try {
				if (!reader.supports(mod)) continue;
				reader.load(mod, entry, host);
				if (!entry.settings.isEmpty()) return entry;
			} catch (Exception | LinkageError e) {
				// A mod that changed inside must not take the others with it
				LOG.warn("Couldn't read the settings of {} ({})", entry.name, reader.name(), e);
				entry.settings.clear();
				entry.problem = "Couldn't read its settings, maybe this version is too new: " + Setting.describe(e);
			}
		}
		entry.setSaver(null);
		entry.setOpener(ModMenuBridge.plainOpener(entry.id));
		if (entry.hasMenu()) entry.settings.add(Setting.link(entry, entry.name + " settings", entry.problem != null ? entry.problem : "Its settings can't be read one by one, only opened", "", () -> ""));
		else if (ELSEWHERE.containsKey(entry.id)) entry.settings.add(elsewhere(entry, ELSEWHERE.get(entry.id)));
		return entry;
	}

	static Setting elsewhere(ModEntry entry, String where) {
		return Setting.link(entry, entry.name + " settings", "Not in here. " + where, "", () -> where);
	}

	/** Our own settings, from the settings screen. */
	private static ModEntry own(Screen host) {
		ModEntry entry = new ModEntry(UniversalTool.MOD_ID, "Universal Tool");
		new SettingsScreen(host).listInto(entry);
		entry.setSaver(at.tpollheimer.universaltool.config.ModConfig::save);
		entry.setOpener((parent, query) -> setScreen(new SettingsScreen(parent)));
		return entry;
	}

	/** For {@link SettingsScreen#listInto}. */
	public static Setting toggle(ModEntry mod, String page, String name, String help, java.util.function.BooleanSupplier get, java.util.function.Consumer<Boolean> set) {
		return Setting.toggle(mod, name, help, page, get, set);
	}

	public static Setting cycle(ModEntry mod, String page, String name, String help, java.util.function.Supplier<String> get, java.util.function.IntConsumer next) {
		return Setting.cycle(mod, name, help, page, get, next);
	}

	/** The settings that have every word of the query somewhere, best first. */
	public static List<Setting> search(List<ModEntry> mods, String query) {
		String q = query.trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty()) return List.of();
		String[] words = q.split("\\s+");
		record Hit(Setting setting, int rank) {
		}
		List<Hit> hits = new ArrayList<>();
		for (ModEntry mod : mods) {
			for (Setting s : mod.settings) {
				int rank = s.rank(q, words);
				if (rank >= 0) hits.add(new Hit(s, rank));
			}
		}
		// Sorting keeps the mods' order within a rank
		hits.sort(Comparator.comparingInt(Hit::rank));
		return hits.stream().map(Hit::setting).toList();
	}

	/** The search by meaning: "warn me when my health is low". For what {@link #search} doesn't find by its exact words. */
	public static final class Meaning {
		private static final int MOST = 100;
		private static List<String> similar;
		private final List<Setting> settings = new ArrayList<>();
		/** Built beside the game: it takes a moment for thousands of settings. */
		private final CompletableFuture<WordSearch> words;

		public Meaning(List<ModEntry> mods) {
			List<WordSearch.Doc> docs = new ArrayList<>();
			for (ModEntry mod : mods) {
				for (Setting s : mod.settings) {
					settings.add(s);
					docs.add(s.doc());
				}
			}
			words = CompletableFuture.supplyAsync(() -> new WordSearch(docs, similarWords()));
		}

		/** Best first, without the ones in {@code found}. */
		public List<Setting> search(String query, List<Setting> found) {
			Set<Setting> known = new HashSet<>(found);
			return words.join().search(query, MOST).stream().map(h -> settings.get(h.doc())).filter(s -> !known.contains(s)).toList();
		}

		private static synchronized List<String> similarWords() {
			if (similar == null) {
				try (InputStream in = ModList.class.getResourceAsStream("/assets/universal-tool/search-words.txt")) {
					similar = in == null ? List.of() : new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
				} catch (IOException e) {
					LOG.warn("Couldn't read the similar words", e);
					similar = List.of();
				}
			}
			return similar;
		}
	}

	static void setScreen(Screen screen) {
		Platform.setScreen(screen);
	}
}
