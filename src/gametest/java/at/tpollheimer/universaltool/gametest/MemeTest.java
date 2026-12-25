package at.tpollheimer.universaltool.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.config.ModConfig;
import at.tpollheimer.universaltool.meme.GemstoneMeme;

/** The gemstone cat and the drop montage in the real game, with made-up clips instead of anyone's own files. */
@SuppressWarnings("UnstableApiUsage")
public class MemeTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.guiScale().set(3));
		context.getInput().resizeWindow(1920, 1080);
		// Sounds from a resource pack made for Greenhouse Tool (this test brings one) still count, without that mod
		context.runOnClient(mc -> {
			if (!Platform.hasSound("greenhouse_tool:meme.airhorn")) throw new AssertionError("greenhouse_tool:meme.airhorn from the pack isn't found");
			if (Platform.hasSound("greenhouse_tool:meme.nothing")) throw new AssertionError("a sound that isn't there was found");
			if (GemstoneMeme.elsewhere()) throw new AssertionError("Greenhouse Tool isn't installed here");
			if (!ModConfig.get().importedMemeFiles || !ModConfig.get().importedMemeSettings) throw new AssertionError("the first start should be over");
		});
		context.runOnClient(mc -> Platform.setScreen(null));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			// Meme: the cat mining a gemstone, then the Glossy montage (muted in the test)
			context.runOnClient(mc -> {
				ModConfig.get().memeSound = false;
				GemstoneMeme.onGemBroken(net.minecraft.world.item.Items.STAINED_GLASS.red());
			});
			context.waitTicks(10);
			context.takeScreenshot("meme-cat");
			context.runOnClient(mc -> {
				GemstoneMeme.onGemBroken(net.minecraft.world.item.Items.STAINED_GLASS.purple());
				GemstoneMeme.onGlossy();
			});
			context.waitTicks(20);
			context.takeScreenshot("meme-glossy");
			context.waitTicks(25);
			context.takeScreenshot("meme-glossy-2");
			boolean hidden = context.computeOnClient(mc -> GemstoneMeme.hidesHud());
			if (!hidden) throw new AssertionError("The montage should hide the other HUDs");
			context.waitTicks(140);

			// A dye drop starts the same montage, with the dye's name and item
			context.runOnClient(mc -> GemstoneMeme.onDye("Wild Strawberry Dye", net.minecraft.world.item.ItemStack.EMPTY));
			context.waitTicks(30);
			context.takeScreenshot("meme-dye");
			context.waitTicks(190);
			boolean back = context.computeOnClient(mc -> !GemstoneMeme.hidesHud());
			if (!back) throw new AssertionError("The HUD should be back after the montage");

			// Your own clips: made-up test strips (coloured blocks) for the cat, a chaos clip and the ending
			context.runOnClient(mc -> {
				try {
					java.nio.file.Path dir = GemstoneMeme.folder();
					writeClip(dir, "cat", 0xFFFF8800, 40, 60, 2000);
					writeClip(dir.resolve("chaos"), "test", 0xFF00CCFF, 48, 27, 1000);
					writeClip(dir, "ending", 0xFFFF00CC, 64, 36, 10000);
					// full-screen overlays: a frame around the edges that runs all the time, and one in the sequence
					writeOverlay(dir.resolve("overlay"), "a_loop", 0xFFFFEE00, ",\"loop\":true");
					writeOverlay(dir.resolve("overlay"), "b_turn", 0xFFFF3300, "");
				} catch (java.io.IOException e) {
					throw new RuntimeException(e);
				}
				GemstoneMeme.loadFiles();
				GemstoneMeme.onGemBroken(net.minecraft.world.item.Items.STAINED_GLASS.lime());
			});
			context.waitTicks(10);
			context.takeScreenshot("meme-own-cat");
			context.runOnClient(mc -> GemstoneMeme.onGlossy());
			context.waitTicks(30);
			context.takeScreenshot("meme-own-chaos");
			// The chaos takes 10 s of real time; the test machine runs slowly, so wait for the ending itself
			context.waitFor(mc -> GemstoneMeme.phase() == GemstoneMeme.Phase.ENDING, 20 * 120);
			context.waitTicks(5);
			context.takeScreenshot("meme-own-ending");
			context.runOnClient(mc -> {
				try {
					java.nio.file.Path dir = GemstoneMeme.folder();
					for (String f : new String[] {"cat.png", "cat.json", "ending.png", "ending.json", "chaos/test.png", "chaos/test.json", "overlay/a_loop.png", "overlay/a_loop.json", "overlay/b_turn.png", "overlay/b_turn.json"}) java.nio.file.Files.deleteIfExists(dir.resolve(f));
				} catch (java.io.IOException e) {
					throw new RuntimeException(e);
				}
				GemstoneMeme.loadFiles();
			});
			context.waitTicks(60);
		}
	}

	private static void writeClip(java.nio.file.Path dir, String name, int argb, int w, int h, int ms) throws java.io.IOException {
		writeClip(dir, name, argb, w, h, ms, "");
	}

	private static void writeClip(java.nio.file.Path dir, String name, int argb, int w, int h, int ms, String extraJson) throws java.io.IOException {
		java.nio.file.Files.createDirectories(dir);
		int frames = 6;
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w * frames, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		for (int f = 0; f < frames; f++) {
			int inset = (frames - 1 - f) * Math.min(w, h) / (frames * 3);
			for (int y = inset; y < h - inset; y++) {
				for (int x = inset; x < w - inset; x++) {
					boolean edge = y == inset || x == inset || y == h - inset - 1 || x == w - inset - 1;
					img.setRGB(f * w + x, y, edge ? 0xFF000000 : argb);
				}
			}
		}
		javax.imageio.ImageIO.write(img, "png", dir.resolve(name + ".png").toFile());
		java.nio.file.Files.writeString(dir.resolve(name + ".json"), "{\"frames\":" + frames + ",\"fps\":" + (frames * 1000 / ms) + ",\"width\":" + w + ",\"height\":" + h + extraJson + "}");
	}

	/** A 64x36 overlay: transparent in the middle, a coloured frame at the edges (like the green-screen packs). */
	private static void writeOverlay(java.nio.file.Path dir, String name, int argb, String extraJson) throws java.io.IOException {
		java.nio.file.Files.createDirectories(dir);
		int w = 64, h = 36, frames = 4;
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w * frames, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		for (int f = 0; f < frames; f++) {
			int band = 2 + f;
			for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
				if (x < band || y < band || x >= w - band || y >= h - band) img.setRGB(f * w + x, y, argb);
			}
		}
		javax.imageio.ImageIO.write(img, "png", dir.resolve(name + ".png").toFile());
		java.nio.file.Files.writeString(dir.resolve(name + ".json"), "{\"frames\":4,\"fps\":8,\"width\":64,\"height\":36" + extraJson + "}");
	}
}
