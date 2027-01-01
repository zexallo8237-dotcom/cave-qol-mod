package caveqol.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CaveQol implements ClientModInitializer {
	public static final String MOD_ID = "caveqol";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	/** Comandi che ha solo il nostro server: le funzioni valgono solo lì. */
	private static final String[] SERVER_COMMANDS = {"skriptjei", "miningindex"};

	private static boolean openSettings;
	private static boolean openMove;

	@Override
	public void onInitializeClient() {
		Config.load();
		PinPanel.register();
		VaultData.register();
		MobKill.register();
		Trails.register();
		BossFx.register();
		Updater.start();
		caveqol.client.jei.JeiRecipes.register();
		// /caveqol menus: accende e spegne i clic fermi nei menu
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
				ClientCommands.literal(MOD_ID).executes(context -> {
					// la chat si chiude dopo il comando: il menu si apre al tick dopo
					openSettings = true;
					return Command.SINGLE_SUCCESS;
				}).then(ClientCommands.literal("update").executes(context -> {
					Updater.update();
					return Command.SINGLE_SUCCESS;
				})).then(ClientCommands.literal("removeold").executes(context -> {
					OldMod.remove();
					return Command.SINGLE_SUCCESS;
				})).then(ClientCommands.literal("layouts").executes(context -> {
					openLayouts = true;
					return Command.SINGLE_SUCCESS;
				})).then(ClientCommands.literal("tutorial").executes(context -> {
					openTutorial = true;
					return Command.SINGLE_SUCCESS;
				})).then(ClientCommands.literal("move").executes(context -> {
					openMove = true;
					return Command.SINGLE_SUCCESS;
				})).then(ClientCommands.literal("menus").executes(context -> {
					Config config = Config.get();
					config.stillMenuIcons = !config.stillMenuIcons;
					Config.save();
					context.getSource().sendFeedback(Component.literal(
							"§aCave QoL: §7menu icons stay still: " + (config.stillMenuIcons ? "§a§lON" : "§c§lOFF")));
					return Command.SINGLE_SUCCESS;
				}))));
		// /updatemod (o /modupdate): come /caveqol update, più facile da ricordare
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
			for (String name : new String[] {"updatemod", "modupdate"}) {
				dispatcher.register(ClientCommands.literal(name).executes(context -> {
					Updater.update();
					return Command.SINGLE_SUCCESS;
				}));
			}
		});
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
		settings = key("open_settings", InputConstants.KEY_O, category);
		move = key("move_panels", InputConstants.KEY_M, category);
		KeyMapping toggle = key("toggle_panel", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping commissions = key("toggle_commissions", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping guild = key("toggle_guild", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping sack = key("toggle_sack", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping collections = key("toggle_collections", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping timers = key("toggle_timers", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping bonuses = key("toggle_bonuses", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping minimap = key("toggle_minimap", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping session = key("toggle_session", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping goals = key("toggle_goals", InputConstants.UNKNOWN.getValue(), category);
		ItemLock.register(category);
		KeyMapping hotc = key("open_hotc", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping tide = key("open_tide", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping guildTree = key("open_guild_tree", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping enchants = key("open_enchanting", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping library = key("open_library", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping map = key("open_map", InputConstants.UNKNOWN.getValue(), category);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			MenuSwap.tick();
			Updater.tick(mc);
			OldMod.tick(mc);
			while (settings.consumeClick()) {
				openSettings = true;
			}
			while (move.consumeClick()) {
				openMove = true;
			}
			toggle(toggle, Config.get().pin);
			toggle(commissions, Config.get().commissions);
			toggle(guild, Config.get().guildQuests);
			toggle(sack, Config.get().guildSack);
			toggle(collections, Config.get().collections);
			toggle(timers, Config.get().timers);
			toggle(bonuses, Config.get().bonuses);
			toggle(minimap, Config.get().miniMap);
			toggle(goals, Config.get().goals);
			toggle(session, Config.get().session);
			command(hotc, "hotc");
			command(tide, "hott");
			command(guildTree, "guild tree");
			command(library, "library");
			command(enchants, "enchanting");
			command(map, "travel");
			if (mc.player == null || Config.get().welcomed || mc.gui.screen() != null || !onCaveServer()) {
				calm = 0;
			} else if (++calm > 60) {
				// prima volta nel server: quanti riquadri vedere e in che stile
				calm = 0;
				mc.gui.setScreen(new LayoutScreen(null, true));
			}
			if (openLayouts) {
				openLayouts = false;
				mc.gui.setScreen(new LayoutScreen(null, false));
			}
			if (openTutorial) {
				openTutorial = false;
				mc.gui.setScreen(new TutorialScreen(null));
			}
			if (openMove) {
				openMove = false;
				mc.gui.setScreen(new MoveScreen(null));
			}
			if (openSettings) {
				openSettings = false;
				mc.gui.setScreen(new SettingsScreen(null));
			}
		});
	}

	/** Apre lo schermo per spostare i riquadri; lo stesso tasto lo chiude (MoveScreen). */
	static KeyMapping move;
	private static KeyMapping settings;
	private static boolean openLayouts;
	private static boolean openTutorial;
	/** Tick senza schermate aperte prima della scelta del primo avvio. */
	private static int calm;

	static KeyMapping moveKey() {
		return move;
	}

	/** Il tasto che apre le impostazioni, com'è scritto nei comandi di Minecraft. */
	static String settingsKey() {
		return settings.isUnbound() ? "/caveqol" : settings.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
	}

	/** Tasto nei comandi di Minecraft, categoria Cave QoL. */
	static KeyMapping key(String name, int code, KeyMapping.Category category) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.caveqol." + name, code, category));
	}

	private static void toggle(KeyMapping key, Config.Spot spot) {
		while (key.consumeClick()) {
			spot.show = !spot.show;
			Config.save();
		}
	}

	private static void command(KeyMapping key, String command) {
		while (key.consumeClick()) {
			if (onCaveServer()) {
				Minecraft.getInstance().getConnection().sendCommand(command);
			}
		}
	}

	public static boolean onCaveServer() {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (connection == null || Minecraft.getInstance().hasSingleplayerServer()) {
			return false;
		}
		for (String command : SERVER_COMMANDS) {
			if (connection.getCommands().getRoot().getChild(command) != null) {
				return true;
			}
		}
		return false;
	}
}
