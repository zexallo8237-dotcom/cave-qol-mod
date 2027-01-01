package caveqol.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import net.fabricmc.loader.api.FabricLoader;

/** config/caveqol.json */
public class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("caveqol.json");
	private static Config instance = new Config();

	/** Nei menu del server l'icona cliccata non si stacca dalla casella. */
	public boolean stillMenuIcons = true;
	/**
	 * Menu in cui si spostano oggetti veri: lì i clic restano normali. Titolo →
	 * caselle del menu con oggetti veri (elenco vuoto = tutte); l'inventario del
	 * giocatore resta sempre normale in questi menu.
	 */
	public Map<String, List<Integer>> realItemMenus = defaultMenus();

	/** Heart of the Cave su una schermata sola al posto del menu del server. */
	public boolean fullHotc = true;
	/** Lo stesso per Guild Tree ed Enchant Library. */
	public boolean fullGuildTree = true;
	public boolean fullLibrary = true;
	/** E per l'enchanting table. */
	public boolean fullEnchants = true;
	public boolean fullStats = true;
	/** Player Vault (/pv) su una schermata sola; ordinamento, verso e righe scelti lì. */
	public boolean fullVaults = true;
	public int vaultSort = 0;
	public boolean vaultDown = true;
	public int vaultRows = 1;
	/** Griglia di crafting tra i PV e l'inventario. */
	public boolean vaultCraft = true;
	/** 0 = chiara, 1-3 = sempre più scura. */
	public int vaultDark = 1;
	/** I pulsanti di stile e colori accanto a quelli di JEI. */
	public boolean themeButtons = true;
	/** Pulsanti attaccati all'inventario (InventoryTabs). */
	public boolean inventoryButtons = true;
	public List<InventoryTabs.Tab> invButtons = InventoryTabs.defaults();
	/** Barra del weather in alto (BossBars.MODES): riquadro, riquadro con l'effetto, vanilla. */
	public int weatherBar = 1;
	/** Barre di boss e giganti come riquadri. */
	public boolean bossPanels = true;
	public boolean fullAquarium = true;
	/** Fast Travel sulla mappa (MapScreen); sotto, com'era all'ultima chiusura e i posti già scoperti. */
	public boolean travelMap = true;
	public float mapZoom = 0;
	public double mapX = 0;
	public double mapZ = 0;
	public List<String> mapKnown = new ArrayList<>();
	/** Animazione dell'estrazione degli aspetti: RollScreen.STYLES. */
	/** Aspetto di tutta la mod: 0 Classic, 1 Linear, 2 Ore UI (Look). */
	public int style = 0;
	/** Grandezza del contenuto delle impostazioni, in %; la finestra non cambia (SettingsScreen.steps). */
	public int display = 100;
	/** Righe delle impostazioni senza spiegazioni: si leggono passandoci sopra. */
	public boolean compactRows = false;
	/** Finestre che si aprono, barre e interruttori che si muovono (Anim). */
	public boolean animations = true;
	/** La scelta del primo avvio (LayoutScreen) è già stata fatta. */
	public boolean welcomed;
	/** /menu come schermata della mod (MenuScreen). Gli altri menu: fullHotc, fullGuildTree... */
	public boolean fullMenu = false;
	/** Menu a cassa del server nello stile della mod (ChestScreen). */
	public boolean polishedMenus = false;
	/** Con quei menu l'inventario si vede sempre, non solo dove serve. */
	public boolean menuInventory = false;
	/** Inventario unito al menu, al posto della finestra a parte. */
	public boolean inventoryAttached = false;
	public int roll = 0;
	/** Scie di /cosmetics disegnate come nell'anteprima (Trails). */
	public boolean trails = true;
	/** Effetti dei boss disegnati dalla mod (BossFx). */
	public boolean bossFx = true;
	/** Barra della pesca (FishBar) al posto di quella fatta di caratteri dal server. */
	public boolean fishBar = true;
	/** Finestra dei dialoghi degli NPC (DialogueBox); spenta, parlano in chat. */
	public boolean dialogues = true;
	/** Vita ed esperienza (HealthHud): cuori, barra o sfere, con i loro stili; orbExp 1 = esperienza di Minecraft. */
	public int healthMode = 1;
	public int healthBar;
	public int healthOrb;
	public int orbExp;
	/** Il testo nella barra di JEI scurisce gli altri oggetti del menu aperto. */
	public boolean menuSearch = true;

	/** La scoreboard a riquadri (BoardPanel). */
	public boolean boardPanels = true;
	public Spot board = boardSpot();
	public Spot mining = boardSpot();
	public Spot pet = boardSpot();
	public Spot party = boardSpot();
	public Spot objectives = boardSpot();
	/** I riquadri della scoreboard sono già stati uniti una prima volta. */
	private boolean boardJoined;
	/** Il pin era unito alla scoreboard quando è stata spenta: riaccendendola ci torna. */
	private boolean pinWasJoined;
	/** Ordine all'inizio, come nella scoreboard: i pin finiscono qui. */
	private static final List<String> BOARD = List.of("board", "mining", "pet", "party", "pin", "objectives");
	/** Riquadro del pin (PinPanel). */
	public Spot pin;
	public boolean onlyMissing = false;
	/** Lascia il pin anche nella scoreboard. */
	public boolean keepInScoreboard = false;
	/** Com'era salvato fino alla 1.5.0: si legge una volta per riempire "pin". */
	private Boolean showPanel;
	private Float panelX;
	private Float panelY;
	private Integer panelSize;
	/** Riquadri uniti (Dock): per ogni gruppo i nomi (Panel.id) dall'alto in basso. */
	public List<List<String>> groups = new ArrayList<>();
	public boolean mergePanels = true;
	/** Mentre si trascina, i bordi si allineano agli altri riquadri e allo schermo. */
	public boolean alignPanels = true;
	/** MergeAnim.NAMES */
	public int mergeAnimation = 0;
	/** Posizione di un riquadro (Panel): x e y da 0 a 1, dimensione in %. */
	/** Posto di un'icona: lato dello schermo e altezza, da 0 (in alto) a 1. */
	public static class Icon {
		public boolean right;
		public float y;

		Icon(boolean right, float y) {
			this.right = right;
			this.y = y;
		}
	}

	public static class Spot {
		public boolean show = true;
		public float x;
		public float y;
		public int size = 100;
		/** Resta fermo lui: dx e dy sono le distanze dal punto dello schermo scelto (corner, da 0 = in alto a sinistra a 8 = in basso a destra). */
		public boolean anchor;
		public int corner;
		public float dx;
		public float dy;
		/** I riquadri del gruppo hanno un piccolo spazio in mezzo. */
		public boolean gap;
		/** Spostato con il mouse: Dock.position ricava dx e dy da x e y. */
		transient boolean moved;

		public Spot() {
		}

		Spot(float x, float y) {
			this.x = x;
			this.y = y;
		}
	}

	/** Com'erano salvate le Commissions fino alla 1.4.0: si leggono una volta per riempire "commissions". */
	private Boolean showCommissions;
	private Float commissionX;
	private Float commissionY;
	private Integer commissionSize;
	/** Riquadri (Panel); sfondo e bordo sono come quello del pin. */
	public Spot commissions;
	public boolean commissionsInScoreboard = false;
	public Spot guildQuests = new Spot(0.01f, 0.27f);
	public boolean guildInScoreboard = false;
	/** Quest finite nascoste; finite tutte, sparisce il riquadro e il tempo resta nei Timers. */
	public boolean guildHideDone = true;
	/** Guild Sack: righe in QuestPanel.ROWS. */
	public Spot guildSack = new Spot(0.3f, 0.55f);
	public int sackRows = 0;
	/** Collezioni: QuestPanel.COLLECTION_ROWS e COLLECTION_LEVELS. */
	public Spot collections = new Spot(0.3f, 0.1f);
	public int collectionRows = 0;
	public int collectionLevels = 0;
	/** Drop da cercare: GoalsPanel.STYLES. */
	public Spot goals = new Spot(0.3f, 0.26f);
	public int goalStyle = 0;
	/** Bussola in alto: Compass.MODES */
	public int compass = 0;
	/** Oggetti bloccati con L (ItemLock): chiavi item_id. */
	public boolean itemLock = true;
	public List<String> lockedItems = new ArrayList<>();
	/** Cosa sta facendo Claude (ClaudePanel), solo per gli owner. */
	public Spot claude = new Spot(0.01f, 0.85f);
	/** Cosa sta facendo il bot di prova (BotPanel), solo per gli owner. */
	public Spot bot = new Spot(0.22f, 0.4f);
	public Spot timers = new Spot(0.01f, 0.02f);
	/** TimersPanel.STYLES */
	public int timerStyle = 0;
	/** Bonus temporanei: BonusPanel.STYLES */
	public Spot bonuses = new Spot(0.49f, 0.6f);
	public int bonusStyle = 0;
	/** Minimappa (MapPanel): STYLES, DIRECTIONS e ZOOMS. */
	public Spot miniMap = new Spot(1f, 1f);
	public int miniStyle = 0;
	public int miniDirection = 0;
	public int miniZoom = 1;
	public Spot session = new Spot(1f, 0.02f);
	/** SessionPanel.STYLES */
	public int sessionStyle = 0;
	/** Ogni quanto cambiano i numeri: SessionPanel.UPDATES */
	public int sessionUpdate = 1;
	/** Blocchi ed exp all'ora o al minuto: SessionPanel.RATES */
	public int sessionRate = 0;
	/** Avviso dei drop rari (DropAlert): STYLES, CORNERS e la rarità minima di RARITIES. */
	public boolean dropAlerts = true;
	public int dropStyle = 0;
	public int dropCorner = 0;
	public int dropRarity = 0;
	public boolean dropSound = true;
	/** Modelli nuovi dei mob dei minerali (MobModels) e animazione quando appaiono (MobSpawn). */
	/** Avviso in chat ogni ora quando c'è una versione nuova (Updater). */
	public boolean updateMessages = true;
	public boolean mobModels = true;
	public boolean mobSpawns = true;
	public boolean mobKills = true;
	/** Barra della vita sopra ai mob (MobBars): STYLES e dimensione in %. */
	public boolean mobBars = true;
	public int barStyle = 0;
	public int barSize = 100;
	/** Danni fatti (DamageNumbers): STYLES e dimensione in %. */
	public boolean damageNumbers = true;
	public int damageStyle = 1;
	public int damageSize = 100;
	/** Aspetto di tutti i riquadri. */
	public int background = 60;
	public int blur = 40;
	public boolean border = true;
	/** Riquadri nascosti con un menu aperto: Dock.HIDE */
	public int hideInMenus = 0;
	/** Con un menu aperto, da quella parte: Dock.IN_MENUS. */
	public int inMenus = 0;
	/** Icone dei riquadri nei menu spostate dal giocatore (Dock.tabs), per nome del riquadro. */
	public Map<String, Icon> icons = new HashMap<>();
	/** Riquadri tenuti aperti con un clic sulla loro icona. */
	public List<String> openIcons = new ArrayList<>();
	/** La ricetta fissata resta aperta anche nei menu. */
	public boolean pinInMenus = true;
	/** Striscia colorata a sinistra, un colore per riquadro (Panel.accent). */
	public boolean accents = true;
	/** RRGGBB */
	public String borderColor = GRAY;
	public static final String GRAY = "5C5C68";

	public int borderRgb() {
		try {
			return Integer.parseInt(borderColor, 16) & 0xFFFFFF;
		} catch (NumberFormatException e) {
			return 0x5C5C68;
		}
	}

	/** Riquadro com'era all'inizio (pulsante Reset). */
	public void resetPanel() {
		Config d = new Config();
		pin = defaultPin();
		onlyMissing = d.onlyMissing;
		keepInScoreboard = d.keepInScoreboard;
	}

	public void resetBoard() {
		Config d = new Config();
		boardPanels = d.boardPanels;
		for (Spot s : List.of(board, mining, pet, party, objectives)) {
			s.show = true;
		}
		attachBoard(false);
	}

	private List<Spot> spots() {
		return List.of(pin, commissions, guildQuests, guildSack, collections, timers, bonuses, session, goals, miniMap, claude, bot, board, mining, pet, party, objectives);
	}

	/** Posizione, dimensione e gruppi di tutti i riquadri come all'inizio; accesi e spenti restano così. */
	void resetPositions() {
		// prima: lascia ogni riquadro dove si vede
		Dock.splitAll();
		List<Spot> now = spots();
		Config d = new Config();
		d.pin = defaultPin();
		d.commissions = defaultCommissions();
		List<Spot> first = d.spots();
		for (int i = 0; i < now.size(); i++) {
			now.get(i).x = first.get(i).x;
			now.get(i).y = first.get(i).y;
			now.get(i).size = first.get(i).size;
			now.get(i).anchor = false;
			now.get(i).gap = false;
		}
		attachBoard(false);
		icons.clear();
	}

	/** Aspetto e unione di tutti i riquadri; i gruppi restano. */
	public void resetLook() {
		Config d = new Config();
		mergePanels = d.mergePanels;
		alignPanels = d.alignPanels;
		mergeAnimation = d.mergeAnimation;
		background = d.background;
		blur = d.blur;
		border = d.border;
		accents = d.accents;
		hideInMenus = d.hideInMenus;
		inMenus = d.inMenus;
		borderColor = d.borderColor;
	}

	public void resetCommissions() {
		Config d = new Config();
		commissions = defaultCommissions();
		commissionsInScoreboard = d.commissionsInScoreboard;
	}

	public void resetGuild() {
		Config d = new Config();
		guildQuests = d.guildQuests;
		guildInScoreboard = d.guildInScoreboard;
		guildHideDone = d.guildHideDone;
	}

	public void resetSack() {
		Config d = new Config();
		guildSack = d.guildSack;
		sackRows = d.sackRows;
	}

	public void resetCollections() {
		Config d = new Config();
		collections = d.collections;
		collectionRows = d.collectionRows;
		collectionLevels = d.collectionLevels;
	}

	public void resetGoals() {
		Config d = new Config();
		goals = d.goals;
		goalStyle = d.goalStyle;
	}

	public void resetBot() {
		bot = new Config().bot;
	}

	public void resetClaude() {
		claude = new Config().claude;
	}

	public void resetTimers() {
		Config d = new Config();
		timers = d.timers;
		timerStyle = d.timerStyle;
	}

	public void resetBonuses() {
		Config d = new Config();
		bonuses = d.bonuses;
		bonusStyle = d.bonusStyle;
	}

	public void resetMiniMap() {
		Config d = new Config();
		miniMap = d.miniMap;
		miniStyle = d.miniStyle;
		miniDirection = d.miniDirection;
		miniZoom = d.miniZoom;
	}

	public void resetSession() {
		Config d = new Config();
		session = d.session;
		sessionStyle = d.sessionStyle;
		sessionUpdate = d.sessionUpdate;
		sessionRate = d.sessionRate;
	}

	public void resetDrops() {
		Config d = new Config();
		dropAlerts = d.dropAlerts;
		dropStyle = d.dropStyle;
		dropCorner = d.dropCorner;
		dropRarity = d.dropRarity;
		dropSound = d.dropSound;
	}

	public void resetModels() {
		Config d = new Config();
		mobModels = d.mobModels;
		mobSpawns = d.mobSpawns;
		mobKills = d.mobKills;
		bossFx = d.bossFx;
	}

	public void resetHealth() {
		Config d = new Config();
		healthMode = d.healthMode;
		healthBar = d.healthBar;
		healthOrb = d.healthOrb;
		orbExp = d.orbExp;
	}

	public void resetMobs() {
		Config d = new Config();
		mobBars = d.mobBars;
		barStyle = d.barStyle;
		barSize = d.barSize;
		damageNumbers = d.damageNumbers;
		damageStyle = d.damageStyle;
		damageSize = d.damageSize;
	}

	private static Spot boardSpot() {
		return new Spot(1f, 0.25f);
	}

	/**
	 * Unisce i riquadri della scoreboard a destra. Il pin ci va anche lui, ma se
	 * all = false resta dov'è quando il giocatore lo ha già unito ad altri.
	 */
	public void attachBoard(boolean all) {
		int size = pin.size;
		List<String> ids = new ArrayList<>(BOARD);
		if (!all && groups.stream().anyMatch(g -> g.contains("pin"))) {
			ids.remove("pin");
		}
		for (List<String> g : groups) {
			g.removeAll(ids);
		}
		groups.removeIf(g -> g.size() < 2);
		mergePanels = true;
		groups.add(ids);
		float y = boardSpot().y;
		for (Spot s : List.of(board, mining, pet, party, objectives, ids.contains("pin") ? pin : board)) {
			s.x = 1f;
			s.y = y;
			s.size = size;
			s.anchor = false;
			s.gap = false;
		}
		fixGroups();
	}

	/** Accende o spegne i riquadri della scoreboard; il pin unito a loro non deve coprire la scoreboard vera. */
	public void showBoard(boolean on) {
		boardPanels = on;
		boolean joined = groups.stream().anyMatch(g -> g.contains("pin") && g.contains("board"));
		if (!on && joined) {
			Dock.leave(Panel.PIN);
			Spot left = defaultPin();
			pin.x = left.x;
			pin.y = left.y;
			pinWasJoined = true;
		} else if (on && pinWasJoined) {
			pinWasJoined = false;
			for (List<String> g : groups) {
				if (g.contains("board") && groups.stream().noneMatch(o -> o.contains("pin"))) {
					int at = g.indexOf("objectives");
					g.add(at < 0 ? g.size() : at, "pin");
					pin.x = board.x;
					pin.y = board.y;
					pin.size = board.size;
					pin.gap = board.gap;
					pin.anchor = false;
				}
			}
		}
	}

	private static Spot defaultPin() {
		return new Spot(0.01f, 0.3f);
	}

	private static Spot defaultCommissions() {
		return new Spot(0.01f, 0.55f);
	}

	private static Spot fix(Spot spot, Spot fallback) {
		if (spot == null) {
			return fallback;
		}
		spot.x = Math.clamp(spot.x, 0f, 1f);
		spot.y = Math.clamp(spot.y, 0f, 1f);
		spot.size = Math.clamp(spot.size, 50, 200);
		spot.corner = Math.clamp(spot.corner, 0, 8);
		spot.dx = Float.isFinite(spot.dx) ? spot.dx : 0;
		spot.dy = Float.isFinite(spot.dy) ? spot.dy : 0;
		return spot;
	}

	void fix() {
		if (commissions == null) {
			commissions = defaultCommissions();
			commissions.show = showCommissions == null || showCommissions;
			commissions.x = commissionX == null ? commissions.x : commissionX;
			commissions.y = commissionY == null ? commissions.y : commissionY;
			commissions.size = commissionSize == null ? 100 : commissionSize;
		}
		showCommissions = null;
		commissionX = null;
		commissionY = null;
		commissionSize = null;
		Config d = new Config();
		commissions = fix(commissions, null);
		guildQuests = fix(guildQuests, d.guildQuests);
		guildSack = fix(guildSack, d.guildSack);
		sackRows = Math.clamp(sackRows, 0, QuestPanel.ROWS.length - 1);
		collections = fix(collections, d.collections);
		collectionRows = Math.clamp(collectionRows, 0, QuestPanel.COLLECTION_ROWS.length - 1);
		collectionLevels = Math.clamp(collectionLevels, 0, QuestPanel.COLLECTION_LEVELS.length - 1);
		goals = fix(goals, d.goals);
		goalStyle = Math.clamp(goalStyle, 0, GoalsPanel.STYLES.length - 1);
		compass = Math.clamp(compass, 0, Compass.MODES.length - 1);
		if (icons == null) {
			icons = new HashMap<>();
		}
		if (openIcons == null) {
			openIcons = new ArrayList<>();
		}
		icons.values().removeIf(i -> i == null);
		icons.values().forEach(i -> i.y = Float.isFinite(i.y) ? Math.clamp(i.y, 0f, 1f) : 0);
		if (lockedItems == null) {
			lockedItems = new ArrayList<>();
		}
		claude = fix(claude, d.claude);
		bot = fix(bot, d.bot);
		timers = fix(timers, d.timers);
		invButtons = new ArrayList<>(invButtons == null ? d.invButtons : invButtons);
		invButtons.removeIf(t -> t == null || t.command == null || t.name == null || t.slot < 0 || t.slot > 13);
		invButtons.forEach(InventoryTabs::renew);
		bonuses = fix(bonuses, d.bonuses);
		bonusStyle = Math.clamp(bonusStyle, 0, BonusPanel.STYLES.length - 1);
		miniMap = fix(miniMap, d.miniMap);
		miniStyle = Math.clamp(miniStyle, 0, MapPanel.STYLES.length - 1);
		miniDirection = Math.clamp(miniDirection, 0, MapPanel.DIRECTIONS.length - 1);
		miniZoom = Math.clamp(miniZoom, 0, MapPanel.ZOOMS.length - 1);
		session = fix(session, d.session);
		timerStyle = Math.clamp(timerStyle, 0, TimersPanel.STYLES.length - 1);
		sessionStyle = Math.clamp(sessionStyle, 0, SessionPanel.STYLES.length - 1);
		sessionUpdate = Math.clamp(sessionUpdate, 0, SessionPanel.UPDATES.length - 1);
		sessionRate = Math.clamp(sessionRate, 0, SessionPanel.RATES.length - 1);
		dropStyle = Math.clamp(dropStyle, 0, DropAlert.STYLES.length - 1);
		dropCorner = Math.clamp(dropCorner, 0, DropAlert.CORNERS.length - 1);
		dropRarity = Math.clamp(dropRarity, 0, DropAlert.RARITIES.length - 1);
		barStyle = Math.clamp(barStyle, 0, MobBars.STYLES.length - 1);
		barSize = Math.clamp(barSize, 50, 200);
		damageStyle = Math.clamp(damageStyle, 0, DamageNumbers.STYLES.length - 1);
		damageSize = Math.clamp(damageSize, 50, 200);
		if (pin == null) {
			pin = defaultPin();
			pin.show = showPanel == null || showPanel;
			pin.x = panelX == null ? pin.x : panelX;
			pin.y = panelY == null ? pin.y : panelY;
			pin.size = panelSize == null ? 100 : panelSize;
		}
		showPanel = null;
		panelX = null;
		panelY = null;
		panelSize = null;
		pin = fix(pin, null);
		board = fix(board, d.board);
		mining = fix(mining, d.mining);
		pet = fix(pet, d.pet);
		party = fix(party, d.party);
		objectives = fix(objectives, d.objectives);
		if (groups == null) {
			groups = new ArrayList<>();
		}
		if (!boardJoined) {
			boardJoined = true;
			attachBoard(false);
		}
		roll = Math.clamp(roll, 0, RollScreen.STYLES.length - 1);
		// fino alla 1.52.0 il 3 era "Never": adesso quei riquadri diventano icone
		hideInMenus = hideInMenus > 2 ? 0 : Math.max(0, hideInMenus);
		inMenus = Math.clamp(inMenus, 0, Dock.IN_MENUS.length - 1);
		mergeAnimation = Math.clamp(mergeAnimation, 0, MergeAnim.NAMES.length - 1);
		fixGroups();
		background = Math.clamp(background, 0, 100);
		blur = Math.clamp(blur, 0, 100);
		if (borderColor == null || !borderColor.matches("[0-9A-Fa-f]{6}")) {
			borderColor = GRAY;
		}
	}

	/** Solo nomi veri, ognuno in un gruppo solo, e gruppi da almeno due. */
	private void fixGroups() {
		Set<String> free = new HashSet<>();
		Panel.ALL.forEach(p -> free.add(p.id));
		List<List<String>> good = new ArrayList<>();
		for (List<String> ids : groups == null || !mergePanels ? List.<List<String>>of() : groups) {
			List<String> list = new ArrayList<>();
			int found = 0;
			boolean column = false;
			for (String id : ids == null ? List.<String>of() : ids) {
				if (Dock.COLUMN.equals(id)) {
					column = !list.isEmpty();
				} else if (free.remove(id)) {
					if (column) {
						list.add(Dock.COLUMN);
						column = false;
					}
					list.add(id);
					found++;
				}
			}
			if (found > 1) {
				good.add(list);
			}
		}
		groups = good;
	}

	private static Map<String, List<Integer>> defaultMenus() {
		Map<String, List<Integer>> menus = new LinkedHashMap<>();
		menus.put("Trash", List.of());
		menus.put("Craft Item", List.of(10, 11, 12, 19, 20, 21, 28, 29, 30));
		return menus;
	}

	public static Config get() {
		return instance;
	}

	/** Com'è tutto all'inizio. */
	static Config fresh() {
		Config c = new Config();
		c.fix();
		return c;
	}

	/** Fa leggere a chi chiede Config.get() un'altra configurazione, solo per questa domanda. */
	static <T> T with(Config other, java.util.function.Supplier<T> question) {
		Config was = instance;
		instance = other;
		try {
			return question.get();
		} finally {
			instance = was;
		}
	}

	static String snapshot() {
		return GSON.toJson(instance);
	}

	static void restore(String snapshot) {
		instance = GSON.fromJson(snapshot, Config.class);
		instance.fix();
	}

	public static void load() {
		if (Files.exists(FILE)) {
			try {
				String text = Files.readString(FILE);
				Config read = GSON.fromJson(text, Config.class);
				if (read != null) {
					// chi aveva già la mod ha già i riquadri al loro posto
					read.welcomed |= !text.contains("\"welcomed\"");
					// prima i toni erano solo del Player Vault e i menu curati sempre scuri
					if (!text.contains("\"themeButtons\"") && read.polishedMenus && read.vaultDark == 0) {
						read.vaultDark = 3;
					}
					instance = read;
				}
			} catch (IOException | JsonParseException e) {
				// file rotto: valori predefiniti, senza sovrascriverlo
				CaveQol.LOGGER.warn("Impossibile leggere {}", FILE, e);
				return;
			}
		}
		if (instance.realItemMenus == null) {
			instance.realItemMenus = defaultMenus();
		}
		instance.fix();
		save();
	}

	public static void save() {
		try {
			Files.writeString(FILE, GSON.toJson(instance));
		} catch (IOException e) {
			CaveQol.LOGGER.warn("Impossibile scrivere {}", FILE, e);
		}
	}
}
