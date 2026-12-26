package at.tpollheimer.universaltool.gametest;

import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.phys.Vec3;

import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.line.CuttingLine;
import at.tpollheimer.universaltool.line.LineFile;

/** The cutting line in the real game: a point you look at has to be under the crosshair. */
@SuppressWarnings("UnstableApiUsage")
public class LineTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> Platform.setScreen(null));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			for (String c : new String[] {"gamemode creative @a", "fill 0 100 -2 0 100 0 minecraft:oak_log", "fill 0 100 -6 0 106 -6 minecraft:stripped_spruce_wood",
					"fill -4 103 -5 -1 103 -5 minecraft:stripped_spruce_wood", "fill 1 104 -5 4 104 -5 minecraft:stripped_spruce_wood", "tp @a 0.5 101 0.5 180 0"}) world.getServer().runCommand(c);
			context.waitTicks(20);
			world.getConnection().waitForChunksRender();
			context.runOnClient(mc -> CuttingLine.useForTest(List.of(new LineFile.Spot(new LineFile.Point(0.5, 101, 0.5), "test",
					List.of(new LineFile.Point(0.5, 101.5, -5), new LineFile.Point(0.5, 105.5, -5), new LineFile.Point(-2.5, 103.5, -4), new LineFile.Point(3.5, 104.5, -4), new LineFile.Point(6, 102, 6))))));
			context.waitTicks(5);
			context.takeScreenshot("cutting-line");
			for (float[] look : new float[][] {{180, 0}, {150, -30}, {200, 20}}) {
				context.runOnClient(mc -> {
					mc.player.setYRot(look[0]);
					mc.player.setXRot(look[1]);
				});
				context.waitTicks(5);
				context.runOnClient(mc -> {
					Vec3 eye = mc.player.getEyePosition(), to = mc.player.getViewVector(1f), at = eye.add(to.scale(5));
					float w = mc.getWindow().getGuiScaledWidth() / 2f, h = mc.getWindow().getGuiScaledHeight() / 2f;
					float[] s = CuttingLine.onScreen(at.x, at.y, at.z);
					check(s != null && Math.abs(s[0] - w) < 2 && Math.abs(s[1] - h) < 2, "what you look at isn't under the crosshair: " + (s == null ? "behind" : s[0] + ", " + s[1]) + " instead of " + w + ", " + h);
					float[] up = CuttingLine.onScreen(at.x, at.y + 1, at.z);
					check(up != null && up[1] < s[1] - 10, "a higher point isn't higher on the screen");
					Vec3 back = eye.subtract(to.scale(5));
					check(CuttingLine.onScreen(back.x, back.y, back.z) == null, "a point behind you is on the screen");
				});
			}
			context.takeScreenshot("cutting-line-turned");
			context.runOnClient(mc -> CuttingLine.useForTest(null));
		}
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("Cutting line test: " + what);
	}
}
