package at.tpollheimer.universaltool.gametest;

import java.nio.file.Files;
import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;

import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.record.Recorder;
import at.tpollheimer.universaltool.record.Waypointer;

/** The recorder in the real game: clicks, a teleport, a log that goes away, and the way Waypointer hands over its route. */
@SuppressWarnings("UnstableApiUsage")
public class RecordTest implements FabricClientGameTest {
	/** Looks like Waypointer's entrypoint, so Fabric has to connect it to ours the same way. */
	public interface FakeEntrypoint {
		void onWaypointerApiReady(FakeApi api);
	}

	public interface FakeApi {
		List<Group> activeGroups();
	}

	public record Group(String name, List<Point> waypoints) {
	}

	public record Point(int x, int y, int z, String name) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		var entries = FabricLoader.getInstance().getEntrypointContainers("waypointer:api", FakeEntrypoint.class);
		check(entries.size() == 1, "our entrypoint for Waypointer isn't there");
		entries.get(0).getEntrypoint().onWaypointerApiReady(() -> List.of(new Group("Fig test", List.of(new Point(1, 2, 3, "first"), new Point(4, 5, 6, "second")))));
		check(Waypointer.available(), "Waypointer's API didn't arrive");

		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> !message.getString().contains("Tree Gift") && !message.getString().contains("✎"));
		context.runOnClient(mc -> Platform.setScreen(null));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			KeyMapping attack = context.computeOnClient(mc -> mc.options.keyAttack);
			KeyMapping use = context.computeOnClient(mc -> mc.options.keyUse);
			context.runOnClient(mc -> Recorder.start());
			context.waitTicks(10);
			world.getServer().runCommand("execute at @p run setblock ~3 ~1 ~ minecraft:stripped_spruce_wood");
			context.waitTicks(10);
			world.getServer().runCommand("execute at @p run setblock ~3 ~1 ~ minecraft:air");
			context.waitTicks(10);
			context.getInput().pressKey(attack);
			context.waitTicks(5);
			context.getInput().pressKey(use);
			context.waitTicks(10);
			context.takeScreenshot("recorder");
			// Another mod hides both, like a chat filter or a status bar mod does
			world.getServer().runCommand("tellraw @a {text:\"Fig Tree Gift\\nYou helped cut 100.0% and gained 4 rewards!\",hover_event:{action:\"show_text\",value:\"Fig Log x64\"}}");
			context.runOnClient(mc -> mc.getConnection().handleSystemChat(new ClientboundSystemChatPacket(Component.literal("100/100❤     321/400✎ Mana"), true)));
			context.waitTicks(5);
			world.getServer().runCommand("execute as @p at @s run tp @s ~20 ~5 ~");
			context.waitTicks(20);
			context.runOnClient(mc -> Recorder.stop(null));
			context.waitTicks(5);
			context.takeScreenshot("recorder-done");
			String text = context.computeOnClient(mc -> {
				try {
					return Files.readString(Recorder.lastFile());
				} catch (java.io.IOException e) {
					throw new RuntimeException(e);
				}
			});
			System.out.println("[RecordTest]\n" + text);
			for (String wanted : new String[] {"R,0,0,Fig test", "P,0,0,1,4,5,6,second", "\nT,", "\nI,", "\nW,", ",L,", ",R,", ",air,stripped_spruce_wood", ",stripped_spruce_wood,air", ",tree_gift", ",cut,100.0", ",rewards,4", ",Fig Log x64", ",321,400"}) {
				check(text.contains(wanted), "the recording has no \"" + wanted.strip() + "\"");
			}
			check(!text.contains(context.computeOnClient(mc -> mc.getUser().getName())), "the player's name is in the recording");

			// Leaving the world ends a recording that's still running
			context.runOnClient(mc -> Recorder.start());
			context.waitTicks(5);
		}
		context.waitTicks(5);
		check(!context.computeOnClient(mc -> Recorder.running()), "still recording after leaving the world");
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("Recorder test: " + what);
	}
}
