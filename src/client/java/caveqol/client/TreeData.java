package caveqol.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;

/**
 * Un albero di potenziamenti come lo manda il server: Heart of the Cave (righe
 * "hotc", qol_hotc.sk), Guild Tree ("gtree"), Enchant Library ("lib", qol_trees.sk)
 * ed enchanting table ("ench").
 */
public final class TreeData {
	public static final TreeData HOTC = new TreeData("Heart of the Cave", "up", "pinnode", "Menu", "menu", "Active Bonuses");
	/** Albero della pesca (righe "tide", tide.sk). */
	public static final TreeData TIDE = new TreeData("Heart of the Tide", "tup", "tpin", "Menu", "menu", "Active Bonuses");
	public static final TreeData GUILD = new TreeData("Guild Tree", "gup", null, "Guild", "guild", "Overview");
	public static final TreeData LIBRARY = new TreeData("Enchant Library", "lup", "lpin", "Enchanting", "enchanting", "Total Bonus");
	/** Enchanting table (righe "ench", qol_enchants.sk): le icone sono oggetti di PinData. */
	public static final TreeData ENCHANTS = new TreeData("Enchanting", "eup", "epin", "Library", "library", "Your Experience");
	private static final List<TreeData> ALL = List.of(HOTC, TIDE, GUILD, LIBRARY, ENCHANTS);

	private static final String SEPARATOR = " ;; ";
	/** Il server espelle chi manda troppi comandi: ognuno costa COST punti, che calano di uno a tick. */
	private static final int COST = 20;
	private static final int LIMIT = 120;
	private static final int ANSWER_TICKS = 60;

	/** Pezzo di percorso; sides = lati collegati tra U, D, L, R. */
	public record Path(int row, int col, String sides, boolean on, int tree) {
	}

	/** Riga della descrizione; label null = solo testo. */
	public record Line(String label, Component text) {
	}

	public record Price(String key, long need, long have) {
	}

	/** Costo di più livelli insieme. */
	public record Plan(int levels, List<Price> prices) {
	}

	public static final class Node {
		public String key;
		public int row;
		public int col;
		public int level;
		public int max;
		public boolean mega;
		public boolean can;
		/** Modificatore già preso (Enchant Library): "on", "off", altrimenti "-". */
		public String mode = "-";
		/** Albero della Enchant Library, da 1; 0 = uno solo. */
		public int tree;
		public String icon;
		public String name;
		public Component problem;
		public final List<Line> lines = new ArrayList<>();
		/** "1", "10" e "max" (tutti quelli che ci si può permettere). */
		public final Map<String, Plan> plans = new HashMap<>();

		public boolean maxed() {
			return level >= max;
		}

		public int affordable() {
			Plan plan = plans.get("max");
			return plan == null ? 0 : plan.levels();
		}
	}

	/** Un pezzo della Enchant Library. */
	public record Part(int index, String icon, int level, int max, String name) {
	}

	public static final class Tree {
		/** In alto a destra, null = quanti nodi si hanno. */
		public Component info;
		public final List<Part> parts = new ArrayList<>();
		public int rows;
		/** Colonne: 5, o quante ne servono (il Guild Tree ne ha 7). */
		public int cols = 5;
		public String pinned;
		public final List<Path> paths = new ArrayList<>();
		public final Map<String, Node> nodes = new LinkedHashMap<>();
		public final List<Component> bonuses = new ArrayList<>();
		/** Enchant Library: bonus di ogni pezzo. */
		public final Map<Integer, List<Component>> partBonuses = new HashMap<>();
		/** Enchanting con l'inventario: caselle con un oggetto incantabile (vero = si può migliorare), null = elenco dei pezzi. */
		public Map<Integer, Boolean> slots;
		/** Casella dell'oggetto mostrato: 0-35 inventario, 40 mano secondaria, 101-104 armatura, -1 = niente. */
		public int pick = -1;
	}

	private Tree tree;
	private Tree incoming;
	/** Nodo mostrato a destra, ricordato fino all'uscita dal server. */
	private String selected;
	private static int spam;
	private int waiting;
	private String pendingKey;
	private int pending;

	final String title;
	private final String upCommand;
	/** null = niente pin */
	private final String pinCommand;
	final String backName;
	final String backCommand;
	final String bonusTitle;

	private TreeData(String title, String upCommand, String pinCommand, String backName, String backCommand, String bonusTitle) {
		this.title = title;
		this.upCommand = upCommand;
		this.pinCommand = pinCommand;
		this.backName = backName;
		this.backCommand = backCommand;
		this.bonusTitle = bonusTitle;
	}

	public boolean canPin() {
		return pinCommand != null;
	}

	public Tree tree() {
		return tree;
	}

	public Node selected() {
		return tree == null || selected == null ? null : tree.nodes.get(selected);
	}

	public void select(String key) {
		selected = key;
	}

	static void resetAll() {
		ALL.forEach(TreeData::reset);
		spam = 0;
	}

	private void reset() {
		tree = null;
		incoming = null;
		selected = null;
		waiting = 0;
		pending = 0;
		pendingKey = null;
		picking = 0;
	}

	/** Livelli chiesti ma non ancora confermati per questo nodo. */
	public int pending(Node node) {
		return node.key.equals(pendingKey) ? pending : 0;
	}

	/** Si può ancora chiedere questo numero di livelli? */
	public boolean canUpgrade(Node node, int levels) {
		return levels > 0 && picking == 0 && (pendingKey == null || node.key.equals(pendingKey)) && pending(node) + levels <= node.affordable();
	}

	/** I clic veloci si sommano e partono insieme. */
	public void upgrade(Node node, int levels) {
		if (canUpgrade(node, levels)) {
			pendingKey = node.key;
			pending += levels;
		}
	}

	public void pin(Node node) {
		if (spam <= LIMIT && canPin()) {
			send(pinCommand + " " + node.key);
		}
	}

	/** Tick rimasti ad aspettare l'oggetto appena scelto: intanto non si incanta niente. */
	private int picking;

	/** Enchanting: mostra l'oggetto di un'altra casella. */
	public boolean pick(int place) {
		if (pendingKey != null || picking > 0 || spam > LIMIT) {
			return false;
		}
		picking = ANSWER_TICKS;
		send("epick " + place);
		return true;
	}

	/** Accende o spegne un modificatore. */
	public void toggle(Node node) {
		if (spam <= LIMIT) {
			send(upCommand + " " + node.key + ":0");
		}
	}

	private static void send(String text) {
		spam += COST;
		Minecraft.getInstance().getConnection().sendCommand("cavepin " + text);
	}

	private int asked;

	public static void tick() {
		if (spam > 0) {
			spam--;
		}
		ALL.forEach(TreeData::sendPending);
	}

	private void sendPending() {
		if (picking > 0) {
			picking--;
		}
		if (waiting > 0 && --waiting == 0) {
			// nessuna risposta: si riparte da quello che dice il server
			pending = 0;
			pendingKey = null;
		}
		if (pendingKey != null && waiting == 0 && spam <= LIMIT) {
			asked = pending;
			waiting = ANSWER_TICKS;
			send(upCommand + " " + pendingKey + ":" + asked);
		}
	}

	private static Component text(String text) {
		return PinData.legacy(text.strip());
	}

	void handle(String line) {
		String[] head = line.split(" ", 2);
		String rest = head.length > 1 ? head[1] : "";
		if (head[0].equals("begin")) {
			incoming = new Tree();
			incoming.rows = Integer.parseInt(rest);
			return;
		}
		if (incoming == null) {
			return;
		}
		String[] p = rest.split(SEPARATOR, -1);
		switch (head[0]) {
			case "path" -> {
				String[] w = rest.split(" ");
				incoming.paths.add(new Path(Integer.parseInt(w[0]), Integer.parseInt(w[1]), w[2], w[3].equals("1"), w.length > 4 ? Integer.parseInt(w[4]) : 0));
			}
			case "node" -> {
				Node n = new Node();
				n.key = p[0];
				n.row = Integer.parseInt(p[1]);
				n.col = Integer.parseInt(p[2]);
				n.level = Integer.parseInt(p[3]);
				n.max = Integer.parseInt(p[4]);
				n.mega = p[5].equals("1");
				n.icon = p[6];
				n.name = p[7];
				n.can = p[8].strip().equals("1");
				if (p.length > 10) {
					n.mode = p[9];
					n.tree = Integer.parseInt(p[10].strip());
				}
				incoming.cols = Math.max(incoming.cols, n.col);
				incoming.nodes.put(n.key, n);
			}
			case "line" -> incoming.nodes.get(p[0]).lines.add(new Line(p[1].equals("-") ? null : p[1], text(p.length > 2 ? p[2] : "")));
			case "problem" -> incoming.nodes.get(p[0]).problem = text(p[1]);
			case "cost" -> {
				String[] w = rest.split(" ");
				List<Price> prices = new ArrayList<>();
				for (String part : w[3].split(",")) {
					String[] v = part.split("\\*");
					if (v.length == 3) {
						prices.add(new Price(v[0], Long.parseLong(v[1]), Long.parseLong(v[2])));
					}
				}
				incoming.nodes.get(w[0]).plans.put(w[1], new Plan(Integer.parseInt(w[2]), List.copyOf(prices)));
			}
			case "info" -> incoming.info = text(rest);
			case "tree" -> {
				String[] w = rest.split(" ", 5);
				incoming.parts.add(new Part(Integer.parseInt(w[0]), w[1], Integer.parseInt(w[2]), Integer.parseInt(w[3]), w[4].strip()));
			}
			case "bonus" -> incoming.bonuses.add(text(rest));
			case "tbonus" -> {
				String[] w = rest.split(" ", 2);
				incoming.partBonuses.computeIfAbsent(Integer.parseInt(w[0]), k -> new ArrayList<>()).add(text(w[1]));
			}
			case "pick" -> {
				String[] w = rest.strip().split(" ");
				incoming.pick = Integer.parseInt(w[0]);
				incoming.slots = new HashMap<>();
				if (!w[1].equals("-")) {
					for (String part : w[1].split(",")) {
						String[] v = part.split(":");
						incoming.slots.put(Integer.parseInt(v[0]), v[1].equals("1"));
					}
				}
			}
			case "end" -> {
				picking = 0;
				String[] w = rest.split(" ");
				incoming.pinned = w[2];
				tree = incoming;
				incoming = null;
				if (waiting > 0 && w[1].equals(pendingKey)) {
					waiting = 0;
					pending = Math.max(0, pending - asked);
					if (pending == 0) {
						pendingKey = null;
					}
				}
				if (w[0].equals("1")) {
					open(w[1]);
				}
			}
			default -> CaveQol.LOGGER.warn("Riga sconosciuta per un albero: {}", head[0]);
		}
	}

	private void open(String key) {
		if (tree.nodes.containsKey(key)) {
			selected = key;
		}
		if (selected() == null) {
			selected = tree.nodes.values().stream().filter(n -> n.can).findFirst().or(() -> tree.nodes.values().stream().findFirst())
					.map(n -> n.key).orElse(null);
		}
		show(new TreeScreen(this));
	}

	static void show(Screen screen) {
		Minecraft mc = Minecraft.getInstance();
		// da un menu del server (/menu): si chiude quello, senza riportare il mouse al centro
		if (mc.gui.screen() instanceof AbstractContainerScreen<?> && mc.player != null) {
			mc.getConnection().send(new ServerboundContainerClosePacket(mc.player.containerMenu.containerId));
			mc.player.containerMenu = mc.player.inventoryMenu;
		}
		mc.gui.setScreen(screen);
	}
}
