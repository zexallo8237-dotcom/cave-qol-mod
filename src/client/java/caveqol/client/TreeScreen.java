package caveqol.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Un albero intero su una schermata (Heart of the Cave, Heart of the Tide, Guild Tree, Enchant
 * Library): albero a sinistra, nodo scelto a destra. La Enchant Library ha un
 * albero per pezzo e un elenco dei pezzi ancora più a sinistra; l'enchanting table
 * ("books") ha in mezzo l'oggetto e intorno i libri dei suoi enchant, e sotto l'inventario
 * da cui si sceglie l'oggetto, con accanto l'armatura indossata.
 */
public class TreeScreen extends Screen {
	private static final int SIDE_W = 222;
	private static final int TOP = 32;
	/** Elenco dei pezzi della Enchant Library. */
	private static final int PART_W = 96;
	private static final int PART_H = 24;
	/** Pezzo aperto, ricordato tra una volta e l'altra. */
	private static int part = 1;

	/** Enchanting table: mezza casella di un libro e dell'oggetto al centro. */
	private static final int BOOK = 22;
	private static final int ITEM = 26;
	/** Altezza della parte con l'inventario. */
	private static final int INV_H = 94;
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final String[] ROMAN = {"-", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

	private static final int WHITE = 0xFFFFFFFF;
	private static final int SUB = 0xFFA5A5AF;
	private static final int GRAY = 0xFFAAAAAA;
	private static final int DIM = 0xFF6E6E78;
	private static final int BACK = 0xF01A1A1E;
	private static final int TREE_BACK = 0xFF18181C;
	private static final int MID = 0xFF2E2E35;
	private static final int EDGE = 0xFF4E4E58;
	private static final int GREEN = 0xFF55FF55;
	private static final int RED = 0xFFFF5555;
	private static final int GOLD = 0xFFFFC83C;
	/** Rotaie dal bordo al centro: mezza larghezza, colore acceso, colore spento. */
	private static final int[][] RAIL = {{4, 0xFFAAB0BE, 0xFF4E505A}, {3, TREE_BACK, TREE_BACK}, {2, 0xFF16703E, 0xFF28292F}, {1, 0xFF96FFAA, 0xFF3A3C44}};

	private record Segment(int x0, int y0, int x1, int y1, boolean on, int tree) {
	}

	private record Button(String name, int x, int y, int w, boolean active, String plan, Runnable action) {
	}

	private final TreeData data;
	private final boolean books;
	/** Distanza tra i nodi. */
	private int px;
	private final int py;
	private int treeW;
	/** Quanto spazio prende l'elenco dei pezzi. */
	private final int partsW;
	/** Enchanting con l'inventario sotto (server dalla 1.42). */
	private final boolean inv;
	private int w;
	private final List<Button> buttons = new ArrayList<>();
	private List<Segment> segments = List.of();
	private TreeData.Tree built;
	private int h;
	private int x;
	private int y;
	private float scale = 1;

	public TreeScreen(TreeData data) {
		super(Component.literal(data.title));
		this.data = data;
		books = data == TreeData.ENCHANTS;
		boolean parts = books || data == TreeData.LIBRARY;
		px = books ? 104 : parts ? 62 : 80;
		py = books ? 74 : parts ? 57 : 52;
		treeW = parts ? 332 : 4 * px + 108;
		inv = books && data.tree() != null && data.tree().slots != null;
		partsW = parts && !inv ? PART_W + 6 : 0;
		w = 12 + partsW + treeW + 16 + SIDE_W + 12;
	}

	/** Misure e rotaie, quando arrivano dati nuovi o cambia la finestra. */
	private void layout() {
		TreeData.Tree tree = data.tree();
		if (built != tree) {
			built = tree;
			segments = segments(tree);
			// il nodo scelto dal server (es. /pin) può essere in un altro pezzo
			TreeData.Node selected = data.selected();
			if (!tree.parts.isEmpty() && selected != null && !selected.key.equals(shown)) {
				part = selected.tree;
			}
			if (inv && selected == null) {
				// oggetto nuovo: il primo enchant che si può migliorare
				best();
				selected = data.selected();
			}
			shown = selected == null ? null : selected.key;
		}
		if (books) {
			// i drill hanno più di dieci enchant: quattro colonne invece di due
			boolean wide = tree.nodes.values().stream().anyMatch(n -> (n.tree == 0 || n.tree == part) && (n.col == 1 || n.col == 5));
			px = wide ? 86 : 104;
			treeW = wide ? 432 : 332;
			w = 12 + partsW + treeW + 16 + SIDE_W + 12;
		}
		if (partsW == 0 && !books) {
			px = tree.cols > 5 ? 70 : 80;
			treeW = (tree.cols - 1) * px + 108;
			w = 12 + treeW + 16 + SIDE_W + 12;
		}
		h = TOP + treeHeight(tree) + 16 + (inv ? INV_H : 0);
		// su uno schermo piccolo si rimpicciolisce tutto
		scale = Math.min(1f, Math.min((width - 8f) / w, (height - 8f) / h));
		x = Math.round((width / scale - w) / 2);
		y = Math.round((height / scale - h) / 2);
	}

	private String shown;

	/** Nodi dell'albero aperto. */
	private List<TreeData.Node> nodes() {
		return built.nodes.values().stream().filter(this::open).toList();
	}

	private boolean open(TreeData.Node n) {
		return open(n.tree);
	}

	private boolean open(int tree) {
		return tree == 0 || tree == (inv ? 1 : part);
	}

	private int treeHeight(TreeData.Tree tree) {
		if (data == TreeData.LIBRARY) {
			// con il nodo segreto le righe sono cinque
			return 4 * py + 62;
		}
		return Math.max((tree.rows - 1) * 52 + 62, 246);
	}

	private int nodeX(int col) {
		return x + 12 + partsW + (treeW - (built.cols - 1) * px) / 2 + (col - 1) * px;
	}

	private int nodeY(int row) {
		int low = 1;
		int high = built.rows;
		if (partsW > 0 || books) {
			// gli alberi della Library non usano tutte le righe: si centrano
			low = nodes().stream().mapToInt(n -> n.row).min().orElse(1);
			high = nodes().stream().mapToInt(n -> n.row).max().orElse(5);
		}
		return y + TOP + (treeHeight(built) - (high - low) * py) / 2 - (books ? 10 : 5) + (high - row) * py;
	}

	/** Collegamenti tra caselle vicine (righe e colonne, non pixel). */
	private List<Segment> segments(TreeData.Tree tree) {
		List<Segment> list = new ArrayList<>();
		for (int t = tree.parts.isEmpty() ? 0 : 1; t <= tree.parts.size(); t++) {
			for (int row = 1; row <= tree.rows; row++) {
				for (int col = 1; col <= tree.cols; col++) {
					if (side(tree, t, row, col, 'R') && side(tree, t, row, col + 1, 'L')) {
						list.add(new Segment(col, row, col + 1, row, on(tree, t, row, col) && on(tree, t, row, col + 1), t));
					}
					// tra due libri niente linea: li unisce solo quella centrale
					if ((!books || col == 3) && side(tree, t, row, col, 'U') && side(tree, t, row + 1, col, 'D')) {
						list.add(new Segment(col, row, col, row + 1, on(tree, t, row, col) && on(tree, t, row + 1, col), t));
					}
				}
			}
		}
		return list;
	}

	private static TreeData.Node node(TreeData.Tree tree, int t, int row, int col) {
		for (TreeData.Node n : tree.nodes.values()) {
			if (n.tree == t && n.row == row && n.col == col) {
				return n;
			}
		}
		return null;
	}

	private static TreeData.Path path(TreeData.Tree tree, int t, int row, int col) {
		for (TreeData.Path p : tree.paths) {
			if (p.tree() == t && p.row() == row && p.col() == col) {
				return p;
			}
		}
		return null;
	}

	private static boolean side(TreeData.Tree tree, int t, int row, int col, char side) {
		TreeData.Path p = path(tree, t, row, col);
		return p != null ? p.sides().indexOf(side) >= 0 : node(tree, t, row, col) != null;
	}

	private static boolean on(TreeData.Tree tree, int t, int row, int col) {
		TreeData.Path p = path(tree, t, row, col);
		if (p != null) {
			return p.on();
		}
		TreeData.Node n = node(tree, t, row, col);
		return n != null && n.level > 0;
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private TreeData.Node nodeAt(double mx, double my) {
		for (TreeData.Node n : nodes()) {
			int half = books ? BOOK : 18;
			if (in(mx, my, nodeX(n.col) - half, nodeY(n.row) - half, half * 2, half * 2)) {
				return n;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ disegno

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Look.fill(g, 0, 0, width, height, Anim.dim(this, 0x7D000000));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (data.tree() == null) {
			return;
		}
		layout();
		int mx = (int) (mouseX / scale);
		int my = (int) (mouseY / scale);
		g.pose().pushMatrix();
		g.pose().scale(scale, scale);
		Anim.open(g, this, width / scale / 2, height / scale / 2);
		Look.begin(scale);
		Look.box(g, x, y, w, h, BACK, EDGE);
		Look.head(g, x, y, w, 21);
		g.text(Look.font(), getTitle().copy().withStyle(Look::title), x + 12, y + 12, WHITE, true);
		int right = x + w - 12;
		long owned = built.nodes.values().stream().filter(n -> n.level > 0).count();
		String all = "/" + built.nodes.size() + " perks";
		if (built.info != null) {
			g.text(Look.font(), built.info, right - Look.font().width(built.info), y + 12, WHITE, true);
		} else {
			g.text(Look.font(), all, right - Look.font().width(all), y + 12, DIM, true);
			g.text(Look.font(), "" + owned, right - Look.font().width(all) - Look.font().width("" + owned), y + 12, SUB, true);
		}
		if (!inv) {
			parts(g, mx, my);
		}
		tree(g, mx, my);
		side(g, mx, my);
		if (inv) {
			inventory(g, mx, my);
		}
		g.pose().popMatrix();
		ItemStack over = inv ? stack(slotAt(mx, my)) : ItemStack.EMPTY;
		if (!over.isEmpty()) {
			g.setTooltipForNextFrame(font, over, mouseX, mouseY);
		}
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	/** Elenco dei pezzi, con quanti potenziamenti si hanno. */
	private void parts(GuiGraphicsExtractor g, int mx, int my) {
		for (TreeData.Part p : built.parts) {
			int py = partY(p.index());
			boolean open = p.index() == part;
			boolean over = in(mx, my, x + 12, py, PART_W, PART_H - 2);
			Look.fill(g, x + 12, py, x + 12 + PART_W, py + PART_H - 2, open || over ? MID : TREE_BACK);
			if (open) {
				Look.fill(g, x + 12, py, x + 14, py + PART_H - 2, Look.chosen(GREEN));
			}
			ItemStack item = books ? PinData.item(p.icon()) : ItemStack.EMPTY;
			if (item.isEmpty()) {
				Panel.icon(g, books ? PARTS[p.index() - 1] : p.icon(), x + 18, py + 3);
				if (books) {
					// manca l'oggetto: l'icona del pezzo, spenta
					Look.fill(g, x + 18, py + 3, x + 34, py + 19, (open || over ? MID : TREE_BACK) & 0xFFFFFF | 0xA0000000);
				}
			} else {
				g.item(item, x + 18, py + 3);
			}
			g.text(Look.font(), p.name(), x + 38, py + 3, open || over ? WHITE : SUB, true);
			g.text(Look.font(), p.max() == 0 ? "None" : p.level() + "/" + p.max(), x + 38, py + 12, p.max() > 0 && p.level() >= p.max() ? GOLD : DIM, true);
			// freccia: c'è qualcosa da migliorare
			if (built.nodes.values().stream().anyMatch(n -> n.tree == p.index() && n.can && !n.maxed())) {
				arrow(g, x + 12 + PART_W - 7, py + 9);
			}
		}
	}

	// --- inventario dell'enchanting: 0-35, 40 = mano secondaria (solo se piena), 101-104 = armatura indossata

	private ItemStack stack(int place) {
		if (place < 0 || minecraft.player == null) {
			return ItemStack.EMPTY;
		}
		return place > 100 ? minecraft.player.getItemBySlot(ARMOR[place - 101]) : place == 40 ? minecraft.player.getOffhandItem() : minecraft.player.getInventory().getItem(place);
	}

	private int invX() {
		return x + (w - 162) / 2;
	}

	private int invY() {
		return y + h - INV_H + 4;
	}

	/** Armatura in colonna a sinistra, allineata alle righe dell'inventario. */
	private int slotX(int place) {
		return place > 100 ? invX() - 32 : place == 40 ? invX() + 176 : invX() + place % 9 * 18;
	}

	private int slotY(int place) {
		int row = place > 100 ? place - 101 : place == 40 || place < 9 ? 3 : place / 9 - 1;
		return invY() + row * 18 + (row == 3 && place <= 100 ? 4 : 0);
	}

	private int slotAt(double mx, double my) {
		for (int place = 0; place <= 104; place++) {
			if (slotShown(place) && in(mx, my, slotX(place), slotY(place), 18, 18)) {
				return place;
			}
		}
		return -1;
	}

	private boolean slotShown(int place) {
		return place < 36 || place > 100 || place == 40 && !stack(40).isEmpty();
	}

	private void inventory(GuiGraphicsExtractor g, int mx, int my) {
		Look.fill(g, x + 12, invY() - 9, x + w - 12, invY() - 8, EDGE);
		int hover = slotAt(mx, my);
		for (int place = 0; place <= 104; place++) {
			if (!slotShown(place)) {
				continue;
			}
			int sx = slotX(place);
			int sy = slotY(place);
			boolean picked = place == built.pick;
			ItemStack stack = stack(place);
			Boolean ready = stack.isEmpty() ? null : built.slots.get(place);
			Look.fill(g, sx, sy, sx + 18, sy + 18, picked ? WHITE : place == hover && ready != null ? SUB : EDGE);
			Look.fill(g, sx + 1, sy + 1, sx + 17, sy + 17, picked ? 0xFF26362C : TREE_BACK);
			if (stack.isEmpty()) {
				continue;
			}
			g.item(stack, sx + 1, sy + 1);
			g.itemDecorations(Look.font(), stack, sx + 1, sy + 1);
			g.nextStratum();
			if (ready == null) {
				// non si può incantare: sbiadito
				Look.fill(g, sx + 1, sy + 1, sx + 17, sy + 17, TREE_BACK & 0xFFFFFF | 0xB4000000);
			} else if (ready) {
				arrow(g, sx + 14, sy + 1);
			}
		}
	}

	/** Sceglie un nodo da migliorare, altrimenti il più in basso (nei libri quello in alto a sinistra). */
	private void best() {
		nodes().stream().min(java.util.Comparator.comparingInt(o -> (books ? o.col * 5 - o.row : o.row) + (o.can && !o.maxed() ? 0 : 50))).ifPresent(o -> data.select(o.key));
	}

	private int partY(int index) {
		return y + TOP + (index - 1) * PART_H;
	}

	private static void arrow(GuiGraphicsExtractor g, int x, int y) {
		for (int k = 0; k < 4; k++) {
			Look.fill(g, x - k, y + k, x + 1 + k, y + 1 + k, 0xFFFFD65A);
		}
	}

	private void tree(GuiGraphicsExtractor g, int mx, int my) {
		int th = treeHeight(built);
		int left = x + 12 + partsW;
		Look.box(g, left, y + TOP, treeW, th, TREE_BACK, EDGE);
		for (int i = 0; i < 4 && !Look.classic(); i++) {
			// contorno e linea, prima gli spenti
			for (Segment s : segments) {
				if (s.on() == (i % 2 == 1) && open(s.tree())) {
					Look.rail(g, nodeX(s.x0()), nodeY(s.y1()), nodeX(s.x1()), nodeY(s.y0()), s.on(), i < 2);
				}
			}
			g.nextStratum();
		}
		for (int i = 0; i < RAIL.length && Look.classic(); i++) {
			// bordi: prima gli accesi, così dove si toccano non resta un pezzo chiaro
			rails(g, RAIL[i], i == 0);
			rails(g, RAIL[i], i != 0);
		}
		if (books) {
			books(g, mx, my);
			return;
		}
		TreeData.Node hover = nodeAt(mx, my);
		TreeData.Node selected = data.selected();
		for (TreeData.Node n : nodes()) {
			int cx = nodeX(n.col);
			int cy = nodeY(n.row);
			boolean have = n.level > 0;
			String state = (n.mega ? "mega_" : "") + (!have ? "locked" : n.maxed() && !n.mega ? "max" : n.mode.equals("off") ? "off" : "on");
			// i nodi normali hanno intorno un pixel vuoto: si taglia
			int size = n.mega ? 18 : 16;
			int from = n.mega ? 0 : 1;
			if (Look.classic()) {
				blit(g, state, cx - size, cy - size, from, size);
			} else {
				Look.node(g, cx, cy, size, state);
				g.nextStratum();
			}
			blit(g, "icon_" + n.icon + (have ? "" : "_off"), cx - 10, cy - (Look.ore() ? 11 : 10), 0, 10);
			if (n == hover && n != selected) {
				Look.outline(g, cx - size - 1, cy - size - 1, size * 2 + 2, size * 2 + 2, SUB);
			}
			if (n == selected) {
				Look.outline(g, cx - size - 2, cy - size - 2, size * 2 + 4, size * 2 + 4, WHITE);
			}
			if (n.max > 1) {
				String level = "" + n.level;
				g.text(Look.font(), level, cx + 19, cy - 15, n.maxed() ? GOLD : have ? GREEN : DIM, true);
				g.text(Look.font(), "/" + n.max, cx + 19 + Look.font().width(level), cy - 15, n.maxed() ? GOLD : DIM, true);
			}
			if (n.can && !n.maxed()) {
				arrow(g, cx + 13, cy - 18);
			}
		}
		// nome solo sotto al nodo scelto e a quello sotto il mouse: i collegamenti restano interi
		g.nextStratum();
		if (selected != null && open(selected) && selected != hover) {
			label(g, selected, SUB);
		}
		if (hover != null) {
			label(g, hover, WHITE);
		}
	}

	/** Icone dei pezzi, nell'ordine di qolEnchKinds. */
	private static final String[] PARTS = {"pickaxe", "helmet", "chestplate", "leggings", "boots", "sack", "rod", "fishsack"};

	private static void item(GuiGraphicsExtractor g, ItemStack stack, int cx, int cy) {
		g.pose().pushMatrix();
		g.pose().translate(cx - 16, cy - 16);
		g.pose().scale(2, 2);
		g.item(stack, 0, 0);
		g.pose().popMatrix();
	}

	private static void frame(GuiGraphicsExtractor g, int cx, int cy, int half, int fill, int edge) {
		if (Look.linear()) {
			Look.round(g, cx - half, cy - half, half * 2, half * 2, 7, Look.color(fill), 0);
			g.nextStratum();
			Look.round(g, cx - half, cy - half, half * 2, half * 2, 7, Look.color(edge), 0.67f);
			return;
		}
		Look.fill(g, cx - half, cy - half, cx + half, cy + half, edge);
		Look.fill(g, cx - half + 2, cy - half + 2, cx + half - 2, cy + half - 2, fill);
	}

	private static String roman(int level) {
		return level < ROMAN.length ? ROMAN[level] : "" + level;
	}

	/** Enchanting table: l'oggetto al centro e i suoi enchant ai lati. */
	private void books(GuiGraphicsExtractor g, int mx, int my) {
		int center = nodeX(3);
		if (built.parts.isEmpty()) {
			g.centeredText(Look.font(), "Nothing to enchant in your inventory", center, y + TOP + treeHeight(built) / 2 - 4, SUB);
			return;
		}
		TreeData.Part open = built.parts.get(inv ? 0 : part - 1);
		ItemStack held = PinData.item(open.icon());
		if (held.isEmpty()) {
			int middle = y + TOP + treeHeight(built) / 2;
			g.centeredText(Look.font(), "No " + open.name() + " found", center, middle - 10, WHITE);
			g.centeredText(Look.font(), open.name().equals("Pickaxe") || open.name().equals("Sack") ? "Keep one in your inventory" : "Wear one or keep it in your inventory", center, middle + 4, SUB);
			return;
		}
		g.centeredText(Look.font(), held.getHoverName(), center, y + TOP + 7, WHITE);
		List<TreeData.Node> nodes = nodes();
		int low = nodes.stream().mapToInt(n -> n.row).min().orElse(1);
		int high = nodes.stream().mapToInt(n -> n.row).max().orElse(1);
		int cy = (nodeY(low) + nodeY(high)) / 2;
		frame(g, center, cy, ITEM, 0xFF16161B, WHITE);
		item(g, held, center, cy);
		TreeData.Node hover = nodeAt(mx, my);
		for (TreeData.Node n : nodes) {
			int bx = nodeX(n.col);
			int by = nodeY(n.row);
			boolean have = n.level > 0;
			if (n == data.selected() || n == hover) {
				Look.outline(g, bx - BOOK - 2, by - BOOK - 2, BOOK * 2 + 4, BOOK * 2 + 4, n == data.selected() ? WHITE : SUB);
			}
			frame(g, bx, by, BOOK, n.maxed() ? 0xFF30240F : have ? 0xFF1A2A22 : 0xFF1E1E24, n.maxed() ? GOLD : have ? 0xFF46DC78 : 0xFF5C5C68);
			item(g, PinData.item(n.icon), bx, by);
			g.centeredText(Look.font(), n.name, bx, by + BOOK + 4, have ? WHITE : SUB);
			g.centeredText(Look.font(), roman(n.level) + " / " + roman(n.max), bx, by + BOOK + 14, n.maxed() ? GOLD : n.can ? GREEN : have ? WHITE : DIM);
			if (n.can && !n.maxed()) {
				g.nextStratum();
				arrow(g, bx + BOOK - 3, by - BOOK - 1);
			}
		}
	}

	private void label(GuiGraphicsExtractor g, TreeData.Node n, int edge) {
		String name = shortName(n);
		int nw = Look.font().width(name);
		int left = nodeX(n.col) - nw / 2;
		int top = nodeY(n.row) + 21;
		Look.box(g, left - 4, top, nw + 7, 12, 0xFF1A1A1E, edge);
		g.text(Look.font(), name, left, top + 2, WHITE, true);
	}

	/** Sotto ai nodi della Library basta "Fortune" al posto di "Empowered Fortune". */
	private String shortName(TreeData.Node n) {
		if (partsW == 0) {
			return n.name;
		}
		return n.name.endsWith(" Mastery") ? "Mastery" : n.name.replace("Empowered ", "");
	}

	private void rails(GuiGraphicsExtractor g, int[] rail, boolean on) {
		int r = rail[0];
		for (Segment s : segments) {
			if (s.on() == on && open(s.tree())) {
				Look.fill(g, nodeX(s.x0()) - r, nodeY(s.y1()) - r, nodeX(s.x1()) + r, nodeY(s.y0()) + r, on ? rail[1] : rail[2]);
			}
		}
	}

	/** Pezzo quadrato di una nostra texture, grande il doppio. */
	private static void blit(GuiGraphicsExtractor g, String name, int x, int y, int from, int size) {
		int texture = name.startsWith("icon_") ? 16 : 32;
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/hotc/" + name + ".png"), x, y, from, from,
				size * 2, size * 2, size, size, texture, texture);
	}

	private void side(GuiGraphicsExtractor g, int mx, int my) {
		buttons.clear();
		int a = x + 12 + partsW + treeW + 16;
		int right = a + SIDE_W;
		int bottom = y + h - 28 - (inv ? INV_H : 0);
		buttons.add(new Button(data.backName, right - 146, bottom, 70, true, null, () -> minecraft.getConnection().sendCommand(data.backCommand)));
		buttons.add(new Button("Done", right - 70, bottom, 70, true, null, this::onClose));
		int yy = y + 36;
		// nella Enchant Library solo i bonus del pezzo aperto
		List<Component> bonuses = data == TreeData.LIBRARY ? built.partBonuses.getOrDefault(part, List.of()) : built.bonuses;
		TreeData.Node n = data.selected();
		if (n != null && (!books || open(n))) {
			yy = node(g, n, a, yy, mx, my) + 6;
			if (!bonuses.isEmpty()) {
				Look.fill(g, a, yy, right, yy + 1, EDGE);
			}
			yy += 7;
		}
		if (!bonuses.isEmpty()) {
			g.text(Look.font(), data.bonusTitle, a, yy, GRAY, true);
		}
		yy += 13;
		int col = 0;
		for (Component bonus : bonuses) {
			if (yy > bottom - 12) {
				// finirebbe sotto ai pulsanti
				break;
			}
			boolean wide = Look.font().width(bonus) == 0 || Look.font().width(bonus) > SIDE_W / 2 - 4;
			if (wide && col == 1) {
				yy += 11;
				col = 0;
			}
			if (Look.font().width(bonus) > SIDE_W) {
				// a capo, altrimenti uscirebbe dal riquadro
				for (var part : Look.font().split((FormattedText) bonus, SIDE_W)) {
					g.text(Look.font(), part, a, yy, WHITE, true);
					yy += 11;
				}
				continue;
			}
			g.text(Look.font(), bonus, a + col * SIDE_W / 2, yy, WHITE, true);
			if (wide || col == 1) {
				yy += 11;
				col = 0;
			} else {
				col = 1;
			}
		}
		for (Button b : buttons) {
			boolean over = b.active() && in(mx, my, b.x(), b.y(), b.w(), 16);
			if (b.active() && (b.name().equals("Done") || b.name().startsWith("Max") && Look.linear())) {
				Look.primary(g, b.x(), b.y(), b.w(), 16, over);
			} else {
				Look.button(g, b.x(), b.y(), b.w(), 16, over);
			}
			g.centeredText(Look.font(), b.name(), b.x() + b.w() / 2, b.y() + 4, b.active() ? WHITE : DIM);
		}
	}

	/** @return dove finisce */
	private int node(GuiGraphicsExtractor g, TreeData.Node n, int a, int yy, int mx, int my) {
		int right = a + SIDE_W;
		if (books) {
			g.item(PinData.item(n.icon), a, yy - 3);
		} else {
			g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/hotc/icon_" + n.icon + ".png"), a, yy, 0, 0, 10, 10, 10, 10, 16, 16);
		}
		String title = books && n.level > 0 ? n.name + " " + roman(n.level) : n.name;
		g.text(Look.font(), Component.literal(title).withStyle(Look::title), a + (books ? 20 : 15), yy + 1, n.level > 0 ? GREEN : RED, true);
		if (n.mega) {
			String kind = data == TreeData.LIBRARY ? "Modifier" : "Mega Perk";
			g.text(Look.font(), kind, right - Look.font().width(kind), yy + 1, DIM, true);
		} else {
			String all = "/" + n.max;
			String level = "" + n.level;
			g.text(Look.font(), all, right - Look.font().width(all), yy + 1, n.maxed() ? GOLD : DIM, true);
			g.text(Look.font(), level, right - Look.font().width(all) - Look.font().width(level), yy + 1, n.maxed() ? GOLD : GRAY, true);
		}
		Look.bar(g, a, yy + 15, SIDE_W, 3, (double) n.level / n.max, MID, n.maxed() ? GOLD : Look.linear() ? 0xFF5E6AD2 : GREEN);
		yy += 26;
		for (TreeData.Line line : n.lines) {
			int width = Look.font().width(line.text());
			if (line.label() == null) {
				if (width == 0) {
					yy += 4;
				}
				for (var part : Look.font().split((FormattedText) line.text(), SIDE_W)) {
					if (width > 0) {
						g.text(Look.font(), part, a, yy, WHITE, true);
						yy += 11;
					}
				}
			} else if (Look.font().width(line.label()) + 8 + width <= SIDE_W) {
				g.text(Look.font(), line.label(), a, yy, GRAY, true);
				g.text(Look.font(), line.text(), right - width, yy, WHITE, true);
				yy += 12;
			} else {
				// testo lungo: a capo sotto l'etichetta
				g.text(Look.font(), line.label(), a, yy, GRAY, true);
				yy += 11;
				for (var part : Look.font().split((FormattedText) line.text(), SIDE_W - 8)) {
					g.text(Look.font(), part, a + 8, yy, WHITE, true);
					yy += 10;
				}
				yy += 2;
			}
		}
		if (n.maxed()) {
			if (!n.mode.equals("-")) {
				boolean on = n.mode.equals("on");
				g.text(Look.font(), on ? "Enabled" : "Disabled", a, yy + 3, on ? GREEN : RED, true);
				buttons.add(new Button(on ? "Disable" : "Enable", a, yy + 17, 70, true, null, () -> data.toggle(n)));
				return yy + 37;
			}
			String text = n.mega ? "Unlocked!" : "Maxed out!";
			g.text(Look.font(), text, a, yy + 3, n.mega ? GREEN : GOLD, true);
			return yy + 14;
		}
		Look.fill(g, a, yy + 3, right, yy + 4, EDGE);
		yy += 10;
		if (n.problem != null) {
			for (var part : Look.font().split((FormattedText) n.problem, SIDE_W)) {
				g.text(Look.font(), part, a, yy, WHITE, true);
				yy += 11;
			}
			yy += 3;
		}
		// il costo è di un livello, o del pulsante sotto il mouse
		TreeData.Plan ten = n.plans.get("10");
		int most = n.affordable();
		int by = yy + 13 + 18 * Math.max(2, n.plans.values().stream().mapToInt(p -> p.prices().size()).max().orElse(0));
		int left = data.pending(n);
		// +10 solo dove i livelli sono tanti
		boolean many = data == TreeData.HOTC;
		int buttonCount = 2 + (many ? 1 : 0) + (data.canPin() ? 1 : 0);
		int bw = (SIDE_W - 4 * (buttonCount - 1)) / buttonCount;
		int bx = a;
		buttons.add(new Button(books ? n.level == 0 ? "Enchant" : "Upgrade" : n.level == 0 ? "Unlock" : "+1", bx, by, bw, data.canUpgrade(n, 1), "1", () -> data.upgrade(n, 1)));
		bx += bw + 4;
		if (many) {
			buttons.add(new Button("+10", bx, by, bw, ten != null && ten.levels() == 10 && data.canUpgrade(n, 10), "10", () -> data.upgrade(n, 10)));
			bx += bw + 4;
		}
		buttons.add(new Button(most > left ? "Max (+" + (most - left) + ")" : "Max", bx, by, bw, data.canUpgrade(n, most - left), "max", () -> data.upgrade(n, most - left)));
		bx += bw + 4;
		if (data.canPin()) {
			buttons.add(new Button(n.key.equals(built.pinned) ? "Unpin" : "Pin", bx, by, right - bx, true, null, () -> data.pin(n)));
		}
		TreeData.Plan plan = n.plans.get("1");
		for (Button b : buttons) {
			if (b.plan() != null && in(mx, my, b.x(), b.y(), b.w(), 16)) {
				TreeData.Plan other = n.plans.get(b.plan());
				if (other != null && other.levels() > 0) {
					plan = other;
				}
			}
		}
		if (plan != null && !plan.prices().isEmpty()) {
			g.text(Look.font(), plan.levels() == 1 ? "Cost" : "Cost of " + plan.levels() + " levels", a, yy, GRAY, true);
			int py = yy + 11;
			for (TreeData.Price price : plan.prices()) {
				ItemStack stack = PinData.item(price.key());
				if (!stack.isEmpty()) {
					g.item(stack, a, py);
				}
				boolean sigils = price.key().equals("@sigils");
				Component name = sigils ? PinData.legacy("&d⚑ Sigils") : stack.isEmpty() ? Component.literal(price.key()) : stack.getHoverName();
				g.text(Look.font(), name, sigils ? a : a + 20, py + 4, WHITE, true);
				String count = String.format(java.util.Locale.US, "%,d/%,d", price.have(), price.need());
				g.text(Look.font(), count, right - Look.font().width(count), py + 4, price.have() >= price.need() ? GREEN : RED, true);
				py += 18;
			}
		}
		return by + 18;
	}

	// ------------------------------------------------------------------- mouse

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (built == null) {
			return false;
		}
		double mx = event.x() / scale;
		double my = event.y() / scale;
		if (event.button() == 0) {
			for (Button b : List.copyOf(buttons)) {
				if (b.active() && in(mx, my, b.x(), b.y(), b.w(), 16)) {
					click();
					b.action().run();
					return true;
				}
			}
		}
		if (inv) {
			int place = slotAt(mx, my);
			if (place >= 0) {
				if (place != built.pick && built.slots.containsKey(place) && !stack(place).isEmpty() && data.pick(place)) {
					click();
				}
				return true;
			}
		}
		for (TreeData.Part p : built.parts) {
			if (!inv && event.button() == 0 && p.index() != part && in(mx, my, x + 12, partY(p.index()), PART_W, PART_H - 2)) {
				part = p.index();
				click();
				// a destra un nodo da migliorare, altrimenti il più in basso
				best();
				shown = data.selected() == null ? null : data.selected().key;
				return true;
			}
		}
		TreeData.Node n = nodeAt(mx, my);
		if (n == null || event.button() > 1) {
			return super.mouseClicked(event, doubled);
		}
		data.select(n.key);
		shown = n.key;
		click();
		// clic destro = fissa il costo, come nel menu del server
		if (event.button() == 1 && !n.maxed() && data.canPin()) {
			data.pin(n);
		}
		return true;
	}

	private static void click() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
