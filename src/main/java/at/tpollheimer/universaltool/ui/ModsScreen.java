package at.tpollheimer.universaltool.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import at.tpollheimer.universaltool.compat.BaseScreen;
import at.tpollheimer.universaltool.compat.Gfx;
import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.mods.ModEntry;
import at.tpollheimer.universaltool.mods.ModList;
import at.tpollheimer.universaltool.mods.Setting;
import at.tpollheimer.universaltool.theme.Theme;

/**
 * {@code /ut mods}: every mod's settings in one list. Search all of them, see where a setting is in its mod's own menu,
 * and change it right here. What can't be changed here opens the mod's own menu.
 */
public class ModsScreen extends BaseScreen {
	private static final int ROW_H = 25, HEADING_H = 17, SIDE_H = 15;

	/** A heading (setting == null) or a setting; {@code meant}: found by its meaning, not by its words. */
	private record Line(String heading, Setting setting, boolean meant) {
		Line(String heading, Setting setting) {
			this(heading, setting, false);
		}
	}

	private final Screen parent;
	private final Hits hits = new Hits(), rightHits = new Hits();
	private List<ModEntry> mods;
	private ModList.Meaning meaning;
	/** The mod picked on the left; null: all. Remembered by id, because the mods are read again. */
	private String picked;
	private String query;
	private List<Line> lines = List.of();
	private Map<ModEntry, Integer> counts = Map.of();
	private double scroll, sideScroll;
	private boolean readAgain;
	private EditBox searchBox, valueBox;
	private Setting editing;
	private String editText = "";
	private final Deque<Runnable> undo = new ArrayDeque<>();
	private String note;
	private boolean noteBad;
	private int splitX;

	public ModsScreen(Screen parent, String query) {
		super(Component.literal("All mods' settings"));
		this.parent = parent;
		this.query = query;
	}

	@Override
	protected void init() {
		super.init();
		if (mods == null) mods = ModList.read(this);
		if (meaning == null) meaning = new ModList.Meaning(mods);
		searchBox = new EditBox(font, 0, 0, 200, 14, Component.literal("Search"));
		searchBox.setMaxLength(80);
		searchBox.setHint(Component.literal("Search a name, or say what it should do"));
		searchBox.setValue(query);
		searchBox.setResponder(text -> {
			if (text.equals(query)) return;
			query = text;
			scroll = 0;
			list();
		});
		valueBox = new EditBox(font, 0, 0, 160, 14, Component.literal("Value"));
		valueBox.setMaxLength(1000);
		valueBox.setValue(editText);
		valueBox.setResponder(text -> editText = text);
		valueBox.visible = editing != null;
		addRenderableWidget(searchBox);
		addRenderableWidget(valueBox);
		setFocused(editing != null ? valueBox : searchBox);
		list();
	}

	/** Works out what's shown: the search's hits, or everything of the picked mod under its headings. */
	private void list() {
		List<Line> out = new ArrayList<>();
		Map<ModEntry, Integer> n = new LinkedHashMap<>();
		boolean searching = !query.isBlank();
		if (searching) {
			List<Setting> exact = ModList.search(mods, query);
			for (Setting s : exact) {
				n.merge(s.mod, 1, Integer::sum);
				if (picked == null || s.mod.id.equals(picked)) out.add(new Line(null, s));
			}
			boolean first = true;
			for (Setting s : meaning.search(query, exact)) {
				n.merge(s.mod, 1, Integer::sum);
				if (picked != null && !s.mod.id.equals(picked)) continue;
				if (first) out.add(new Line(out.isEmpty() ? "Closest to what you typed" : "Similar", null));
				first = false;
				out.add(new Line(null, s, true));
			}
		} else {
			String path = null;
			for (ModEntry mod : mods) {
				n.put(mod, mod.settings.size());
				if (!mod.id.equals(picked)) continue;
				for (Setting s : mod.settings) {
					if (!s.path().equals(path) && !s.path().isEmpty()) out.add(new Line(s.path(), null));
					path = s.path();
					out.add(new Line(null, s));
				}
			}
		}
		lines = out;
		counts = n;
	}

	private void pick(String id) {
		picked = id;
		scroll = 0;
		list();
	}

	// ---- Changing

	private void changed(Setting s, Runnable takeBack) {
		if (takeBack != null) {
			undo.push(takeBack);
			note = s.title() + ": " + s.value();
			noteBad = false;
		} else if (s.error != null) {
			note = s.error;
			noteBad = true;
		} else {
			note = s.mod.name + " kept it as it was";
			noteBad = true;
		}
	}

	private void edit(Setting s) {
		editing = s;
		valueBox.setValue(s.raw());
		valueBox.visible = true;
		setFocused(valueBox);
	}

	private void endEdit(boolean save) {
		Setting s = editing;
		if (save && !editText.equals(s.raw())) {
			changed(s, s.type(editText));
			if (noteBad) return; // still open, to correct it
		}
		editing = null;
		valueBox.visible = false;
		setFocused(searchBox);
	}

	private void openMenu(Setting s) {
		readAgain = true;
		if (!s.mod.openMenu(this, s.mod.settings.size() == 1 ? null : s.name)) {
			note = s.mod.problem != null ? s.mod.problem : s.mod.name + " has no menu that can be opened from here";
			noteBad = true;
		}
	}

	private void undoLast() {
		if (undo.isEmpty()) return;
		undo.pop().run();
		note = "Undone";
		noteBad = false;
	}

	// ---- Drawing

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		if (readAgain) {
			// Back from a mod's own menu: things may have changed there. The old ways back belong to the old reading
			readAgain = false;
			undo.clear();
			mods = ModList.read(this);
			meaning = new ModList.Meaning(mods);
			list();
		}
		hits.begin();
		rightHits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		p.backdrop(width, height);
		int w = Math.min(640, width - 24);
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = 14, y1 = height - 14;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		p.title("ALL MODS", x0 + 10, y0 + 8);
		int sideW = w < 460 ? 100 : 140;
		searchBox.setX(x0 + sideW + 16);
		searchBox.setY(y0 + 5);
		searchBox.setWidth(x1 - 10 - searchBox.getX());

		int top = y0 + 26, bottom = y1 - 28;
		g.fill(x0 + 6, top - 3, x1 - 6, top - 2, Painter.alpha(t.chipBorder, 0x80));
		splitX = x0 + 6 + sideW + 5;
		drawSide(p, x0 + 6, sideW, top, bottom);
		g.fill(splitX, top, splitX + 1, bottom, Painter.alpha(t.chipBorder, 0x60));
		drawList(p, splitX + 7, x1 - 8, top, bottom);
		drawFooter(p, x0, x1, y1);
	}

	private void drawSide(Painter p, int sx, int sideW, int top, int bottom) {
		Gfx g = p.g;
		Theme t = p.t;
		List<ModEntry> shown = new ArrayList<>(counts.keySet());
		shown.sort(java.util.Comparator.comparingInt(mods::indexOf));
		double max = Math.max(0, (shown.size() + 1) * SIDE_H - (bottom - top));
		sideScroll = Math.max(0, Math.min(sideScroll, max));
		g.scissor(sx, top, sx + sideW, bottom);
		int y = top - (int) sideScroll;
		for (int i = -1; i < shown.size(); i++, y += SIDE_H) {
			if (y + SIDE_H <= top || y >= bottom) continue;
			ModEntry mod = i < 0 ? null : shown.get(i);
			String id = mod == null ? null : mod.id;
			boolean sel = java.util.Objects.equals(id, picked);
			int hy = Math.max(y, top), hh = Math.min(y + SIDE_H, bottom) - hy;
			p.row(sx, y, sx + sideW, SIDE_H, 0, sel, !sel && p.hover(sx, hy, sideW, hh));
			String n = String.valueOf(mod == null ? counts.values().stream().mapToInt(Integer::intValue).sum() : counts.get(mod));
			g.text(g.clip(mod == null ? "All mods" : mod.name, sideW - 16 - g.width(n)), sx + 5, y + 4, sel ? t.heading : mod != null && mod.problem != null ? t.warn : t.textSecondary, t.textShadow);
			g.text(n, sx + sideW - 6 - g.width(n), y + 4, t.textFaint, false);
			hits.add(sx, hy, sideW, hh, () -> pick(id), mod != null && mod.problem != null ? tip(g, mod.problem) : null);
		}
		g.endScissor();
		p.scrollbar(sx + sideW + 1, top, bottom, sideScroll, max);
	}

	private void drawList(Painter p, int x0, int x1, int top, int bottom) {
		Gfx g = p.g;
		Theme t = p.t;
		if (lines.isEmpty()) {
			int total = mods.stream().mapToInt(m -> m.settings.size()).sum();
			String text = !query.isBlank() ? "Nothing found" + (picked != null ? " in this mod. Click \"All mods\" to search everywhere." : ". Say it in other words, or try just one.")
					: "Type to search " + total + " settings of " + mods.size() + " mods, or pick a mod on the left.";
			int y = top + 8;
			for (FormattedCharSequence line : g.wrap(text, x1 - x0 - 12)) {
				g.text(line, x0 + 6, y, t.textSecondary, false);
				y += 11;
			}
			return;
		}
		int total = 0;
		for (Line l : lines) total += l.setting == null ? HEADING_H : ROW_H;
		double max = Math.max(0, total - (bottom - top));
		scroll = Math.max(0, Math.min(scroll, max));
		g.scissor(x0, top, x1, bottom);
		int y = top - (int) scroll;
		int i = 0;
		for (Line l : lines) {
			int h = l.setting == null ? HEADING_H : ROW_H;
			if (y + h > top && y < bottom) {
				if (l.setting == null) {
					p.label(g.clip(l.heading, x1 - x0 - 6), x0 + 2, y + 5);
					g.fill(x0, y + 15, x1, y + 16, Painter.alpha(t.accentPrimary, 0x70));
				} else drawSetting(p, l.setting, l.meant, x0, x1, y, i, top, bottom);
			}
			if (l.setting != null) i++;
			y += h;
		}
		g.endScissor();
		p.scrollbar(x1 + 3, top, bottom, scroll, max);
	}

	private void drawSetting(Painter p, Setting s, boolean meant, int x0, int x1, int y, int index, int top, int bottom) {
		Gfx g = p.g;
		Theme t = p.t;
		int hy = Math.max(y, top), hh = Math.min(y + ROW_H, bottom) - hy;
		boolean hover = p.hover(x0, hy, x1 - x0, hh);
		p.row(x0, y, x1, ROW_H, index, s == editing, hover);
		// The tooltip first: the controls on top of it take their own clicks
		hits.add(x0, hy, x1 - x0, hh, null, hover ? details(g, s) : null);
		boolean click = y + 5 >= top && y + 19 <= bottom && !s.readOnly && editing == null;
		int x = x1 - 5, cy = y + 6;
		switch (s.kind) {
			case TOGGLE -> x = chip(p, x, cy, s.on() ? "On" : "Off", s.on(), t.accentBoard, click ? () -> changed(s, s.toggle()) : null);
			case CYCLE -> {
				int right = x;
				x = chip(p, x, cy, g.clip(s.value(), 120) + "  ▸", true, t.accentSort, click ? () -> changed(s, s.cycle(1)) : null);
				if (click) rightHits.add(x, cy, right - x, 12, () -> changed(s, s.cycle(-1)), null);
			}
			case SLIDER -> {
				x = chip(p, x, cy, "+", false, t.accentBoard, click ? () -> changed(s, s.nudge(1)) : null) - 2;
				x = chip(p, x, cy, s.value(), false, t.accentBoard, click ? () -> edit(s) : null) - 2;
				x = chip(p, x, cy, "−", false, t.accentBoard, click ? () -> changed(s, s.nudge(-1)) : null);
			}
			case TEXT -> {
				String v = s.value();
				x = chip(p, x, cy, v.isEmpty() ? "empty" : g.clip(v, 120), false, t.accentBoard, click ? () -> edit(s) : null);
			}
			case LINK -> {
				if (s.mod.hasMenu()) x = chip(p, x, cy, "Open", false, t.accentPrimary, y + 5 >= top && y + 19 <= bottom && editing == null ? () -> openMenu(s) : null);
				String v = g.clip(s.value(), s.mod.hasMenu() ? 80 : 220);
				if (!v.isEmpty()) {
					x -= g.width(v) + 5;
					g.text(v, x, cy + 2, t.textSecondary, false);
				}
			}
		}
		if (s.kind != Setting.Kind.LINK && s.mod.hasMenu() && hover && editing == null) x = chip(p, x - 3, cy, "Menu", false, t.accentPrimary, () -> openMenu(s));
		int textW = x - x0 - 12;
		g.text(g.clip(s.title(), textW), x0 + 6, y + 4, s.readOnly ? t.textFaint : t.heading, t.textShadow);
		String path = s.path();
		// Found by its meaning: the description says why
		String below = meant && !s.description.isEmpty() ? s.mod.name + ": " + s.description.replace('\n', ' ') : query.isBlank() ? s.description.replace('\n', ' ') : s.mod.name + (path.isEmpty() ? "" : " › " + path);
		g.text(g.clip(below, textW), x0 + 6, y + 14, s.error != null ? t.bad : t.textFaint, false);
	}

	/** Right-aligned; returns its left edge. */
	private static int chip(Painter p, int right, int y, String label, boolean active, int color, Runnable action) {
		int x = right - p.g.width(p.t.chipLabel(label)) - 8;
		p.chip(x, y, label, active, color, action);
		return x;
	}

	private void drawFooter(Painter p, int x0, int x1, int y1) {
		Gfx g = p.g;
		Theme t = p.t;
		if (editing != null) {
			int by = y1 - 21;
			String label = g.clip(editing.title(), 150) + ":";
			g.text(label, x0 + 10, by + 3, t.heading, t.textShadow);
			valueBox.setX(x0 + 16 + g.width(label));
			valueBox.setY(by);
			int bx = x1 - 10 - 50;
			p.button(bx, by - 1, 50, "Save", t.accentPrimary, true, true, () -> endEdit(true), null);
			p.button(bx - 54, by - 1, 50, "Cancel", t.text, false, true, () -> endEdit(false), null);
			valueBox.setWidth(bx - 60 - valueBox.getX());
			if (noteBad && note != null) g.text(g.clip(note, x1 - x0 - 20), x0 + 10, by - 11, t.bad, t.textShadow);
			return;
		}
		p.button(x1 - 60, y1 - 22, 50, "Done", t.accentPrimary, true, true, this::onClose, null);
		p.button(x1 - 114, y1 - 22, 50, "Undo", t.text, false, !undo.isEmpty(), this::undoLast, "Take back your last change");
		if (note != null) g.text(g.clip(note, x1 - x0 - 134), x0 + 10, y1 - 18, noteBad ? t.bad : t.good, t.textShadow);
	}

	private List<Component> details(Gfx g, Setting s) {
		String text = s.description;
		String where = s.mod.name + (s.path().isEmpty() ? "" : " › " + s.path());
		if (s.error != null) text = s.error + (text.isEmpty() ? "" : "\n" + text);
		return tip(g, s.title() + (text.isEmpty() ? "" : "\n" + text) + "\n§7" + where + (s.readOnly ? "\n§7Locked by the mod" : ""));
	}

	/** Splits a text into tooltip lines that fit. */
	private static List<Component> tip(Gfx g, String text) {
		List<Component> out = new ArrayList<>();
		for (String para : text.split("\n")) {
			String color = para.startsWith("§7") ? "§7" : "";
			StringBuilder line = new StringBuilder();
			for (String word : para.split(" ")) {
				if (!line.isEmpty() && g.width(line + " " + word) > 240) {
					out.add(Component.literal(line.toString()));
					line = new StringBuilder(color);
				}
				line.append(line.isEmpty() || line.toString().equals(color) && !color.isEmpty() ? "" : " ").append(word);
			}
			if (out.size() > 16) return out;
			out.add(Component.literal(line.toString()));
		}
		return out;
	}

	@Override
	protected void drawOverlay(Gfx g, int mx, int my, float delta) {
		List<Component> tip = hits.tooltipAt(mx, my);
		if (tip != null) g.tooltip(tip, mx, my);
	}

	// ---- Input

	@Override
	protected boolean click(double x, double y, int button) {
		if (searchBox.isMouseOver(x, y) || valueBox.visible && valueBox.isMouseOver(x, y)) return false; // the text boxes take it
		if (button == 1) return rightHits.click(x, y);
		return button == 0 && hits.click(x, y);
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		if (x < splitX) sideScroll -= amount * SIDE_H * 2;
		else scroll -= amount * ROW_H * 2;
		return true;
	}

	@Override
	protected boolean key(int key, boolean shift) {
		if (editing == null) return false;
		if (key == KEY_ENTER) endEdit(true);
		else if (key == KEY_ESCAPE) endEdit(false);
		else return false;
		return true;
	}

	@Override
	public void onClose() {
		Platform.setScreen(parent);
	}

	/** Closed, or a mod's menu takes over: each changed mod writes its settings file. */
	@Override
	public void removed() {
		if (mods != null) for (ModEntry mod : mods) mod.save();
		super.removed();
	}

	// ---- For the in-game tests

	public List<ModEntry> modsForTest() {
		return mods;
	}

	public void showForTest(String mod, String search) {
		meaning = new ModList.Meaning(mods);
		picked = mod;
		searchBox.setValue(search);
		scroll = 0;
		list();
	}

	public List<Setting> shownForTest() {
		return lines.stream().filter(l -> l.setting != null).map(Line::setting).toList();
	}

	public void editForTest(Setting s, String text) {
		edit(s);
		valueBox.setValue(text);
	}

	public void finishEditForTest() {
		endEdit(true);
	}

	public void toggleForTest(Setting s) {
		changed(s, s.toggle());
	}

	public void undoForTest() {
		undoLast();
	}
}
