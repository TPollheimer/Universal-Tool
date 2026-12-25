package at.tpollheimer.universaltool.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import at.tpollheimer.universaltool.UniversalTool;
import at.tpollheimer.universaltool.compat.BaseScreen;
import at.tpollheimer.universaltool.compat.Gfx;
import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.mouse.HidKeys;
import at.tpollheimer.universaltool.mouse.KeySetups;
import at.tpollheimer.universaltool.mouse.MouseCaps;
import at.tpollheimer.universaltool.mouse.MouseFinder;
import at.tpollheimer.universaltool.mouse.MouseProblem;
import at.tpollheimer.universaltool.mouse.MouseProfile;
import at.tpollheimer.universaltool.mouse.MouseReport;
import at.tpollheimer.universaltool.mouse.MouseService;
import at.tpollheimer.universaltool.mouse.Os;
import at.tpollheimer.universaltool.theme.Theme;

/**
 * {@code /ut mouse}: the mouse's settings, in game. It draws only what the mouse's {@link MouseCaps} list. Changes are
 * made here and only written to the mouse with "Save to mouse"; the mouse keeps them (all apps, no mod needed afterwards).
 */
public class MouseScreen extends BaseScreen {
	/** The command that lets your user open the mouse (a udev rule), shown when permission is missing. */
	public static final String UDEV_COMMAND = "echo 'KERNEL==\"hidraw*\", SUBSYSTEM==\"hidraw\", ATTRS{idVendor}==\"1e7d\", ATTRS{idProduct}==\"2e2c\", TAG+=\"uaccess\"'"
			+ " | sudo tee /etc/udev/rules.d/70-roccat-kone-aimo.rules && sudo udevadm control --reload && sudo udevadm trigger";
	private static final int[] PALETTE = {0xFF0000, 0xFF7F00, 0xFFFF00, 0x7FFF00, 0x00FF00, 0x00FFCC, 0x00AAFF, 0x0000FF, 0x7F00FF, 0xFF00FF,
			0xFF66B2, 0xFFFFFF, 0x000000};

	private enum Tab {
		BUTTONS("Buttons"), PERFORMANCE("Performance"), LIGHTING("Lighting");

		final String label;

		Tab(String label) {
			this.label = label;
		}

		boolean in(MouseCaps c) {
			return switch (this) {
				case PERFORMANCE -> c.dpi() != null || !c.pollingHz().isEmpty();
				case LIGHTING -> c.lighting() != null;
				case BUTTONS -> c.buttons() != null;
			};
		}
	}

	private final Screen parent;
	private final Hits hits = new Hits();
	private Tab tab = Tab.BUTTONS;
	private int editing = -1;
	private boolean shiftLayer;
	private MouseProfile loadedFrom;
	/** The copy being changed, null until the mouse was read. */
	private MouseProfile profile;
	/** Slot whose action is being picked, -1 none; capturing: waiting for a key for a shortcut. */
	private int picking = -1;
	private boolean capturing;
	private String captureNote;
	/** "Click again" confirmations: what, and until when. */
	private String confirming;
	private long confirmUntil;
	private boolean copied;
	/** The unsupported mouse whose details are open, or null. */
	private MouseFinder.Found details;
	/** Your named setups; making a new one: its name box and the key it gets (-1 none yet). */
	private final KeySetups setups = new KeySetups(UniversalTool.configDir().resolve("key-setups.json"));
	private boolean naming;
	private EditBox nameBox;
	private String nameText = "";
	private int newModifiers, newUsage = -1;

	public MouseScreen(Screen parent) {
		super(Component.literal("Mouse"));
		this.parent = parent;
		MouseService.refresh();
	}

	@Override
	protected void init() {
		super.init();
		nameBox = new EditBox(font, 0, 0, 150, 14, Component.literal("Name"));
		nameBox.setMaxLength(KeySetups.MAX_NAME);
		nameBox.setHint(Component.literal("e.g. Pets"));
		nameBox.setValue(nameText);
		nameBox.setResponder(text -> nameText = text);
		nameBox.visible = false;
		addRenderableWidget(nameBox);
		if (MouseService.state() == MouseService.State.IDLE || MouseService.state() == MouseService.State.PROBLEM) MouseService.tryAgain();
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		MouseService.watch();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		p.backdrop(width, height);
		int w = Math.min(520, width - 24);
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = 14, y1 = height - 14;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		p.title("MOUSE", x0 + 10, y0 + 8);
		if (!Os.current().tested) {
			p.chip(x0 + 70, y0 + 5, "⚠ Untested on " + Os.current().label + ": report problems", false, t.warn, MouseScreen::reportProblem);
		}
		p.rightText(mouseName(), x1 - 10, y0 + 8, t.textFaint);
		if (MouseService.mouseName() != null && MouseService.state() != MouseService.State.PROBLEM) {
			String label = "disconnect".equals(confirming) ? "Discard changes?" : "Disconnect";
			int bw = g.width(t.chipLabel(label)) + 12;
			p.button(x1 - 18 - g.width(mouseName()) - bw, y0 + 4, bw, label, t.text, false, ready(), () -> {
				if (dirty() && !confirm("disconnect")) return;
				closePicker();
				MouseService.disconnect();
			}, "Let go of this mouse and pick one from the list");
		}
		int top = y0 + 26;
		g.fill(x0 + 6, top - 3, x1 - 6, top - 2, Painter.alpha(t.chipBorder, 0x80));
		if (System.currentTimeMillis() > confirmUntil) confirming = null;

		if (MouseService.state() == MouseService.State.PROBLEM || MouseService.activeProfile() < 0) {
			profile = null;
			loadedFrom = null;
			editing = -1;
			closePicker();
		}
		syncFromService();
		if (profile == null) {
			drawNotReady(p, g, t, x0, top, x1, y1);
		} else {
			int y = top + 4;
			MouseCaps caps = profile.caps();
			if (caps.profiles() > 1) y = drawProfiles(p, t, x0 + 10, y, x1 - 10);
			int tx = x0 + 10;
			for (Tab tb : Tab.values()) {
				if (!tb.in(caps)) continue;
				if (!tab.in(caps)) tab = tb;
				tx += p.chip(tx, y, tb.label, tab == tb, t.accentPlots, () -> {
					tab = tb;
					closePicker();
				}) + 4;
			}
			y += 18;
			if (tab.in(caps)) switch (tab) {
				case PERFORMANCE -> drawPerformance(p, g, t, x0 + 10, y, x1 - 10);
				case LIGHTING -> drawLighting(p, g, t, x0 + 10, y, x1 - 10);
				case BUTTONS -> drawButtons(p, g, t, x0 + 10, y, x1 - 10);
			}
			drawBottom(p, g, t, x0, y1, x1);
			if (picking >= 0 && caps.buttons() != null) drawPicker(p, g, t, x0, top, x1, y1);
		}
		nameBox.visible = naming && picking >= 0 && !capturing;
		if (profile == null) {
			int doneW = Math.max(50, g.width(t.chipLabel("Done")) + 12);
			p.button(x1 - 10 - doneW, y1 - 22, doneW, "Done", t.accentPrimary, true, true, this::onClose, null);
		}
	}

	@Override
	protected void drawOverlay(Gfx g, int mx, int my, float delta) {
		var tip = hits.tooltipAt(mx, my);
		if (tip != null) g.tooltip(tip, mx, my);
	}

	// ---- Not connected ---------------------------------------------------------------------------------------------

	private void drawNotReady(Painter p, Gfx g, Theme t, int x0, int top, int x1, int y1) {
		int x = x0 + 14, y = top + 10, textW = x1 - x0 - 28;
		MouseService.State st = MouseService.state();
		if (st == MouseService.State.CHOOSE) {
			if (details != null && MouseService.found().stream().anyMatch(f -> f.usbId().equals(details.usbId()))) drawUnsupported(p, g, t, details, x, y, x1, y1);
			else drawChooser(p, g, t, x, y, x1 - 14, y1);
			return;
		}
		if (st != MouseService.State.PROBLEM) {
			g.text(MouseService.message().isEmpty() ? "Reading the mouse…" : MouseService.message(), x, y, t.textSecondary, false);
			return;
		}
		MouseProblem.Kind kind = MouseService.problem();
		if (kind == MouseProblem.Kind.NOT_SUPPORTED && !MouseService.unsupported().isEmpty()) {
			drawUnsupported(p, g, t, MouseService.unsupported().getFirst(), x, y, x1, y1);
			return;
		}
		String head, body;
		switch (kind == null ? MouseProblem.Kind.FAILED : kind) {
			case NO_SYSTEM -> {
				head = "Not on this system";
				body = "Mouse settings work on Linux, Windows and macOS.";
			}
			case NOT_FOUND -> {
				head = "No mouse found that the mod can change";
				body = "Plug it in and press Try again. Supported so far: ROCCAT Kone Aimo (Remastered / 16K, USB 1e7d:2e2c). Is your mouse plugged in but not found? Please report it.";
			}
			case NO_PERMISSION -> {
				switch (Os.current()) {
					case WINDOWS -> {
						head = "Windows didn't let the game open the mouse";
						body = "Another program may be holding it. Close the mouse's own app (like ROCCAT Swarm), also next to the clock, and press Try again.";
					}
					case MAC -> {
						head = "macOS didn't let the game open the mouse";
						body = "Allow your launcher under System Settings → Privacy & Security → Input Monitoring, restart it, and close the mouse's own app if it's running. Then press Try again.";
					}
					default -> {
						head = "Linux needs to let you open the mouse (once)";
						body = "Run this in a terminal one time (it asks for your password; that's sudo, not the game), then unplug the mouse, plug it back in and press Try again:";
					}
				}
			}
			default -> {
				head = "That didn't work";
				body = MouseService.message();
			}
		}
		g.text(head, x, y, t.heading, t.textShadow);
		y += 14;
		for (FormattedCharSequence line : g.wrap(body, textW)) {
			g.text(line, x, y, t.text, false);
			y += 10;
		}
		if (kind == MouseProblem.Kind.NO_PERMISSION && Os.current() == Os.LINUX) {
			y += 4;
			List<FormattedCharSequence> command = g.wrap(UDEV_COMMAND, textW - 4);
			g.fill(x - 2, y - 2, x1 - 14, y + 10 * command.size() + 1, Painter.alpha(0x000000, 0x80));
			for (FormattedCharSequence line : command) {
				g.text(line, x, y, t.good, false);
				y += 10;
			}
			y += 8;
			p.button(x, y, 0, copied ? "Copied ✔" : "Copy the command", t.accentPlots, false, true, () -> {
				Platform.copy(UDEV_COMMAND);
				copied = true;
			}, "It adds a udev rule that lets the logged-in user (you) open this mouse, nothing else");
			y += 22;
		}
		if (kind != MouseProblem.Kind.NO_SYSTEM) {
			int bx = x;
			bx += p.button(bx, y + 6, 0, "Try again", t.accentPrimary, false, true, MouseService::tryAgain, null) + 4;
			if (!MouseService.found().isEmpty()) bx += p.button(bx, y + 6, 0, "All mice", t.text, false, true, MouseService::disconnect, "Shows every mouse that's plugged in") + 4;
			if (kind == MouseProblem.Kind.NOT_FOUND || kind == MouseProblem.Kind.FAILED) {
				p.button(bx, y + 6, 0, "Report on GitHub", t.text, false, true, MouseScreen::reportProblem, "Opens a new issue in your browser. You decide there whether to send it");
			}
		}
	}

	/** Every mouse that's plugged in, one row each. New ones show up by themselves. */
	private void drawChooser(Painter p, Gfx g, Theme t, int x, int y, int right, int y1) {
		g.text("Choose your mouse", x, y, t.heading, t.textShadow);
		y += 12;
		g.text(g.clip("Plug one in and it shows up here by itself.", right - x), x, y, t.textFaint, false);
		y += 14;
		List<MouseFinder.Found> all = MouseService.found();
		if (all.isEmpty()) g.text("No mouse found yet…", x, y + 4, t.textSecondary, false);
		for (int i = 0; i < all.size() && y < y1 - 66; i++) {
			MouseFinder.Found f = all.get(i);
			p.row(x, y, right, 28, i, false, p.hover(x, y, right - x, 28));
			g.text(g.clip(f.name(), right - x - 130), x + 6, y + 5, t.text, false);
			g.text("USB " + f.usbId(), x + 6, y + 16, t.textFaint, false);
			p.rightText((f.supported() ? "Connect" : "Not supported yet") + "  ▸", right - 6, y + 10, f.supported() ? t.good : t.warn);
			hits.add(x, y, right - x, 28, () -> {
				copied = false;
				if (f.supported()) MouseService.connectTo(f);
				else details = f;
			}, null);
			y += 30;
		}
		if (!MouseService.message().isEmpty()) g.text(g.clip(MouseService.message(), right - x), x, y1 - 36, t.textFaint, false);
	}

	/** A mouse without a driver: what to do, and its read-only details. */
	private void drawUnsupported(Painter p, Gfx g, Theme t, MouseFinder.Found f, int x, int y, int x1, int y1) {
		int textW = x1 - 14 - x;
		String body = "The mod can't change this mouse, so it doesn't write anything to it. Want it supported? \"Report on GitHub\" opens a new issue in your browser with the "
				+ "details below already in it: you only have to submit it (needs a GitHub account). Nothing is sent by itself.";
		if (f.name().toLowerCase(java.util.Locale.ROOT).contains("kone ii")) {
			body += " Meanwhile, without any app: hold the left, middle and right buttons and the DPI button (DPI+ on the wired Kone II) for 3 seconds to change DPI, polling rate and lighting on the mouse itself (Turtle Beach's driverless setup).";
		}
		g.text(g.clip("⚠ " + f.name() + " (USB " + f.usbId() + ") isn't supported yet", textW), x, y, t.heading, t.textShadow);
		y += 14;
		for (FormattedCharSequence line : g.wrap(body, textW)) {
			g.text(line, x, y, t.text, false);
			y += 10;
		}
		y += 4;
		for (var i : f.interfaces()) {
			if (y > y1 - 80) break;
			g.text(g.clip("Interface " + i.number() + " (" + i.node() + ")", textW), x, y, t.textSecondary, false);
			y += 10;
			for (String line : i.descriptorSummary().split("\n")) {
				if (y > y1 - 70) break;
				g.text(g.clip(line, textW - 10), x + 8, y, t.textFaint, false);
				y += 10;
			}
		}
		y += 6;
		int bx = x;
		bx += p.button(bx, y, 0, "Report on GitHub", t.accentPrimary, true, true, () -> {
			MouseReport.Link link = MouseReport.support(f, versions());
			if (!link.complete()) { // too long for a link: the issue asks to paste them
				Platform.copy(f.details());
				copied = true;
			}
			Platform.openUri(link.url());
		}, "Opens a new issue in your browser, already filled in. You decide there whether to send it") + 4;
		bx += p.button(bx, y, 0, copied ? "Copied ✔" : "Copy details", t.accentPlots, false, true, () -> {
			Platform.copy(f.details());
			copied = true;
		}, "Name, USB ids and what the mouse says about its data reports. Nothing was written to the mouse") + 4;
		p.button(bx, y, 0, "All mice", t.text, false, true, () -> {
			details = null;
			copied = false;
			if (MouseService.state() != MouseService.State.CHOOSE) MouseService.disconnect();
		}, "Shows every mouse that's plugged in");
	}

	// ---- Profiles and tabs ---------------------------------------------------------------------------------------------

	private int drawProfiles(Painter p, Theme t, int x, int y, int right) {
		p.label("Profile", x, y + 2);
		int cx = x + 52;
		int active = MouseService.activeProfile();
		for (int i = 0; i < profile.caps().profiles(); i++) {
			int idx = i;
			cx += p.chip(cx, y, (i + 1) + (i == active ? " · in use" : ""), editing == i, t.accentBoard, () -> pickProfile(idx)) + 4;
		}
		if (editing != active && active >= 0) {
			p.button(cx + 4, y - 2, 0, "Use this one", t.accentPlots, false, ready(), () -> MouseService.setActive(editing),
					"Make the mouse use profile " + (editing + 1) + " now (its profile buttons switch too)");
		}
		return y + 20;
	}

	private void pickProfile(int i) {
		if (i == editing) return;
		if (dirty() && !confirm("switch")) return;
		editing = i;
		loadedFrom = null;
		closePicker();
	}

	/** Takes the profile from the service when it (re)loaded, unless there are unsaved changes. */
	private void syncFromService() {
		if (editing < 0) {
			int active = MouseService.activeProfile();
			if (active < 0) return;
			editing = active;
		}
		MouseProfile now = MouseService.profile(editing);
		if (now == null) return;
		// A fresh read: take it, unless that would throw away changes (after saving, the read matches them)
		boolean matches = profile != null && profile.sameAs(now);
		if (loadedFrom != now && (profile == null || loadedFrom == null || !dirty() || matches)) {
			loadedFrom = now;
			profile = now.copy();
		}
	}

	private boolean dirty() {
		return loadedFrom != null && profile != null && !profile.sameAs(loadedFrom);
	}

	private boolean ready() {
		return MouseService.state() == MouseService.State.READY;
	}

	// ---- Performance -------------------------------------------------------------------------------------------------

	private void drawPerformance(Painter p, Gfx g, Theme t, int x, int y, int right) {
		MouseCaps.Dpi c = profile.caps().dpi();
		if (c != null) {
			p.label("DPI stages", x, y);
			g.text("The DPI buttons switch between these. Click a stage to start on it.", x + 70, y, t.textFaint, false);
			y += 14;
			for (int i = 0; i < c.stages(); i++) {
				int idx = i, dpi = profile.dpi(i);
				boolean on = profile.activeStage() == i;
				p.row(x, y, right, 16, i, on, p.hover(x, y, right - x, 16));
				p.chip(x + 4, y + 2, "Stage " + (i + 1), on, t.accentBoard, () -> profile.setActiveStage(idx));
				int vx = x + 80;
				vx += p.button(vx, y, 18, "−", t.text, false, dpi > c.min(), () -> profile.setDpi(idx, profile.dpi(idx) - c.step()), "−" + c.step() + " DPI") + 6;
				String v = dpi + " DPI";
				g.text(v, vx + (60 - g.width(v)) / 2, y + 4, t.text, false);
				vx += 66;
				vx += p.button(vx, y, 18, "+", t.text, false, dpi < c.max(), () -> profile.setDpi(idx, profile.dpi(idx) + c.step()), "+" + c.step() + " DPI") + 8;
				for (int preset : c.presets()) vx += p.chip(vx, y + 2, String.valueOf(preset), dpi == preset, t.accentPlots, () -> profile.setDpi(idx, preset)) + 3;
				y += 18;
			}
			y += 8;
		}
		if (!profile.caps().pollingHz().isEmpty()) {
			p.label("Polling rate", x, y + 2);
			int cx = x + 80;
			for (int hz : profile.caps().pollingHz()) cx += p.chip(cx, y, hz + " Hz", profile.pollingHz() == hz, t.accentBoard, () -> profile.setPollingHz(hz)) + 4;
			y += 18;
		}
		if (c != null && c.hasXy()) g.text("X and Y sensitivity are set together.", x, y + 4, t.textFaint, false);
	}

	// ---- Lighting ----------------------------------------------------------------------------------------------------

	private void drawLighting(Painter p, Gfx g, Theme t, int x, int y, int right) {
		MouseCaps.Lighting c = profile.caps().lighting();
		int vx = x + 70;
		if (!c.effects().isEmpty()) {
			p.label("Effect", x, y + 2);
			for (Map.Entry<Integer, String> e : c.effects().entrySet()) {
				int code = e.getKey();
				vx += p.chip(vx, y, e.getValue(), profile.effect() == code, t.accentBoard, () -> profile.setEffect(code)) + 4;
			}
			y += 18;
		}
		if (c.maxSpeed() > 0) {
			p.label("Speed", x, y + 2);
			vx = x + 70;
			vx += p.button(vx, y - 1, 18, "−", t.text, false, profile.effectSpeed() > 1, () -> profile.setEffectSpeed(profile.effectSpeed() - 1), null) + 6;
			g.text(profile.effectSpeed() + " / " + c.maxSpeed(), vx, y + 3, t.text, false);
			vx += 40;
			p.button(vx, y - 1, 18, "+", t.text, false, profile.effectSpeed() < c.maxSpeed(), () -> profile.setEffectSpeed(profile.effectSpeed() + 1), null);
			y += 18;
		}
		if (c.maxBrightness() > 0) {
			int max = c.maxBrightness(), step = Math.max(1, Math.round(max / 10f));
			p.label("Brightness", x, y + 2);
			vx = x + 70;
			int pct = Math.round(profile.brightness() * 100f / max);
			vx += p.button(vx, y - 1, 18, "−", t.text, false, profile.brightness() > 0, () -> profile.setBrightness(Math.max(0, profile.brightness() - step)), null) + 6;
			g.text(pct + " %", vx, y + 3, t.text, false);
			vx += 40;
			p.button(vx, y - 1, 18, "+", t.text, false, profile.brightness() < max, () -> profile.setBrightness(Math.min(max, profile.brightness() + step)), null);
			y += 18;
		}
		y += 6;
		for (String zone : c.zones()) {
			p.label(zone, x, y + 3);
			int rgb = profile.color(zone);
			g.fill(x + 70, y + 1, x + 90, y + 13, 0xFF000000 | rgb);
			p.border(x + 70, y + 1, x + 90, y + 13, t.chipBorder);
			int sx = x + 98;
			for (int shade : PALETTE) {
				boolean on = rgb == shade;
				g.fill(sx, y + 2, sx + 12, y + 12, 0xFF000000 | shade);
				p.border(sx - (on ? 1 : 0), y + 2 - (on ? 1 : 0), sx + 12 + (on ? 1 : 0), y + 12 + (on ? 1 : 0), on ? t.accentPrimary | 0xFF000000 : t.chipBorder);
				hits.add(sx, y + 2, 12, 10, () -> profile.setColor(zone, shade), List.of(Component.literal(shade == 0 ? "Off" : String.format("#%06X", shade))));
				sx += 15;
			}
			y += 18;
		}
	}

	// ---- Buttons -----------------------------------------------------------------------------------------------------

	private void drawButtons(Painter p, Gfx g, Theme t, int x, int y, int right) {
		MouseCaps.Buttons c = profile.caps().buttons();
		int count = c.names().size();
		if (c.shiftLayer() == null) {
			shiftLayer = false;
		} else {
			int cx = x;
			cx += p.chip(cx, y, "Normal", !shiftLayer, t.accentBoard, () -> shiftLayer = false) + 4;
			p.chip(cx, y, "While holding " + c.shiftLayer(), shiftLayer, t.accentBoard, () -> shiftLayer = true);
			y += 18;
		}
		for (int i = 0; i < count; i++) {
			int slot = i + (shiftLayer ? count : 0);
			boolean hover = p.hover(x, y, right - x, 15);
			p.row(x, y, right, 15, i, picking == slot, hover);
			g.text(c.names().get(i), x + 6, y + 4, t.text, false);
			String what = what(slot), group = group(c, profile.action(slot));
			int color = profile.action(slot) == c.disabled() ? t.textFaint : group == null ? t.warn : t.good;
			p.rightText(what + "  ▸", right - 6, y + 4, color);
			if (group != null) p.rightText(group, right - 14 - g.width(what + "  ▸"), y + 4, t.textFaint);
			hits.add(x, y, right - x, 15, () -> {
				closePicker();
				picking = slot;
			}, null);
			y += 16;
		}
		if (!profile.hasLeftClick()) g.text("⚠ No button does a left click on this profile", x, y + 4, t.warn, false);
		g.text("One action per button, no macros: nothing here plays itself.", x, y + 16, t.textFaint, false);
	}

	/** What a slot does; one of your setups by its name. */
	private String what(int slot) {
		MouseCaps.Buttons c = profile.caps().buttons();
		if (profile.action(slot) == c.shortcut()) {
			int[] k = profile.shortcut(slot);
			String name = setups.nameOf(k[0], k[1]);
			if (name != null) return name.equals(profile.describe(slot)) ? name : name + " (" + profile.describe(slot) + ")";
		}
		return profile.describe(slot);
	}

	/** The group an action is in, null for one the mod only keeps. */
	private static String group(MouseCaps.Buttons c, int action) {
		if (action == c.shortcut()) return "Keyboard";
		for (MouseCaps.Group gr : c.groups()) if (gr.codes().contains(action)) return gr.name();
		return null;
	}

	private void closePicker() {
		picking = -1;
		capturing = false;
		captureNote = null;
		naming = false;
	}

	private static final int GROUP_W = 142;

	/** What a button should do, in groups, over everything (a click outside closes it). */
	private void drawPicker(Painter p, Gfx g, Theme t, int x0, int top, int x1, int y1) {
		MouseCaps.Buttons c = profile.caps().buttons();
		int slot = picking, count = c.names().size();
		int w = Math.min(490, x1 - x0 - 12), px = (x0 + x1 - w) / 2, chipsX = px + GROUP_W, chipsR = px + w - 8;
		boolean small = capturing || naming;
		List<Section> sections = small ? List.of() : sections(c, slot);
		int h = capturing ? 72 : naming ? 104 : 40;
		for (Section sec : sections) h += sectionHeight(g, t, sec, chipsR - chipsX);
		int py = Math.max(top, (top + y1 - h) / 2);
		hits.add(0, 0, width, height, this::closePicker, null);
		g.fill(x0 + 1, top - 2, x1 - 1, y1 - 1, Painter.alpha(0x000000, 0x90));
		g.fill(px + 8, py, px + w - 8, py + h, 0xFF000000 | t.panel.fill); // some themes' panels are see-through
		g.fill(px, py + 8, px + w, py + h - 8, 0xFF000000 | t.panel.fill);
		p.panel(t.panel, px, py, px + w, py + h);
		hits.add(px, py, w, h, () -> {
		}, null);
		String button = c.names().get(slot % count) + (slot >= count ? " (" + c.shiftLayer() + ")" : "");
		if (capturing) {
			g.text(naming ? "New setup" : button, px + 8, py + 6, t.heading, t.textShadow);
			g.text(g.clip("Press the key, with Ctrl / Shift / Alt if you like.", w - 16), px + 8, py + 26, t.text, false);
			g.text("Esc: cancel", px + 8, py + 40, t.textFaint, false);
			if (captureNote != null) g.text(g.clip(captureNote, w - 16), px + 8, py + 56, t.warn, false);
			return;
		}
		if (naming) {
			drawNaming(p, g, t, px, py, w, button);
			return;
		}
		g.text(button, px + 8, py + 6, t.heading, t.textShadow);
		String now = "Now: " + what(slot);
		g.text(g.clip(now, w - 16), px + 8, py + 18, group(c, profile.action(slot)) == null ? t.warn : t.textSecondary, false);
		int y = py + 32;
		for (int i = 0; i < sections.size(); i++) {
			Section sec = sections.get(i);
			int sh = sectionHeight(g, t, sec, chipsR - chipsX);
			p.row(px + 4, y, px + w - 4, sh, i, false, false);
			g.text(sec.name, px + 8, y + 4, t.text, false);
			g.text(g.clip(sec.hint, GROUP_W - 14), px + 8, y + 14, t.textFaint, false);
			int cx = chipsX, cy = y + 4;
			for (Option o : sec.options) {
				int cw = g.width(t.chipLabel(o.label)) + 8;
				if (cx > chipsX && cx + cw > chipsR) {
					cx = chipsX;
					cy += 15;
				}
				p.chip(cx, cy, o.label, o.on, o.remove ? t.accentDanger : t.accentBoard, o.pick);
				cx += cw + (o.glued ? 0 : 4);
			}
			y += sh;
		}
	}

	/** One choice in the picker. Glued: the next one belongs to it. */
	private record Option(String label, boolean on, boolean remove, boolean glued, Runnable pick) {
	}

	private record Section(String name, String hint, List<Option> options) {
	}

	private List<Section> sections(MouseCaps.Buttons c, int slot) {
		List<Section> out = new ArrayList<>();
		if (c.shortcut() >= 0) {
			int[] k = profile.action(slot) == c.shortcut() ? profile.shortcut(slot) : null;
			boolean named = k != null && setups.nameOf(k[0], k[1]) != null;
			List<Option> keys = new ArrayList<>();
			if (k != null && !named) keys.add(new Option(profile.describe(slot), true, false, false, this::closePicker));
			keys.add(new Option("Press a key…", false, false, false, () -> {
				capturing = true;
				captureNote = null;
			}));
			out.add(new Section("Keyboard", "One key, like Ctrl + P", keys));
			List<Option> mine = new ArrayList<>();
			for (KeySetups.Setup s : setups.all()) {
				boolean on = k != null && k[0] == s.modifiers() && k[1] == s.usage();
				String label = s.name().equals(s.keys()) ? s.name() : s.name() + " (" + s.keys() + ")";
				mine.add(new Option(label, on, false, true, () -> {
					profile.setAction(slot, c.shortcut(), s.modifiers(), s.usage());
					closePicker();
				}));
				String id = "delete " + s.name();
				boolean sure = id.equals(confirming);
				mine.add(new Option(sure ? "Delete?" : "×", sure, true, false, () -> {
					if (confirm(id)) edit(() -> setups.remove(s));
				}));
			}
			mine.add(new Option("+ New setup…", false, false, false, () -> {
				naming = true;
				nameBox.setValue("");
				newUsage = k == null ? -1 : k[1];
				newModifiers = k == null ? 0 : k[0];
				setFocused(nameBox);
			}));
			out.add(new Section("My setups", "Your keys, with a name", mine));
		}
		for (MouseCaps.Group gr : c.groups()) {
			List<Option> options = new ArrayList<>();
			for (int code : gr.codes()) {
				if (code == c.disabled() && c.neverDisabled().contains(slot % c.names().size())) continue; // the wheel needs its slots
				options.add(new Option(c.actions().get(code), profile.action(slot) == code, false, false, () -> {
					profile.setAction(slot, code, 0, 0);
					closePicker();
				}));
			}
			if (!options.isEmpty()) out.add(new Section(gr.name(), gr.hint(), options));
		}
		return out;
	}

	private static int sectionHeight(Gfx g, Theme t, Section sec, int w) {
		int lines = 1, cx = 0;
		for (Option o : sec.options) {
			int cw = g.width(t.chipLabel(o.label)) + 8;
			if (cx > 0 && cx + cw > w) {
				cx = 0;
				lines++;
			}
			cx += cw + (o.glued ? 0 : 4);
		}
		return Math.max(26, lines * 15 + 6);
	}

	/** Making a setup: a name and a key. It's saved in the mod's config and put on the button. */
	private void drawNaming(Painter p, Gfx g, Theme t, int px, int py, int w, String button) {
		g.text("New setup for: " + button, px + 8, py + 6, t.heading, t.textShadow);
		g.text("Name", px + 8, py + 27, t.textSecondary, false);
		nameBox.setX(px + 52);
		nameBox.setY(py + 23);
		g.text("Key", px + 8, py + 48, t.textSecondary, false);
		int kx = px + 52;
		if (newUsage >= 0) {
			String keys = HidKeys.label(newModifiers, newUsage);
			g.text(keys, kx, py + 48, t.good, false);
			kx += g.width(keys) + 8;
		}
		p.button(kx, py + 44, 0, newUsage < 0 ? "Press a key…" : "Change", t.accentPlots, false, true, () -> {
			capturing = true;
			captureNote = null;
		}, null);
		g.text(g.clip(captureNote != null ? captureNote : "One key press per button, never a sequence.", w - 16), px + 8, py + 66, captureNote != null ? t.warn : t.textFaint, false);
		int bx = px + 8;
		bx += p.button(bx, py + 82, 0, "Save and use", t.accentPrimary, true, newUsage >= 0, () -> {
			int slot = picking;
			edit(() -> {
				KeySetups.Setup s = setups.save(nameText, newModifiers, newUsage);
				profile.setAction(slot, profile.caps().buttons().shortcut(), s.modifiers(), s.usage());
				closePicker();
			});
		}, "Puts it on this button. The mouse keeps it after \"Save to mouse\"") + 4;
		p.button(bx, py + 82, 0, "Back", t.text, false, true, () -> {
			naming = false;
			captureNote = null;
		}, null);
	}

	private interface Edit {
		void run() throws java.io.IOException;
	}

	private void edit(Edit e) {
		try {
			e.run();
		} catch (java.io.IOException ex) {
			captureNote = "Couldn't save it: " + ex.getMessage();
		}
	}

	@Override
	protected boolean keyNamed(String name, int hidModifiers) {
		if (picking < 0) return false;
		if (name.equals("key.keyboard.escape")) {
			if (capturing) capturing = false;
			else if (naming) naming = false;
			else closePicker();
			return true;
		}
		if (!capturing) return false;
		if (HidKeys.modifier(name) != 0) return true; // wait for the key itself
		int usage = HidKeys.usage(name);
		if (usage < 0) {
			captureNote = "The mouse can't send that key: pick another";
			return true;
		}
		if (naming) {
			newModifiers = hidModifiers;
			newUsage = usage;
			capturing = false;
			captureNote = null;
			setFocused(nameBox);
			return true;
		}
		profile.setAction(picking, profile.caps().buttons().shortcut(), hidModifiers, usage);
		closePicker();
		return true;
	}

	// ---- Save, backup, done ------------------------------------------------------------------------------------------

	private void drawBottom(Painter p, Gfx g, Theme t, int x0, int y1, int x1) {
		int y = y1 - 22;
		boolean dirty = dirty();
		String msg = MouseService.message();
		int msgColor = MouseService.state() == MouseService.State.WORKING ? t.textSecondary : msg.contains("✔") ? t.good : t.textFaint;
		g.text(g.clip(dirty && MouseService.state() != MouseService.State.WORKING ? "Unsaved changes" : msg, x1 - x0 - 20), x0 + 10, y - 14,
				dirty ? t.warn : msgColor, false);
		int bx = x0 + 10;
		bx += p.button(bx, y, 0, "Back up now", t.text, false, ready(), MouseService::backupNow,
				"Saves " + profile.caps().everything() + (profile.caps().buttons() != null ? " (settings and buttons)" : "") + " to config/universal-tool/mouse-backups") + 4;
		p.button(bx, y, 0, "restore".equals(confirming) ? "Click again to restore" : "Restore last backup", t.accentDanger, false, ready(), () -> {
			if (confirm("restore")) MouseService.restoreLatest();
		}, "Writes the newest backup back into " + profile.caps().everything());
		int doneW = Math.max(50, g.width(t.chipLabel("Done")) + 12);
		int dx = x1 - 10 - doneW;
		p.button(dx, y, doneW, "leave".equals(confirming) ? "Discard?" : "Done", t.accentPrimary, !dirty, true, () -> {
			if (!dirty() || confirm("leave")) onClose();
		}, dirty ? "There are unsaved changes" : null);
		String saveLabel = "save".equals(confirming) ? "No left click! Save anyway" : "Save to mouse";
		int saveW = Math.max(90, g.width(t.chipLabel(saveLabel)) + 12);
		p.button(dx - 4 - saveW, y, saveW, saveLabel, t.accentPrimary, true, dirty && ready(), () -> {
			if (profile.caps().buttons() != null && !profile.hasLeftClick() && !confirm("save")) return;
			MouseService.save(editing, profile.copy());
		}, "Writes this profile to the mouse and reads it back to check");
		int undoW = g.width(t.chipLabel("Undo changes")) + 12;
		if (dirty) p.button(dx - 8 - saveW - undoW, y, undoW, "Undo changes", t.text, false, true, () -> loadedFrom = null, null);
	}

	private static void reportProblem() {
		Platform.openUri(MouseReport.problem(MouseService.mouseName(), MouseService.message(), versions()));
	}

	private static String versions() {
		return "Universal Tool " + UniversalTool.version() + ", Minecraft " + Platform.MC_VERSION;
	}

	/** The connected mouse's name, empty while there's none. */
	private static String mouseName() {
		String name = MouseService.mouseName();
		return name == null ? "" : name;
	}

	/** First click arms, a second within 4 s does it. */
	private boolean confirm(String what) {
		if (what.equals(confirming)) {
			confirming = null;
			return true;
		}
		confirming = what;
		confirmUntil = System.currentTimeMillis() + 4000;
		return false;
	}

	/** For the in-game test: tab 0–2 (buttons, performance, lighting), the Easy-Shift layer, a slot's picker open (-1 none), waiting for a key. */
	public void showForTest(int tabIndex, boolean shift, int pick, boolean capture) {
		tab = Tab.values()[tabIndex];
		shiftLayer = shift;
		picking = pick;
		capturing = capture;
	}

	/** For the in-game test: making a setup with this name and key; {@code save} presses "Save and use". */
	public void newSetupForTest(int slot, String name, int modifiers, int usage, boolean save) throws java.io.IOException {
		closePicker();
		picking = slot;
		naming = true;
		nameBox.setValue(name);
		newModifiers = modifiers;
		newUsage = usage;
		if (!save) return;
		setups.save(nameText, modifiers, usage);
		profile.setAction(slot, profile.caps().buttons().shortcut(), modifiers, usage);
		closePicker();
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (nameBox != null && nameBox.visible && nameBox.isMouseOver(x, y)) return false; // the text box takes it
		return button == 0 && hits.click(x, y);
	}

	@Override
	public void onClose() {
		Platform.setScreen(parent);
	}
}
