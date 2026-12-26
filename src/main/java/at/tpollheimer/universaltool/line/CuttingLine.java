package at.tpollheimer.universaltool.line;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import at.tpollheimer.universaltool.UniversalTool;
import at.tpollheimer.universaltool.compat.Gfx;
import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.config.ModConfig;
import at.tpollheimer.universaltool.util.SkyBlock;

/**
 * Shows where to aim when you stand at a known spot of a tree: numbered points joined by a thin line. The points are
 * fixed and come from a file. It only draws: it never moves your view, never clicks, and doesn't react to what you cut.
 */
public final class CuttingLine {
	private static final int LINE = 0xA0FFFFFF, EDGE = 0x70000000, FIRST = 0xFF55FF55, POINT = 0xFFFFD34D;

	private static List<LineFile.Spot> spots;
	private static List<LineFile.Spot> forTest;

	private CuttingLine() {
	}

	private static Path ownFile() {
		return UniversalTool.configDir().resolve("cutting-lines.txt");
	}

	public static void toggle() {
		ModConfig cfg = ModConfig.get();
		cfg.cuttingLine = !cfg.cuttingLine;
		ModConfig.save();
		say(cfg.cuttingLine ? "Cutting line on. Stand at a spot it knows to see where to aim." : "Cutting line off.");
	}

	/** Reads the lines again: the player's own file if there is one, else the ones in the mod. */
	public static void reload() {
		boolean own = Files.exists(ownFile());
		LineFile.Result r = load();
		say(r.spots().size() + " spots from " + (own ? "your cutting-lines.txt" : "the mod")
				+ (r.problems().isEmpty() ? "." : ". Couldn't read " + String.join(", ", r.problems()) + "."));
	}

	private static LineFile.Result load() {
		LineFile.Result r;
		try {
			r = LineFile.read(Files.exists(ownFile()) ? Files.readString(ownFile()) : bundled());
		} catch (IOException e) {
			UniversalTool.LOGGER.warn("Couldn't read the cutting lines", e);
			r = new LineFile.Result(List.of(), List.of("the file"));
		}
		spots = r.spots();
		return r;
	}

	private static String bundled() throws IOException {
		try (InputStream in = CuttingLine.class.getResourceAsStream("/assets/universal-tool/cutting-lines.txt")) {
			if (in == null) throw new IOException("cutting-lines.txt is missing in the mod");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	/** In-game tests aren't on SkyBlock: these spots show anywhere, whatever the setting. Null for normal. */
	public static void useForTest(List<LineFile.Spot> list) {
		forTest = list;
	}

	public static void render(Gfx g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || forTest == null && (!ModConfig.get().cuttingLine || !SkyBlock.isOn())) return;
		if (spots == null) load();
		Vec3 me = mc.player.position();
		LineFile.Spot spot = LineFile.at(forTest == null ? spots : forTest, me.x, me.y, me.z);
		if (spot == null) return;

		Camera camera = mc.gameRenderer.mainCamera();
		Matrix4f view = camera.getViewRotationProjectionMatrix(new Matrix4f());
		List<LineFile.Point> aims = spot.aims();
		for (int i = 1; i < aims.size(); i++) {
			float[] a = seen(view, camera.position(), aims.get(i - 1)), b = seen(view, camera.position(), aims.get(i));
			if (LineFile.cutBehind(a, b)) line(g, screen(a), screen(b));
		}
		for (int i = aims.size() - 1; i >= 0; i--) {
			float[] p = seen(view, camera.position(), aims.get(i));
			if (p[3] < 0.05f) continue;
			float[] s = screen(p);
			int x = Math.round(s[0]), y = Math.round(s[1]), color = i == 0 ? FIRST : POINT;
			g.fill(x - 2, y - 2, x + 2, y + 2, 0xC0000000);
			g.fill(x - 1, y - 1, x + 1, y + 1, color);
			g.text(Integer.toString(i + 1), x + 4, y - 9, color, true);
		}
	}

	/** Where a point in the world is on the screen (x, y in GUI pixels), or null if it's behind you. */
	public static float[] onScreen(double x, double y, double z) {
		Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
		float[] p = seen(camera.getViewRotationProjectionMatrix(new Matrix4f()), camera.position(), new LineFile.Point(x, y, z));
		return p[3] < 0.05f ? null : screen(p);
	}

	private static float[] seen(Matrix4f view, Vec3 eye, LineFile.Point p) {
		Vector4f v = view.transform(new Vector4f((float) (p.x() - eye.x), (float) (p.y() - eye.y), (float) (p.z() - eye.z), 1));
		return new float[] {v.x, v.y, v.z, v.w};
	}

	private static float[] screen(float[] p) {
		var window = Minecraft.getInstance().getWindow();
		return new float[] {(p[0] / p[3] + 1) / 2 * window.getGuiScaledWidth(), (1 - p[1] / p[3]) / 2 * window.getGuiScaledHeight()};
	}

	/** A line one GUI pixel wide with a dark edge, at any angle. */
	private static void line(Gfx g, float[] a, float[] b) {
		float dx = b[0] - a[0], dy = b[1] - a[1];
		int length = Math.round(Math.min(10_000, (float) Math.hypot(dx, dy)) * 2);
		g.push();
		g.translate(a[0], a[1]);
		g.rotateDegrees((float) Math.toDegrees(Math.atan2(dy, dx)));
		g.scale(0.5f);
		g.fill(0, -2, length, 2, EDGE);
		g.fill(0, -1, length, 1, LINE);
		g.pop();
	}

	private static void say(String text) {
		Platform.message(Component.literal("[Universal Tool] ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal(text).withStyle(ChatFormatting.GRAY)));
	}
}
