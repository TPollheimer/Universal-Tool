package at.tpollheimer.universaltool.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import at.tpollheimer.universaltool.mouse.FakeAimo;
import at.tpollheimer.universaltool.mouse.MouseFinder;
import at.tpollheimer.universaltool.mouse.MouseService;
import at.tpollheimer.universaltool.theme.Theme;
import at.tpollheimer.universaltool.theme.Themes;
import at.tpollheimer.universaltool.ui.AccountsScreen;
import at.tpollheimer.universaltool.ui.MouseScreen;
import at.tpollheimer.universaltool.ui.SettingsScreen;

/**
 * Starts the real game, opens every screen (the account screen and settings in every theme, the mouse screen with a
 * stand-in mouse) and saves screenshots (build/run/clientGameTest/screenshots). Fails if a screen throws.
 */
@SuppressWarnings("UnstableApiUsage")
public class ScreenshotTest implements FabricClientGameTest {
	private static final String[] PAGES = {"General", "All mods", "Mouse", "Low health", "Etherwarp zoom", "Route recorder", "Accounts", "Memes", "Greenhouse"};

	@Override
	public void runTest(ClientGameTestContext context) {
		// The icon that launchers and Mod Menu show
		var mod = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("universal-tool").orElseThrow();
		if (mod.getMetadata().getIconPath(128).flatMap(mod::findPath).isEmpty()) throw new AssertionError("The mod's icon is missing");
		context.runOnClient(mc -> mc.options.guiScale().set(3));
		context.getInput().resizeWindow(1920, 1080);
		context.waitTicks(10);

		// Title screen with the Accounts button, and the account screen in every theme
		context.waitTicks(5);
		context.takeScreenshot("title");
		for (Theme theme : Themes.all()) {
			String id = theme.id;
			context.runOnClient(mc -> Themes.select(id));
			context.setScreen(() -> new AccountsScreen(null));
			context.getInput().setCursorPos(2, 1078); // off the UI so no tooltip shows
			context.waitTicks(3);
			context.takeScreenshot("accounts-" + id);
		}
		context.setScreen(() -> null);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			// Settings: every page in the default theme, the first page in every theme
			context.runOnClient(mc -> Themes.select("glass"));
			for (String page : PAGES) {
				context.setScreen(() -> new SettingsScreen(null, page));
				context.getInput().setCursorPos(2, 1078);
				context.waitTicks(3);
				context.takeScreenshot("settings-" + page.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
			}
			for (Theme theme : Themes.all()) {
				String id = theme.id;
				context.runOnClient(mc -> Themes.select(id));
				context.setScreen(() -> new SettingsScreen(null, "General"));
				context.getInput().setCursorPos(2, 1078);
				context.waitTicks(3);
				context.takeScreenshot("settings-theme-" + id);
			}
			context.runOnClient(mc -> Themes.select("glass"));

			// The mouse screen, with a stand-in Kone Aimo
			context.runOnClient(mc -> MouseService.useForTest(FakeAimo::new));
			var mouse = context.computeOnClient(mc -> new MouseScreen(null));
			context.setScreen(() -> mouse);
			context.getInput().setCursorPos(2, 1078);
			for (int i = 0; i < 40 && context.computeOnClient(mc -> MouseService.state()) != MouseService.State.READY; i++) context.waitTicks(2);
			String[] names = {"mouse-buttons", "mouse-performance", "mouse-lighting"};
			for (int tab = 0; tab < 3; tab++) {
				final int tb = tab;
				context.runOnClient(mc -> mouse.showForTest(tb, false, -1, false));
				context.waitTicks(2);
				context.takeScreenshot(names[tab]);
			}
			context.runOnClient(mc -> mouse.showForTest(0, true, 19, false));
			context.waitTicks(2);
			context.takeScreenshot("mouse-buttons-picker");
			context.runOnClient(mc -> mouse.showForTest(0, true, 19, true));
			context.waitTicks(2);
			context.takeScreenshot("mouse-buttons-key");
			// Your own setups: naming one, then two of them in the picker and on the buttons
			context.runOnClient(mc -> mouse.showForTest(0, false, -1, false));
			context.runOnClient(mc -> newSetup(mouse, 7, "Pets", 1, 0x13, true));
			context.runOnClient(mc -> newSetup(mouse, 8, "Wardrobe", 0, 0x3E, false));
			context.waitTicks(2);
			context.takeScreenshot("mouse-setup-new");
			context.runOnClient(mc -> newSetup(mouse, 8, "Wardrobe", 0, 0x3E, true));
			context.waitTicks(2);
			context.takeScreenshot("mouse-setups");
			context.runOnClient(mc -> mouse.showForTest(0, false, 8, false));
			context.waitTicks(2);
			context.takeScreenshot("mouse-setups-picker");
			// Disconnected: the list of mice, and it notices a new one by itself
			var plugged = new java.util.concurrent.CopyOnWriteArrayList<MouseFinder.Found>();
			plugged.add(new MouseFinder.Found("ROCCAT Kone Aimo 16K", 0x1E7D, 0x2E2C, java.util.List.of()));
			context.runOnClient(mc -> {
				MouseService.foundForTest(() -> java.util.List.copyOf(plugged));
				MouseService.disconnect();
			});
			context.setScreen(() -> new MouseScreen(null));
			context.waitFor(mc -> MouseService.state() == MouseService.State.CHOOSE, 200);
			plugged.add(new MouseFinder.Found("Turtle Beach Kone II Air", 0x1E7D, 0x2C00, java.util.List.of()));
			context.waitFor(mc -> MouseService.found().size() == 2, 20 * 60);
			context.waitTicks(2);
			context.takeScreenshot("mouse-choose");
			context.runOnClient(mc -> MouseService.foundForTest(null));
			// No permission yet
			context.runOnClient(mc -> {
				MouseService.useForTest(() -> null);
				MouseService.connect();
			});
			context.setScreen(() -> new MouseScreen(null));
			context.waitTicks(6);
			context.takeScreenshot("mouse-permission");
			// An unsupported mouse: named, with its read-only details
			context.runOnClient(mc -> MouseService.unsupportedForTest(new MouseFinder.Found("Turtle Beach Kone II Air", 0x1E7D, 0x2C00,
					java.util.List.of(new MouseFinder.Interface("/dev/hidraw3", 2, "usage pages: 0x0001, 0xff00\nfeature 0x00: 64 bytes\ninput 0x01: 8 bytes\n", "0600ff0901")))));
			context.setScreen(() -> new MouseScreen(null));
			context.waitTicks(6);
			context.takeScreenshot("mouse-unsupported");
			// Windows: marked as untested
			context.runOnClient(mc -> at.tpollheimer.universaltool.mouse.Os.useForTest(at.tpollheimer.universaltool.mouse.Os.WINDOWS));
			context.waitTicks(2);
			context.takeScreenshot("mouse-untested-system");
			context.runOnClient(mc -> at.tpollheimer.universaltool.mouse.Os.useForTest(null));
			// No mouse at all (the test machine has none)
			context.runOnClient(mc -> {
				MouseService.unsupportedForTest(null);
				MouseService.useDriverForTest(null);
			});
			context.setScreen(() -> new MouseScreen(null));
			context.waitTicks(6);
			context.takeScreenshot("mouse-not-found");
			// A simpler mouse: every tab asked for, but only what it has may be drawn (anything else throws)
			context.runOnClient(mc -> {
				MouseService.unsupportedForTest(null);
				MouseService.useDriverForTest(SmallMouse::new);
			});
			var small = context.computeOnClient(mc -> new MouseScreen(null));
			context.setScreen(() -> small);
			for (int i = 0; i < 40 && context.computeOnClient(mc -> MouseService.state()) != MouseService.State.READY; i++) context.waitTicks(2);
			if (context.computeOnClient(mc -> MouseService.state()) != MouseService.State.READY) throw new AssertionError("The simple mouse didn't connect");
			for (int tab = 0; tab < 3; tab++) {
				final int tb = tab;
				context.runOnClient(mc -> small.showForTest(tb, true, tb == 0 ? 1 : -1, false));
				context.waitTicks(2);
			}
			context.takeScreenshot("mouse-simple");
			context.runOnClient(mc -> {
				MouseService.unsupportedForTest(null);
				MouseService.useForTest(null);
			});
			context.setScreen(() -> null);
		}
	}

	private static void newSetup(MouseScreen mouse, int slot, String name, int modifiers, int usage, boolean save) {
		try {
			mouse.newSetupForTest(slot, name, modifiers, usage, save);
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}
}
