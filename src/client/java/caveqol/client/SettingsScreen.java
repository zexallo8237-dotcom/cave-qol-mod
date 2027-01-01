package caveqol.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Impostazioni: schede a sinistra, ricerca in alto a destra, una scheda per opzione con la sua spiegazione.
 * I riquadri accesi si vedono tutti intorno alla finestra: un clic apre la pagina di quello (Dock.release).
 */
public class SettingsScreen extends Screen {
	private static final int WHITE = 0xFFFFFFFF;
	private static final int SUB = 0xFFA5A5AF;
	private static final int HELP = 0xFF8C8C96;
	private static final int BACK = 0xFF1A1A1E;
	private static final int MID = 0xFF2E2E35;
	private static final int EDGE = 0xFF4E4E58;
	private static final int CARD = 0xFF25252B;
	private static final int CARD_EDGE = 0xFF3A3A44;
	private static final int ON = 0xFF55FF55;
	private static final int OFF = 0xFF787882;
	private static final int FOUND = 0xFFD25A;
	private static final String CUSTOM = "Custom";
	private static final String[][] COLORS = {{"Gray", Config.GRAY}, {"White", "F0F0F5"}, {"Gold", "FFAA00"}, {"Aqua", "55DDFF"},
			{"Green", "55FF55"}, {"Purple", "AA55FF"}, {"Pink", "FF7AC8"}, {CUSTOM, null}};
	/** Pagine: 0 = General; quelle dei riquadri sono in LIST. */
	static final int PANELS = 1;
	static final int BOARD = 2;
	static final int PIN = 3;
	static final int COMMISSIONS = 4;
	static final int GUILD = 5;
	static final int SACK = 6;
	static final int COLLECTIONS = 7;
	static final int TIMERS = 8;
	static final int SESSION = 9;
	static final int GOALS = 10;
	static final int COMPASS = 11;
	static final int DROPS = 12;
	static final int MOBS = 13;
	static final int MINING = 14;
	static final int PET = 15;
	static final int PARTY = 16;
	static final int OBJECTIVES = 17;
	static final int CLAUDE = 18;
	static final int BOT = 23;
	static final int BONUSES = 19;
	static final int MINIMAP = 20;
	/** Le schermate della mod al posto dei menu del server. */
	static final int SCREENS = 21;
	/** Vita ed esperienza (HealthHud). */
	static final int HEALTH = 22;
	/** Colonna delle schede; nelle pagine dei riquadri c'è anche l'elenco, da SIDE a listEnd(). */
	private static final int SIDE = 88;
	private static final int LIST_NAMES = 183;
	/** Altezza di una scheda. */
	private static final int TAB = 22;
	/** Spazio tra due opzioni. */
	private static final int GAP = 3;
	/** Larghezza dell'esempio accanto alle opzioni dei mob. */
	private static final int BESIDE = 118;
	private static final int BUTTON = 62;

	/** Un'icona è un oggetto o, se vuoto, un disegno della mod. */
	private record Icon(ItemStack item, String file) {
	}

	private static Icon icon(Item item, String key) {
		return new Icon(PinData.model(item, key), null);
	}

	/** Una scheda a sinistra e la pagina che apre. */
	private record Category(String name, int page, Icon icon) {
	}

	private static List<Category> categories;

	private static List<Category> categories() {
		if (categories == null) {
			categories = List.of(
					new Category("General", 0, icon(Items.REDSTONE_TORCH, "menu_settings")),
					new Category("Screens", SCREENS, icon(Items.HEART_OF_THE_SEA, "menu_hotc")),
					new Category("Panels", PANELS, icon(PinData.vanilla("map"), "opt_bar")),
					new Category("Health", HEALTH, icon(PinData.vanilla("dragon_breath"), "flask_1")),
					new Category("Compass", COMPASS, icon(Items.COMPASS, "guide_menu")),
					new Category("Rare Drops", DROPS, icon(Items.NETHER_STAR, "stat_magic_find")),
					new Category("Mobs", MOBS, icon(Items.ROTTEN_FLESH, "guide_mobs")));
		}
		return categories;
	}

	/** Un riquadro nell'elenco; l'icona è un oggetto o, se vuoto, un disegno della mod. */
	private record Entry(Panel panel, String name, ItemStack item, String icon) {
	}

	private static List<Entry> list;

	private static List<Entry> list() {
		if (list != null && Panel.CLAUDE.allowed() != (list.getLast().panel() == Panel.CLAUDE)) {
			list = null;
		}
		if (list == null) {
			list = List.of(
					new Entry(Panel.BOARD, "Title", PinData.model(Items.COMPASS, "guide_menu"), null),
					new Entry(Panel.MINING, "Mining Level", PinData.model(Items.STONE_PICKAXE, "guide_mining"), null),
					new Entry(Panel.PET, "Pet", PinData.model(Items.BONE, "menu_pets"), null),
					new Entry(Panel.PARTY, "Party", PinData.model(Items.CAKE, "menu_party"), null),
					new Entry(Panel.OBJECTIVES, "Objectives", PinData.model(Items.BOOK, "menu_guide"), null),
					new Entry(Panel.PIN, "Pinned Recipe", PinData.model(Items.TRIPWIRE_HOOK, "menu_pin"), null),
					new Entry(Panel.COMMISSIONS, "Commissions", PinData.model(Items.PAPER, "menu_commissions"), null),
					new Entry(Panel.GUILD, "Guild Quests", PinData.model(PinData.vanilla("purple_banner"), "menu_guild"), null),
					new Entry(Panel.SACK, "Guild Sack", PinData.model(Items.ENDER_CHEST, "menu_guildsack"), null),
					new Entry(Panel.COLLECTIONS, "Collections", PinData.model(Items.PAINTING, "menu_collections"), null),
					new Entry(Panel.TIMERS, "Timers", null, "timers"),
					new Entry(Panel.BONUSES, "Bonuses", null, "bonuses"),
					new Entry(Panel.MAP, "Minimap", null, "map"),
					new Entry(Panel.SESSION, "Session", null, "session"),
					new Entry(Panel.GOALS, "Drop Goals", PinData.model(Items.BOOK, "mob_index"), null));
			if (Panel.CLAUDE.allowed()) {
				list = new ArrayList<>(list);
				list.add(new Entry(Panel.BOT, "CaveBot", null, "bot"));
				list.add(new Entry(Panel.CLAUDE, "Claude", null, "claude"));
			}
		}
		return list;
	}

	/** Nome e icona di un riquadro, per Dock. */
	static String name(Panel p) {
		return list().stream().filter(e -> e.panel() == p).map(Entry::name).findFirst().orElse(p.id);
	}

	static void icon(GuiGraphicsExtractor g, Panel p, int x, int y) {
		list().stream().filter(e -> e.panel() == p).findFirst().ifPresent(e -> icon(g, e, x, y));
	}

	private static void icon(GuiGraphicsExtractor g, Entry e, int x, int y) {
		if (e.item() != null) {
			g.item(e.item(), x, y);
		} else {
			Panel.icon(g, e.icon(), x, y);
		}
	}

	/** Riquadro della pagina aperta, o null. */
	private static Entry entry() {
		for (Entry e : list()) {
			if (e.panel().tab == tab) {
				return e;
			}
		}
		return null;
	}

	/** Pagina con l'elenco dei riquadri. */
	private static boolean panels() {
		return tab == PANELS || entry() != null;
	}

	private static boolean board(Panel p) {
		return p instanceof BoardPanel;
	}

	private static boolean shown(Panel p) {
		return p.spot().show && (!board(p) || Config.get().boardPanels);
	}

	private static void show(Panel p, boolean on) {
		p.spot().show = on;
		if (on && board(p) && !Config.get().boardPanels) {
			Config.get().showBoard(true);
		}
	}

	/** Ultima pagina aperta nella scheda Panels. */
	private static int lastPanel = PANELS;
	private static int tab;

	/** Pagina aperta. */
	static int tab() {
		return tab;
	}

	private sealed interface Option {
		String name();

		/** Spiegazione breve sotto al nome; vuota se il nome basta. */
		String help();

		Icon icon();
	}

	private record Toggle(String name, String help, Icon icon, BooleanSupplier get, Consumer<Boolean> set) implements Option {
	}

	private record Slider(String name, String help, Icon icon, int min, int max, int step, IntSupplier get, IntConsumer set) implements Option {
	}

	/** Scelta tra più valori: ogni clic passa al prossimo. */
	private record Choice(String name, String help, Icon icon, String[] values, IntSupplier get, IntConsumer set) implements Option {
	}

	private record Color(String name, String help, Icon icon) implements Option {
	}

	/** Barra che si ferma solo su alcune percentuali; cambia quando si lascia il mouse. */
	private record Steps(String name, String help, Icon icon, Supplier<List<Integer>> steps, IntSupplier get, IntConsumer set) implements Option {
	}

	/** Un pulsante che apre un'altra schermata. */
	private record Action(String name, String help, Icon icon, String label, Consumer<Screen> run) implements Option {
	}

	private record Button(String name, int x, Runnable action) {
	}

	/** Una riga dell'elenco: un'opzione, o il titolo di una pagina nei risultati della ricerca (option vuoto). */
	private record Row(int page, Option option, List<FormattedCharSequence> help, int top, int h) {
	}

	private final Screen parent;
	private final List<Row> rows = new ArrayList<>();
	private final List<Button> buttons = new ArrayList<>();
	private int w;
	private int h;
	private int x;
	private int y;
	private Slider dragging;
	private boolean barDragged;
	/** Il menu a tendina aperto: pagina e nome della sua opzione; vuoto = nessuno. */
	private String open;
	private boolean custom;
	private EditBox hex;
	private EditBox search;
	private String query = "";
	private float scroll;
	private int total;
	private long drawn;

	/** Com'era la scelta dei PV aprendo le impostazioni. */
	private boolean vaults = Config.get().fullVaults;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Cave QoL"));
		this.parent = parent;
		custom = colorName().equals(CUSTOM);
	}

	// ----------------------------------------------------------------- opzioni

	private static Toggle toggle(String name, String help, Icon icon, BooleanSupplier get, Consumer<Boolean> set) {
		return new Toggle(name, help, icon, get, set);
	}

	private static final String[] LOOKS = {"Full Screen", "Chest"};

	/** Un menu che ha anche una schermata della mod. */
	private static Choice screen(String name, String help, Icon icon, BooleanSupplier full, Consumer<Boolean> set) {
		return new Choice(name, help, icon, LOOKS, () -> full.getAsBoolean() ? 0 : 1, v -> set.accept(v == 0));
	}

	private static Toggle show(String help, Panel panel) {
		return new Toggle("Show Panel", help, null, () -> shown(panel), v -> show(panel, v));
	}

	private static Slider size(Panel panel) {
		return new Slider("Size", "", null, 50, 200, 5, () -> panel.spot().size, v -> Dock.resize(panel, v));
	}

	/** Le opzioni di una pagina. */
	private static List<Option> options(int page) {
		Config c = Config.get();
		return switch (page) {
			case 0 -> List.of(
					new Action("Panel Layouts", "Three ready-made layouts, the look of the menus and a code to share yours.", icon(Items.PAINTING, "menu_collections"), "Choose", from -> Minecraft.getInstance().gui.setScreen(new LayoutScreen(from, false))),
					new Action("Mod Tutorial", "The basics of the mod, one panel at a time.", icon(Items.COMPASS, "guide_menu"), "Start", from -> Minecraft.getInstance().gui.setScreen(new TutorialScreen(from))),
					new Choice("Style", "How the whole mod looks: panels, settings and screens.", icon(Items.PAINTING, "opt_style"), Look.NAMES, () -> c.style, v -> c.style = v),
					new Steps("Display Size", "Smaller: more options fit in the page.", icon(PinData.vanilla("map"), "opt_bar"), SettingsScreen::steps, SettingsScreen::display, v -> c.display = v),
					toggle("Compact Rows", "Point at an option to read about it.", icon(Items.PAPER, "opt_format"), () -> c.compactRows, v -> c.compactRows = v),
					toggle("Animations", "Windows open smoothly and bars fill up.", icon(Items.BLAZE_POWDER, "opt_particles"), () -> c.animations, v -> c.animations = v),
					toggle("Search in Menus", "The JEI search darkens the other items.", icon(Items.BOOK, "craft_search"), () -> c.menuSearch, v -> c.menuSearch = v),
					toggle("Lock Items", "Press L on an item to keep it safe.", icon(Items.BARRIER, "craft_locked"), () -> c.itemLock, v -> c.itemLock = v),
					new Choice("Weather Bar", "The bar at the top while a weather is active.", icon(Items.RAW_GOLD, "weather_rich_veins"), BossBars.MODES, () -> c.weatherBar, v -> c.weatherBar = v),
					toggle("Boss Bars", "Bosses and giants have a panel too, with the health they just lost.", icon(Items.NETHER_STAR, "stat_magic_find"), () -> c.bossPanels, v -> c.bossPanels = v),
					toggle("Fishing Bar", "Shows when to reel in.", icon(Items.FISHING_ROD, "stat_cat_fishing"), () -> c.fishBar, v -> c.fishBar = v),
					toggle("Trails", "Draws the trails from /cosmetics.", icon(Items.FEATHER, "opt_trails"), () -> c.trails, v -> c.trails = v),
					toggle("Still Menu Icons", "Icons stay still when you click.", icon(Items.ENCHANTED_BOOK, "opt_compact"), () -> c.stillMenuIcons, v -> c.stillMenuIcons = v),
					toggle("Update Messages", "Tells you when a new version is out.", icon(Items.BOOK, "menu_info"), () -> c.updateMessages, v -> c.updateMessages = v));
			case SCREENS -> List.of(
					new Choice("Chest Menus", "How the menus of the server look when they stay a chest.", icon(Items.PAINTING, "menu_collections"), new String[] {"Vanilla", "Polished"}, () -> c.polishedMenus ? 1 : 0, v -> c.polishedMenus = v == 1),
					new Choice("Menu Colors", "Inventory, chests, vaults and JEI. Only with the Classic style.", icon(Items.PAINTING, "opt_colors"), MenuTheme.TONES, () -> MenuTheme.tone(), v -> c.vaultDark = v),
					toggle("Color Buttons", "Style and colors, next to the JEI buttons in every menu.", icon(Items.PAINTING, "opt_colors"), () -> c.themeButtons, v -> c.themeButtons = v),
					toggle("Inventory Buttons", "Your own tabs on the inventory (E). The + adds and moves them.", icon(PinData.vanilla("compass"), "guide_menu"), () -> c.inventoryButtons, v -> c.inventoryButtons = v),
					new Choice("Inventory Below", "Your inventory under the polished chest menus.", icon(Items.CHEST, "opt_inventory"), new String[] {"When Needed", "Always"}, () -> c.menuInventory ? 1 : 0, v -> c.menuInventory = v == 1),
					new Choice("Inventory Look", "Separate: a window of its own. Attached: one piece with the menu.", icon(Items.CHEST, "opt_inventory"), new String[] {"Separate", "Attached"}, () -> c.inventoryAttached ? 1 : 0, v -> c.inventoryAttached = v == 1),
					screen("Menu", "Full Screen: also your levels and stats.", icon(Items.REDSTONE_TORCH, "menu_settings"), () -> c.fullMenu, v -> c.fullMenu = v),
					screen("Hearts", "Heart of the Cave and of the Tide. Full Screen: the whole tree at once.", icon(Items.HEART_OF_THE_SEA, "menu_hotc"), () -> c.fullHotc, v -> c.fullHotc = v),
					screen("Guild Tree", "Full Screen: the whole tree at once.", icon(PinData.vanilla("purple_banner"), "menu_guild"), () -> c.fullGuildTree, v -> c.fullGuildTree = v),
					screen("Enchant Library", "Full Screen: all the trees together.", icon(PinData.vanilla("chiseled_bookshelf"), "ench_library"), () -> c.fullLibrary, v -> c.fullLibrary = v),
					screen("Enchanting", "Full Screen: pick any item from your inventory.", icon(Items.ENCHANTING_TABLE, "ench_table"), () -> c.fullEnchants, v -> c.fullEnchants = v),
					screen("Stats", "Full Screen: all of them, and where they come from.", icon(Items.PLAYER_HEAD, "menu_stats"), () -> c.fullStats, v -> c.fullStats = v),
					screen("Vaults", "Full Screen: all your vaults together, with search.", icon(PinData.vanilla("ender_chest"), "menu_vault"), () -> c.fullVaults, v -> c.fullVaults = v),
					screen("Aquarium", "Full Screen: your trophy fish swim in one big tank.", icon(PinData.vanilla("tropical_fish_bucket"), "menu_aquarium"), () -> c.fullAquarium, v -> c.fullAquarium = v),
					screen("Fast Travel", "Full Screen: a map of the cave.", new Icon(null, "map"), () -> c.travelMap, v -> c.travelMap = v),
					toggle("NPC Dialogues", "NPCs talk in a window. Off: in chat.", icon(Items.BOOK, "menu_guide"), () -> c.dialogues, v -> c.dialogues = v),
					new Choice("Cosmetic Draw", "The animation when you draw with Trophy Dust.", icon(Items.GLOWSTONE_DUST, "menu_trophy_dust"), RollScreen.STYLES, () -> c.roll, v -> c.roll = v));
			case PANELS -> List.of(
					toggle("Merge Panels", "Drag one next to another to join them. Drag its title to take it out.", null, () -> c.mergePanels, v -> {
						if (!v) {
							Dock.splitAll();
						}
						c.mergePanels = v;
					}),
					new Choice("Merge Animation", "How two panels join.", null, MergeAnim.NAMES, () -> c.mergeAnimation, v -> c.mergeAnimation = v),
					toggle("Align Panels", "Panels stick to each other's edges.", null, () -> c.alignPanels, v -> c.alignPanels = v),
					new Choice("In Menus", "What they do while a menu is open. Icons: point at one to open it, click to keep it open, drag to move it.", null, Dock.IN_MENUS, () -> c.inMenus, v -> c.inMenus = v),
					new Choice("Menu Side", "The side of the screen where this happens.", null, Dock.HIDE, () -> c.hideInMenus, v -> c.hideInMenus = v),
					toggle("Colored Edge", "Each panel has its own color on the left.", null, () -> c.accents, v -> c.accents = v),
					new Slider("Background", "How dark it is behind the text.", null, 0, 100, 5, () -> c.background, v -> c.background = v),
					new Slider("Blur", "Blurs the world behind the panels.", null, 0, 100, 5, () -> c.blur, v -> c.blur = v),
					toggle("Border", "A line around each panel.", null, () -> c.border, v -> c.border = v),
					new Color("Border Color", "", null));
			case COMMISSIONS -> List.of(
					show("Your active commissions.", Panel.COMMISSIONS),
					toggle("Keep in Scoreboard", "Pinned ones stay there too.", null, () -> c.commissionsInScoreboard, v -> c.commissionsInScoreboard = v),
					size(Panel.COMMISSIONS));
			case GUILD -> List.of(
					show("The quests of your guild.", Panel.GUILD),
					toggle("Keep in Scoreboard", "Pinned ones stay there too.", null, () -> c.guildInScoreboard, v -> c.guildInScoreboard = v),
					toggle("Hide Completed", "Finished quests disappear.", null, () -> c.guildHideDone, v -> c.guildHideDone = v),
					size(Panel.GUILD));
			case SACK -> List.of(
					show("What your guild needs next.", Panel.SACK),
					new Choice("Resources", "The ones closest to a new level.", null, QuestPanel.ROWS, () -> c.sackRows, v -> c.sackRows = v),
					size(Panel.SACK));
			case COLLECTIONS -> List.of(
					show("What you need for the next level.", Panel.COLLECTIONS),
					new Choice("Collections", "Current: what you mine or fish now.", null, QuestPanel.COLLECTION_ROWS, () -> c.collectionRows, v -> c.collectionRows = v),
					new Choice("Levels", "Can hide the ones you finished.", null, QuestPanel.COLLECTION_LEVELS, () -> c.collectionLevels, v -> c.collectionLevels = v),
					size(Panel.COLLECTIONS));
			case TIMERS -> List.of(
					show("Next weather, guild quests, abilities.", Panel.TIMERS),
					new Choice("Style", "Strip: only icons and times.", null, TimersPanel.STYLES, () -> c.timerStyle, v -> c.timerStyle = v),
					size(Panel.TIMERS));
			case BONUSES -> List.of(
					show("The bonuses you have right now.", Panel.BONUSES),
					new Choice("Style", "Totals: added up for each stat.", null, BonusPanel.STYLES, () -> c.bonusStyle, v -> c.bonusStyle = v),
					size(Panel.BONUSES));
			case MINIMAP -> List.of(
					show("Blue dots: party. Green dots: guild.", Panel.MAP),
					new Choice("Style", "Places: also the three closest places.", null, MapPanel.STYLES, () -> c.miniStyle, v -> c.miniStyle = v),
					new Choice("Direction", "", null, MapPanel.DIRECTIONS, () -> c.miniDirection, v -> c.miniDirection = v),
					new Choice("Zoom", "", null, MapPanel.ZOOMS, () -> c.miniZoom, v -> c.miniZoom = v),
					size(Panel.MAP));
			case SESSION -> List.of(
					show("What you did since you joined.", Panel.SESSION),
					new Choice("Style", "Full: also what you collected.", null, SessionPanel.STYLES, () -> c.sessionStyle, v -> c.sessionStyle = v),
					new Choice("Show Speed", "", null, SessionPanel.RATES, () -> c.sessionRate, v -> c.sessionRate = v),
					new Choice("Update Every", "", null, SessionPanel.UPDATES, () -> c.sessionUpdate, v -> c.sessionUpdate = v),
					size(Panel.SESSION));
			case GOALS -> List.of(
					show("Kills left for the drops you want.", Panel.GOALS),
					new Choice("Style", "List: up to three drops.", null, GoalsPanel.STYLES, () -> c.goalStyle, v -> c.goalStyle = v),
					size(Panel.GOALS));
			case BOT -> List.of(show("What the test bot is doing. Only for owners.", Panel.BOT), size(Panel.BOT));
			case CLAUDE -> List.of(show("What Claude is doing. Only for owners.", Panel.CLAUDE), size(Panel.CLAUDE));
			case PIN -> List.of(
					show("The recipe you pinned.", Panel.PIN),
					toggle("Open in Menus", "It never becomes an icon.", null, () -> c.pinInMenus, v -> c.pinInMenus = v),
					toggle("Only Missing Items", "Hides what you already have.", null, () -> c.onlyMissing, v -> c.onlyMissing = v),
					toggle("Keep in Scoreboard", "It stays there too.", null, () -> c.keepInScoreboard, v -> c.keepInScoreboard = v),
					size(Panel.PIN));
			case COMPASS -> List.of(new Choice("Compass", "Right-click a place in Fast Travel to follow it. Always: it is there even without a place.", icon(Items.COMPASS, "guide_menu"), Compass.MODES, () -> c.compass, v -> c.compass = v));
			case HEALTH -> {
				List<Option> list = new ArrayList<>();
				list.add(new Choice("Show Health As", "Hearts: everything stays as in Minecraft.", null, HealthHud.MODES, () -> c.healthMode, v -> c.healthMode = v));
				if (c.healthMode == 1) {
					list.add(new Choice("Bar Style", "Your exp is in the same style.", null, HealthHud.BARS, () -> c.healthBar, v -> c.healthBar = v));
				} else if (c.healthMode == 2) {
					list.add(new Choice("Orb Style", "", null, HealthHud.ORBS, () -> c.healthOrb, v -> c.healthOrb = v));
					list.add(new Choice("Show Exp As", "A second orb, or the bar of Minecraft.", null, HealthHud.EXP, () -> c.orbExp, v -> c.orbExp = v));
				}
				yield list;
			}
			case DROPS -> List.of(
					toggle("Show Alerts", "An alert when you find a rare drop.", icon(Items.NETHER_STAR, "stat_magic_find"), () -> c.dropAlerts, v -> c.dropAlerts = v),
					new Choice("Style", "By Rarity: Legendary in the center.", icon(Items.RAW_GOLD, "opt_drops"), DropAlert.STYLES, () -> c.dropStyle, v -> c.dropStyle = v),
					new Choice("Corner", "Where the small alerts appear.", icon(PinData.vanilla("map"), "opt_bar"), DropAlert.CORNERS, () -> c.dropCorner, v -> c.dropCorner = v),
					new Choice("From Rarity", "Less rare drops don't show an alert.", icon(Items.EXPERIENCE_BOTTLE, "opt_skill"), DropAlert.RARITIES, () -> c.dropRarity, v -> c.dropRarity = v),
					toggle("Sound", "Plays a sound with the alert.", icon(Items.BLAZE_POWDER, "opt_particles"), () -> c.dropSound, v -> c.dropSound = v));
			case MOBS -> List.of(
					toggle("Health Bars", "A health bar above each mob.", null, () -> c.mobBars, v -> c.mobBars = v),
					new Choice("Bar Style", "", null, MobBars.STYLES, () -> c.barStyle, v -> c.barStyle = v),
					new Slider("Bar Size", "", null, 50, 200, 5, () -> c.barSize, v -> c.barSize = v),
					toggle("Damage Numbers", "The damage you deal.", null, () -> c.damageNumbers, v -> c.damageNumbers = v),
					new Choice("Number Style", "Sum: quick hits add up.", null, DamageNumbers.STYLES, () -> c.damageStyle, v -> c.damageStyle = v),
					new Slider("Number Size", "", null, 50, 200, 5, () -> c.damageSize, v -> c.damageSize = v),
					toggle("New Mob Models", "Every ore mob has its own look.", null, () -> c.mobModels, v -> c.mobModels = v),
					toggle("Spawn Animations", "Each mob appears in its own way.", null, () -> c.mobSpawns, v -> c.mobSpawns = v),
					toggle("Kill Effects", "Effects from /cosmetics on the mob.", null, () -> c.mobKills, v -> c.mobKills = v),
					toggle("Boss Effects", "Fire, lightning and danger zones in boss fights.", null, () -> c.bossFx, v -> c.bossFx = v));
			default -> {
				Panel p = panel(page);
				yield List.of(show(switch (page) {
					case MINING -> "Your level and exp.";
					case PET -> "Level and exp of your pet.";
					case PARTY -> "Your party and its health.";
					case OBJECTIVES -> "Your next Guide objectives.";
					default -> "The name of the server.";
				}, p), toggle("Scoreboard as Panels", "Off: the normal scoreboard is back.", null, () -> c.boardPanels, c::showBoard), size(p));
			}
		};
	}

	private static Panel panel(int page) {
		return list().stream().map(Entry::panel).filter(p -> p.tab == page).findFirst().orElse(null);
	}

	/** Tutte le pagine, nell'ordine in cui si cercano. */
	private static List<Integer> pages() {
		List<Integer> all = new ArrayList<>();
		for (Category c : categories()) {
			all.add(c.page());
			if (c.page() == PANELS) {
				list().forEach(e -> all.add(e.panel().tab));
			}
		}
		return all;
	}

	private static String title(int page) {
		for (Entry e : list()) {
			if (e.panel().tab == page) {
				return e.name();
			}
		}
		return page == PANELS ? "All Panels" : categories().stream().filter(c -> c.page() == page).findFirst().map(Category::name).orElse("");
	}

	private static Icon iconOf(int page) {
		for (Entry e : list()) {
			if (e.panel().tab == page) {
				return new Icon(e.item(), e.icon());
			}
		}
		return page == PANELS ? categories().get(0).icon() : categories().stream().filter(c -> c.page() == page).findFirst().map(Category::icon).orElse(null);
	}

	private static void icon(GuiGraphicsExtractor g, Icon icon, int x, int y) {
		if (icon.item() != null) {
			g.item(icon.item(), x, y);
		} else {
			Panel.icon(g, icon.file(), x, y);
		}
	}

	private void go(int page) {
		tab = page;
		if (panels()) {
			lastPanel = page;
		}
		query = "";
		scroll = 0;
		if (search != null) {
			search.setFocused(false);
		}
		click();
		rebuildWidgets();
	}

	/** Un riquadro cliccato sullo schermo (Dock). */
	void open(Panel panel) {
		go(panel.tab);
	}

	/** Grandezza della finestra al 100% e larghezza del pannello con l'esempio. */
	private static final int W = 440;
	private static final int H = 250;
	private static final int PREVIEW = 150;
	/** Quanto è grande il contenuto: 1 = come l'interfaccia del gioco. */
	private float k = 1;
	private int preview = PREVIEW;
	/** Il pannello con l'esempio ci sta, a destra della finestra? Altrimenti l'esempio sta dentro. */
	private boolean beside = true;
	private Steps stepping;
	/** Percentuale scelta con la barra, prima di lasciare il mouse. */
	private Integer pending;

	/** Percentuali in cui il carattere resta nitido: con quello di Minecraft un pixel è sempre largo un numero intero di pixel. */
	private static List<Integer> steps() {
		var window = Minecraft.getInstance().getWindow();
		List<Integer> out = new ArrayList<>();
		if (Look.linear()) {
			for (int p = 50; p <= 150; p += 5) {
				add(out, p, p / 100f);
			}
			return out;
		}
		int gui = window.getGuiScale();
		for (int n = 1; n <= gui * 2; n++) {
			float size = n / (float) gui;
			if (size >= 0.5f && size <= 1.5f) {
				add(out, Math.round(size * 100), size);
			}
		}
		return out;
	}

	/** Più grande del normale solo se la finestra ci sta. */
	private static void add(List<Integer> out, int percent, float size) {
		var window = Minecraft.getInstance().getWindow();
		if (size <= 1 || W * size <= window.getGuiScaledWidth() - 6 && H * size <= window.getGuiScaledHeight() - 6) {
			out.add(percent);
		}
	}

	/** La percentuale nitida più vicina a quella scelta. */
	private static int display() {
		return near(steps(), Config.get().display);
	}

	private static int near(List<Integer> steps, int percent) {
		return steps.stream().min(Comparator.comparingInt(p -> Math.abs(p - percent))).orElse(100);
	}

	@Override
	protected void init() {
		k = display() / 100f;
		if (!Look.linear()) {
			int gui = minecraft.getWindow().getGuiScale();
			k = Math.round(k * gui) / (float) gui;
		}
		// da qui tutte le misure sono in unità del contenuto: la finestra resta grande uguale
		width = Math.round(minecraft.getWindow().getGuiScaledWidth() / k);
		height = Math.round(minecraft.getWindow().getGuiScaledHeight() / k);
		w = Math.min(Math.round(W / Math.min(k, 1)), width - 6);
		h = Math.min(Math.round(H / Math.min(k, 1)), height - 6);
		preview = Math.round(PREVIEW / k);
		beside = w + 2 * GAP + 2 + preview + 6 <= width;
		x = (width - w) / 2;
		if (beside) {
			x = Math.min(x, width - 4 - preview - GAP - 1 - w);
		}
		y = (height - h) / 2;
		dragging = null;
		barDragged = false;
		open = null;
		buttons.clear();
		boolean typing = search != null && search.isFocused();
		int box = searchW();
		search = new EditBox(Look.font(), x + w - 8 - box + 19, y + 10, box - 32, 9, Component.literal("Search"));
		search.setBordered(false);
		search.setMaxLength(30);
		search.setHint(Component.literal("Search...").withStyle(s -> s.withColor(0x787882)));
		search.setValue(query);
		search.setResponder(text -> {
			if (!text.equals(query)) {
				boolean was = query.isBlank();
				query = text;
				scroll = 0;
				open = null;
				if (was != query.isBlank()) {
					buttons();
				}
				layout();
			}
		});
		addRenderableWidget(search);
		if (typing) {
			setFocused(search);
			search.setFocused(true);
		}
		hex = new EditBox(Look.font(), 0, 0, 58, 13, Component.literal("Color"));
		hex.setMaxLength(7);
		hex.setValue(Config.get().borderColor);
		hex.setResponder(text -> {
			String value = text.startsWith("#") ? text.substring(1) : text;
			boolean valid = value.matches("[0-9A-Fa-f]{6}");
			hex.setTextColor(valid ? WHITE : 0xFFFF5555);
			if (valid) {
				Config.get().borderColor = value.toUpperCase();
			}
		});
		hex.visible = false;
		addRenderableWidget(hex);
		buttons();
		layout();
	}

	private void buttons() {
		Config c = Config.get();
		buttons.clear();
		int at = x + w - 8 - BUTTON;
		buttons.add(new Button("Done", at, this::onClose));
		if (searching()) {
			return;
		}
		Entry e = entry();
		if (e != null && board(e.panel())) {
			buttons.add(new Button("Join All", at - BUTTON - 4, () -> {
				c.attachBoard(true);
				rebuildWidgets();
			}));
			if (tab == BOARD) {
				buttons.add(new Button("Reset", at - 2 * (BUTTON + 4), () -> {
					c.resetBoard();
					rebuildWidgets();
				}));
			}
			return;
		}
		Runnable reset = switch (tab) {
			case COMMISSIONS -> c::resetCommissions;
			case GUILD -> c::resetGuild;
			case SACK -> c::resetSack;
			case COLLECTIONS -> c::resetCollections;
			case TIMERS -> c::resetTimers;
			case BONUSES -> c::resetBonuses;
			case MINIMAP -> c::resetMiniMap;
			case SESSION -> c::resetSession;
			case CLAUDE -> c::resetClaude;
			case BOT -> c::resetBot;
			case GOALS -> c::resetGoals;
			case PIN -> c::resetPanel;
			case COMPASS -> () -> c.compass = 0;
			case DROPS -> c::resetDrops;
			case HEALTH -> c::resetHealth;
			case PANELS -> () -> {
				c.resetLook();
				custom = false;
			};
			case MOBS -> () -> {
				c.resetMobs();
				c.resetModels();
			};
			default -> null;
		};
		if (reset != null) {
			buttons.add(new Button("Reset", at - BUTTON - 4, () -> {
				if (e != null) {
					Dock.leave(e.panel());
				}
				reset.run();
				// le opzioni leggono il riquadro: dopo il reset è un altro
				rebuildWidgets();
			}));
		}
		if (tab == SESSION) {
			buttons.add(new Button("Restart", at - 2 * (BUTTON + 4), SessionPanel::restart));
		}
	}

	private boolean searching() {
		return !query.isBlank();
	}

	private static boolean compact() {
		return Config.get().compactRows;
	}

	private boolean narrow() {
		return !searching() && (panels() || tab == MOBS);
	}

	/** Righe dell'elenco, con le spiegazioni già a capo. */
	private void layout() {
		rows.clear();
		int top = 0;
		if (searching()) {
			String q = query.strip().toLowerCase(Locale.ROOT);
			for (int page : pages()) {
				boolean all = title(page).toLowerCase(Locale.ROOT).contains(q);
				List<Option> found = options(page).stream().filter(o -> all || o.name().toLowerCase(Locale.ROOT).contains(q) || o.help().toLowerCase(Locale.ROOT).contains(q)).toList();
				if (found.isEmpty()) {
					continue;
				}
				rows.add(new Row(page, null, List.of(), top, 18));
				top += 18 + GAP;
				for (Option o : found) {
					top = add(page, o, top);
				}
			}
		} else {
			for (Option o : options(tab)) {
				top = add(tab, o, top);
			}
		}
		total = Math.max(0, top - GAP);
		scroll = Math.clamp(scroll, 0, Math.max(0, total - viewH()));
	}

	private int add(int page, Option o, int top) {
		int room = x1() - 6 - textX(o);
		if (!narrow()) {
			room -= (o instanceof Toggle ? 40 : control()) + 6;
		}
		List<FormattedCharSequence> help = compact() || o.help().isEmpty() ? List.of() : Look.font().split(mark(o.help()), room);
		int size = compact() ? 18 : help.isEmpty() ? 20 : (narrow() ? 21 : 19) + help.size() * 10;
		rows.add(new Row(page, o, help, top, size));
		return top + size + GAP;
	}

	/** Il testo con le lettere cercate in giallo. */
	private Component mark(String text) {
		String q = query.strip().toLowerCase(Locale.ROOT);
		int i = q.isEmpty() ? -1 : text.toLowerCase(Locale.ROOT).indexOf(q);
		if (i < 0) {
			return Component.literal(text);
		}
		return Component.literal(text.substring(0, i)).append(Component.literal(text.substring(i, i + q.length())).withStyle(s -> s.withColor(FOUND))).append(Component.literal(text.substring(i + q.length())));
	}

	private static String colorName() {
		for (String[] color : COLORS) {
			if (Config.get().borderColor.equalsIgnoreCase(color[1])) {
				return color[0];
			}
		}
		return CUSTOM;
	}

	/** La finestra copre questo punto dello schermo: lì il riquadro non prende i clic. */
	public boolean covers(double mx, double my) {
		return inside(mx / k, my / k);
	}

	private boolean inside(double mx, double my) {
		return in(mx, my, x, y, w, h) || side() && in(mx, my, x + w, y, GAP + 1 + preview, h) || open != null && in(mx, my, dropX(), listY(), control(), listH()) || dragging != null || stepping != null || barDragged;
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	/** Questa pagina ha l'esempio nel pannello a destra? */
	private boolean side() {
		return beside && !searching() && (panels() || tab == MOBS);
	}

	/** Fine dell'elenco dei riquadri: dopo i nomi c'è l'interruttore. */
	private int listEnd() {
		return LIST_NAMES + Look.switchW(entryH()) + 4;
	}

	/** Bordo sinistro della parte con le opzioni. */
	private int left() {
		return x + (panels() && !searching() ? listEnd() : SIDE);
	}

	private int x0() {
		return left() + 6;
	}

	private int x1() {
		return x + w - 9 - (tab == MOBS && !searching() && !side() ? BESIDE + 6 : 0);
	}

	private int textX(Option o) {
		return x0() + (o.icon() == null ? 7 : 27);
	}

	private int searchW() {
		// accanto deve starci il titolo più lungo, con la sua icona
		return Math.clamp(x + w - 8 - (x + (panels() ? listEnd() : SIDE)) - 116, 84, 130);
	}

	/** Parte in cui scorrono le opzioni. */
	private int viewY() {
		return y + 28;
	}

	private int viewH() {
		return h - 28 - 28 - (sample() == 0 ? 0 : sample() + 5);
	}

	/** Altezza dell'esempio sotto alle opzioni di un riquadro. */
	private int sample() {
		if (tab == HEALTH && !searching()) {
			return 96;
		}
		if (!panels() || searching() || side()) {
			return 0;
		}
		return Math.clamp(h - 56 - 5 - total, tab == PANELS ? 70 : 54, 100);
	}

	private int rowY(Row row) {
		return viewY() + row.top() - Math.round(scroll);
	}

	private Row colorRow() {
		return rows.stream().filter(r -> r.option() instanceof Color).findFirst().orElse(null);
	}

	private static String key(Row row) {
		return row.page() + " " + (row.option() == null ? "" : row.option().name());
	}

	/** La riga del menu a tendina aperto. */
	private Row openRow() {
		return open == null ? null : rows.stream().filter(r -> r.option() != null && key(r).equals(open)).findFirst().orElse(null);
	}

	/** Voci del menu a tendina aperto. */
	private int listCount() {
		Row row = openRow();
		return row == null ? 0 : row.option() instanceof Choice c ? c.values().length : COLORS.length;
	}

	private int listH() {
		return listCount() * 13 + 2;
	}

	/** Larghezza dei pulsanti con le scelte. */
	private int control() {
		return narrow() ? 86 : 100;
	}

	private int dropX() {
		return x1() - 6 - control();
	}

	private int sliderW() {
		return control() - 32;
	}

	/** Centro del controllo di una riga. */
	private int middle(Row row) {
		return rowY(row) + (narrow() && !compact() ? 10 : row.h() / 2);
	}

	/** Altezza di una riga dell'elenco dei riquadri. */
	private int entryH() {
		return Math.min(18, (h - 30) / list().size());
	}

	private int entryY(int i) {
		return y + 27 + i * entryH();
	}

	/** Riga dell'elenco dei riquadri sotto il mouse; -1 = Look, -3 = Move, -2 = nessuna. */
	private int entryAt(double mx, double my) {
		if (!panels() || searching()) {
			return -2;
		}
		for (int i = 0; i < 2; i++) {
			if (in(mx, my, topX(i), y + 6, topW(i), 16)) {
				return i == 0 ? -1 : -3;
			}
		}
		for (int i = 0; i < list().size(); i++) {
			if (in(mx, my, x + SIDE + 1, entryY(i), listEnd() - SIDE - 1, entryH())) {
				return i;
			}
		}
		return -2;
	}

	private int topX(int i) {
		return x + SIDE + 5 + i * 65;
	}

	/** "All Panels" è più lungo di "Move". */
	private static int topW(int i) {
		return i == 0 ? 62 : 38;
	}

	/** L'interruttore a destra della riga. */
	private boolean dot(double mx) {
		return mx >= x + listEnd() - Look.switchW(entryH()) - 7;
	}

	private int listY() {
		// sotto la sua riga, o sopra se non c'è posto
		Row row = openRow();
		int at = row == null ? y : middle(row);
		int size = listH();
		return at + 8 + size <= height ? at + 8 : at - 8 - size;
	}

	private Row rowAt(double mx, double my) {
		if (!in(mx, my, x0(), viewY(), x1() - x0(), viewH())) {
			return null;
		}
		for (Row row : rows) {
			if (in(mx, my, x0(), rowY(row), x1() - x0(), row.h())) {
				return row;
			}
		}
		return null;
	}

	private boolean clearAt(double mx, double my) {
		return !query.isEmpty() && in(mx, my, x + w - 21, y + 6, 13, 16);
	}

	// ----------------------------------------------------------------- disegno

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		// niente sfocatura del gioco: qui si deve vedere bene l'aspetto dei riquadri
		Look.fill(g, 0, 0, g.guiWidth(), g.guiHeight(), Anim.dim(this, 0x60000000));
	}

	/** Scelta sotto il mouse nel menu a tendina aperto: gli esempi la mostrano come se fosse già presa. */
	private Option tried;
	private int real;
	private String realColor;

	private void poke(int mx, int my) {
		Row row = openRow();
		int i = row == null || !in(mx, my, dropX(), listY(), control(), listH()) ? -1 : (my - listY() - 1) / 13;
		if (i < 0 || i >= listCount()) {
			return;
		}
		if (row.option() instanceof Choice c) {
			real = c.get().getAsInt();
			tried = c;
			c.set().accept(i);
		} else if (COLORS[i][1] != null) {
			realColor = Config.get().borderColor;
			tried = row.option();
			Config.get().borderColor = COLORS[i][1];
		}
	}

	private void unpoke() {
		if (tried instanceof Choice c) {
			c.set().accept(real);
		} else if (tried != null) {
			Config.get().borderColor = realColor;
		}
		tried = null;
	}

	/** Il valore scelto davvero. */
	private int value(Choice c) {
		return tried instanceof Choice t && t.name().equals(c.name()) ? real : c.get().getAsInt();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		// ogni pagina ha i suoi interruttori
		String was = Anim.owner("settings " + tab + query);
		try {
			window(g, mouseX, mouseY, delta);
		} finally {
			Anim.owner(was);
			unpoke();
		}
	}

	private void window(GuiGraphicsExtractor g, int screenX, int screenY, float delta) {
		int mouseX = (int) Math.floor(screenX / k);
		int mouseY = (int) Math.floor(screenY / k);
		poke(mouseX, mouseY);
		// lo stile cambia anche la finestra, il resto solo gli esempi
		boolean style = tab == 0 && tried != null && tried.name().equals("Style");
		Look.begin(1);
		Dock.draw(g, true);
		DropAlert.draw(g);
		if (tab != DROPS) {
			Compass.draw(g, tab == COMPASS);
		}
		boolean compass = tab != DROPS && !Dock.hovered() && !inside(mouseX, mouseY) && Compass.over(screenX, screenY);
		Dock.pick(g, Look.font(), entry() == null || searching() ? null : entry().panel(), compass);
		if (!style) {
			unpoke();
		}
		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().scale(k, k);
		Anim.open(g, this, x + w / 2f, y + h / 2f);
		Look.begin(k);
		if (tab == HEALTH) {
			// le righe dipendono da quello che si sceglie nella prima
			layout();
		}
		Look.box(g, x, y, w, h, BACK, EDGE);
		if (Look.linear()) {
			// la colonna delle schede è più scura
			Look.round(g, x + 0.4f, y + 0.4f, SIDE, h - 0.8f, 7, 0xFF0A0B0C, 0);
			g.fill(x + SIDE - 10, y + 1, x + SIDE, y + h - 1, 0xFF0A0B0C);
		} else if (Look.ore()) {
			g.fill(x + 1, y + 1, x + SIDE, y + h - 1, 0xFF3E3F41);
		}
		Look.head(g, x, y, w, 25);
		Look.fill(g, x + SIDE, y + (Look.ore() ? 26 : 1), x + SIDE + 1, y + h - 1, EDGE);
		g.text(Look.font(), Component.literal("Cave QoL").withStyle(Look::title), x + 10, y + 10, WHITE, true);
		for (int i = 0; i < categories().size(); i++) {
			Category c = categories().get(i);
			int ty = y + 28 + i * TAB;
			boolean open = !searching() && (c.page() == PANELS ? panels() : tab == c.page());
			boolean over = in(mouseX, mouseY, x + 1, ty, SIDE - 1, TAB);
			if (Look.linear()) {
				if (open || over) {
					Look.row(g, x + 3, ty + 1, SIDE - 5, TAB - 2, open ? MID : 0xFF26262C);
				}
				Look.symbol(g, i, x + 8, ty + 3, open ? WHITE : 0xFF9CA0A8);
				g.text(Look.font(), open ? Component.literal(c.name()).withStyle(Look::title) : Component.literal(c.name()), x + 28, ty + 7, open || over ? WHITE : 0xFFB4B8BF, true);
				continue;
			}
			if (Look.ore()) {
				if (open) {
					Look.primary(g, x + 3, ty + 1, SIDE - 4, TAB - 1, false);
				} else {
					Look.button(g, x + 3, ty + 1, SIDE - 4, TAB - 1, over);
				}
			} else if (open) {
				Look.fill(g, x + 1, ty, x + SIDE, ty + TAB, MID);
				Look.fill(g, x + 1, ty, x + 3, ty + TAB, ON);
			}
			icon(g, c.icon(), x + (Look.ore() ? 5 : 7), ty + (Look.ore() ? 2 : 3));
			g.text(Look.font(), c.name(), x + (Look.ore() ? 24 : 27), ty + (Look.ore() ? 6 : 7), open || over || Look.ore() ? WHITE : SUB, true);
		}
		boolean list = panels() && !searching();
		if (list) {
			entries(g, mouseX, mouseY);
		}
		// titolo e ricerca
		int tx = left() + 8;
		if (searching()) {
			g.text(Look.font(), Component.literal("Results").withStyle(Look::title), tx, y + 10, WHITE, true);
		} else {
			icon(g, iconOf(tab), tx, y + 6);
			g.text(Look.font(), Component.literal(title(tab)).withStyle(Look::title), tx + 20, y + 10, WHITE, true);
		}
		int sw = searchW();
		int sx = x + w - 8 - sw;
		Look.box(g, sx, y + 6, sw, 16, 0xFF101014, search.isFocused() || in(mouseX, mouseY, sx, y + 6, sw, 16) ? SUB : EDGE);
		g.item(magnifier(), sx + 1, y + 6);
		if (!query.isEmpty()) {
			cross(g, x + w - 18, y + 11, clearAt(mouseX, mouseY) ? WHITE : SUB);
		}
		cards(g, mouseX, mouseY);
		if (!style) {
			poke(mouseX, mouseY);
		}
		Row hot = open != null ? openRow() : rowAt(mouseX, mouseY);
		Integer draw = hot != null && hot.option() != null && hot.option().name().equals("Cosmetic Draw") ? rowY(hot) : null;
		if (draw != null) {
			// passando sulla riga o scegliendo dal menu a tendina
			int room = Math.round(Math.min(230, width - x - w - 12) * k);
			if (room >= 120) {
				int px = x + w + GAP + 1;
				float s = (room - 12) / (float) RollScreen.SAMPLE_W;
				int tall = Math.round((RollScreen.SAMPLE_H * s + 37) / k);
				int py = Math.clamp(draw - 20, y, y + h - tall);
				Look.box(g, px, py, Math.round(room / k), tall, BACK, EDGE);
				Look.head(g, px, py, Math.round(room / k), 25);
				g.text(Look.font(), Component.literal("Preview").withStyle(Look::title), px + 10, py + 10, WHITE, true);
				g.pose().pushMatrix();
				g.pose().scale(1 / k, 1 / k);
				Look.begin(1);
				RollScreen.sample(g, Config.get().roll, (px + 6) * k, (py + 31) * k, s);
				g.pose().popMatrix();
				Look.begin(k);
			}
		} else if (side()) {
			beside(g);
		} else {
			example(g);
		}
		if (!style) {
			unpoke();
		}
		for (Button b : buttons) {
			boolean on = in(mouseX, mouseY, b.x(), y + h - 22, BUTTON, 16);
			if (b.name().equals("Done")) {
				Look.primary(g, b.x(), y + h - 22, BUTTON, 16, on);
			} else {
				box(g, b.x(), y + h - 22, BUTTON, 16, on);
			}
			g.centeredText(Look.font(), b.name(), b.x() + BUTTON / 2, y + h - 18, WHITE);
		}
		Row color = colorRow();
		hex.visible = custom && color != null && middle(color) - 7 >= viewY() && middle(color) + 7 <= viewY() + viewH();
		if (hex.visible) {
			hex.setPosition(dropX() + 13, middle(color) - 7);
		}
		g.nextStratum();
		super.extractRenderState(g, mouseX, mouseY, delta);
		if (open != null) {
			dropdown(g, mouseX, mouseY);
		} else if (undo != null) {
			tip(g, undo, "Changed. Click to go back to " + original(undo) + ".");
		} else if (compact()) {
			hint(g, mouseX, mouseY);
		}
		g.pose().popMatrix();
	}

	private String pointed = "";
	private long pointedAt;

	/** Con le righe compatte la spiegazione compare fermandosi sopra a un'opzione. */
	private void hint(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Row row = dragging != null || stepping != null || barDragged ? null : rowAt(mouseX, mouseY);
		String now = row == null || row.option() == null ? "" : key(row);
		long time = System.currentTimeMillis();
		if (!now.equals(pointed)) {
			pointed = now;
			pointedAt = time;
		}
		if (now.isEmpty() || row.option().help().isEmpty() || time - pointedAt < 250) {
			return;
		}
		tip(g, row, row.option().help());
	}

	/** Una scritta sotto a una riga. */
	private void tip(GuiGraphicsExtractor g, Row row, String text) {
		List<FormattedCharSequence> lines = Look.font().split(Component.literal(text), 190);
		int wide = 0;
		for (FormattedCharSequence line : lines) {
			wide = Math.max(wide, Look.font().width(line));
		}
		int tall = lines.size() * 10 + 7;
		int hx = Math.min(textX(row.option()), x1() - wide - 12);
		int hy = rowY(row) + row.h() + 1;
		if (hy + tall > y + h - 4) {
			hy = rowY(row) - tall - 1;
		}
		g.nextStratum();
		Look.box(g, hx, hy, wide + 12, tall, 0xFF101014, SUB);
		for (int i = 0; i < lines.size(); i++) {
			g.text(Look.font(), lines.get(i), hx + 6, hy + 4 + i * 10, WHITE, true);
		}
	}

	private static ItemStack magnifier;

	private static ItemStack magnifier() {
		if (magnifier == null) {
			magnifier = PinData.model(Items.BOOK, "craft_search");
		}
		return magnifier;
	}

	private static void cross(GuiGraphicsExtractor g, int x, int y, int color) {
		for (int k = 0; k < 5; k++) {
			Look.fill(g, x + k, y + k, x + k + 1, y + k + 1, color);
			Look.fill(g, x + 4 - k, y + k, x + 5 - k, y + k + 1, color);
		}
	}

	private void cards(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		undo = null;
		lastY = mouseY;
		int top = viewY();
		int bottom = top + viewH();
		int from = x0();
		int to = x1();
		Row hover = open != null ? openRow() : dragging != null || stepping != null || barDragged ? null : rowAt(mouseX, mouseY);
		g.enableScissor(from, top, to, bottom);
		for (Row row : rows) {
			int ry = rowY(row);
			if (ry + row.h() <= top || ry >= bottom) {
				continue;
			}
			if (row.option() == null) {
				if (Look.classic()) {
					g.fill(from, ry, to, ry + row.h(), row == hover ? 0xFF3C3C45 : MID);
				} else {
					Look.button(g, from, ry, to - from, row.h(), row == hover);
				}
				icon(g, iconOf(row.page()), from + 4, ry + 1);
				g.text(Look.font(), mark(title(row.page())).copy().withStyle(Look::title), from + 25, ry + 5, WHITE, true);
				String go = "Open >";
				g.text(Look.font(), go, to - 6 - Look.font().width(go), ry + 5, row == hover ? WHITE : HELP, true);
				continue;
			}
			card(g, row, ry, row == hover, mouseX);
		}
		g.disableScissor();
		if (rows.isEmpty()) {
			g.centeredText(Look.font(), "Nothing found", (from + to) / 2, top + 40, SUB);
		}
		if (total > viewH()) {
			int size = Math.max(16, viewH() * viewH() / total);
			int at = top + Math.round((viewH() - size) * scroll / (total - viewH()));
			Look.scroll(g, to + 2, top, 3, bottom - top, at, size, barDragged || in(mouseX, mouseY, to + 1, top, 6, viewH()));
		}
	}

	// --------------------------------------------- opzioni cambiate

	/** Riga con il pallino sotto il mouse. */
	private Row undo;
	private int lastY;

	private int mouseY() {
		return lastY;
	}

	/** Valore di partenza di ogni opzione, per pagina e nome. Accesi e dimensione dei riquadri no: li decide la disposizione scelta. */
	private static final java.util.Map<String, Integer> ORIGINAL = new java.util.HashMap<>();

	private static Integer value(Option o) {
		return switch (o) {
			case Toggle t -> t.name().equals("Show Panel") || t.name().equals("Scoreboard as Panels") ? null : t.get().getAsBoolean() ? 1 : 0;
			case Slider s -> s.name().equals("Size") ? null : (Integer) s.get().getAsInt();
			case Choice c -> c.get().getAsInt();
			case Steps s -> s.get().getAsInt();
			case Color c -> Config.get().borderRgb();
			case Action a -> null;
		};
	}

	private static Integer originalOf(int page, Option o) {
		if (ORIGINAL.isEmpty()) {
			Config d = Config.fresh();
			Config.with(d, () -> {
				for (int p : pages()) {
					options(p).forEach(one -> ORIGINAL.put(p + " " + one.name(), value(one)));
				}
				// le righe della vita cambiano con la prima
				for (int mode = 0; mode < HealthHud.MODES.length; mode++) {
					d.healthMode = mode;
					options(HEALTH).forEach(one -> ORIGINAL.putIfAbsent(HEALTH + " " + one.name(), value(one)));
				}
				return null;
			});
		}
		return ORIGINAL.get(page + " " + o.name());
	}

	private boolean changed(Row row) {
		// mentre si guarda una scelta di un menu a tendina conta quella vera
		if (row.option() == null || tried != null && tried.name().equals(row.option().name())) {
			return false;
		}
		Integer first = originalOf(row.page(), row.option());
		return first != null && !first.equals(value(row.option()));
	}

	/** Il valore di partenza, scritto. */
	private static String original(Row row) {
		int v = originalOf(row.page(), row.option());
		return switch (row.option()) {
			case Toggle t -> v == 1 ? "On" : "Off";
			case Choice c -> c.values()[v];
			case Color c -> COLORS[0][0];
			default -> v + "%";
		};
	}

	private void reset(Row row) {
		int v = originalOf(row.page(), row.option());
		switch (row.option()) {
			case Toggle t -> t.set().accept(v == 1);
			case Slider s -> s.set().accept(v);
			case Choice c -> c.set().accept(v);
			case Steps s -> s.set().accept(v);
			case Color c -> {
				Config.get().borderColor = Config.GRAY;
				custom = false;
			}
			case Action a -> {
			}
		}
	}

	/** Il pallino, subito dopo il nome. */
	private int resetX(Row row) {
		return textX(row.option()) + Look.font().width(row.option().name()) + 6;
	}

	private void card(GuiGraphicsExtractor g, Row row, int ry, boolean over, int mouseX) {
		Option option = row.option();
		int from = x0();
		int to = x1();
		int right = to - 6;
		int mid = middle(row);
		Look.box(g, from, ry, to - from, row.h(), CARD, over ? OFF : CARD_EDGE);
		boolean off = option instanceof Toggle t && !t.get().getAsBoolean();
		int tx = textX(option);
		if (option.icon() != null) {
			icon(g, option.icon(), from + 6, ry + (row.h() - 16) / 2);
		}
		g.text(Look.font(), mark(option.name()), tx, ry + (compact() ? 5 : row.help().isEmpty() || narrow() ? 6 : 5), off ? SUB : WHITE, true);
		if (changed(row)) {
			// cambiata: il pallino la rimette com'era
			int rx = resetX(row);
			int ny = ry + (compact() ? 5 : row.help().isEmpty() || narrow() ? 6 : 5);
			boolean on = over && in(mouseX, mouseY(), rx - 3, ry, 11, 17);
			Look.round(g, rx, ny + 1, 5, 5, 2.5f, on ? WHITE : 0xFFFFC83C, 0);
			undo = on ? row : undo;
		}
		for (int i = 0; i < row.help().size(); i++) {
			g.text(Look.font(), row.help().get(i), tx, ry + (narrow() ? 18 : 16) + i * 10, HELP, true);
		}
		switch (option) {
			case Toggle t -> Look.toggle(g, Look.font(), right, mid, !off);
			case Slider s -> {
				int value = s.get().getAsInt();
				int sx = dropX();
				int at = sx + Math.round(sliderW() * (value - s.min()) / (float) (s.max() - s.min()));
				if (Look.classic()) {
					g.fill(sx, mid - 1, sx + sliderW(), mid + 1, EDGE);
					g.fill(sx, mid - 1, at, mid + 1, SUB);
					g.fill(at - 2, mid - 4, at + 2, mid + 4, WHITE);
				} else {
					Look.line(g, sx, mid - 1, sliderW(), 2, (at - sx) / (double) sliderW(), EDGE, Look.linear() ? 0xFF5E6AD2 : ON);
					g.nextStratum();
					Look.knob(g, at, mid);
				}
				String text = value + "%";
				g.text(Look.font(), text, right - Look.font().width(text), mid - 4, SUB, true);
			}
			case Steps s -> {
				List<Integer> steps = s.steps().get();
				int value = pending != null ? pending : s.get().getAsInt();
				int last = steps.size() - 1;
				int sx = dropX() + 4;
				int wide = sliderW() - 4;
				int now = steps.indexOf(near(steps, value));
				int color = Look.linear() ? 0xFF5E6AD2 : ON;
				Look.line(g, sx, mid - 1, wide, 2, last == 0 ? 1 : now / (double) last, EDGE, color);
				g.nextStratum();
				for (int i = 0; i <= last && last < 9; i++) {
					int at = sx + Math.round(wide * i / (float) Math.max(1, last));
					Look.fill(g, at - 1, mid - 3, at + 1, mid + 3, i <= now ? color : SUB);
				}
				g.nextStratum();
				Look.knob(g, sx + Math.round(wide * now / (float) Math.max(1, last)), mid);
				String text = value + "%";
				g.text(Look.font(), text, right - Look.font().width(text), mid - 4, SUB, true);
			}
			case Choice c -> {
				box(g, dropX(), mid - 7, control(), 14, over && mouseX >= dropX());
				g.text(Look.font(), c.values()[value(c)], dropX() + 6, mid - 4, WHITE, true);
				arrow(g, mid);
			}
			case Action a -> {
				box(g, dropX(), mid - 7, control(), 14, over);
				g.centeredText(Look.font(), a.label(), dropX() + control() / 2, mid - 4, WHITE);
			}
			case Color c -> {
				int dx = dropX();
				box(g, dx, mid - 7, control(), 14, over && mouseX >= dx);
				Look.fill(g, dx + 4, mid - 3, dx + 10, mid + 3, 0xFF000000 | Config.get().borderRgb());
				if (!custom) {
					g.text(Look.font(), colorName(), dx + 14, mid - 4, WHITE, true);
				}
				arrow(g, mid);
			}
		}
	}

	/** L'esempio in un pannello suo, a destra della finestra; è grande come nel gioco anche con il menu più piccolo. */
	private void beside(GuiGraphicsExtractor g) {
		long time = System.currentTimeMillis();
		float ms = Math.min(100, time - drawn);
		drawn = time;
		int px = x + w + GAP + 1;
		Look.box(g, px, y, preview, h, BACK, EDGE);
		Look.head(g, px, y, preview, 25);
		g.text(Look.font(), Component.literal("Preview").withStyle(Look::title), px + 10, y + 10, WHITE, true);
		int ex = Math.round((px + 6) * k);
		int ey = Math.round((y + 31) * k);
		int room = Math.round((preview - 12) * k);
		int tall = Math.round((h - 37) * k);
		g.pose().pushMatrix();
		g.pose().scale(1 / k, 1 / k);
		Look.begin(1);
		if (tab == MOBS) {
			Look.fill(g, ex, ey, ex + room, ey + 106, 0xFF24272C);
			DamageNumbers.example(g, Look.font(), ex + 1, ey + 12, room - 2, 93);
			g.nextStratum();
			Look.outline(g, ex, ey, room, 106, EDGE);
		} else if (tab == PANELS) {
			merging(g, ex, ey, room / 126f, ms);
		} else if (!Dock.sample(g, entry().panel(), ex, ey, room, tall, true)) {
			g.centeredText(Look.font(), "Empty right now", ex + room / 2, ey + 20, SUB);
		}
		g.pose().popMatrix();
		Look.begin(k);
	}

	/** Due riquadri che si uniscono, largo 126 per s. */
	private static void merging(GuiGraphicsExtractor g, int ex, int ey, float s, float ms) {
		g.pose().pushMatrix();
		g.pose().translate(ex, ey);
		g.pose().scale(s, s);
		Look.fill(g, 0, 0, 126, 79, 0xFF24272C);
		PanelBlur.draw(g, 1, 0, 0, 126, 79);
		Dock.example(g, 1, 1, 124, 77, ms);
		g.nextStratum();
		Look.outline(g, 0, 0, 126, 79, EDGE);
		g.pose().popMatrix();
	}

	/** L'esempio dal vivo, dentro alla finestra: accanto alle opzioni dei mob, sotto a quelle dei riquadri. */
	private void example(GuiGraphicsExtractor g) {
		long time = System.currentTimeMillis();
		float ms = Math.min(100, time - drawn);
		drawn = time;
		if (searching()) {
			return;
		}
		if (tab == MOBS) {
			int ex = x + w - 8 - BESIDE;
			int ey = viewY();
			Look.fill(g, ex, ey, ex + BESIDE, ey + 96, 0xFF24272C);
			DamageNumbers.example(g, Look.font(), ex + 1, ey + 10, BESIDE - 2, 85);
			g.nextStratum();
			Look.outline(g, ex, ey, BESIDE, 96, EDGE);
			g.centeredText(Look.font(), "How it looks", ex + BESIDE / 2, ey + 102, HELP);
			return;
		}
		int size = sample();
		if (size == 0) {
			return;
		}
		int ey = y + h - 28 - size;
		int from = left() + 6;
		int room = x + w - 8 - from;
		Look.fill(g, left() + 1, ey - 3, x + w - 1, ey - 2, CARD_EDGE);
		if (tab == HEALTH) {
			Look.fill(g, from, ey, from + room, ey + size, 0xFF24272C);
			PanelBlur.draw(g, 1, from, ey, room, size);
			g.nextStratum();
			HealthHud.example(g, Look.font(), from + 4, ey + 4, room - 8, size - 8);
			g.nextStratum();
			Look.outline(g, from, ey, room, size, EDGE);
			return;
		}
		if (tab == PANELS) {
			float s = size / 79f;
			merging(g, from + Math.round((room - 126 * s) / 2), ey, s, ms);
		} else if (!Dock.sample(g, entry().panel(), from, ey, room, size, false)) {
			g.centeredText(Look.font(), "Empty right now", from + room / 2, ey + size / 2 - 4, SUB);
		}
	}

	/** Freccina dei menu a tendina. */
	private void arrow(GuiGraphicsExtractor g, int mid) {
		for (int k = 0; k < 4; k++) {
			Look.fill(g, dropX() + control() - 11 + k, mid - 2 + k, dropX() + control() - 4 - k, mid - 1 + k, SUB);
		}
	}

	/** Il menu a tendina aperto; la scelta di adesso è verde. */
	private void dropdown(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Row row = openRow();
		if (row == null) {
			return;
		}
		g.nextStratum();
		int dx = dropX();
		int ly = listY();
		Look.box(g, dx, ly, control(), listH(), BACK, EDGE);
		Choice choice = row.option() instanceof Choice c ? c : null;
		for (int i = 0; i < listCount(); i++) {
			int cy = ly + 1 + i * 13;
			if (in(mouseX, mouseY, dx, cy, control(), 13)) {
				Look.fill(g, dx + 1, cy, dx + control() - 1, cy + 13, MID);
			}
			if (choice != null) {
				g.text(Look.font(), choice.values()[i], dx + 6, cy + 3, i == value(choice) ? Look.chosen(ON) : WHITE, true);
				continue;
			}
			if (COLORS[i][1] != null) {
				Look.fill(g, dx + 4, cy + 3, dx + 10, cy + 9, 0xFF000000 | Integer.parseInt(COLORS[i][1], 16));
			} else {
				g.text(Look.font(), "#", dx + 4, cy + 3, SUB, true);
			}
			g.text(Look.font(), COLORS[i][0], dx + 14, cy + 3, WHITE, true);
		}
	}


	/** Elenco dei riquadri. */
	private void entries(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int from = x + SIDE + 1;
		int to = x + listEnd();
		int over = entryAt(mouseX, mouseY);
		int size = entryH();
		Look.fill(g, to, y + (Look.ore() ? 26 : 1), to + 1, y + h - 1, EDGE);
		for (int i = 0; i < 2; i++) {
			box(g, topX(i), y + 6, topW(i), 16, over == (i == 0 ? -1 : -3));
			if (i == 0 && tab == PANELS) {
				Look.outline(g, topX(i), y + 6, topW(i), 16, Look.chosen(ON));
			}
			g.centeredText(Look.font(), i == 0 ? "All Panels" : "Move", topX(i) + topW(i) / 2, y + 10, WHITE);
		}
		for (int i = 0; i < list().size(); i++) {
			Entry e = list().get(i);
			int ry = entryY(i);
			boolean on = shown(e.panel());
			boolean open = e.panel().tab == tab;
			if (open) {
				Look.fill(g, from, ry, to, ry + size, MID);
			}
			int color = e.panel().accent() == 0 ? 0xFF55FFFE : e.panel().accent();
			Look.fill(g, from, ry, from + 2, ry + size, on ? color : 0xFF3A3A42);
			icon(g, e, from + 4, ry + (size - 16) / 2);
			g.text(Look.font(), e.name(), from + 23, ry + (size - 8) / 2, on ? WHITE : over == i || open ? SUB : OFF, true);
			Look.toggle(g, to - 4, ry, size, on);
		}
		// le icone dei riquadri spenti sono più scure
		g.nextStratum();
		for (int i = 0; i < list().size(); i++) {
			if (!shown(list().get(i).panel())) {
				Look.fill(g, from + 4, entryY(i), from + 20, entryY(i) + size, Look.color(list().get(i).panel().tab == tab ? MID : BACK) & 0xFFFFFF | 0xA0000000);
			}
		}
	}

	static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean over) {
		Look.button(g, x, y, w, h, over);
	}

	// ------------------------------------------------------------------- mouse

	private void slide(double mx) {
		double part = Math.clamp((mx - dropX()) / sliderW(), 0, 1);
		int value = (int) Math.round((dragging.min() + part * (dragging.max() - dragging.min())) / dragging.step()) * dragging.step();
		dragging.set().accept(Math.clamp(value, dragging.min(), dragging.max()));
	}

	private void slideBar(double my) {
		int size = Math.max(16, viewH() * viewH() / Math.max(1, total));
		double part = Math.clamp((my - viewY() - size / 2.0) / Math.max(1, viewH() - size), 0, 1);
		scroll = (float) (part * Math.max(0, total - viewH()));
	}

	private static void click() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
	}

	/** Lo stesso evento nelle unità del contenuto. */
	private MouseButtonEvent scaled(MouseButtonEvent event) {
		return new MouseButtonEvent(event.x() / k, event.y() / k, event.buttonInfo());
	}

	private void step(double mx) {
		List<Integer> steps = stepping.steps().get();
		double part = Math.clamp((mx - dropX() - 4) / (sliderW() - 4), 0, 1);
		pending = steps.get((int) Math.round(part * (steps.size() - 1)));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent real, boolean doubled) {
		MouseButtonEvent event = scaled(real);
		double mx = event.x();
		double my = event.y();
		if (event.button() != 0) {
			return super.mouseClicked(event, doubled);
		}
		if (open != null) {
			Row row = openRow();
			int i = (int) Math.floor((my - listY() - 1) / 13);
			boolean hit = row != null && in(mx, my, dropX(), listY(), control(), listH()) && i >= 0 && i < listCount();
			open = null;
			if (hit) {
				click();
				if (row.option() instanceof Choice c) {
					c.set().accept(i);
					// lo stile cambia carattere e misure possibili
					rebuildWidgets();
				} else {
					custom = COLORS[i][1] == null;
					if (!custom) {
						Config.get().borderColor = COLORS[i][1];
					}
					rebuildWidgets();
				}
			}
			return true;
		}
		if (!inside(mx, my) && tab != DROPS && Compass.over(real.x(), real.y())) {
			go(COMPASS);
			return true;
		}
		if (clearAt(mx, my)) {
			search.setValue("");
			click();
			return true;
		}
		for (int i = 0; i < categories().size(); i++) {
			if (in(mx, my, x + 1, y + 28 + i * TAB, SIDE - 1, TAB)) {
				int page = categories().get(i).page();
				if (searching() || !(page == PANELS ? panels() : tab == page)) {
					go(page == PANELS ? lastPanel : page);
				}
				return true;
			}
		}
		int entry = entryAt(mx, my);
		if (entry == -3) {
			click();
			Minecraft.getInstance().gui.setScreen(new MoveScreen(parent));
			return true;
		}
		if (entry >= -1) {
			Panel p = entry < 0 ? null : list().get(entry).panel();
			if (p != null && dot(mx)) {
				show(p, !shown(p));
				click();
			} else {
				go(p == null ? PANELS : p.tab);
			}
			return true;
		}
		for (Button b : List.copyOf(buttons)) {
			if (in(mx, my, b.x(), y + h - 22, BUTTON, 16)) {
				click();
				b.action().run();
				return true;
			}
		}
		if (total > viewH() && in(mx, my, x1() + 1, viewY(), 6, viewH())) {
			barDragged = true;
			slideBar(my);
			return true;
		}
		if (super.mouseClicked(event, doubled)) {
			return true;
		}
		// un clic altrove lascia la casella
		search.setFocused(false);
		setFocused(null);
		Row row = rowAt(mx, my);
		if (row == null) {
			return false;
		}
		if (row.option() == null) {
			go(row.page());
			return true;
		}
		if (changed(row) && in(mx, my, resetX(row) - 3, rowY(row), 11, 17)) {
			reset(row);
			click();
			rebuildWidgets();
			return true;
		}
		switch (row.option()) {
			case Action a -> {
				click();
				a.run().accept(this);
			}
			case Toggle t -> {
				t.set().accept(!t.get().getAsBoolean());
				click();
				layout();
			}
			case Slider s -> {
				if (mx >= dropX() - 4 && mx <= dropX() + sliderW() + 4) {
					dragging = s;
					slide(mx);
				}
			}
			case Steps s -> {
				if (mx >= dropX() - 4 && mx <= dropX() + sliderW() + 4) {
					stepping = s;
					step(mx);
				}
			}
			case Choice c -> {
				if (mx >= dropX()) {
					open = key(row);
					click();
				}
			}
			case Color c -> {
				if (mx >= dropX()) {
					open = key(row);
					click();
				}
			}
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent real, double dx, double dy) {
		MouseButtonEvent event = scaled(real);
		if (stepping != null) {
			step(event.x());
			return true;
		}
		if (dragging != null) {
			slide(event.x());
			return true;
		}
		if (barDragged) {
			slideBar(event.y());
			return true;
		}
		return super.mouseDragged(event, dx / k, dy / k);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent real) {
		MouseButtonEvent event = scaled(real);
		if (stepping != null) {
			// la pagina cambia solo adesso: altrimenti la barra scapperebbe da sotto il mouse
			Steps s = stepping;
			int value = pending;
			stepping = null;
			pending = null;
			if (value != s.get().getAsInt()) {
				s.set().accept(value);
				click();
				rebuildWidgets();
			}
			return true;
		}
		dragging = null;
		barDragged = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double realX, double realY, double dx, double dy) {
		double mx = realX / k;
		double my = realY / k;
		if (open == null && inside(mx, my)) {
			scroll = Math.clamp(scroll - (float) dy * 16, 0, Math.max(0, total - viewH()));
			return true;
		}
		return super.mouseScrolled(mx, my, dx, dy);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().gui.setScreen(parent);
	}

	@Override
	public void removed() {
		Config.save();
		if (vaults != Config.get().fullVaults) {
			// lo sa solo il plugin dei PV: glielo si dice una volta, uscendo
			vaults = Config.get().fullVaults;
			VaultData.settings();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
