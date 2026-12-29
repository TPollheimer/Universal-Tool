package at.tpollheimer.universaltool.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import at.tpollheimer.universaltool.UniversalTool;
import at.tpollheimer.universaltool.compat.BaseScreen;
import at.tpollheimer.universaltool.compat.Gfx;
import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.config.ModConfig;
import at.tpollheimer.universaltool.health.LowHealth;
import at.tpollheimer.universaltool.keep.EarlyStart;
import at.tpollheimer.universaltool.keep.Keeper;
import at.tpollheimer.universaltool.meme.GemstoneMeme;
import at.tpollheimer.universaltool.mods.ModEntry;
import at.tpollheimer.universaltool.mods.ModList;
import at.tpollheimer.universaltool.record.Recorder;
import at.tpollheimer.universaltool.theme.Theme;
import at.tpollheimer.universaltool.theme.Themes;
import at.tpollheimer.universaltool.util.Fmt;

/**
 * {@code /ut}: everything you can turn off or adjust. Topics on the left, the chosen topic's settings on the
 * right, grouped under small headings.
 */
public class SettingsScreen extends BaseScreen {
	private static final String GREENHOUSE_TOOL = "https://github.com/TPollheimer/Greenhouse-Tool/releases/latest";
	private static final int ROW_H = 24;
	private static final int SIDE_ITEM_H = 20;

	/** The topics in the sidebar, in order, with the line shown under the topic's title. */
	private static final String[][] PAGES = {
			{"General", "Look, menus, server textures and the mod's files"},
			{"All mods", "Every mod's settings in one place, and saved for your next modpack"},
			{"Mouse", "Your gaming mouse's settings, saved on the mouse"},
			{"Low health", "A big warning when your health gets low"},
			{"Etherwarp zoom", "Zoom in while etherwarp is ready"},
			{"Route recorder", "Find what costs time on a route, and see where to aim"},
			{"Accounts", "Switching Minecraft accounts"},
			{"Memes", "Gemstone cat and the big-drop montage"},
			{"Greenhouse", "Looking for the greenhouse features? They're in Greenhouse Tool"}};

	/** Groups that share a topic; every other group is its own topic. */
	private static final java.util.Map<String, String> PAGE_OF = java.util.Map.ofEntries(
			java.util.Map.entry("Look", "General"), java.util.Map.entry("Server textures", "General"), java.util.Map.entry("Files", "General"),
			java.util.Map.entry("Menus", "General"),
			java.util.Map.entry("Search", "All mods"), java.util.Map.entry("Settings saver", "All mods"),
			java.util.Map.entry("Cutting line", "Route recorder"), java.util.Map.entry("Tree helper", "Route recorder"),
			java.util.Map.entry("Drops that start the montage", "Memes"), java.util.Map.entry("How it plays", "Memes"),
			java.util.Map.entry("Your meme files", "Memes"));

	/** The topic you had open last time. */
	private static String lastPage = PAGES[0][0];

	/** A row's control on the right. */
	private sealed interface Control permits Toggle, Choice, Stepper, Action {
	}

	private record Toggle(BooleanSupplier get, Consumer<Boolean> set) implements Control {
	}

	/** Click: next value. */
	private record Choice(Supplier<String> value, Runnable next) implements Control {
	}

	private record Stepper(Supplier<String> value, Runnable minus, Runnable plus) implements Control {
	}

	private record Action(Supplier<String> label, Runnable run, boolean danger) implements Control {
	}

	/** A section heading (control == null) or a setting. */
	private record Row(String label, String help, Control control) {
	}

	private final Screen parent;
	private final Hits hits = new Hits();
	private final java.util.Map<String, List<Row>> pages = new java.util.LinkedHashMap<>();
	private List<Row> rows;
	private String page;
	private double scroll;
	private long resetArmedUntil;
	private String toast;
	private long toastUntil;

	public SettingsScreen(Screen parent) {
		this(parent, lastPage);
	}

	/** Opens on one topic (e.g. "Memes"). */
	public SettingsScreen(Screen parent, String page) {
		super(Component.literal("Universal Tool settings"));
		this.parent = parent;
		for (String[] pg : PAGES) pages.put(pg[0], new ArrayList<>());
		build();
		select(pages.containsKey(page) ? page : PAGES[0][0]);
	}

	private void select(String name) {
		if (!name.equals(page)) scroll = 0;
		page = name;
		lastPage = name;
		rows = pages.get(name);
	}

	private void build() {
		ModConfig cfg = ModConfig.get();
		section("Look");
		rows.add(new Row("Theme", "How the windows look", new Choice(() -> Themes.current().name, () -> {
			Theme next = Themes.next();
			Themes.select(next.id);
			cfg.theme = next.id;
		})));

		section("Menus");
		rows.add(new Row("Cursor in the middle", "Menus open with the cursor in the middle, even if you were still moving the mouse",
				toggle(() -> cfg.centerCursor, v -> cfg.centerCursor = v)));

		section("Server textures");
		rows.add(new Row("Keep server packs loaded", "Server resource packs (like SkyBlock's) stay loaded between servers instead of reloading each time",
				toggle(() -> cfg.keepServerPacks, v -> cfg.keepServerPacks = v)));

		section("Files");
		rows.add(new Row("Config folder", "Settings, custom themes, mouse backups", new Action(() -> "Open", () -> Platform.openUri(UniversalTool.configDir().toUri().toString()), false)));

		section("Search");
		rows.add(new Row("Search every mod's settings", "Find a setting by name, see which mod has it and where, and change it. /ut mods does the same",
				new Action(() -> "Open", () -> Platform.setScreen(new ModsScreen(this, "")), false)));
		Keeper keeper = EarlyStart.keeper();
		if (keeper != null) {
			section("Settings saver");
			rows.add(new Row("Save my settings", "When you close the game: every mod's settings and your keybinds, in a folder outside the modpack. A new modpack then asks if you want them back",
					toggle(keeper::on, keeper::setOn)));
			rows.add(new Row("Saved settings", "Bring some back, or undo that", new Action(() -> "Open", () -> Platform.setScreen(new KeepScreen(this, keeper, null)), false)));
			rows.add(new Row("Save now", "Without closing the game", new Action(() -> "Save", () -> showToast(keeper.saveNow() != null ? "Saved" : "Not saved"), false)));
		}

		section("Mouse");
		rows.add(new Row("Your mouse", "DPI stages, polling rate, lighting and button layout, saved on the mouse (only supported mice)",
				new Action(() -> "Open", () -> Platform.setScreen(new MouseScreen(this)), false)));

		section("Low health");
		rows.add(new Row("Warn me", "A big \"LOW HEALTH\" above the crosshair", toggle(() -> cfg.lowHealth, v -> cfg.lowHealth = v)));
		rows.add(new Row("Below", "Percent of your full health. /ut health 40 does the same", new Stepper(
				() -> cfg.lowHealthPercent + "%", () -> cfg.lowHealthPercent = Math.max(5, cfg.lowHealthPercent - 5),
				() -> cfg.lowHealthPercent = Math.min(95, cfg.lowHealthPercent + 5))));
		rows.add(new Row("Red edges", "The top and bottom of the screen glow red", toggle(() -> cfg.lowHealthEdges, v -> cfg.lowHealthEdges = v)));
		rows.add(new Row("Sound", "One note each time you drop below it, only for you", toggle(() -> cfg.lowHealthSound, v -> cfg.lowHealthSound = v)));
		rows.add(new Row("Try it", "Shows it for 3 seconds", new Action(() -> "Show", () -> {
			Platform.setScreen(null);
			LowHealth.preview();
		}, false)));

		section("Etherwarp zoom");
		rows.add(new Row("Zoom in for etherwarp", "Sneak with an AOTE/AOTV with Etherwarp Merger or the Etherwarp Conduit (SkyBlock)",
				toggle(() -> cfg.etherZoom, v -> cfg.etherZoom = v)));
		rows.add(new Row("Only from", "Zoom only when the block you aim at is at least this far away (always: any block you can warp to)", new Stepper(
				() -> cfg.etherZoomMinDistance <= 0 ? "always" : cfg.etherZoomMinDistance + " blocks",
				() -> cfg.etherZoomMinDistance = Math.max(0, cfg.etherZoomMinDistance - 2),
				() -> cfg.etherZoomMinDistance = Math.min(50, cfg.etherZoomMinDistance + 2))));
		rows.add(new Row("Up to", "No zoom past this or when you don't aim at a block: etherwarp reaches 57 blocks, 61 with Tuned Transmission", new Stepper(
				() -> cfg.etherZoomMaxDistance + " blocks",
				() -> cfg.etherZoomMaxDistance = Math.max(cfg.etherZoomMinDistance + 1, cfg.etherZoomMaxDistance - 1),
				() -> cfg.etherZoomMaxDistance = Math.min(61, cfg.etherZoomMaxDistance + 1))));
		rows.add(new Row("How far", "How much closer it gets (percent less field of view)", new Stepper(
				() -> cfg.etherZoomPercent + "%", () -> cfg.etherZoomPercent = Math.max(5, cfg.etherZoomPercent - 5),
				() -> cfg.etherZoomPercent = Math.min(80, cfg.etherZoomPercent + 5))));
		rows.add(new Row("Mouse while zoomed", "Slower turning while zoomed in, for precise aim (100% = unchanged)", new Stepper(
				() -> cfg.etherZoomMouse + "%", () -> cfg.etherZoomMouse = Math.max(10, cfg.etherZoomMouse - 10),
				() -> cfg.etherZoomMouse = Math.min(100, cfg.etherZoomMouse + 10))));
		rows.add(new Row("How smooth", "How long zooming in and out takes", new Stepper(
				() -> cfg.etherZoomTime <= 0 ? "instant" : String.format(java.util.Locale.ROOT, "%.2f s", cfg.etherZoomTime),
				() -> cfg.etherZoomTime = Math.max(0, Math.round((cfg.etherZoomTime - 0.05) * 100) / 100.0),
				() -> cfg.etherZoomTime = Math.min(1, Math.round((cfg.etherZoomTime + 0.05) * 100) / 100.0))));

		section("Route recorder");
		rows.add(new Row("Record", "Your position, aim, keys, clicks, warps, logs that disappear and Waypointer's route. No names, no chat. /ut record does the same",
				new Action(() -> Recorder.running() ? "Stop" : "Start", () -> {
					Platform.setScreen(null);
					Recorder.toggle();
				}, false)));
		rows.add(new Row("Your recordings", "They stay on your computer until you share or delete them", new Action(() -> "Open", Recorder::openFolder, false)));
		section("Cutting line");
		rows.add(new Row("Show where to aim", "Numbered points at a tree, for spots it knows (19 figs and the two giant mangroves on Galatea so far). It only draws. Hypixel's rules don't mention this: use it at your own risk",
				toggle(() -> cfg.cuttingLine, v -> cfg.cuttingLine = v)));
		section("Tree helper");
		rows.add(new Row("Watch the tree I'm cutting", "Mangroves and figs: counts the logs and tells you what's left. It only shows things. Hypixel's rules don't mention this: use it at your own risk",
				toggle(() -> cfg.treeHelper, v -> cfg.treeHelper = v)));
		rows.add(new Row("Percentage", "How far the tree is, the same number Hypixel shows above it", toggle(() -> cfg.treePercent, v -> cfg.treePercent = v)));
		rows.add(new Row("Next tree", "When the stem and branches you hit should be enough. Rather too seldom than wrong", toggle(() -> cfg.treeNext, v -> cfg.treeNext = v)));
		rows.add(new Row("Left something behind", "When part of the top or trunk stands and has stopped falling", toggle(() -> cfg.treeLeftBehind, v -> cfg.treeLeftBehind = v)));
		rows.add(new Row("Go back", "When a tree you left stopped falling too early", toggle(() -> cfg.treeGoBack, v -> cfg.treeGoBack = v)));
		rows.add(new Row("Only when it's worth it", "Compares the size of the tree with how far away it is. Off: always go back", toggle(() -> cfg.treeOnlyWorth, v -> cfg.treeOnlyWorth = v)));
		rows.add(new Row("Sound for \"Go back\"", "A bell, only for you", toggle(() -> cfg.treeSound, v -> cfg.treeSound = v)));

		section("Accounts");
		rows.add(new Row("Accounts button", "On the title screen and the server list", toggle(() -> cfg.accountsButtonOnTitle, v -> cfg.accountsButtonOnTitle = v)));
		rows.add(new Row("Manage accounts", "Add, import from Prism, switch", new Action(() -> "Accounts…", () -> Platform.setScreen(new AccountsScreen(this)), false)));

		section("Memes");
		rows.add(new Row("Gemstone cat & drop montage", "A cat mines every gemstone you break; a big drop goes full MLG",
				toggle(() -> cfg.memeGemstones, v -> cfg.memeGemstones = v)));
		if (GemstoneMeme.elsewhere()) {
			rows.add(new Row("Greenhouse Tool still plays it", "Your Greenhouse Tool has the memes too, so it plays them, not Universal Tool. That changes by itself with a Greenhouse Tool without them.",
					new Action(() -> "OK", () -> {
					}, false)));
		}
		section("Drops that start the montage");
		rows.add(new Row("Glossy Gemstone drops", "A Glossy Gemstone drop starts the montage", toggle(() -> cfg.memeGlossy, v -> cfg.memeGlossy = v)));
		rows.add(new Row("Dye drops too", "Any dye you drop starts the montage", toggle(() -> cfg.memeDyes, v -> cfg.memeDyes = v)));
		rows.add(new Row("Phoenix drops too", "A Phoenix pet drop starts the montage", toggle(() -> cfg.memePhoenix, v -> cfg.memePhoenix = v)));
		rows.add(new Row("Ender Dragon drops too", "An Ender Dragon pet drop starts the montage", toggle(() -> cfg.memeEnderDragon, v -> cfg.memeEnderDragon = v)));
		rows.add(new Row("Daedalus Stick drops too", "A Daedalus Stick drop starts the montage", toggle(() -> cfg.memeDaedalus, v -> cfg.memeDaedalus = v)));
		section("How it plays");
		rows.add(new Row("Hide other HUDs", "Hotbar, chat, scoreboard and other mods' HUDs vanish while it plays",
				toggle(() -> cfg.memeHideHud, v -> cfg.memeHideHud = v)));
		rows.add(new Row("Chaos", "How much happens at once on a Glossy drop", new Choice(
				() -> switch (cfg.memeChaos) { case 1 -> "1 · some"; case 2 -> "2 · more"; default -> "3 · MAXIMUM"; },
				() -> cfg.memeChaos = cfg.memeChaos >= 3 ? 1 : cfg.memeChaos + 1)));
		rows.add(new Row("Cat zooms in at the end", "When its 3 seconds are up, the cat flies into the camera", toggle(() -> cfg.memeCatZoom, v -> cfg.memeCatZoom = v)));
		rows.add(new Row("Meme speed", "Speeds up the cat and the chaos", new Choice(() -> speedLabel(cfg.memeSpeed), () -> cfg.memeSpeed = nextSpeed(cfg.memeSpeed))));
		rows.add(new Row("Ending after the chaos", "Your ending clip (meme/ending.png) once the chaos is over", toggle(() -> cfg.memeEnding, v -> cfg.memeEnding = v)));
		rows.add(new Row("Ending speed", "Speeds up just the ending", new Choice(() -> speedLabel(cfg.memeEndingSpeed), () -> cfg.memeEndingSpeed = nextSpeed(cfg.memeEndingSpeed))));
		rows.add(new Row("Meme sounds", "Minecraft's own sounds: goat horn, hit dings, fireworks", toggle(() -> cfg.memeSound, v -> cfg.memeSound = v)));
		section("Your meme files");
		rows.add(new Row("Your own cat & chaos clips", "cat.png and chaos/*.png in config/universal-tool/meme", new Action(() -> "Open", () -> {
			GemstoneMeme.loadFiles();
			Platform.openUri(GemstoneMeme.folder().toUri().toString());
		}, false)));
		rows.add(new Row("Reload meme files", "After adding or changing them", new Action(() -> "Reload", () -> showToast("Loaded " + GemstoneMeme.loadFiles()), false)));
		rows.add(new Row("Try it", "/ut meme cat, glossy, dye, phoenix, dragon, daedalus do the same", new Action(() -> "Glossy!", () -> {
			Platform.setScreen(null);
			GemstoneMeme.loadNow();
			GemstoneMeme.onGemBroken(net.minecraft.world.item.Items.STAINED_GLASS.purple());
			GemstoneMeme.glossyTest();
		}, false)));

		// Only a link, so nobody wonders where those features went
		section("Greenhouse");
		rows.add(new Row("Greenhouse Tool", "Flows, harvest tracker, plant timers and gear check are a separate mod. Opens its download page in your browser",
				new Action(() -> "Download", () -> Platform.openUri(GREENHOUSE_TOOL), false)));
	}

	/** Our own settings for the search over all mods. Buttons only open this screen's topics, so they're left out. */
	public void listInto(ModEntry entry) {
		for (var topic : pages.entrySet()) {
			String group = null;
			for (Row r : topic.getValue()) {
				if (r.control == null) group = r.label;
				String path = group == null ? topic.getKey() : topic.getKey() + " > " + group;
				if (r.control instanceof Toggle tg) entry.settings.add(ModList.toggle(entry, path, r.label, r.help, tg.get, tg.set));
				else if (r.control instanceof Choice ch) entry.settings.add(ModList.cycle(entry, path, r.label, r.help, ch.value, way -> ch.next.run()));
				else if (r.control instanceof Stepper st) entry.settings.add(ModList.cycle(entry, path, r.label, r.help, st.value, way -> (way > 0 ? st.plus : st.minus).run()));
			}
		}
	}

	/** Starts a group of settings: under its topic, with a small heading if the topic has more than one group. */
	private void section(String name) {
		String pg = PAGE_OF.getOrDefault(name, name);
		rows = pages.computeIfAbsent(pg, k -> new ArrayList<>());
		if (!pg.equals(name)) rows.add(new Row(name, null, null));
	}

	private static Toggle toggle(BooleanSupplier get, Consumer<Boolean> set) {
		return new Toggle(get, set);
	}

	private static final double[] SPEEDS = {1, 1.5, 2, 3};

	private static String speedLabel(double v) {
		return (v == Math.rint(v) ? String.valueOf((int) v) : String.valueOf(v)) + "×";
	}

	private static double nextSpeed(double v) {
		for (int i = 0; i < SPEEDS.length; i++) if (Math.abs(SPEEDS[i] - v) < 0.01) return SPEEDS[(i + 1) % SPEEDS.length];
		return 1;
	}

	private void showToast(String text) {
		toast = text;
		toastUntil = System.currentTimeMillis() + 2500;
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		p.backdrop(width, height);
		int w = Math.min(600, width - 24);
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = 14, y1 = height - 14;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		p.title("SETTINGS", x0 + 10, y0 + 8);
		p.rightText("Universal Tool " + UniversalTool.version(), x1 - 10, y0 + 8, t.textFaint);

		int top = y0 + 26, bottom = y1 - 28;
		g.fill(x0 + 6, top - 3, x1 - 6, top - 2, Painter.alpha(t.chipBorder, 0x80));

		// ---- Topics on the left
		int sideW = w < 420 ? 92 : 124;
		int sx0 = x0 + 6, sx1 = sx0 + sideW;
		int sy = top + 4;
		// All topics fit, also in a small window
		int itemH = Math.max(11, Math.min(SIDE_ITEM_H, (bottom - sy) / PAGES.length - 1)), textY = (itemH - 8) / 2;
		for (String[] pg : PAGES) {
			String name = pg[0];
			boolean sel = name.equals(page);
			boolean hover = p.hover(sx0, sy, sideW, itemH);
			p.row(sx0, sy, sx1, itemH, 0, sel, hover && !sel);
			if (sel) g.fill(sx0, sy, sx0 + 2, sy + itemH - 1, t.accentPrimary | 0xFF000000);
			int count = 0;
			for (Row r : pages.get(name)) if (r.control != null) count++;
			String n = String.valueOf(count);
			g.text(g.clip(name, sideW - 18 - g.width(n)), sx0 + 7, sy + textY, sel ? t.heading : t.textSecondary, t.textShadow);
			g.text(n, sx1 - 5 - g.width(n), sy + textY, t.textFaint, false);
			if (!sel) hits.add(sx0, sy, sideW, itemH, () -> select(name), null);
			sy += itemH + 1;
		}
		g.fill(sx1 + 5, top, sx1 + 6, bottom, Painter.alpha(t.chipBorder, 0x60));

		// ---- The chosen topic on the right
		int cx0 = sx1 + 12, cx1 = x1 - 8, cw = cx1 - cx0;
		String blurb = "";
		for (String[] pg : PAGES) if (pg[0].equals(page)) blurb = pg[1];
		g.text(page, cx0 + 2, top + 4, t.heading, t.textShadow);
		g.text(g.clip(blurb, cw - 4), cx0 + 2, top + 15, t.textFaint, false);
		int listTop = top + 28;
		g.fill(cx0, listTop - 3, cx1, listTop - 2, Painter.alpha(t.chipBorder, 0x50));

		int total = 0;
		for (Row r : rows) total += height(g, r, cw);
		double max = Math.max(0, total - (bottom - listTop));
		scroll = Math.max(0, Math.min(scroll, max));
		g.scissor(cx0, listTop, cx1, bottom);
		boolean mouseIn = my >= listTop && my < bottom && mx >= cx0;
		int y = listTop - (int) scroll;
		int i = 0;
		boolean first = true;
		for (Row r : rows) {
			int h = height(g, r, cw);
			if (y + h >= listTop && y <= bottom) {
				if (r.control == null) {
					// A group heading: a gap above (not for the first), the name, a rule under it
					int hy = y + (first ? 2 : 8);
					p.label(r.label, cx0 + 2, hy);
					g.fill(cx0, hy + 10, cx1, hy + 11, Painter.alpha(t.accentPrimary, 0x70));
				} else {
					boolean hover = mouseIn && p.hover(cx0, y, cw, h);
					p.row(cx0, y, cx1, h, i, false, hover);
					int ctrlW = drawControl(p, r.control, cx1 - 6, y + (h - 12) / 2, mouseIn, listTop, bottom);
					int textW = cw - 18 - ctrlW;
					g.text(g.clip(r.label, textW), cx0 + 6, y + 4, t.heading, t.textShadow);
					int ly = y + 15;
					for (String line : wrap(g, r.help, textW)) {
						g.text(line, cx0 + 6, ly, t.textFaint, false);
						ly += 10;
					}
				}
			}
			if (r.control != null) i++;
			y += h;
			first = false;
		}
		g.endScissor();
		p.scrollbar(cx1 + 3, listTop, bottom, scroll, max);

		int doneW = Math.max(50, g.width(t.chipLabel("Done")) + 12);
		p.button(x1 - 10 - doneW, y1 - 22, doneW, "Done", t.accentPrimary, true, true, this::onClose, null);
		if (toast != null && System.currentTimeMillis() < toastUntil) g.text(toast, cx0 + 2, y1 - 18, t.good, t.textShadow);
	}

	/** A row's height: headings are short, settings grow by a line when their help text needs two. */
	private int height(Gfx g, Row r, int contentW) {
		if (r.control == null) return r == rows.get(0) ? 16 : 22;
		int lines = wrap(g, r.help, contentW - 18 - controlWidth(g, r.control)).size();
		return Math.max(ROW_H, 17 + lines * 10);
	}

	/** Roughly the width a control takes (for laying out before drawing). */
	private int controlWidth(Gfx g, Control c) {
		Theme t = at.tpollheimer.universaltool.theme.Themes.current();
		return switch (c) {
			case Toggle tg -> Math.max(28, g.width(t.chipLabel("Off")) + 8);
			case Choice ch -> g.width(t.chipLabel(ch.value().get() + "  ▸")) + 8;
			case Stepper st -> Math.max(70, g.width(st.value().get()) + 8) + g.width("+") + g.width("−") + 20;
			case Action a -> g.width(t.chipLabel(a.label().get())) + 8;
		};
	}

	/** Splits help text into at most two lines that fit {@code w} (the second ends in … if it still doesn't). */
	private static List<String> wrap(Gfx g, String text, int w) {
		List<String> out = new ArrayList<>();
		if (text == null || text.isEmpty()) return out;
		if (g.width(text) <= w) {
			out.add(text);
			return out;
		}
		StringBuilder line = new StringBuilder();
		String[] words = text.split(" ");
		int k = 0;
		for (; k < words.length; k++) {
			String next = line.isEmpty() ? words[k] : line + " " + words[k];
			if (g.width(next) > w && !line.isEmpty()) break;
			line.setLength(0);
			line.append(next);
		}
		out.add(line.toString());
		if (k < words.length) out.add(g.clip(String.join(" ", java.util.Arrays.copyOfRange(words, k, words.length)), w));
		return out;
	}

	/** Draws a control right-aligned at {@code right}; returns its width. Clicks only count inside the list area. */
	private int drawControl(Painter p, Control c, int right, int y, boolean mouseIn, int top, int bottom) {
		Theme t = p.t;
		Gfx g = p.g;
		boolean clickable = y - 2 >= top && y + 12 <= bottom;
		switch (c) {
			case Toggle tg -> {
				boolean on = tg.get().getAsBoolean();
				String label = on ? "On" : "Off";
				int cw = Math.max(28, g.width(t.chipLabel(label)) + 8);
				int x = right - cw;
				p.chip(x, y, label, on, t.accentBoard, clickable ? () -> {
					tg.set().accept(!on);
					ModConfig.save();
				} : null);
				return cw;
			}
			case Choice ch -> {
				String label = ch.value().get() + "  ▸";
				int cw = g.width(t.chipLabel(label)) + 8;
				p.chip(right - cw, y, label, true, t.accentSort, clickable ? () -> {
					ch.next().run();
					ModConfig.save();
				} : null);
				return cw;
			}
			case Stepper st -> {
				String value = st.value().get();
				int vw = Math.max(70, g.width(value) + 8);
				int plusW = g.width("+") + 8, minusW = g.width("−") + 8;
				int x = right - plusW;
				p.chip(x, y, "+", false, t.accentBoard, clickable ? () -> {
					st.plus().run();
					ModConfig.save();
				} : null);
				x -= vw + 2;
				g.text(value, x + (vw - g.width(value)) / 2, y + 2, t.text, t.textShadow);
				x -= minusW + 2;
				p.chip(x, y, "−", false, t.accentBoard, clickable ? () -> {
					st.minus().run();
					ModConfig.save();
				} : null);
				return right - x;
			}
			case Action a -> {
				String label = a.label().get();
				int cw = g.width(t.chipLabel(label)) + 8;
				p.chip(right - cw, y, label, false, a.danger() ? t.accentDanger : t.accentPrimary, clickable ? a.run() : null);
				return cw;
			}
		}
	}

	@Override
	protected boolean click(double x, double y, int button) {
		return button == 0 && hits.click(x, y);
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		scroll -= amount * ROW_H;
		return true;
	}

	/** Up/down (arrow keys) switch topics. */
	@Override
	protected boolean key(int key, boolean shift) {
		int dir = key == KEY_UP ? -1 : key == KEY_DOWN ? 1 : 0;
		if (dir == 0) return false;
		for (int k = 0; k < PAGES.length; k++) {
			if (PAGES[k][0].equals(page)) {
				select(PAGES[Math.floorMod(k + dir, PAGES.length)][0]);
				return true;
			}
		}
		return false;
	}

	@Override
	public void onClose() {
		Platform.setScreen(parent);
	}

	@Override
	public void removed() {
		ModConfig.save();
		super.removed();
	}
}
