package at.tpollheimer.universaltool;

import java.nio.file.Path;
import java.util.function.BooleanSupplier;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import at.tpollheimer.universaltool.accounts.SessionSwitcher;
import at.tpollheimer.universaltool.compat.Platform;
import at.tpollheimer.universaltool.config.ModConfig;
import at.tpollheimer.universaltool.health.LowHealth;
import at.tpollheimer.universaltool.keep.EarlyStart;
import at.tpollheimer.universaltool.keep.Keeper;
import at.tpollheimer.universaltool.line.CuttingLine;
import at.tpollheimer.universaltool.meme.GemstoneMeme;
import at.tpollheimer.universaltool.record.Recorder;
import at.tpollheimer.universaltool.theme.Theme;
import at.tpollheimer.universaltool.theme.Themes;
import at.tpollheimer.universaltool.tree.TreeHelper;
import at.tpollheimer.universaltool.ui.AccountsScreen;
import at.tpollheimer.universaltool.ui.KeepScreen;
import at.tpollheimer.universaltool.ui.ModsScreen;
import at.tpollheimer.universaltool.ui.MouseScreen;
import at.tpollheimer.universaltool.ui.SettingsScreen;
import at.tpollheimer.universaltool.zoom.EtherwarpZoom;

/**
 * Universal Tool: client tools that aren't tied to one game mode. Your mouse's settings in game, an account switcher,
 * the etherwarp zoom, menus that open with the cursor in the middle, server packs that stay loaded and the gemstone memes. Split off from
 * Greenhouse Tool (its 1.20.0); the first start takes your accounts, mouse backups and settings over from it.
 */
public class UniversalTool implements ClientModInitializer {
	public static final String MOD_ID = "universal-tool";
	public static final String NAMESPACE = "universal_tool";
	public static final Logger LOGGER = LoggerFactory.getLogger("Universal Tool");

	private static BooleanSupplier openKey, modsKey, recordKey, lineKey, treeKey;
	private static Screen pendingScreen;
	private static boolean askedAboutSettings;

	@Override
	public void onInitializeClient() {
		for (String line : at.tpollheimer.universaltool.util.Migration.fromGreenhouseTool(configDir(), configDir().resolveSibling("greenhouse-tool"))) LOGGER.info(line);
		ModConfig.load();
		takeMemeFilesOver();
		GemstoneMeme.loadInBackground();
		Themes.load(configDir().resolve("themes"));
		if (!Themes.select(ModConfig.get().theme)) ModConfig.get().theme = Themes.current().id;

		openKey = Platform.registerKey(NAMESPACE, "key.universal_tool.open", Platform.UNBOUND);
		modsKey = Platform.registerKey(NAMESPACE, "key.universal_tool.mods", Platform.UNBOUND);
		recordKey = Platform.registerKey(NAMESPACE, "key.universal_tool.record", Platform.UNBOUND);
		lineKey = Platform.registerKey(NAMESPACE, "key.universal_tool.line", Platform.UNBOUND);
		treeKey = Platform.registerKey(NAMESPACE, "key.universal_tool.tree", Platform.UNBOUND);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (pendingScreen != null) {
				Platform.setScreen(pendingScreen);
				pendingScreen = null;
			}
			while (openKey.getAsBoolean()) {
				if (Platform.screen() == null) Platform.setScreen(new SettingsScreen(null));
			}
			while (modsKey.getAsBoolean()) {
				if (Platform.screen() == null) Platform.setScreen(new ModsScreen(null, ""));
			}
			askAboutSettings();
			while (recordKey.getAsBoolean()) Recorder.toggle();
			while (lineKey.getAsBoolean()) CuttingLine.toggle();
			while (treeKey.getAsBoolean()) TreeHelper.toggle();
			EtherwarpZoom.tick();
			Recorder.tick();
			TreeHelper.tick();
			LowHealth.tick();
			GemstoneMeme.tick();
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			Recorder.stop(null);
			ModConfig.save();
		});

		// Save everyone's settings last, when the other mods have written theirs
		Identifier last = Identifier.fromNamespaceAndPath(MOD_ID, "last");
		ClientLifecycleEvents.CLIENT_STOPPING.addPhaseOrdering(Event.DEFAULT_PHASE, last);
		ClientLifecycleEvents.CLIENT_STOPPING.register(last, client -> {
			if (EarlyStart.keeper() != null) EarlyStart.keeper().stop();
		});

		// Read messages before any other mod: once one hides a message, no later listener gets it. We never hide any.
		Identifier first = Identifier.fromNamespaceAndPath(MOD_ID, "first");
		ClientReceiveMessageEvents.ALLOW_GAME.addPhaseOrdering(first, Event.DEFAULT_PHASE);
		ClientReceiveMessageEvents.ALLOW_GAME.register(first, (message, overlay) -> {
			try {
				GemstoneMeme.onMessage(message, overlay);
				Recorder.onMessage(message);
				TreeHelper.onMessage(message);
			} catch (Exception e) {
				LOGGER.warn("Couldn't read a chat message", e);
			}
			return true;
		});
		Platform.registerHud(NAMESPACE, "meme", GemstoneMeme::render);
		Platform.registerHud(NAMESPACE, "recorder", Recorder::render);
		Platform.registerHud(NAMESPACE, "cutting_line", CuttingLine::render);
		Platform.registerHud(NAMESPACE, "tree", TreeHelper::render);
		Platform.registerHud(NAMESPACE, "low_health", LowHealth::render);

		// Accounts: remember who the launcher started us as, and add an "Accounts" button to the title and server list
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> SessionSwitcher.rememberLaunchUser());
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (!ModConfig.get().accountsButtonOnTitle) return;
			if (!(screen instanceof TitleScreen) && !(screen instanceof JoinMultiplayerScreen)) return;
			String label = "Accounts: " + client.getUser().getName();
			int w = Math.min(160, client.font.width(label) + 16);
			Screens.getWidgets(screen).add(Button.builder(Component.literal(label), b -> Platform.setScreen(new AccountsScreen(screen))).bounds(4, 4, w, 20).build());
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			dispatcher.register(commands("ut"));
			dispatcher.register(commands("universaltool"));
		});

		LOGGER.info("Universal Tool loaded for Minecraft {}, theme {}", Platform.MC_VERSION, Themes.current().id);
	}

	/** On the title screen, once per start: a new modpack asks if you want your settings back, and a finished restore says so. */
	private static void askAboutSettings() {
		if (askedAboutSettings || !(Platform.screen() instanceof TitleScreen title)) return;
		askedAboutSettings = true;
		Keeper keeper = EarlyStart.keeper();
		if (keeper == null) return;
		String news = keeper.takeNews();
		if (news != null || keeper.on() && keeper.question() != null) Platform.setScreen(new KeepScreen(title, keeper, news));
	}

	/** Once: copies your meme files from Greenhouse Tool's config folder. If that fails, the next start tries again. */
	private static void takeMemeFilesOver() {
		if (ModConfig.get().importedMemeFiles) return;
		try {
			int n = at.tpollheimer.universaltool.util.Migration.memeFiles(configDir(), configDir().resolveSibling("greenhouse-tool"));
			if (n > 0) LOGGER.info("Took {} meme file(s) over from Greenhouse Tool", n);
			ModConfig.get().importedMemeFiles = true;
			ModConfig.save();
		} catch (java.io.IOException e) {
			LOGGER.warn("Couldn't copy the meme files from Greenhouse Tool: {}", e.toString());
		}
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> commands(String name) {
		return ClientCommands.literal(name)
				.executes(ctx -> open(new SettingsScreen(null)))
				.then(ClientCommands.literal("settings").executes(ctx -> open(new SettingsScreen(null))))
				.then(ClientCommands.literal("mods")
						.executes(ctx -> open(new ModsScreen(null, "")))
						.then(ClientCommands.argument("search", StringArgumentType.greedyString())
								.executes(ctx -> open(new ModsScreen(null, StringArgumentType.getString(ctx, "search"))))))
				.then(ClientCommands.literal("keep").executes(ctx -> EarlyStart.keeper() == null ? 0 : open(new KeepScreen(null, EarlyStart.keeper(), null))))
				.then(ClientCommands.literal("mouse").executes(ctx -> open(new MouseScreen(null))))
				.then(ClientCommands.literal("accounts").executes(ctx -> open(new AccountsScreen(null))))
				.then(ClientCommands.literal("line")
						.executes(ctx -> {
							CuttingLine.toggle();
							return Command.SINGLE_SUCCESS;
						})
						.then(ClientCommands.literal("reload").executes(ctx -> {
							CuttingLine.reload();
							return Command.SINGLE_SUCCESS;
						})))
				.then(ClientCommands.literal("tree").executes(ctx -> {
					TreeHelper.toggle();
					return Command.SINGLE_SUCCESS;
				}))
				.then(ClientCommands.literal("health")
						.executes(ctx -> {
							ModConfig cfg = ModConfig.get();
							cfg.lowHealth = !cfg.lowHealth;
							ModConfig.save();
							feedback(ctx.getSource(), cfg.lowHealth ? "Low health warning on, below " + cfg.lowHealthPercent + " %." : "Low health warning off.");
							return Command.SINGLE_SUCCESS;
						})
						.then(ClientCommands.argument("percent", IntegerArgumentType.integer(5, 95)).executes(ctx -> {
							ModConfig cfg = ModConfig.get();
							cfg.lowHealth = true;
							cfg.lowHealthPercent = IntegerArgumentType.getInteger(ctx, "percent");
							ModConfig.save();
							feedback(ctx.getSource(), "Low health warning on, below " + cfg.lowHealthPercent + " %.");
							return Command.SINGLE_SUCCESS;
						})))
				.then(ClientCommands.literal("record")
						.executes(ctx -> {
							Recorder.toggle();
							return Command.SINGLE_SUCCESS;
						})
						.then(ClientCommands.literal("folder").executes(ctx -> {
							Recorder.openFolder();
							return Command.SINGLE_SUCCESS;
						})))
				.then(ClientCommands.literal("meme")
						.then(ClientCommands.literal("cat").executes(ctx -> {
							GemstoneMeme.loadNow();
							GemstoneMeme.onGemBroken(net.minecraft.world.item.Items.STAINED_GLASS.red());
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("glossy").executes(ctx -> {
							GemstoneMeme.loadNow();
							GemstoneMeme.glossyTest();
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("dye").executes(ctx -> {
							GemstoneMeme.loadNow();
							GemstoneMeme.onDye("Wild Strawberry Dye", net.minecraft.world.item.ItemStack.EMPTY);
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("phoenix").executes(ctx -> {
							GemstoneMeme.loadNow();
							GemstoneMeme.onRare(at.tpollheimer.universaltool.meme.DropText.Rare.PHOENIX, net.minecraft.world.item.ItemStack.EMPTY);
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("dragon").executes(ctx -> {
							GemstoneMeme.loadNow();
							GemstoneMeme.onRare(at.tpollheimer.universaltool.meme.DropText.Rare.ENDER_DRAGON, net.minecraft.world.item.ItemStack.EMPTY);
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("daedalus").executes(ctx -> {
							GemstoneMeme.loadNow();
							GemstoneMeme.onRare(at.tpollheimer.universaltool.meme.DropText.Rare.DAEDALUS_STICK, net.minecraft.world.item.ItemStack.EMPTY);
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("reload").executes(ctx -> {
							feedback(ctx.getSource(), "Meme files: " + GemstoneMeme.loadFiles() + ".");
							return Command.SINGLE_SUCCESS;
						})))
				.then(ClientCommands.literal("theme")
						.executes(ctx -> {
							StringBuilder sb = new StringBuilder("Themes: ");
							for (Theme t : Themes.all()) sb.append(t.id.equals(Themes.current().id) ? "§a" : "§7").append(t.id).append(" §8(").append(t.name).append(")§7  ");
							feedback(ctx.getSource(), sb.toString());
							return Command.SINGLE_SUCCESS;
						})
						.then(ClientCommands.argument("id", StringArgumentType.word())
								.suggests((ctx, b) -> SharedSuggestionProvider.suggest(Themes.all().stream().map(t -> t.id), b))
								.executes(ctx -> {
									String id = StringArgumentType.getString(ctx, "id");
									if (!Themes.select(id)) {
										feedback(ctx.getSource(), "§cNo theme called " + id + ". Run /" + name + " theme to list them.");
										return 0;
									}
									ModConfig.get().theme = id;
									ModConfig.save();
									feedback(ctx.getSource(), "Theme: " + Themes.current().name);
									return Command.SINGLE_SUCCESS;
								})));
	}

	private static void feedback(FabricClientCommandSource source, String text) {
		source.sendFeedback(Component.literal("[Universal Tool] ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal(text).withStyle(ChatFormatting.GRAY)));
	}

	private static int open(Screen screen) {
		pendingScreen = screen;
		return Command.SINGLE_SUCCESS;
	}

	public static Path configDir() {
		return FabricLoader.getInstance().getConfigDir().resolve(MOD_ID);
	}

	public static String version() {
		return FabricLoader.getInstance().getModContainer(MOD_ID).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");
	}
}
