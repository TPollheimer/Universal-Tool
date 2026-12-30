package at.tpollheimer.universaltool.mods;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import com.odtheking.odin.features.ModuleManager;
import com.teamresourceful.resourcefulconfig.common.config.Configurations;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.Screen;

import at.hannibal2.skyhanni.SkyHanniMod;
import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.config.ModConfig;
import at.tpollheimer.universaltool.keep.EarlyStart;
import at.tpollheimer.universaltool.keep.Keeper;
import at.tpollheimer.universaltool.theme.Themes;
import at.tpollheimer.universaltool.ui.KeepScreen;
import at.tpollheimer.universaltool.ui.ModsScreen;

/**
 * The search over all mods, read from the real Zoomify (YACL) and from stand-ins for SkyHanni, Odin, SBO, NoFrills and
 * SkyOcean's library that have the names of the real ones; and the settings saver's screen.
 */
@SuppressWarnings("UnstableApiUsage")
public class ModsTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> Themes.select("glass"));
		readers(context);
		moreReaders(context);
		screen(context);
		keeper(context);
	}

	private static ModEntry read(Adapter reader, String id, String name) {
		ModEntry e = new ModEntry(id, name);
		try {
			reader.load(null, e, null);
		} catch (Exception ex) {
			throw new AssertionError(name + " couldn't be read", ex);
		}
		return e;
	}

	private static Setting find(ModEntry mod, String title) {
		return mod.settings.stream().filter(s -> s.title().equals(title)).findFirst().orElseThrow(() -> new AssertionError(mod.name + " has no " + title + ": " + mod.settings.stream().map(Setting::title).toList()));
	}

	private static List<ModEntry> standIns() {
		return List.of(read(new MoulConfigAdapter(), "skyhanni", "SkyHanni"), read(new OdinAdapter(), "odin", "Odin"), read(new SboAdapter(), "sbo", "SBO"),
				read(new NoFrillsAdapter(), "nofrills", "NoFrills"), read(new ResourcefulConfigAdapter(), "skyocean", "SkyOcean"));
	}

	private static void readers(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			List<ModEntry> mods = standIns();
			var config = SkyHanniMod.INSTANCE.getConfigManager().getProcessor().getConfigObject();
			Setting title = find(mods.get(0), "Title Warning"), price = find(mods.get(0), "Title Price"), place = find(mods.get(0), "Place");
			check(title.path().equals("Misc › Tracker › Item Warnings"), "path: " + title.path());
			Runnable back = title.toggle();
			check(!config.title, "SkyHanni's switch didn't change");
			back.run();
			check(config.title, "undo didn't switch it back");
			check(price.type("12.5m") != null && config.minimumTitle == 12_500_000, "typed price: " + config.minimumTitle);
			check(price.value().equals("12,500,000") && price.type(price.value()) == null && price.error == null, "a big number as it's shown: " + price.value() + " " + price.error);
			check(price.type("80m") == null && price.error != null && config.minimumTitle == 12_500_000, "a price over the maximum was taken");
			back = place.cycle(1);
			check(config.place == SkyHanniMod.Place.TOP_RIGHT && place.value().equals("Top right"), "dropdown: " + place.value());
			back.run();
			check(config.place == SkyHanniMod.Place.TOP_LEFT, "undo didn't step the dropdown back");
			check(find(mods.get(0), "Color").kind == Setting.Kind.LINK, "colours belong in SkyHanni's own menu");
			check(config.saves == 0, "saved too early");
			mods.get(0).save();
			mods.get(0).save();
			check(config.saves == 1, "SkyHanni saved " + config.saves + " times");

			var module = ModuleManager.INSTANCE.getModules().get("Tick Timers");
			find(mods.get(1), "Tick Timers").toggle();
			check(module.getEnabled() && module.switched == 1, "Odin's module wasn't switched on through its own toggle()");
			Setting size = find(mods.get(1), "Size");
			size.nudge(1);
			check(size.value().equals("1.1"), "Odin's size after one +: " + size.value());
			mods.get(1).save();
			check(ModuleManager.INSTANCE.config.saves == 1, "Odin's config file wasn't saved");

			find(mods.get(2), "Loot Announcer Screen").toggle();
			check(net.sbo.mod.settings.Settings.INSTANCE.announcer.getValue(), "SBO's switch didn't change");
			Setting risky = find(mods.get(2), "Risky Thing");
			check(risky.kind == Setting.Kind.LINK && risky.description.contains("banned"), "a setting SBO warns about could be switched on without the warning");
			mods.get(2).save();
			check(net.sbo.mod.settings.Settings.INSTANCE.saves == 1, "SBO wasn't saved");

			find(mods.get(3), "Key Alert").toggle();
			check(nofrills.hud.clickgui.ClickGui.FEATURE.isActive(), "NoFrills' switch didn't change");
			mods.get(3).save();
			check(nofrills.config.Config.saves == 1, "NoFrills wasn't saved");

			find(mods.get(4), "Pet drop title").toggle();
			Setting cooldown = find(mods.get(4), "Cooldown");
			check(cooldown.type("45") != null && cooldown.value().equals("45"), "SkyOcean's number: " + cooldown.value());
			mods.get(4).save();
			check(Configurations.INSTANCE.config.saves == 1, "SkyOcean wasn't saved");

			List<Setting> hits = ModList.search(mods, "title drop");
			List<String> best = hits.stream().limit(2).map(Setting::title).sorted().toList();
			check(best.equals(List.of("Dropped Title", "Pet drop title")), "the names with both words come first, not " + best);
			check(ModList.search(mods, "skyhanni price").getFirst() == price, "a mod's name and a setting's name together find nothing");
			check(ModList.search(mods, "xyzzy").isEmpty(), "found something for nonsense");
			// Back to how they were, for the pictures
			find(mods.get(2), "Loot Announcer Screen").toggle();
		});

		// The real YACL, with the real Zoomify's menu
		context.runOnClient(mc -> {
			Screen menu = (Screen) Reflect.callStatic(Reflect.requireClass("dev.isxander.zoomify.config.SettingsGuiFactoryKt"), "createSettingsGui", (Object) null);
			Object yacl = Reflect.get(menu, "config");
			ModEntry zoomify = new ModEntry("zoomify", "Zoomify");
			YaclAdapter.readConfig(zoomify, yacl);
			zoomify.setSaver((Runnable) Reflect.call(yacl, "saveFunction"));
			check(zoomify.settings.size() > 15, "only " + zoomify.settings.size() + " settings of Zoomify read");
			Setting toggle = zoomify.settings.stream().filter(s -> s.kind == Setting.Kind.TOGGLE && !s.readOnly).findFirst().orElseThrow();
			Path file = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("zoomify.json");
			boolean was = toggle.on();
			String before = text(file);
			Runnable back = toggle.toggle();
			check(back != null && toggle.on() != was, "Zoomify's \"" + toggle.title() + "\" didn't change: " + toggle.error);
			zoomify.save();
			check(!text(file).equals(before), "Zoomify's file didn't change");
			back.run();
			zoomify.save();
			check(toggle.on() == was, "undo didn't work in Zoomify");
			long broken = zoomify.settings.stream().filter(s -> s.value().equals("?")).count();
			check(broken == 0, broken + " of Zoomify's values couldn't be read");
		});
	}

	/** Since 1.4.1: Enhanced Storage's library, blade-addons and NoammAddons. */
	private static void moreReaders(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			var storage = eu.midnightdust.lib.config.MidnightConfig.Storage.class;
			try {
				eu.midnightdust.lib.config.MidnightConfig.register("enhanced_storage", storage);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
			ModEntry es = read(new MidnightLibAdapter(), "enhanced_storage", "Enhanced Storage");
			find(es, "Enable overlay").toggle();
			check(!eu.midnightdust.lib.config.MidnightConfig.Storage.enableOverlay, "Enhanced Storage's switch didn't change");
			Setting width = find(es, "Page width"), size = find(es, "Text size");
			check(width.type("12") != null && eu.midnightdust.lib.config.MidnightConfig.Storage.pageWidth == 12, "its number: " + width.value());
			check(width.type("19") == null, "it took more than the maximum");
			size.nudge(1);
			check(size.value().equals("1.1"), "its decimal number after one +: " + size.value());
			find(es, "Side").cycle(1);
			check(eu.midnightdust.lib.config.MidnightConfig.Storage.side == eu.midnightdust.lib.config.MidnightConfig.Side.RIGHT, "its choice didn't change");
			check(find(es, "Layout density").kind == Setting.Kind.LINK, "the layout density can only be changed in its own menu");
			check(find(es, "Needs another").readOnly && find(es, "Needs another").toggle() == null, "a setting without effect could be changed");
			es.save();
			check(eu.midnightdust.lib.config.MidnightConfig.writes == 1, "Enhanced Storage wasn't saved");

			ModEntry ba = read(new BladeAddonsAdapter(), "blade-addons", "blade-addons");
			find(ba, "Secret spawn timer").toggle();
			check(blade.addon.utils.config.Config.timer, "blade-addons' switch didn't change");
			Setting chests = find(ba, "Warning at chest"), prefix = find(ba, "Message prefix");
			check(chests.path().equals("Dungeons › Croesus") && chests.type("55") != null && blade.addon.utils.config.Config.chests == 55, "its number: " + chests.path() + " " + chests.value());
			find(ba, "Hiding range").nudge(1);
			check(blade.addon.utils.config.Config.range == 4, "its decimal number: " + blade.addon.utils.config.Config.range);
			find(ba, "Display when").cycle(1);
			check(blade.addon.utils.config.Config.when == blade.addon.utils.config.Config.When.IN_BOSS, "its choice didn't change");
			check(prefix.value().equals("[BA]") && prefix.raw().equals("§6[BA]"), "a text's colour codes would be lost when it's edited: " + prefix.raw());
			check(prefix.type("&b[Blade]") != null && blade.addon.utils.config.Config.prefix.equals("§b[Blade]"), "its text: " + blade.addon.utils.config.Config.prefix);
			check(prefix.type("x".repeat(101)) == null && prefix.raw().equals("&b[Blade]"), "a text that's too long was cut off");
			check(find(ba, "Archer color").kind == Setting.Kind.LINK, "colours belong in its own menu");
			ba.save();
			check(blade.addon.utils.config.Config.manager.saves == 1, "blade-addons wasn't saved");

			ModEntry noamm = read(new NoammAddonsAdapter(), "noammaddons", "NoammAddons");
			var feature = com.github.noamm9.features.FeatureManager.INSTANCE.feature;
			find(noamm, "Party Helper").toggle();
			check(feature.enabled && feature.started == 1, "NoammAddons' feature wasn't started through its own toggle()");
			Setting delay = find(noamm, "Delay");
			delay.nudge(1);
			check(delay.value().equals("0.6") && delay.path().equals("General › Party Helper › Timing"), "its number: " + delay.value() + " in " + delay.path());
			find(noamm, "Mode").cycle(-1);
			check(find(noamm, "Mode").value().equals("Title"), "its choice: " + find(noamm, "Mode").value());
			check(noamm.settings.stream().noneMatch(s -> s.title().equals("Hidden One")), "a setting it hides is listed");
			noamm.save();
			check(com.github.noamm9.config.ConfigManager.INSTANCE.saves == 1, "NoammAddons wasn't saved");
			com.github.noamm9.NoammAddons.isCheat = true;
			ModEntry cheat = read(new NoammAddonsAdapter(), "noammaddons", "NoammAddons");
			check(cheat.settings.size() == 1 && cheat.settings.getFirst().kind == Setting.Kind.LINK, "the cheat build's settings can be changed");
			com.github.noamm9.NoammAddons.isCheat = false;
		});
	}

	private static void screen(ClientGameTestContext context) {
		ModsScreen screen = context.computeOnClient(mc -> new ModsScreen(null, ""));
		context.setScreen(() -> screen);
		context.waitTicks(2);
		boolean wasOn = context.computeOnClient(mc -> {
			check(screen.modsForTest().stream().anyMatch(m -> m.id.equals("universal-tool")), "our own settings aren't in the list");
			for (ModEntry m : standIns()) {
				m.setOpener((parent, query) -> { });
				screen.modsForTest().add(m);
			}
			ModEntry sodium = new ModEntry("sodium", "Sodium");
			sodium.settings.add(ModList.elsewhere(sodium, "Esc → Options → Video Settings"));
			screen.modsForTest().add(sodium);
			screen.modsForTest().add(read(new BladeAddonsAdapter(), "blade-addons", "blade-addons"));
			screen.showForTest(null, "");
			return ModConfig.get().centerCursor;
		});
		context.getInput().setCursorPos(2, 1078);
		context.waitTicks(2);
		context.takeScreenshot("mods-start");
		context.runOnClient(mc -> screen.showForTest(null, "title"));
		context.waitTicks(2);
		context.takeScreenshot("mods-search");
		// By what it does, with a typo and not one word of its name
		context.runOnClient(mc -> screen.showForTest(null, "tell me when a costly item is piked up"));
		context.waitTicks(2);
		context.takeScreenshot("mods-meaning");
		context.runOnClient(mc -> {
			String best = screen.shownForTest().isEmpty() ? "nothing" : screen.shownForTest().getFirst().title();
			check(best.equals("Title Warning") || best.equals("Title Price"), "the search by meaning found " + best);
		});
		context.runOnClient(mc -> screen.showForTest("sodium", ""));
		context.waitTicks(2);
		context.takeScreenshot("mods-elsewhere");
		context.runOnClient(mc -> screen.showForTest("blade-addons", ""));
		context.waitTicks(2);
		context.takeScreenshot("mods-blade");
		// Typed on the keyboard: the text has to reach the search box
		context.runOnClient(mc -> screen.showForTest(null, ""));
		context.getInput().typeChars("cursor middle");
		context.waitTicks(2);
		context.runOnClient(mc -> {
			Setting cursor = screen.shownForTest().getFirst();
			check(cursor.title().equals("Cursor in the middle"), "typing found " + cursor.title());
			screen.toggleForTest(cursor);
			check(ModConfig.get().centerCursor != wasOn, "our own switch didn't change");
			screen.undoForTest();
			check(ModConfig.get().centerCursor == wasOn, "undo didn't work");
			screen.showForTest("skyhanni", "");
		});
		context.getInput().setCursorPos(960, 330);
		context.waitTicks(2);
		context.takeScreenshot("mods-one-mod");
		context.runOnClient(mc -> screen.editForTest(screen.shownForTest().stream().filter(s -> s.title().equals("Title Price")).findFirst().orElseThrow(), "3m"));
		context.getInput().setCursorPos(2, 1078);
		context.waitTicks(2);
		context.takeScreenshot("mods-edit");
		context.runOnClient(mc -> screen.finishEditForTest());
		check(SkyHanniMod.INSTANCE.getConfigManager().getProcessor().getConfigObject().minimumTitle == 3_000_000, "the typed number didn't arrive");
		context.setScreen(() -> null);
		context.waitTicks(1);
	}

	/** The saver in the running game: it started before Minecraft, and the question for a new pack. */
	private static void keeper(ClientGameTestContext context) {
		check(EarlyStart.keeper() != null, "the settings saver didn't start");
		Keeper real = EarlyStart.keeper();
		try {
			Path tmp = Files.createTempDirectory("ut-keep");
			for (String pack : List.of("My old pack 9.00", "My new pack 10.00")) {
				Path config = tmp.resolve(pack).resolve("minecraft/config");
				for (String f : List.of("skyblocker.json", "skyhanni/config.json", "odin/odin-config.json", "NoFrills/Configuration.json", "sbo/config.jsonc", "skyocean/config.jsonc", "zoomify.json", "sodium-options.json")) {
					Files.createDirectories(config.resolve(f).getParent());
					Files.writeString(config.resolve(f), pack);
				}
				Files.writeString(config.resolveSibling("options.txt"), "key_key.jump:key.keyboard.space\n");
			}
			Keeper old = new Keeper(tmp.resolve("store"), tmp.resolve("My old pack 9.00/minecraft"), tmp.resolve("My old pack 9.00/minecraft/config"));
			old.start();
			old.stop();
			Path game = tmp.resolve("My new pack 10.00/minecraft");
			Keeper fresh = new Keeper(tmp.resolve("store"), game, game.resolve("config"));
			fresh.start();
			EarlyStart.useForTest(fresh);
			context.setScreen(() -> new KeepScreen(null, fresh, null));
			context.waitTicks(2);
			context.takeScreenshot("keep-new-pack");
			context.runOnClient(mc -> fresh.bringBack(fresh.offers().getFirst(), Set.of()));
			context.waitTicks(2);
			context.takeScreenshot("keep-restart");
			fresh.stop();
			Keeper next = new Keeper(tmp.resolve("store"), game, game.resolve("config"));
			next.start();
			check(Files.readString(game.resolve("config/skyblocker.json")).equals("My old pack 9.00"), "the settings didn't come back");
			context.setScreen(() -> new KeepScreen(null, next, next.takeNews()));
			context.waitTicks(2);
			context.takeScreenshot("keep-done");
			context.setScreen(() -> null);
			context.waitTicks(1);
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		} finally {
			EarlyStart.useForTest(real);
		}
		check(Platform.keyName(74).length() > 0, "no name for a key");
	}

	private static String text(Path file) {
		try {
			return Files.exists(file) ? Files.readString(file) : "";
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}
}
