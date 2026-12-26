package at.tpollheimer.universaltool.tree;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import at.tpollheimer.universaltool.UniversalTool;
import at.tpollheimer.universaltool.compat.Gfx;
import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.config.ModConfig;
import at.tpollheimer.universaltool.record.RecordLog;
import at.tpollheimer.universaltool.record.Recorder;
import at.tpollheimer.universaltool.record.Waypointer;
import at.tpollheimer.universaltool.tree.TreeWatch.Pos;
import at.tpollheimer.universaltool.util.SkyBlock;

/**
 * Shows what {@link TreeWatch} counts: how much of the mangrove or fig is gone, what you left behind, and which tree to go back
 * to. It only shows text: it never moves your view and never clicks.
 */
public final class TreeHelper {
	/** A waypoint this close to where you hit the tree belongs to it. */
	private static final double WAYPOINT = 8;

	/** The note about a tree that isn't worth it goes away after this. */
	private static final long SKIP_MS = 3000;

	private static final TreeWatch WATCH = new TreeWatch();
	private static TreeWatch.Status status;
	private static Object world;
	private static Pos remindedOf;
	private static long remindedAt;
	private static boolean rang;
	private static String remindedName = "";
	private static boolean forTest;

	private TreeHelper() {
	}

	public static void toggle() {
		ModConfig cfg = ModConfig.get();
		cfg.treeHelper = !cfg.treeHelper;
		ModConfig.save();
		Platform.message(Component.literal("[Universal Tool] ").withStyle(ChatFormatting.DARK_AQUA)
				.append(Component.literal(cfg.treeHelper ? "Tree helper on. It watches the mangroves and figs you cut." : "Tree helper off.").withStyle(ChatFormatting.GRAY)));
	}

	/** In-game tests aren't on SkyBlock: with this it runs anywhere, whatever the setting. */
	public static void useForTest(boolean on) {
		forTest = on;
		reset();
	}

	public static TreeWatch.Status status() {
		return status;
	}

	private static boolean on() {
		return forTest || ModConfig.get().treeHelper;
	}

	private static void reset() {
		WATCH.clear();
		status = null;
		remindedOf = null;
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != world || !on()) {
			world = mc.level;
			reset();
		}
		if (!on() || mc.player == null) return;
		int[] aim = mc.options.keyAttack.isDown() && Platform.screen() == null ? Recorder.aim(mc) : null;
		WATCH.cutting(ms(), aim == null ? null : new Pos(aim[0], aim[1], aim[2]));
		status = WATCH.status(ms(), mc.player.getX(), mc.player.getZ());
		Pos back = status.back();
		// Out of sight nobody knows whether it still falls
		if (back != null && !mc.level.isLoaded(new BlockPos(back.x(), back.y(), back.z()))) {
			back = null;
			status = new TreeWatch.Status(status.percent(), status.next(), status.part(), status.partLogs(), null, 0, false);
		}
		if (back != null && !back.equals(remindedOf)) {
			remindedOf = back;
			remindedAt = ms();
			remindedName = waypoint(back);
			rang = false;
		}
		if (goBack() && !rang) {
			rang = true;
			if (ModConfig.get().treeSound) Platform.playSound("minecraft:block.note_block.bell", 1.2f, 1f);
		}
	}

	private static boolean goBack() {
		ModConfig cfg = ModConfig.get();
		return status.back() != null && cfg.treeGoBack && (status.worth() || !cfg.treeOnlyWorth);
	}

	public static void onMessage(Component message) {
		if (!on() || !forTest && !SkyBlock.isOn()) return;
		String text = message.getString();
		if (RecordLog.isTreeGift(text)) WATCH.gift(ms());
		for (RecordLog.Hit h : RecordLog.hits(text)) WATCH.hit(ms(), (int) Double.parseDouble(h.logs()), !h.penalty().equals("0"));
	}

	public static void onBlock(BlockPos pos, BlockState before, BlockState after) {
		if (!on() || before == after) return;
		boolean mangrove = isMangrove(before) || isMangrove(after);
		boolean was = mangrove ? isMangrove(before) : isFig(before), is = mangrove ? isMangrove(after) : isFig(after);
		if (was == is) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		Pos p = new Pos(pos.getX(), pos.getY(), pos.getZ());
		if (is) WATCH.grown(p);
		else WATCH.gone(ms(), p, mangrove, mc.player.getX(), mc.player.getZ(), q -> {
			BlockState s = mc.level.getBlockState(new BlockPos(q.x(), q.y(), q.z()));
			return mangrove ? isMangrove(s) : isFig(s);
		});
	}

	private static boolean isMangrove(BlockState state) {
		Block b = state.getBlock();
		return b == Blocks.MANGROVE_WOOD || b == Blocks.STRIPPED_MANGROVE_WOOD || b == Blocks.MANGROVE_LOG || b == Blocks.STRIPPED_MANGROVE_LOG;
	}

	/** Hypixel builds its figs from this one. */
	private static boolean isFig(BlockState state) {
		return state.getBlock() == Blocks.STRIPPED_SPRUCE_WOOD;
	}

	/** The name of the Waypointer waypoint at this tree, or "". */
	private static String waypoint(Pos p) {
		String name = "";
		double best = WAYPOINT;
		try {
			for (Waypointer.Route route : Waypointer.routes()) {
				for (Waypointer.Point w : route.points()) {
					double d = Math.hypot(w.x() - p.x(), w.z() - p.z());
					if (d >= best || w.name() == null || w.name().isBlank()) continue;
					best = d;
					name = w.name();
				}
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			UniversalTool.LOGGER.debug("Couldn't read Waypointer's route", e);
		}
		return name;
	}

	public static void render(Gfx g) {
		TreeWatch.Status s = status;
		if (s == null || !forTest && !SkyBlock.isOn()) return;
		ModConfig cfg = ModConfig.get();
		int x = Platform.guiWidth() / 2, y = Platform.guiHeight() / 2;
		if (s.percent() >= 0 && cfg.treePercent) {
			box(g, "Tree " + s.percent() + " %", x, y + 14, 1, 0xFFFFFFFF);
		}
		if (s.back() != null && cfg.treeGoBack && !goBack() && ms() - remindedAt < SKIP_MS) {
			box(g, (remindedName.isEmpty() ? "The last tree" : remindedName) + " still stands. Not worth it, go on", x, y + 28, 1, 0xFFAAAAAA);
		}
		if (goBack()) {
			box(g, "Go back" + (remindedName.isEmpty() ? "" : " to " + remindedName) + ": the tree still stands (" + s.backPercent() + " %)", x, y - 46, 1.5f, 0xFFFF5555);
		} else if (s.part() != null && cfg.treeLeftBehind) {
			box(g, s.part() + " not finished: " + s.partLogs() + (s.partLogs() == 1 ? " log" : " logs") + " left", x, y - 46, 1.5f, 0xFFFFB13D);
		} else if (s.next() && cfg.treeNext) {
			box(g, "Next tree", x, y - 46, 1.5f, 0xFF55FF55);
		}
	}

	/** Text on a dark box, centred at x. */
	private static void box(Gfx g, String text, int x, int y, float scale, int color) {
		int w = g.width(text);
		g.push();
		g.translate(x - w * scale / 2, y);
		g.scale(scale);
		g.fill(-3, -2, w + 3, g.lineHeight() + 1, 0x90000000);
		g.text(text, 0, 0, color, true);
		g.pop();
	}

	private static long ms() {
		return System.nanoTime() / 1_000_000;
	}
}
