package at.tpollheimer.universaltool.record;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import at.tpollheimer.universaltool.UniversalTool;
import at.tpollheimer.universaltool.compat.Gfx;
import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.util.SkyBlock;
import at.tpollheimer.universaltool.zoom.EtherwarpZoom;

/**
 * Writes down how you play a route, to look at afterwards: where you stand and look, clicks, warps, logs that disappear
 * and Waypointer's route. It only watches: nothing you do is changed and nothing is sent anywhere; the file stays in
 * {@code config/universal-tool/recordings}.
 */
public final class Recorder {
	/** How far etherwarp reaches at most. */
	private static final double REACH = 61;
	/** Logs farther away than this are other players' trees. */
	private static final double LOG_DISTANCE = 48;

	private static RecordLog log;
	private static Path file;
	private static long start;
	private static Object world;
	private static String item;

	private Recorder() {
	}

	public static boolean running() {
		return log != null;
	}

	/** Where the last recording went, or null. */
	public static Path lastFile() {
		return file;
	}

	public static Path folder() {
		return UniversalTool.configDir().resolve("recordings");
	}

	public static void openFolder() {
		try {
			Files.createDirectories(folder());
		} catch (IOException e) {
			UniversalTool.LOGGER.warn("Couldn't create the recordings folder", e);
		}
		Platform.openUri(folder().toUri().toString());
	}

	public static void toggle() {
		if (running()) stop(null);
		else start();
	}

	public static void start() {
		Minecraft mc = Minecraft.getInstance();
		if (running() || mc.player == null || mc.level == null) return;
		try {
			Files.createDirectories(folder());
			file = folder().resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".csv");
			log = new RecordLog(Files.newBufferedWriter(file), "mod " + UniversalTool.version() + ", Minecraft " + Platform.MC_VERSION);
			start = System.nanoTime();
			world = mc.level;
			item = null;
		} catch (IOException e) {
			failed(e);
			return;
		}
		int points = 0;
		try {
			int r = 0;
			for (Waypointer.Route route : Waypointer.routes()) {
				log.route(0, r, route.name());
				int i = 0;
				for (Waypointer.Point p : route.points()) log.waypoint(0, r, i++, p.x(), p.y(), p.z(), p.name());
				points += i;
				r++;
			}
		} catch (IOException e) {
			failed(e);
			return;
		} catch (ReflectiveOperationException | RuntimeException e) {
			// Another version of Waypointer: record without its route
			UniversalTool.LOGGER.warn("Couldn't read Waypointer's route", e);
		}
		say("Recording" + (points > 0 ? ", with " + points + " waypoints from Waypointer" : "") + ". Stop it with /ut record. It stops by itself after 10 minutes.");
	}

	/** @param why shown in front of the summary, or null */
	public static void stop(String why) {
		if (!running()) return;
		RecordLog done = log;
		log = null;
		world = null;
		try {
			done.close();
			say((why == null ? "Recorded " : why + " Recorded ") + done.summary(ms()) + ". File: recordings/" + file.getFileName() + " (/ut record folder)");
		} catch (IOException e) {
			failed(e);
		}
	}

	public static void tick() {
		if (!running()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level != world) {
			stop("You changed worlds.");
			return;
		}
		long ms = ms();
		if (ms > RecordLog.MAX_MS) {
			stop("10 minutes are over.");
			return;
		}
		try {
			ItemStack held = mc.player.getMainHandItem();
			int slot = mc.player.getInventory().getSelectedSlot();
			String now = slot + " " + itemId(held);
			if (!now.equals(item)) {
				item = now;
				log.item(ms, slot, itemId(held));
			}
			Vec3 pos = mc.player.position();
			log.state(ms, pos.x, pos.y, pos.z, mc.player.getYRot(), mc.player.getXRot(), keys(mc.options), aim(mc));
		} catch (IOException e) {
			failed(e);
		}
	}

	public static void onClick(boolean left) {
		Minecraft mc = Minecraft.getInstance();
		if (!running() || mc.player == null) return;
		try {
			boolean ether = !left && mc.player.isShiftKeyDown() && EtherwarpZoom.isEtherwarpItem(mc.player.getMainHandItem());
			log.click(ms(), left, mc.player.getYRot(), mc.player.getXRot(), ether);
		} catch (IOException e) {
			failed(e);
		}
	}

	public static void onBlock(BlockPos pos, BlockState before, BlockState after) {
		Minecraft mc = Minecraft.getInstance();
		if (!running() || mc.player == null || before == after) return;
		String b = blockId(before), a = blockId(after);
		if (b.equals(a) || !RecordLog.isLog(b) && !RecordLog.isLog(a)) return;
		if (Vec3.atCenterOf(pos).distanceToSqr(mc.player.position()) > LOG_DISTANCE * LOG_DISTANCE) return;
		try {
			log.block(ms(), pos.getX(), pos.getY(), pos.getZ(), b, a);
		} catch (IOException e) {
			failed(e);
		}
	}

	public static void onMessage(Component message) {
		if (!running()) return;
		try {
			log.message(ms(), message.getString(), () -> hover(message));
		} catch (IOException e) {
			failed(e);
		}
	}

	/** The texts that show when you point at the message, one after the other. */
	private static String hover(Component message) {
		Set<String> texts = new LinkedHashSet<>();
		message.visit((style, part) -> {
			if (style.getHoverEvent() instanceof HoverEvent.ShowText show) texts.add(show.value().getString());
			return Optional.empty();
		}, Style.EMPTY);
		return String.join("\n", texts);
	}

	/** A small sign that it's running. */
	public static void render(Gfx g) {
		if (!running()) return;
		String s = "● REC " + RecordLog.clock(ms());
		g.fill(3, 3, 9 + g.width(s), 15, 0x90000000);
		g.text(s, 6, 5, 0xFFFF5555, false);
	}

	private static long ms() {
		return (System.nanoTime() - start) / 1_000_000;
	}

	/** The block you look at, however far, or null. */
	public static int[] aim(Minecraft mc) {
		Vec3 eye = mc.player.getEyePosition();
		BlockHitResult hit = mc.level.clip(new ClipContext(eye, eye.add(mc.player.getViewVector(1f).scale(REACH)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
		if (hit.getType() == HitResult.Type.MISS) return null;
		BlockPos p = hit.getBlockPos();
		return new int[] {p.getX(), p.getY(), p.getZ()};
	}

	private static String keys(Options o) {
		StringBuilder s = new StringBuilder();
		if (o.keyUp.isDown()) s.append('W');
		if (o.keyLeft.isDown()) s.append('A');
		if (o.keyDown.isDown()) s.append('S');
		if (o.keyRight.isDown()) s.append('D');
		if (o.keyJump.isDown()) s.append('J');
		if (o.keyShift.isDown()) s.append('K');
		if (o.keySprint.isDown()) s.append('P');
		if (o.keyAttack.isDown()) s.append('L');
		if (o.keyUse.isDown()) s.append('R');
		if (Platform.screen() != null) s.append('M');
		return s.toString();
	}

	private static String itemId(ItemStack stack) {
		String id = SkyBlock.itemId(stack);
		return id.isEmpty() ? BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath() : id;
	}

	private static String blockId(BlockState state) {
		return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
	}

	private static void failed(IOException e) {
		log = null;
		world = null;
		UniversalTool.LOGGER.warn("Recording stopped", e);
		say("The recording couldn't be saved: " + e.getMessage());
	}

	private static void say(String text) {
		Platform.message(Component.literal("[Universal Tool] ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal(text).withStyle(ChatFormatting.GRAY)));
	}
}
