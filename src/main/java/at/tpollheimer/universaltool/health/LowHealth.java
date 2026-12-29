package at.tpollheimer.universaltool.health;

import net.minecraft.client.Minecraft;

import at.tpollheimer.universaltool.compat.Gfx;
import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.config.ModConfig;

/**
 * A big warning when your health is below a percentage you choose. It reads the hearts, which also show the share of
 * your health on SkyBlock, and it only shows text: it never heals, moves or clicks.
 */
public final class LowHealth {
	private static final int RED = 0xFF3030;
	private static final long PREVIEW_MS = 3000;

	private static final HealthWatch WATCH = new HealthWatch();
	private static long previewUntil;

	private LowHealth() {
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		ModConfig cfg = ModConfig.get();
		if (!cfg.lowHealth || mc.player == null || mc.player.isCreative() || mc.player.isSpectator()) {
			WATCH.clear();
			return;
		}
		WATCH.update(ms(), mc.player.getHealth(), mc.player.getMaxHealth(), cfg.lowHealthPercent);
		if (WATCH.takeRing()) ring();
	}

	public static boolean showing() {
		return WATCH.low();
	}

	/** Shows it for 3 seconds, whatever your health is. */
	public static void preview() {
		previewUntil = ms() + PREVIEW_MS;
		ring();
	}

	private static void ring() {
		if (ModConfig.get().lowHealthSound) Platform.playSound("minecraft:block.note_block.pling", 0.6f, 1f);
	}

	public static void render(Gfx g) {
		boolean preview = ms() < previewUntil;
		if (!WATCH.low() && !preview) return;
		int w = Platform.guiWidth(), h = Platform.guiHeight();
		// Swells slowly, once a second: seen from the corner of the eye, but no flashing
		double swell = 0.5 + 0.5 * Math.sin(ms() % 1000 / 1000.0 * 2 * Math.PI);
		if (ModConfig.get().lowHealthEdges) {
			int edge = Math.max(12, h / 9), red = (int) (0x50 + 0x40 * swell) << 24 | RED;
			g.gradient(0, 0, w, edge, red, RED);
			g.gradient(0, h - edge, w, h, RED, red);
		}
		int percent = WATCH.low() ? WATCH.percent() : ModConfig.get().lowHealthPercent - 1;
		// Above the crosshair, clear of what you're aiming at and of the tree helper's line
		centred(g, "LOW HEALTH", w, h / 2 - 104, 4, 0xFF000000 | RED);
		centred(g, percent + " %", w, h / 2 - 68, 2, 0xFFFFFFFF);
	}

	private static void centred(Gfx g, String text, int w, int y, float scale, int color) {
		g.push();
		g.translate(w / 2f - g.width(text) * scale / 2, y);
		g.scale(scale);
		g.text(text, 0, 0, color, true);
		g.pop();
	}

	private static long ms() {
		return System.nanoTime() / 1_000_000;
	}
}
