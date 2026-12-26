package at.tpollheimer.universaltool.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.config.ModConfig;
import at.tpollheimer.universaltool.tree.TreeHelper;
import at.tpollheimer.universaltool.tree.TreeWatch;

/** The tree helper in the real game: hits from the chat, logs that go away, and leaving a tree that still stands. */
@SuppressWarnings("UnstableApiUsage")
public class TreeTest implements FabricClientGameTest {
	private static final String HIT = "{text:\"Sweep: 845.52 -> 18.0 logs\"}", HALF = "{text:\"Sweep: 845.52, 18.0 logs (-50%) -> 9.0 logs\"}";

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			Platform.setScreen(null);
			TreeHelper.useForTest(true);
			ModConfig.get().treePercent = true;
		});
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			// 25 + 25 logs of roots, a trunk of 8, 25 + 25 logs of top
			run(world, "gamemode creative @a", "fill -4 99 -4 4 99 14 minecraft:stone", "fill -2 100 6 2 101 10 minecraft:mangrove_wood",
					"fill 0 102 8 0 109 8 minecraft:mangrove_wood", "fill -2 110 6 2 111 10 minecraft:mangrove_wood", "tp @a 0.5 100 0.5 0 -20");
			context.waitTicks(20);
			world.getConnection().waitForChunksRender();
			check(context.computeOnClient(mc -> TreeHelper.status()).percent() == -1, "it counts before the first hit");

			hit(context, world, HIT, "setblock 0 111 8 minecraft:air");
			run(world, "fill -2 111 6 2 111 10 minecraft:air");
			context.waitTicks(5);
			TreeWatch.Status s = context.computeOnClient(mc -> TreeHelper.status());
			check(s.percent() == 27, "25 of 108 logs are gone, Hypixel would say 27 %, it says " + s.percent() + " %");
			context.takeScreenshot("tree-counter");

			hit(context, world, HALF, "setblock 0 105 8 minecraft:air");
			context.waitTicks(20);
			s = context.computeOnClient(mc -> TreeHelper.status());
			check("Top".equals(s.part()) && s.partLogs() == 25, "it doesn't say that 25 logs of the top are left: " + s);
			context.takeScreenshot("tree-top-left");

			run(world, "fill -2 110 6 2 110 10 minecraft:air", "fill 0 102 8 0 109 8 minecraft:air", "fill -2 101 6 2 101 8 minecraft:air", "tp @a 40.5 100 0.5 0 -20");
			context.waitTicks(30);
			s = context.computeOnClient(mc -> TreeHelper.status());
			// 108 logs, more than 30 blocks away
			check(s.back() != null && !s.worth(), "it doesn't say that the tree isn't worth going back: " + s);
			context.takeScreenshot("tree-not-worth-it");
			context.runOnClient(mc -> ModConfig.get().treeOnlyWorth = false);
			context.waitTicks(2);
			context.takeScreenshot("tree-go-back");
			context.runOnClient(mc -> ModConfig.get().treeOnlyWorth = true);

			// Eight hits all over the tree, 18 logs each: enough, although most of the tree still stands
			run(world, "fill -44 99 -4 -36 99 14 minecraft:stone", "fill -42 100 6 -38 101 10 minecraft:mangrove_wood", "fill -40 102 8 -40 109 8 minecraft:mangrove_wood", "fill -42 110 6 -38 111 10 minecraft:mangrove_wood", "tp @a -39.5 100 0.5 0 -20");
			context.waitTicks(20);
			world.getConnection().waitForChunksRender();
			for (String log : new String[] {"-42 111 6", "-38 111 10", "-42 110 10", "-38 110 6", "-40 105 8", "-42 101 6", "-38 101 10", "-42 100 10"}) {
				hit(context, world, HIT, "setblock " + log + " minecraft:air");
			}
			s = context.computeOnClient(mc -> TreeHelper.status());
			check(s.next() && s.percent() < 20, "it doesn't say that the hits are enough: " + s);
			context.takeScreenshot("tree-next");

			// A fig: the trunk comes first. One log of it is left, and a branch counts half
			run(world, "tp @a 80.5 120 0.5 0 -20");
			context.waitTicks(20);
			run(world, "fill 78 99 -4 82 99 14 minecraft:stone", "fill 80 100 8 80 109 8 minecraft:stripped_spruce_wood", "fill 78 110 6 82 111 10 minecraft:stripped_spruce_wood", "tp @a 80.5 100 0.5 0 -20");
			context.waitTicks(20);
			world.getConnection().waitForChunksRender();
			hit(context, world, HIT, "setblock 80 104 8 minecraft:air");
			run(world, "fill 80 100 8 80 102 8 minecraft:air", "fill 80 105 8 80 109 8 minecraft:air");
			context.waitTicks(20);
			hit(context, world, HALF, "setblock 82 111 6 minecraft:air");
			context.waitTicks(3);
			s = context.computeOnClient(mc -> TreeHelper.status());
			check("Trunk".equals(s.part()) && s.partLogs() == 1, "it doesn't say that one log of the fig's trunk is left: " + s);
			context.takeScreenshot("tree-fig");
			context.runOnClient(mc -> {
				TreeHelper.useForTest(false);
				ModConfig.get().treePercent = false;
			});
		}
	}

	private static void hit(ClientGameTestContext context, TestSingleplayerContext world, String message, String log) {
		run(world, "tellraw @a " + message, log);
		context.waitTicks(2);
	}

	private static void run(TestSingleplayerContext world, String... commands) {
		for (String c : commands) world.getServer().runCommand(c);
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("Tree helper test: " + what);
	}
}
