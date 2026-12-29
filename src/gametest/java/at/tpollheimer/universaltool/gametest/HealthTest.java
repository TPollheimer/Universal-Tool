package at.tpollheimer.universaltool.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.config.ModConfig;
import at.tpollheimer.universaltool.health.LowHealth;

/** The low health warning in the real game: hurt below the limit, healed again, and switched off. */
@SuppressWarnings("UnstableApiUsage")
public class HealthTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> Platform.setScreen(null));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("gamemode survival @a");
			// Twice the usual hearts, like on SkyBlock
			world.getServer().runCommand("attribute @p minecraft:max_health base set 40");
			world.getServer().runCommand("effect give @a minecraft:instant_health 1 10");
			context.waitTicks(10);
			check(context, false, "it warns at full health");
			world.getServer().runCommand("damage @p 24 minecraft:generic");
			context.waitTicks(20);
			check(context, false, "it warns at 40 % although the limit is 30 %");
			world.getServer().runCommand("damage @p 6 minecraft:generic");
			context.waitTicks(5);
			check(context, true, "it doesn't warn at 25 %");
			context.takeScreenshot("low-health");
			context.runOnClient(mc -> ModConfig.get().lowHealth = false);
			context.waitTicks(2);
			check(context, false, "it warns although it's off");
			context.runOnClient(mc -> ModConfig.get().lowHealth = true);
			context.waitTicks(2);
			check(context, true, "it doesn't come back when it's switched on");
			world.getServer().runCommand("effect give @a minecraft:instant_health 1 10");
			context.waitTicks(10);
			check(context, false, "it still warns after healing");
		}
	}

	private static void check(ClientGameTestContext context, boolean showing, String message) {
		if (context.computeOnClient(mc -> LowHealth.showing()) != showing) {
			throw new AssertionError(message + " (health " + context.computeOnClient(mc -> mc.player.getHealth() + " of " + mc.player.getMaxHealth()) + ")");
		}
	}
}
