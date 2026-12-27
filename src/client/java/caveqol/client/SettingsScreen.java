package caveqol.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Impostazioni: categorie a sinistra, opzioni a destra, spiegazione in basso. */
public class SettingsScreen extends Screen {
	private static final int W = 410;
	private static final int H = 240;
	private static final int SIDE = 84;
	/** Altezza di una scheda. */
	private static final int TAB = 16;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int SUB = 0xFFA5A5AF;
	private static final int BACK = 0xFF1A1A1E;
	private static final int MID = 0xFF2E2E35;
	private static final int EDGE = 0xFF4E4E58;
	private static final int ON = 0xFF55FF55;
	private static final int OFF = 0xFF787882;
	/** Schede a sinistra e la pagina che aprono; Panels apre l'ultimo riquadro scelto. */
	private static final String[] TABS = {"General", "Screens", "Panels", "Compass", "Rare Drops", "Mobs"};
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
	static final int BONUSES = 19;
	static final int MINIMAP = 20;
	/** Le schermate della mod al posto dei menu del server. */
	static final int SCREENS = 21;
	/** Riga di Border Color nella pagina Look and Merging. */
	private static final int COLOR_ROW = 8;
	/** Elenco dei riquadri: da SIDE a LIST_END. */
	private static final int LIST_END = 200;
	private static final int ROW = 15;
	/** I due pulsanti sopra all'elenco: Look (l'aspetto) e Move (MoveScreen). */
	private static final int TOP_W = 52;
	private static final int TOP_H = 27;
	private static ItemStack look;
	private static ItemStack move;

	/** Un riquadro nell'elenco; l'icona è un oggetto o, se vuoto, un disegno della mod. */
	private record Entry(Panel panel, String name, ItemStack item, String icon) {
	}

	private static List<Entry> list;

	/** Con il riquadro degli owner le righe sono una in più: un po' più strette. */
	private static int row() {
		return Math.min(ROW, (H - 39) / list().size());
	}

	private static List<Entry> list() {
		if (list != null && Panel.CLAUDE.allowed() != (list.getLast().panel() == Panel.CLAUDE)) {
			list = null;
		}
		if (list == null) {
			list = List.of(
					new Entry(Panel.BOARD, "Title", PinData.model(Items.COMPASS, "guide_menu"), null),
					new Entry(Panel.MINING, "Mining Level", PinData.model(Items.STONE_PICKAXE, "guide_mining"), null),
					new Entry(Panel.PET, "Pet", PinData.model(Items.BONE, "menu_pets"), null),
					new Entry(Panel.PARTY, "Party", PinData.model(Items.CLOCK, "stat_cat_misc"), null),
					new Entry(Panel.OBJECTIVES, "Objectives", PinData.model(Items.BOOK, "menu_guide"), null),
					new Entry(Panel.PIN, "Pinned Recipe", PinData.model(Items.TRIPWIRE_HOOK, "menu_pin"), null),
					new Entry(Panel.COMMISSIONS, "Commissions", PinData.model(Items.PAPER, "menu_commissions"), null),
					new Entry(Panel.GUILD, "Guild Quests", PinData.model(PinData.vanilla("purple_banner"), "menu_guild"), null),
					new Entry(Panel.SACK, "Guild Sack", PinData.model(Items.PLAYER_HEAD, "menu_sack"), null),
					new Entry(Panel.COLLECTIONS, "Collections", PinData.model(Items.PAINTING, "menu_collections"), null),
					new Entry(Panel.TIMERS, "Timers", null, "timers"),
					new Entry(Panel.BONUSES, "Bonuses", null, "bonuses"),
					new Entry(Panel.MAP, "Minimap", null, "map"),
					new Entry(Panel.SESSION, "Session", null, "session"),
					new Entry(Panel.GOALS, "Drop Goals", PinData.model(Items.BOOK, "mob_index"), null));
			if (Panel.CLAUDE.allowed()) {
				list = new ArrayList<>(list);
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

	private static int page(int i) {
		return switch (i) {
			case 0 -> 0;
			case 1 -> SCREENS;
			case 2 -> lastPanel;
			case 3 -> COMPASS;
			case 4 -> DROPS;
			default -> MOBS;
		};
	}

	private static boolean open(int i) {
		return i == 2 ? panels() : tab == page(i);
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

		String help();
	}

	private record Toggle(String name, String help, BooleanSupplier get, Consumer<Boolean> set) implements Option {
	}

	private record Slider(String name, String help, int min, int max, int step, IntSupplier get, IntConsumer set) implements Option {
	}

	/** Scelta tra più valori: ogni clic passa al prossimo. */
	private record Choice(String name, String help, String[] values, IntSupplier get, IntConsumer set) implements Option {
	}

	private record Color(String name, String help) implements Option {
	}

	private record Button(String name, int x, Runnable action) {
	}

	private final Screen parent;
	private final List<Option> options = new ArrayList<>();
	private final List<Button> buttons = new ArrayList<>();
	private int x;
	private int y;
	private Slider dragging;
	private boolean colorsOpen;
	private boolean custom;
	private EditBox hex;
	private long drawn;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Cave QoL"));
		this.parent = parent;
		custom = colorName().equals(CUSTOM);
	}

	@Override
	protected void init() {
		x = (width - W) / 2;
		y = Math.max(0, (height - H) / 2);
		dragging = null;
		colorsOpen = false;
		options.clear();
		buttons.clear();
		hex = null;
		Config c = Config.get();
		int right = x + W - 10;
		if (tab == 0) {
			options.add(new Toggle("Still Menu Icons", "Icons in the server menus no longer jump to the cursor when you click them.",
					() -> c.stillMenuIcons, v -> c.stillMenuIcons = v));
			options.add(new Toggle("Trails", "Draws the trails from /cosmetics just like in their preview. Off: the normal game particles.", () -> c.trails, v -> c.trails = v));
			options.add(new Toggle("Fishing Bar", "Draws the bar that shows when to reel in. Off: the simple bar of the server.", () -> c.fishBar, v -> c.fishBar = v));
			options.add(new Toggle("Search in Menus", "Type in the search bar of JEI: in the open menu the items that don't match turn dark. Write # to search in the descriptions.",
					() -> c.menuSearch, v -> c.menuSearch = v));
			options.add(new Toggle("Lock Items", "Hover an item in your inventory and press L to lock it: it can't be dropped, traded or put in the Trash.", () -> c.itemLock, v -> c.itemLock = v));
			options.add(new Toggle("Update Messages", "Tells you in chat, once an hour, when there is a new version of this mod.", () -> c.updateMessages, v -> c.updateMessages = v));
		} else if (tab == SCREENS) {
			options.add(new Toggle("Custom Heart of the Cave", "Shows the whole Heart of the Cave and Heart of the Tide on one screen. Turn it off to go back to the normal server menu.",
					() -> c.fullHotc, v -> c.fullHotc = v));
			options.add(new Toggle("Custom Guild Tree", "Shows the whole Guild Tree on one screen. Turn it off to go back to the normal server menu.",
					() -> c.fullGuildTree, v -> c.fullGuildTree = v));
			options.add(new Toggle("Custom Enchant Library", "Shows all the trees of the Enchant Library on one screen. Turn it off to go back to the normal server menu.",
					() -> c.fullLibrary, v -> c.fullLibrary = v));
			options.add(new Toggle("Custom Enchanting", "Shows all your gear and its enchants on one screen when you use the enchanting table. Turn it off to go back to the normal server menu.",
					() -> c.fullEnchants, v -> c.fullEnchants = v));
			options.add(new Toggle("Custom Stats", "Shows all your stats and where they come from on one screen. Turn it off to go back to the normal server menu.",
					() -> c.fullStats, v -> c.fullStats = v));
			options.add(new Toggle("Custom Aquarium", "Shows your trophy fish swimming in one big tank. Turn it off to go back to the normal server menu.",
					() -> c.fullAquarium, v -> c.fullAquarium = v));
			options.add(new Toggle("Custom Travel Map", "Shows a map of the cave when you use Fast Travel. Turn it off to go back to the normal server menu.",
					() -> c.travelMap, v -> c.travelMap = v));
			options.add(new Choice("Cosmetic Draw", "The animation when you draw a cosmetic with Trophy Dust. Click to skip it. Off: the normal server menu.", RollScreen.STYLES, () -> c.roll, v -> c.roll = v));
		} else if (tab == COMMISSIONS) {
			options.add(show("Shows your active commissions in their own panel.", Panel.COMMISSIONS));
			options.add(new Toggle("Keep in Scoreboard", "Also keeps the pinned commissions in the scoreboard.",
					() -> c.commissionsInScoreboard, v -> c.commissionsInScoreboard = v));
			options.add(size(Panel.COMMISSIONS));
			reset(right, Panel.COMMISSIONS, c::resetCommissions);
		} else if (tab == GUILD) {
			options.add(show("Shows the quests of your guild and when they change.", Panel.GUILD));
			options.add(new Toggle("Keep in Scoreboard", "Also keeps the pinned guild quests in the scoreboard.",
					() -> c.guildInScoreboard, v -> c.guildInScoreboard = v));
			options.add(new Toggle("Hide Completed", "Hides the quests you have finished. When all are done the panel disappears, and Timers shows when new ones come.",
					() -> c.guildHideDone, v -> c.guildHideDone = v));
			options.add(size(Panel.GUILD));
			reset(right, Panel.GUILD, c::resetGuild);
		} else if (tab == SACK) {
			options.add(show("Shows how much your guild needs for the next bonus of each resource. Click it to donate.", Panel.SACK));
			options.add(new Choice("Resources", "Closest: only the ones nearest to their next level.", QuestPanel.ROWS, () -> c.sackRows, v -> c.sackRows = v));
			options.add(size(Panel.SACK));
			reset(right, Panel.SACK, c::resetSack);
		} else if (tab == COLLECTIONS) {
			options.add(show("Shows how much you need for the next level of your collections. Click one to open it.", Panel.COLLECTIONS));
			options.add(new Choice("Collections", "Current Only: the one of the last block you mined, or those of the lake you are fishing in. All: every collection you have started.", QuestPanel.COLLECTION_ROWS, () -> c.collectionRows, v -> c.collectionRows = v));
			options.add(new Choice("Levels", "Not Maxed: hides the collections at their last level.", QuestPanel.COLLECTION_LEVELS, () -> c.collectionLevels, v -> c.collectionLevels = v));
			options.add(size(Panel.COLLECTIONS));
			reset(right, Panel.COLLECTIONS, c::resetCollections);
		} else if (tab == TIMERS) {
			options.add(show("Shows how long until the next weather, the new guild quests and your abilities. Click one to open its menu.", Panel.TIMERS));
			options.add(new Choice("Style", "Strip: only icons and times. List: also the names.", TimersPanel.STYLES, () -> c.timerStyle, v -> c.timerStyle = v));
			options.add(size(Panel.TIMERS));
			reset(right, Panel.TIMERS, c::resetTimers);
		} else if (tab == BONUSES) {
			options.add(show("Shows the bonuses you have right now, such as Momentum, your pickaxe ability or the weather. Timers then only shows what you are waiting for.", Panel.BONUSES));
			options.add(new Choice("Style", "List: with a bar for the time left. Strip: small icons. Totals: added up for each stat.", BonusPanel.STYLES, () -> c.bonusStyle, v -> c.bonusStyle = v));
			options.add(size(Panel.BONUSES));
			reset(right, Panel.BONUSES, c::resetBonuses);
		} else if (tab == MINIMAP) {
			options.add(show("Shows the cave around you. Blue dots are your party, green dots are your guild. Click it to open the full map.", Panel.MAP));
			options.add(new Choice("Style", "Title: the zone on top. Compact: only the map. Places: also the three closest places.", MapPanel.STYLES, () -> c.miniStyle, v -> c.miniStyle = v));
			options.add(new Choice("Direction", "Follow You: what is in front of you is always on top. North Up: the map never turns.", MapPanel.DIRECTIONS, () -> c.miniDirection, v -> c.miniDirection = v));
			options.add(new Choice("Zoom", "How much of the cave you see around you.", MapPanel.ZOOMS, () -> c.miniZoom, v -> c.miniZoom = v));
			options.add(size(Panel.MAP));
			reset(right, Panel.MAP, c::resetMiniMap);
		} else if (tab == SESSION) {
			options.add(show("Shows what you did since you joined. The time stops when you don't mine for a minute.", Panel.SESSION));
			options.add(new Choice("Style", "Short: only the speed. Full: also what you collected.", SessionPanel.STYLES, () -> c.sessionStyle, v -> c.sessionStyle = v));
			options.add(new Choice("Show Speed", "Blocks and Mining XP per hour or per minute.", SessionPanel.RATES, () -> c.sessionRate, v -> c.sessionRate = v));
			options.add(new Choice("Update Every", "How often the numbers change. Rare drops are always shown at once.", SessionPanel.UPDATES, () -> c.sessionUpdate, v -> c.sessionUpdate = v));
			options.add(size(Panel.SESSION));
			buttons.add(new Button("Restart", right - 188, SessionPanel::restart));
			reset(right, Panel.SESSION, c::resetSession);
		} else if (tab == CLAUDE) {
			options.add(show("Shows what Claude is working on, step by step, and when it needs an answer from you. Only owners can see it.", Panel.CLAUDE));
			options.add(size(Panel.CLAUDE));
			reset(right, Panel.CLAUDE, c::resetClaude);
		} else if (tab == GOALS) {
			options.add(show("Shows how many kills are left at most for the drops you want. Right-click a mob in the Mob Index to add its drop.", Panel.GOALS));
			options.add(new Choice("Style", "List: up to three drops. Full and Compact: only the last one you added.", GoalsPanel.STYLES, () -> c.goalStyle, v -> c.goalStyle = v));
			options.add(size(Panel.GOALS));
			reset(right, Panel.GOALS, c::resetGoals);
		} else if (tab == COMPASS) {
			options.add(new Choice("Compass", "Right-click a place in Fast Travel to see where it is. Always: the compass is there even without a place.", Compass.MODES, () -> c.compass, v -> c.compass = v));
			reset(right, null, () -> c.compass = 0);
		} else if (tab == DROPS) {
			options.add(new Toggle("Show Alerts", "Shows an alert when you find a rare drop.", () -> c.dropAlerts, v -> c.dropAlerts = v));
			options.add(new Choice("Style", "By Rarity: Legendary drops in the center, the others in the corner.", DropAlert.STYLES, () -> c.dropStyle, v -> c.dropStyle = v));
			options.add(new Choice("Corner", "Where the small alerts appear.", DropAlert.CORNERS, () -> c.dropCorner, v -> c.dropCorner = v));
			options.add(new Choice("From Rarity", "Drops less rare than this don't show an alert.", DropAlert.RARITIES, () -> c.dropRarity, v -> c.dropRarity = v));
			options.add(new Toggle("Sound", "Plays a sound with the alert.", () -> c.dropSound, v -> c.dropSound = v));
			reset(right, null, c::resetDrops);
		} else if (tab == MOBS) {
			options.add(new Toggle("Health Bars", "Shows a health bar above the mobs instead of their name.", () -> c.mobBars, v -> c.mobBars = v));
			options.add(new Choice("Bar Style", "Minimal: the name only shows for a moment when you hit the mob.", MobBars.STYLES, () -> c.barStyle, v -> c.barStyle = v));
			options.add(new Slider("Bar Size", "How big the health bars are.", 50, 200, 5, () -> c.barSize, v -> c.barSize = v));
			options.add(new Toggle("Damage Numbers", "Shows the damage you deal with new numbers.", () -> c.damageNumbers, v -> c.damageNumbers = v));
			options.add(new Choice("Number Style", "Sum: quick hits on the same mob add up to one number.", DamageNumbers.STYLES, () -> c.damageStyle, v -> c.damageStyle = v));
			options.add(new Slider("Number Size", "How big the damage numbers are.", 50, 200, 5, () -> c.damageSize, v -> c.damageSize = v));
			options.add(new Toggle("New Mob Models", "Every ore mob has its own look and moves in its own way.", () -> c.mobModels, v -> c.mobModels = v));
			options.add(new Toggle("Spawn Animations", "Each new mob appears in its own way, with more effects if it is rare.", () -> c.mobSpawns, v -> c.mobSpawns = v));
			options.add(new Toggle("Kill Effects", "Shows the kill effects from /cosmetics on the mob itself. Off: only particles.", () -> c.mobKills, v -> c.mobKills = v));
			reset(right, null, () -> {
				c.resetMobs();
				c.resetModels();
			});
		} else if (entry() != null && board(entry().panel())) {
			Panel p = entry().panel();
			options.add(show(switch (tab) {
				case MINING -> "Shows your Mining level and how much exp you need for the next one.";
				case PET -> "Shows the level and exp of the pet you summoned.";
				case PARTY -> "Shows the members of your party and their health.";
				case OBJECTIVES -> "Shows your next objectives from the Guide.";
				default -> "Shows the name of the server.";
			}, p));
			options.add(new Toggle("Scoreboard as Panels", "Turns the whole scoreboard into panels. Off: the normal scoreboard is back.", () -> c.boardPanels, c::showBoard));
			options.add(size(p));
			buttons.add(new Button("Join All", right - 126, () -> {
				c.attachBoard(true);
				rebuildWidgets();
			}));
			if (tab == BOARD) {
				buttons.add(new Button("Reset", right - 188, () -> {
					c.resetBoard();
					rebuildWidgets();
				}));
			}
		} else if (tab == PIN) {
			options.add(show("Shows the pinned recipe in its own panel.", Panel.PIN));
			options.add(new Toggle("Only Missing Items", "Hides the items you already have enough of.", () -> c.onlyMissing, v -> c.onlyMissing = v));
			options.add(new Toggle("Keep in Scoreboard", "Also keeps the pinned recipe in the scoreboard.", () -> c.keepInScoreboard, v -> c.keepInScoreboard = v));
			options.add(size(Panel.PIN));
			reset(right, Panel.PIN, c::resetPanel);
		} else {
			options.add(new Toggle("Merge Panels", "Drag a panel next to another one to join them. Drag its title to move it or to take it out.", () -> c.mergePanels, v -> {
				if (!v) {
					Dock.splitAll();
				}
				c.mergePanels = v;
			}));
			options.add(new Choice("Merge Animation", "How two panels join.", MergeAnim.NAMES, () -> c.mergeAnimation, v -> c.mergeAnimation = v));
			options.add(new Toggle("Align Panels", "A panel you drag sticks to the edges of the other panels and of the screen when it is close.", () -> c.alignPanels, v -> c.alignPanels = v));
			options.add(new Choice("Hide in Menus", "Hides the panels on this side of the screen while your inventory or a menu is open. To move them, click Move on the left.", Dock.HIDE, () -> c.hideInMenus, v -> c.hideInMenus = v));
			options.add(new Toggle("Border", "Draws a line around the panels.", () -> c.border, v -> c.border = v));
			options.add(new Toggle("Colored Edge", "Draws a colored line on the left of each panel, with its own color, like in the scoreboard.", () -> c.accents, v -> c.accents = v));
			options.add(new Slider("Background", "How dark the panels are behind the text.", 0, 100, 5, () -> c.background, v -> c.background = v));
			options.add(new Slider("Blur", "How blurry the world behind the panels is.", 0, 100, 5, () -> c.blur, v -> c.blur = v));
			options.add(new Color("Border Color", "Color of the border and of the lines in the panels."));
			buttons.add(new Button("Reset", right - 126, () -> {
				c.resetLook();
				custom = false;
				rebuildWidgets();
			}));
			if (custom) {
				hex = new EditBox(font, dropX() + 13, optionY(COLOR_ROW) - 3, 58, 13, Component.literal("Color"));
				hex.setMaxLength(7);
				hex.setValue(c.borderColor);
				hex.setResponder(text -> {
					String value = text.startsWith("#") ? text.substring(1) : text;
					boolean valid = value.matches("[0-9A-Fa-f]{6}");
					hex.setTextColor(valid ? WHITE : 0xFFFF5555);
					if (valid) {
						c.borderColor = value.toUpperCase();
					}
				});
				addRenderableWidget(hex);
			}
		}
		buttons.add(new Button("Done", right - 62, this::onClose));
	}

	private static Toggle show(String help, Panel panel) {
		return new Toggle("Show Panel", help, () -> shown(panel), v -> show(panel, v));
	}

	private static Slider size(Panel panel) {
		return new Slider("Size", "How big the panel is, with the ones joined to it. You can also drag its corner or use the mouse wheel on it.", 50, 200, 5, () -> panel.spot().size, v -> Dock.resize(panel, v));
	}

	private void reset(int right, Panel panel, Runnable action) {
		buttons.add(new Button("Reset", right - 126, () -> {
			if (panel != null) {
				Dock.leave(panel);
			}
			action.run();
			// le opzioni leggono il riquadro: dopo il reset è un altro
			rebuildWidgets();
		}));
	}

	private static String colorName() {
		for (String[] color : COLORS) {
			if (Config.get().borderColor.equalsIgnoreCase(color[1])) {
				return color[0];
			}
		}
		return CUSTOM;
	}

	/** La finestra copre questo punto: lì il riquadro non prende i clic. */
	public boolean covers(double mx, double my) {
		return in(mx, my, x, y, W, H) || colorsOpen && in(mx, my, dropX(), listY(), control(), COLORS.length * 13 + 2) || dragging != null;
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	/** Distanza tra le opzioni: più stretta dove sono tante. */
	private static int step() {
		return tab == PANELS ? 12 : tab == MOBS ? 13 : 17;
	}

	private int optionY(int i) {
		return y + (panels() ? 30 : 10) + i * step();
	}

	/** Bordo sinistro della parte con le opzioni. */
	private int left() {
		return x + (panels() ? LIST_END : SIDE);
	}

	/** Larghezza dei pulsanti con le scelte. */
	private static int control() {
		return panels() ? 90 : 104;
	}

	private int dropX() {
		return x + W - 10 - control();
	}

	private static int slider() {
		return panels() ? 58 : 104;
	}

	private int sliderX() {
		return x + W - 10 - slider() - (panels() ? 32 : 40);
	}

	private int rowY(int i) {
		return y + 37 + i * row();
	}

	/** Riga dell'elenco sotto il mouse; -1 = Look, -3 = Move, -2 = nessuna. */
	private int rowAt(double mx, double my) {
		if (!panels()) {
			return -2;
		}
		for (int i = 0; i < 2; i++) {
			if (in(mx, my, topX(i), y + 6, TOP_W, TOP_H)) {
				return i == 0 ? -1 : -3;
			}
		}
		for (int i = 0; i < list().size(); i++) {
			if (in(mx, my, x + SIDE + 1, rowY(i), LIST_END - SIDE - 1, row())) {
				return i;
			}
		}
		return -2;
	}

	private int topX(int i) {
		return x + SIDE + 5 + i * (TOP_W + 4);
	}

	/** Il quadratino a destra della riga, che accende e spegne. */
	private boolean dot(double mx) {
		return mx >= x + LIST_END - 18;
	}

	private int listY() {
		// sotto la riga del colore, o sopra se non c'è posto
		int below = optionY(COLOR_ROW) + 12;
		int size = COLORS.length * 13 + 2;
		return below + size <= height ? below : optionY(COLOR_ROW) - 4 - size;
	}

	private int optionAt(double mx, double my) {
		for (int i = 0; i < options.size(); i++) {
			if (in(mx, my, left() + 1, optionY(i) - (step() < 14 ? 2 : 4), x + W - 2 - left(), step())) {
				return i;
			}
		}
		return -1;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		// niente sfocatura del gioco: qui si deve vedere bene l'aspetto del riquadro
		g.fill(0, 0, width, height, 0x60000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Dock.draw(g, true);
		DropAlert.draw(g);
		if (tab == COMPASS) {
			Compass.draw(g, true);
		}
		g.nextStratum();
		g.fill(x, y, x + W, y + H, BACK);
		g.outline(x, y, W, H, EDGE);
		g.fill(x + SIDE, y + 1, x + SIDE + 1, y + H - 1, EDGE);
		g.text(font, Component.literal("Cave QoL").withStyle(s -> s.withBold(true)), x + 10, y + 10, WHITE, true);
		for (int i = 0; i < TABS.length; i++) {
			int ty = y + 26 + i * TAB;
			boolean over = in(mouseX, mouseY, x + 1, ty, SIDE - 1, TAB);
			if (open(i)) {
				g.fill(x + 1, ty, x + SIDE, ty + TAB, MID);
				g.fill(x + 1, ty, x + 3, ty + TAB, ON);
			}
			g.text(font, TABS[i], x + 10, ty + 4, open(i) || over ? WHITE : SUB, true);
		}
		if (panels()) {
			rows(g, mouseX, mouseY);
		}
		int a = left() + 10;
		int right = x + W - 10;
		int hover = colorsOpen ? COLOR_ROW : dragging != null ? options.indexOf(dragging) : optionAt(mouseX, mouseY);
		for (int i = 0; i < options.size(); i++) {
			Option option = options.get(i);
			int oy = optionY(i);
			if (i == hover) {
				int top = oy - (step() < 14 ? 2 : 4);
				g.fill(left() + 5, top, x + W - 5, top + step() - 1, 0x12FFFFFF);
			}
			g.text(font, option.name(), a, oy, WHITE, true);
			int height = Math.min(14, step());
			switch (option) {
				case Toggle t -> {
					boolean on = t.get().getAsBoolean();
					g.fill(right - 18, oy - 1, right, oy + 9, MID);
					g.outline(right - 18, oy - 1, 18, 10, EDGE);
					g.fill(on ? right - 9 : right - 17, oy, on ? right - 1 : right - 9, oy + 8, on ? ON : OFF);
				}
				case Slider s -> {
					int value = s.get().getAsInt();
					int sx = sliderX();
					int at = sx + Math.round(slider() * (value - s.min()) / (float) (s.max() - s.min()));
					g.fill(sx, oy + 3, sx + slider(), oy + 5, EDGE);
					g.fill(sx, oy + 3, at, oy + 5, SUB);
					g.fill(at - 2, oy, at + 2, oy + 8, WHITE);
					String text = value + "%";
					g.text(font, text, right - font.width(text), oy, SUB, true);
				}
				case Choice c -> {
					int dx = dropX();
					box(g, dx, oy - 3, control(), height, i == hover && mouseX >= dx);
					g.centeredText(font, c.values()[c.get().getAsInt()], dx + control() / 2, oy, WHITE);
				}
				case Color c -> {
					int dx = dropX();
					box(g, dx, oy - 3, control(), height, false);
					g.fill(dx + 4, oy + 1, dx + 10, oy + 7, 0xFF000000 | Config.get().borderRgb());
					if (!custom) {
						g.text(font, colorName(), dx + 14, oy, WHITE, true);
					}
					for (int k = 0; k < 4; k++) {
						g.fill(dx + control() - 11 + k, oy + 2 + k, dx + control() - 4 - k, oy + 3 + k, SUB);
					}
				}
			}
		}
		int line = y + (tab == PANELS ? 139 : panels() ? 114 : tab == MOBS ? 127 : 150);
		// mai sopra alle opzioni, anche se un giorno sono di più
		line = Math.max(line, optionY(options.size() - 1) + 13);
		int help = x + W - 10 - a;
		g.fill(left() + 1, line, x + W - 1, line + 1, EDGE);
		long time = System.currentTimeMillis();
		float ms = Math.min(100, time - drawn);
		drawn = time;
		// nelle pagine dei riquadri: l'esempio, o la spiegazione con il mouse sul nome di un'opzione
		boolean explain = !panels() || hover >= 0 && dragging == null && mouseX < (options.get(hover) instanceof Toggle ? right - 22 : options.get(hover) instanceof Slider ? sliderX() - 4 : dropX());
		if (tab == MOBS) {
			// a sinistra l'animazione, a destra la spiegazione
			int bw = 126;
			g.fill(a, line + 6, a + bw, line + 85, 0xFF24272C);
			DamageNumbers.example(g, font, a + 1, line + 7, bw - 2, 77);
			g.nextStratum();
			g.outline(a, line + 6, bw, 79, EDGE);
			a += bw + 7;
			help -= bw + 7;
		} else if (tab == PANELS && !explain) {
			float s = 0.84f;
			g.pose().pushMatrix();
			g.pose().translate(a + (help - 126 * s) / 2, line + 5);
			g.pose().scale(s, s);
			g.fill(0, 0, 126, 79, 0xFF24272C);
			PanelBlur.draw(g, 1, 0, 0, 126, 79);
			Dock.example(g, 1, 1, 124, 77, ms);
			g.nextStratum();
			g.outline(0, 0, 126, 79, EDGE);
			g.pose().popMatrix();
		} else if (panels() && !explain && !Dock.sample(g, entry().panel(), a, line + 6, help, y + H - 30 - line - 6)) {
			g.centeredText(font, "The panel is empty now", a + help / 2, line + 45, SUB);
		}
		if (hover >= 0 && explain) {
			g.text(font, options.get(hover).name(), a, line + 7, WHITE, true);
			int ly = line + 19;
			for (var part : font.split(Component.literal(options.get(hover).help()), help)) {
				g.text(font, part, a, ly, SUB, true);
				ly += 10;
			}
		}
		for (Button b : buttons) {
			box(g, b.x(), y + H - 24, 62, 16, in(mouseX, mouseY, b.x(), y + H - 24, 62, 16));
			g.centeredText(font, b.name(), b.x() + 31, y + H - 20, WHITE);
		}
		super.extractRenderState(g, mouseX, mouseY, delta);
		if (colorsOpen) {
			g.nextStratum();
			int dx = dropX();
			int ly = listY();
			g.fill(dx, ly, dx + control(), ly + COLORS.length * 13 + 2, 0xFF1A1A1E);
			g.outline(dx, ly, control(), COLORS.length * 13 + 2, EDGE);
			for (int i = 0; i < COLORS.length; i++) {
				int cy = ly + 1 + i * 13;
				if (in(mouseX, mouseY, dx, cy, control(), 13)) {
					g.fill(dx + 1, cy, dx + control() - 1, cy + 13, MID);
				}
				if (COLORS[i][1] != null) {
					g.fill(dx + 4, cy + 3, dx + 10, cy + 9, 0xFF000000 | Integer.parseInt(COLORS[i][1], 16));
				} else {
					g.text(font, "#", dx + 4, cy + 3, SUB, true);
				}
				g.text(font, COLORS[i][0], dx + 14, cy + 3, WHITE, true);
			}
		}
	}

	/** Elenco dei riquadri. */
	private void rows(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int from = x + SIDE + 1;
		int to = x + LIST_END;
		int over = rowAt(mouseX, mouseY);
		g.fill(to, y + 1, to + 1, y + H - 1, EDGE);
		if (look == null) {
			look = PinData.model(Items.REDSTONE_TORCH, "menu_settings");
			move = PinData.model(Items.ARROW, "menu_up");
		}
		for (int i = 0; i < 2; i++) {
			box(g, topX(i), y + 6, TOP_W, TOP_H, over == (i == 0 ? -1 : -3));
			if (i == 0 && tab == PANELS) {
				g.outline(topX(i), y + 6, TOP_W, TOP_H, ON);
			}
			g.item(i == 0 ? look : move, topX(i) + TOP_W / 2 - 8, y + 7);
			g.centeredText(font, i == 0 ? "Look" : "Move", topX(i) + TOP_W / 2, y + 23, WHITE);
		}
		for (int i = 0; i < list().size(); i++) {
			Entry e = list().get(i);
			int ry = rowY(i);
			boolean on = shown(e.panel());
			boolean open = e.panel().tab == tab;
			if (open) {
				g.fill(from, ry, to, ry + row(), MID);
			}
			int color = e.panel().accent() == 0 ? 0xFF55FFFE : e.panel().accent();
			g.fill(from, ry, from + 2, ry + row(), on ? color : 0xFF3A3A42);
			icon(g, e, from + 5, ry - 1);
			g.text(font, e.name(), from + 24, ry + 3, on ? WHITE : over == i || open ? SUB : 0xFF787882, true);
			boolean dot = over == i && dot(mouseX);
			g.fill(to - 12, ry + 3, to - 4, ry + 11, on ? ON : 0xFF3A3A42);
			g.outline(to - 12, ry + 3, 8, 8, dot ? WHITE : EDGE);
		}
		// le icone dei riquadri spenti sono più scure
		g.nextStratum();
		for (int i = 0; i < list().size(); i++) {
			if (!shown(list().get(i).panel())) {
				g.fill(from + 5, rowY(i), from + 21, rowY(i) + row(), (list().get(i).panel().tab == tab ? MID : BACK) & 0xFFFFFF | 0xA0000000);
			}
		}
		Entry e = entry();
		if (e != null) {
			icon(g, e, to + 8, y + 6);
			g.text(font, Component.literal(e.name()).withStyle(style -> style.withBold(true)), to + 28, y + 10, WHITE, true);
		} else {
			g.text(font, Component.literal("Look and Merging").withStyle(style -> style.withBold(true)), to + 10, y + 10, WHITE, true);
		}
	}

	static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean over) {
		g.fill(x, y, x + w, y + h, over ? 0xFF3C3C45 : MID);
		g.outline(x, y, w, h, over ? SUB : EDGE);
	}

	private void slide(double mx) {
		double part = Math.clamp((mx - sliderX()) / slider(), 0, 1);
		int value = (int) Math.round((dragging.min() + part * (dragging.max() - dragging.min())) / dragging.step()) * dragging.step();
		dragging.set().accept(Math.clamp(value, dragging.min(), dragging.max()));
	}

	private static void click() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		double mx = event.x();
		double my = event.y();
		if (event.button() != 0) {
			return super.mouseClicked(event, doubled);
		}
		if (colorsOpen) {
			colorsOpen = false;
			int i = (int) Math.floor((my - listY() - 1) / 13);
			if (in(mx, my, dropX(), listY(), control(), COLORS.length * 13 + 2) && i >= 0 && i < COLORS.length) {
				custom = COLORS[i][1] == null;
				if (!custom) {
					Config.get().borderColor = COLORS[i][1];
				}
				click();
				rebuildWidgets();
			}
			return true;
		}
		for (int i = 0; i < TABS.length; i++) {
			if (!open(i) && in(mx, my, x + 1, y + 26 + i * TAB, SIDE - 1, TAB)) {
				tab = page(i);
				click();
				rebuildWidgets();
				return true;
			}
		}
		int row = rowAt(mx, my);
		if (row == -3) {
			click();
			Minecraft.getInstance().gui.setScreen(new MoveScreen(parent));
			return true;
		}
		if (row >= -1) {
			Panel p = row < 0 ? null : list().get(row).panel();
			if (p != null && dot(mx)) {
				show(p, !shown(p));
			} else {
				tab = p == null ? PANELS : p.tab;
				lastPanel = tab;
			}
			click();
			rebuildWidgets();
			return true;
		}
		for (Button b : buttons) {
			if (in(mx, my, b.x(), y + H - 24, 62, 16)) {
				click();
				b.action().run();
				return true;
			}
		}
		if (super.mouseClicked(event, doubled)) {
			return true;
		}
		int i = optionAt(mx, my);
		if (i < 0) {
			return false;
		}
		switch (options.get(i)) {
			case Toggle t -> {
				t.set().accept(!t.get().getAsBoolean());
				click();
			}
			case Slider s -> {
				if (mx >= sliderX() - 4 && mx <= sliderX() + slider() + 4) {
					dragging = s;
					slide(mx);
				}
			}
			case Choice c -> {
				if (mx >= dropX()) {
					c.set().accept((c.get().getAsInt() + 1) % c.values().length);
					click();
				}
			}
			case Color c -> {
				if (mx >= dropX()) {
					colorsOpen = true;
					click();
				}
			}
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging != null) {
			slide(event.x());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = null;
		return super.mouseReleased(event);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().gui.setScreen(parent);
	}

	@Override
	public void removed() {
		Config.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
