package at.tpollheimer.universaltool.ui;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import at.tpollheimer.universaltool.compat.BaseScreen;
import at.tpollheimer.universaltool.compat.Gfx;
import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.keep.Keeper;
import at.tpollheimer.universaltool.keep.SettingsStore;
import at.tpollheimer.universaltool.theme.Theme;

/**
 * The settings saver's screen. Opens by itself once when the modpack is new or was updated and asks whether your
 * settings should come back; from {@code /ut keep} it lists the saved copies. Nothing changes before the next start.
 */
public class KeepScreen extends BaseScreen {
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH);
	private static final int ROW_H = 16;

	private final Screen parent;
	private final Keeper keeper;
	/** The question of a new pack, instead of the list you opened yourself. */
	private final boolean asking;
	private final Hits hits = new Hits();
	private final List<SettingsStore.Copy> copies;
	private SettingsStore.Copy copy;
	private List<SettingsStore.Group> groups = List.of();
	private final Set<String> skip = new HashSet<>();
	private double scroll;
	private String note;
	private boolean bad;

	public KeepScreen(Screen parent, Keeper keeper, String news) {
		super(Component.literal("Your saved settings"));
		this.parent = parent;
		this.keeper = keeper;
		this.asking = keeper.question() != null;
		this.copies = keeper.offers();
		this.note = news;
		this.bad = news != null && news.startsWith("Couldn't");
		if (!copies.isEmpty()) choose(copies.getFirst());
	}

	private void choose(SettingsStore.Copy c) {
		copy = c;
		skip.clear();
		scroll = 0;
		try {
			groups = SettingsStore.groups(c.zip());
		} catch (IOException e) {
			groups = List.of();
			note = "This copy can't be read: " + e.getMessage();
			bad = true;
		}
	}

	private static String label(SettingsStore.Copy c) {
		return c.from() + ", " + WHEN.format(Instant.ofEpochMilli(c.time()).atZone(ZoneId.systemDefault()));
	}

	private String text() {
		if (keeper.waiting()) return "Ready. Close the game and start it again: your settings come back at the start. It has to be a restart, because running mods would write their own settings over yours.";
		if ("new".equals(keeper.question())) return "This modpack is new here. Do you want your own settings back? Until you decide, nothing is changed or saved.";
		if ("changed".equals(keeper.question())) return "Several mods' settings changed while the game was closed, maybe by a modpack update. Do you want your own settings back? Until you decide, nothing is changed or saved.";
		return "A copy of every mod's settings and your keybinds is saved each time you close the game, outside the instance. Account logins are never in it.";
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		p.backdrop(width, height);
		int w = Math.min(440, width - 24);
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = 20, y1 = height - 20;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		p.title(asking ? "BRING BACK YOUR SETTINGS?" : "YOUR SAVED SETTINGS", x0 + 10, y0 + 8);
		int y = y0 + 26;
		g.fill(x0 + 6, y - 3, x1 - 6, y - 2, Painter.alpha(t.chipBorder, 0x80));
		for (FormattedCharSequence line : g.wrap(text(), w - 20)) {
			g.text(line, x0 + 10, y + 2, t.text, false);
			y += 11;
		}
		if (note != null) {
			for (FormattedCharSequence line : g.wrap(note, w - 20)) {
				g.text(line, x0 + 10, y + 5, bad ? t.bad : t.good, false);
				y += 11;
			}
		}
		y += 8;
		boolean choosing = !keeper.waiting() && copy != null;
		int bottom = y1 - 28;
		if (choosing) {
			g.text("From", x0 + 10, y + 2, t.textSecondary, false);
			int cx = x0 + 40;
			int cw = p.chip(cx, y, g.clip(label(copy), w - 170) + (copies.size() > 1 ? "  ▸" : ""), true, t.accentSort,
					copies.size() > 1 ? () -> choose(copies.get((copies.indexOf(copy) + 1) % copies.size())) : null);
			if (copies.size() > 1) g.text((copies.indexOf(copy) + 1) + " of " + copies.size(), cx + cw + 6, y + 2, t.textFaint, false);
			String all = skip.isEmpty() ? "None" : "All";
			int aw = g.width(t.chipLabel(all)) + 8;
			p.chip(x1 - 10 - aw, y, all, false, t.accentBoard, () -> {
				if (skip.isEmpty()) for (SettingsStore.Group gr : groups) skip.add(gr.name());
				else skip.clear();
			});
			y += 17;
			drawGroups(p, x0 + 6, x1 - 6, y, bottom);
		} else if (copy == null && !keeper.waiting()) {
			g.text("Nothing saved yet. The first copy is made when you close the game.", x0 + 10, y + 2, t.textFaint, false);
		}
		drawButtons(p, x0, x1, y1 - 22, choosing);
	}

	/** Two columns of names, click to leave one out. */
	private void drawGroups(Painter p, int x0, int x1, int top, int bottom) {
		Gfx g = p.g;
		Theme t = p.t;
		int colW = (x1 - x0 - 4) / 2, rowsN = (groups.size() + 1) / 2;
		double max = Math.max(0, rowsN * ROW_H - (bottom - top));
		scroll = Math.max(0, Math.min(scroll, max));
		g.scissor(x0, top, x1, bottom);
		for (int i = 0; i < groups.size(); i++) {
			SettingsStore.Group gr = groups.get(i);
			int x = x0 + (i % 2) * (colW + 4), y = top + i / 2 * ROW_H - (int) scroll;
			if (y + ROW_H <= top || y >= bottom) continue;
			boolean on = !skip.contains(gr.name());
			int hy = Math.max(y, top), hh = Math.min(y + ROW_H, bottom) - hy;
			p.row(x, y, x + colW, ROW_H, i / 2, false, p.hover(x, hy, colW, hh));
			g.text(on ? "✔" : "✘", x + 5, y + 4, on ? t.good : t.textFaint, false);
			g.text(g.clip(gr.name(), colW - 24), x + 17, y + 4, on ? t.text : t.textFaint, false);
			hits.add(x, hy, colW, hh, () -> {
				if (!skip.remove(gr.name())) skip.add(gr.name());
			}, null);
		}
		g.endScissor();
		p.scrollbar(x1 + 2, top, bottom, scroll, max);
	}

	private void drawButtons(Painter p, int x0, int x1, int y, boolean choosing) {
		Theme t = p.t;
		int x = x0 + 10;
		if (keeper.waiting()) {
			x += p.button(x, y, 90, "Quit the game", t.accentPrimary, true, true, () -> Minecraft.getInstance().stop(), "Then start it again as usual") + 4;
			p.button(x, y, 60, "Never mind", t.text, false, true, keeper::cancel, "Don't change anything at the next start");
			p.button(x1 - 70, y, 60, "Later", t.text, false, true, this::onClose, "It happens whenever you start the game next");
			return;
		}
		if (choosing) {
			x += p.button(x, y, 90, "Bring them back", t.accentPrimary, asking, skip.size() < groups.size(), () -> {
				note = null;
				keeper.bringBack(copy, skip);
			}, "At the next start. What's there now is saved first, so you can undo it") + 4;
		}
		if (asking && keeper.question() != null) {
			p.button(x, y, 90, "Keep the pack's", t.text, false, true, () -> {
				keeper.keepPack();
				onClose();
			}, "Stay with the settings the modpack came with. Your saved ones aren't deleted");
			p.button(x1 - 70, y, 60, "Ask later", t.text, false, true, this::onClose, "At the next start. Until then nothing is saved");
			return;
		}
		if (keeper.canUndo()) x += p.button(x, y, 50, "Undo", t.text, false, true, keeper::undoAtNextStart, "At the next start: the settings from before you last brought some back") + 4;
		p.button(x1 - 60, y, 50, "Done", t.accentPrimary, !choosing || !asking, true, this::onClose, null);
	}

	@Override
	protected void drawOverlay(Gfx g, int mx, int my, float delta) {
		List<Component> tip = hits.tooltipAt(mx, my);
		if (tip != null) g.tooltip(new ArrayList<>(tip), mx, my);
	}

	@Override
	protected boolean click(double x, double y, int button) {
		return button == 0 && hits.click(x, y);
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		scroll -= amount * ROW_H * 2;
		return true;
	}

	@Override
	public void onClose() {
		Platform.setScreen(parent);
	}
}
