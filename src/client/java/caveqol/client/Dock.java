package caveqol.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.mojang.blaze3d.platform.Window;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Posizione, mouse e unione dei riquadri (Panel). Avvicinandone uno a un altro
 * si uniscono (MergeAnim) e diventano un riquadro solo: Config.groups tiene
 * l'ordine, e tutti i riquadri di un gruppo hanno la stessa posizione e
 * dimensione. Un gruppo può avere più colonne affiancate (in Config.groups le
 * separa "|"), attaccate o con un piccolo spazio (Spot.gap). Il primo titolo
 * sposta il gruppo, gli altri titoli cambiano l'ordine o, di lato, staccano il
 * loro riquadro. Con un anchor (Spot.anchor) quel riquadro resta fermo alla sua
 * distanza dal bordo dello schermo e gli altri si adattano intorno.
 */
public final class Dock {
	static final int LIGHT = 0x78DCFF;
	private static final int CORNER = 9;
	private static final int ARROW = 0xFFAAAAB6;
	private static final int TITLE = 22;
	/** Distanze, in pixel dell'interfaccia: qui si vede che è vicino, qui si unisce, qui si stacca. */
	private static final float NEAR = 42;
	private static final float SNAP = 15;
	private static final float AWAY = 30;
	private static final int PULL = 34;

	private enum Drag {
		NONE, PRESSED, MOVE, ITEM, SIZE
	}

	/** Separa le colonne in Config.groups. */
	static final String COLUMN = "|";
	/** Spazio tra i riquadri con Spot.gap. */
	private static final int SPACE = 3;

	/** Riquadri visibili, colonna per colonna; stack ha anche quelli nascosti. Misure senza la scala. */
	static final class Group {
		final List<List<Panel>> cols;
		final List<Panel> panels;
		final List<List<Panel>> stack;
		/** Il riquadro che resta fermo; null = il gruppo parte dal suo angolo in alto a sinistra. */
		final Panel anchor;
		final boolean gap;
		final int[] colX;
		final int[] colY;
		final int[] colW;
		final int[] colH;
		float x;
		float y;
		float s;
		int w;
		int h;

		Group(List<List<Panel>> stack, List<Panel> visible) {
			this(stack, visible, false);
		}

		/** attached = aperto dalle icone: sempre attaccato e senza riquadro fermo, comunque sia fuori dai menu. */
		Group(List<List<Panel>> stack, List<Panel> visible, boolean attached) {
			this.stack = stack;
			cols = stack.stream().map(col -> col.stream().filter(visible::contains).toList()).filter(col -> !col.isEmpty()).toList();
			panels = flat(cols);
			anchor = attached ? null : explicit(stack);
			gap = !attached && stack.getFirst().getFirst().spot().gap;
			colX = new int[cols.size()];
			colY = new int[cols.size()];
			colW = new int[cols.size()];
			colH = new int[cols.size()];
			measure();
		}

		/** Posti delle colonne; quelle più corte si allineano dalla parte da cui si misura l'anchor. */
		void measure() {
			w = 0;
			h = 0;
			for (int c = 0; c < cols.size(); c++) {
				// attaccate: le due linee in mezzo sono la stessa
				colX[c] = c == 0 ? 0 : w + (gap ? SPACE : -1);
				colW[c] = width(cols.get(c));
				colH[c] = height(cols.get(c)) + (gap ? SPACE * (cols.get(c).size() - 1) : 0);
				w = colX[c] + colW[c];
				h = Math.max(h, colH[c]);
			}
			int row = anchor == null ? 0 : anchor.spot().corner / 3;
			for (int c = 0; c < cols.size(); c++) {
				colY[c] = (h - colH[c]) * row / 2;
			}
		}

		int column(Panel panel) {
			for (int c = 0; c < cols.size(); c++) {
				if (cols.get(c).contains(panel)) {
					return c;
				}
			}
			return -1;
		}

		/** Dove comincia il riquadro i di una colonna; i = quanti sono: dove finisce la colonna. */
		int row(int c, int i) {
			List<Panel> col = cols.get(c);
			return colY[c] + (i == col.size() ? colH[c] : height(col.subList(0, i)) + (gap ? SPACE * i : 0));
		}

		int left(Panel panel) {
			return colX[column(panel)];
		}

		int top(Panel panel) {
			int c = column(panel);
			return row(c, cols.get(c).indexOf(panel));
		}

		/** Punto del riquadro fermo da cui si misura; se è nascosto, il posto che avrebbe. */
		float[] point() {
			Panel p = anchor == null ? panels.getFirst() : anchor;
			int corner = anchor == null ? 0 : anchor.spot().corner;
			float[] at = {0, 0, 0, 0};
			int c = column(p);
			if (c >= 0) {
				at = new float[] {colX[c], top(p), colW[c], p.h};
			} else {
				int before = -1;
				for (List<Panel> col : stack) {
					boolean seen = col.stream().anyMatch(panels::contains);
					if (col.contains(p)) {
						if (seen) {
							int i = (int) col.subList(0, col.indexOf(p)).stream().filter(panels::contains).count();
							at = new float[] {colX[before + 1], row(before + 1, i), colW[before + 1], 0};
						} else {
							at = new float[] {before < 0 ? 0 : colX[before] + colW[before], h * (corner / 3) / 2f, 0, 0};
						}
						break;
					}
					before += seen ? 1 : 0;
				}
			}
			return new float[] {at[0] + at[2] * (corner % 3) / 2, at[1] + at[3] * (corner / 3) / 2};
		}

		boolean covers(double mx, double my) {
			for (int c = 0; c < cols.size(); c++) {
				if (mx >= x + colX[c] * s && my >= y + colY[c] * s && mx < x + (colX[c] + colW[c]) * s && my < y + (colY[c] + colH[c]) * s) {
					return true;
				}
			}
			return false;
		}

		boolean touches(float ax, float ay, float aw, float ah) {
			for (int c = 0; c < cols.size(); c++) {
				if (ax < x + (colX[c] + colW[c]) * s && ax + aw > x + colX[c] * s && ay < y + (colY[c] + colH[c]) * s && ay + ah > y + colY[c] * s) {
					return true;
				}
			}
			return false;
		}

		/** L'angolo per ridimensionare è quello lontano dal punto fermo. */
		boolean handleRight() {
			return point()[0] <= w / 2f;
		}

		boolean handleBottom() {
			return point()[1] <= h / 2f;
		}

		int handleX() {
			return handleRight() ? w : 0;
		}

		int handleY() {
			int c = handleRight() ? cols.size() - 1 : 0;
			return colY[c] + (handleBottom() ? colH[c] : 0);
		}

		boolean corner(double mx, double my) {
			double dx = (mx - x) / s - handleX();
			double dy = (my - y) / s - handleY();
			return covers(mx, my) && Math.abs(dx) <= CORNER && Math.abs(dy) <= CORNER;
		}
	}

	private static List<Panel> flat(List<List<Panel>> cols) {
		return cols.stream().flatMap(List::stream).toList();
	}

	private static List<Group> groups = List.of();
	/** Con un menu aperto i riquadri dalla parte di JEI sono icone sul bordo dello schermo. */
	private record Tab(Panel panel, boolean right, int slot, int x, int y) {
		boolean covers(double mx, double my) {
			return mx >= x && my >= y && mx < x + TAB_W && my < y + TAB_H;
		}
	}

	private static final int TAB_W = 21;
	private static final int TAB_H = 20;
	/** Spazio tra le icone e il riquadro aperto da una di loro. */
	private static final int FLY_GAP = 4;
	/** Sotto ai pulsanti delle pagine di JEI e sopra alla sua ricerca: se li tocca, JEI stringe tutto il suo pannello invece di spostare solo le icone coperte. */
	private static final int JEI_TOP = 30;
	private static final int JEI_BOTTOM = 30;
	/** Dal centro dello schermo: mezzo menu (100) e quattro colonne di JEI. */
	private static final int JEI_ROOM = 190;
	private static List<Tab> tabs = List.of();
	/** Riquadro aperto passando sulla sua icona, e da quando il mouse non ci sta più sopra. */
	private static Panel fly;
	private static Group flying;
	private static long flySeen;
	/** Tutti quelli aperti dalle icone: con un clic restano (Config.openIcons). */
	private static final List<Group> opened = new ArrayList<>();
	/** C'è un riquadro tenuto aperto: [0] a sinistra, [1] a destra. */
	private static final boolean[] kept = new boolean[2];
	/** Appena chiuso con un clic: non si riapre finché il mouse non lascia la sua icona. */
	private static Panel muted;
	/** Aperti con un clic in questa schermata: si vedono anche dove coprono il menu. */
	private static final List<Panel> fresh = new ArrayList<>();
	private static Screen freshIn;
	/** Icona presa con il mouse (il clic si decide quando si lascia), dove, e se si è già mossa. */
	private static Panel icon;
	private static double iconX;
	private static double iconY;
	private static boolean iconMoved;
	/** Le icone che si spostano insieme (con Shift tutta la fila) e il posto da cui sono partite. */
	private static final Map<Panel, Tab> iconFrom = new LinkedHashMap<>();
	/** Dove si vede ogni icona mentre scivola verso il suo posto, e quando è stata disegnata l'ultima volta. */
	private record Shown(double x, double y, long time) {
	}

	private static final Map<Panel, Shown> iconAt = new HashMap<>();
	private static List<net.minecraft.client.renderer.Rect2i> areas = List.of();
	private static Drag drag = Drag.NONE;
	private static Panel held;
	private static double pressX;
	private static double pressY;
	private static float startX;
	private static float startY;
	private static int startSize;
	/** Dov'era il riquadro preso dentro al suo gruppo. */
	private static int startTop;
	private static int startLeft;
	/** Punto che resta fermo mentre si ridimensiona. */
	private static float fixX;
	private static float fixY;
	/** Appena staccato: prima di unirsi di nuovo deve allontanarsi. */
	private static boolean armed;
	/** Di quanto il riquadro staccato è ancora indietro rispetto al mouse. */
	private static float lagX;
	private static float lagY;
	/** A quanti pixel dell'interfaccia un bordo si attacca a un altro. */
	private static final float ALIGN = 4;
	private static final int GUIDE = 0xE055DDFF;
	/** Linee dell'allineamento mentre si trascina: posizione, inizio e fine; null = nessuna. */
	private static float[] guideX;
	private static float[] guideY;
	private static MergeAnim merge;
	/** Fino a quando i riquadri scorrono verso il loro posto. */
	private static long settle;
	private static long last;
	/** Parte di scatto della rotella non ancora usata (touchpad). */
	private static double wheel;
	/** Ultimo riquadro ingrandito con la rotella: vale finché il mouse non si muove, anche se non è più sotto. */
	private static Panel wheeled;
	private static double wheelX;
	private static double wheelY;
	private static long wheelTime;

	private Dock() {
	}

	// ----------------------------------------------------------------- schermo

	static Screen screen() {
		return Minecraft.getInstance().gui.screen();
	}

	/** Schermate in cui i riquadri si guardano soltanto, con l'esempio in quelli vuoti. */
	static boolean showing(Screen s) {
		return s instanceof LayoutScreen || s instanceof TutorialScreen;
	}

	/** Schermate in cui i riquadri si possono usare con il mouse. */
	static boolean onScreen(Screen s) {
		return s instanceof AbstractContainerScreen<?> || s instanceof ChatScreen || s instanceof SettingsScreen || s instanceof MoveScreen || showing(s)
				|| s != null && s.getClass().getName().startsWith("mezz.jei.");
	}

	/** Schermo vuoto per spostare i riquadri. */
	public static boolean moving() {
		return screen() instanceof MoveScreen;
	}

	/** I riquadri si spostano solo nello schermo Move e nelle impostazioni, mai per sbaglio nei menu. */
	private static boolean movable() {
		return moving() || screen() instanceof SettingsScreen;
	}

	static boolean dragging() {
		return drag != Drag.NONE && drag != Drag.PRESSED;
	}

	/** Nessun riquadro in questo rettangolo. */
	static boolean empty(int x, int y, int w, int h) {
		return groups.stream().noneMatch(p -> p.touches(x, y, w, h));
	}

	static double mouseX() {
		Minecraft mc = Minecraft.getInstance();
		return mc.mouseHandler.getScaledXPos(mc.getWindow());
	}

	static double mouseY() {
		Minecraft mc = Minecraft.getInstance();
		return mc.mouseHandler.getScaledYPos(mc.getWindow());
	}

	private static int screenW() {
		return Minecraft.getInstance().getWindow().getGuiScaledWidth();
	}

	private static int screenH() {
		Window window = Minecraft.getInstance().getWindow();
		return window.getGuiScaledHeight();
	}

	// ------------------------------------------------------------------ gruppi

	private static Panel panel(String id) {
		for (Panel p : Panel.ALL) {
			if (p.id.equals(id)) {
				return p;
			}
		}
		return null;
	}

	/** Le colonne del gruppo salvato di un riquadro, nascosti compresi; da solo se non è unito. */
	private static List<List<Panel>> stack(Panel panel) {
		for (List<String> ids : Config.get().groups) {
			if (ids.contains(panel.id)) {
				List<List<Panel>> cols = new ArrayList<>();
				cols.add(new ArrayList<>());
				for (String id : ids) {
					if (id.equals(COLUMN)) {
						cols.add(new ArrayList<>());
					} else {
						cols.getLast().add(panel(id));
					}
				}
				cols.removeIf(List::isEmpty);
				return cols;
			}
		}
		return List.of(List.of(panel));
	}

	private static void save(List<List<Panel>> stack) {
		List<Panel> all = flat(stack);
		List<List<String>> groups = Config.get().groups;
		groups.removeIf(ids -> all.stream().anyMatch(p -> ids.contains(p.id)));
		if (all.size() > 1) {
			List<String> ids = new ArrayList<>();
			for (List<Panel> col : stack) {
				if (!col.isEmpty()) {
					if (!ids.isEmpty()) {
						ids.add(COLUMN);
					}
					col.forEach(p -> ids.add(p.id));
				}
			}
			groups.add(ids);
		}
	}

	/** Angolo in alto a sinistra del gruppo; con un anchor, layout ne ricava le distanze. */
	private static void place(List<List<Panel>> stack, float x, float y) {
		for (Panel p : flat(stack)) {
			p.spot().x = Math.clamp(x / screenW(), 0f, 1f);
			p.spot().y = Math.clamp(y / screenH(), 0f, 1f);
			p.spot().moved = true;
		}
	}

	/** Dimensione di un riquadro e di quelli uniti a lui. */
	static void resize(Panel panel, int size) {
		flat(stack(panel)).forEach(p -> p.spot().size = size);
	}

	/** Toglie un riquadro dal suo gruppo. Se era l'anchor, agli altri fa da anchor il primo che resta. */
	static void leave(Panel panel) {
		List<List<Panel>> rest = new ArrayList<>(stack(panel).stream().map(ArrayList::new).toList());
		if (flat(rest).size() > 1) {
			rest.forEach(col -> col.remove(panel));
			rest.removeIf(List::isEmpty);
			Config.get().groups.removeIf(ids -> ids.contains(panel.id));
			save(rest);
			if (panel.spot().anchor) {
				Config.Spot next = rest.getFirst().getFirst().spot();
				next.anchor = true;
				next.corner = panel.spot().corner;
				next.moved = true;
			}
		}
	}

	/** Separa tutti i gruppi: ogni riquadro resta dov'è. */
	static void splitAll() {
		for (Group group : groups) {
			int i = 0;
			for (Panel p : group.panels) {
				if (group.panels.size() > 1) {
					place(List.of(List.of(p)), group.x + group.left(p) * group.s, group.y + group.top(p) * group.s + 3 * i++);
				}
			}
		}
		Config.get().groups.clear();
		merge = null;
	}

	// ------------------------------------------------------------------ anchor

	private static Panel explicit(List<List<Panel>> stack) {
		return flat(stack).stream().filter(p -> p.spot().anchor).findFirst().orElse(null);
	}

	/** Il gruppo di un riquadro, se adesso si vede (AnchorWindow). */
	static Group of(Panel panel) {
		return group(panel);
	}

	/** Il riquadro resta fermo, misurato da uno dei nove punti (0 = in alto a sinistra, 8 = in basso a destra). Il gruppo non si sposta. */
	static void anchor(Group group, Panel panel, int corner) {
		flat(group.stack).forEach(p -> p.spot().anchor = false);
		panel.spot().anchor = true;
		panel.spot().corner = corner;
		place(group.stack, group.x, group.y);
		layout();
	}

	/** Distanza dal bordo (o dal centro) dello schermo, in pixel dell'interfaccia: x e y. */
	static float[] distance(Group group) {
		float[] at = group.point();
		int corner = group.anchor == null ? 0 : group.anchor.spot().corner;
		return new float[] {away(group.x + at[0] * group.s, screenW(), corner % 3), away(group.y + at[1] * group.s, screenH(), corner / 3)};
	}

	private static float away(float at, int screen, int side) {
		return side == 0 ? at : side == 1 ? at - screen / 2f : screen - at;
	}

	private static float from(float away, int screen, int side) {
		return side == 0 ? away : side == 1 ? screen / 2f + away : screen - away;
	}

	static void distance(Group group, boolean vertical, float value) {
		if (group.anchor == null) {
			anchor(group, group.panels.getFirst(), 0);
		}
		Config.Spot spot = explicit(group.stack).spot();
		if (vertical) {
			spot.dy = value;
		} else {
			spot.dx = value;
		}
		layout();
		// mai fuori dallo schermo: vale la distanza che si vede
		Group now = group(group.panels.getFirst());
		if (now != null) {
			float[] real = distance(now);
			spot.dx = Math.abs(real[0] - spot.dx) > 0.01f ? real[0] : spot.dx;
			spot.dy = Math.abs(real[1] - spot.dy) > 0.01f ? real[1] : spot.dy;
		}
	}

	/** Uniti con un piccolo spazio in mezzo; il riquadro fermo resta dov'è. */
	static void gap(Group group, boolean gap) {
		flat(group.stack).forEach(p -> p.spot().gap = gap);
		layout();
	}

	/** Posto del gruppo sullo schermo. */
	private static void position(Group group) {
		Config.Spot first = group.panels.getFirst().spot();
		Config.Spot a = group.anchor == null ? null : group.anchor.spot();
		float x = first.x * screenW();
		float y = first.y * screenH();
		float[] at = group.point();
		if (a != null && !a.moved) {
			x = from(a.dx, screenW(), a.corner % 3) - at[0] * group.s;
			y = from(a.dy, screenH(), a.corner / 3) - at[1] * group.s;
		}
		group.x = Math.clamp(x, 0, Math.max(0, screenW() - group.w * group.s));
		group.y = Math.clamp(y, 0, Math.max(0, screenH() - group.h * group.s));
		if (a != null) {
			if (a.moved) {
				float[] away = distance(group);
				a.dx = away[0];
				a.dy = away[1];
			}
			// se l'anchor viene tolto, il gruppo riparte da qui
			for (Panel p : flat(group.stack)) {
				p.spot().x = group.x / screenW();
				p.spot().y = group.y / screenH();
				p.spot().moved = false;
			}
		}
	}

	/** Altezza di un riquadro con il suo esempio dentro, senza la scala (Layouts). */
	static int tall(Panel p, int size) {
		int was = p.spot().size;
		p.spot().size = size;
		p.grouped = true;
		p.room = Integer.MAX_VALUE;
		int h = p.measure(fontOf(p), true) ? p.h : 0;
		p.spot().size = was;
		return h;
	}

	static int height(List<Panel> panels) {
		int sum = 0;
		for (Panel p : panels) {
			sum += p.h;
		}
		return sum;
	}

	private static int width(List<Panel> panels) {
		int max = 0;
		for (Panel p : panels) {
			max = Math.max(max, p.w);
		}
		return max;
	}

	/** Misure di un riquadro; in MoveScreen quelli accesi ma vuoti diventano un segnaposto grigio. */
	/** Il carattere con cui scrive un riquadro, alla sua dimensione. */
	private static Font fontOf(Panel p) {
		Look.begin(p.spot().size / 100f);
		return Look.font();
	}

	private static boolean measure(Panel p, Font font, boolean settings) {
		font = fontOf(p);
		p.ghost = false;
		if (p.measure(font, settings)) {
			return true;
		}
		// con true si misura l'esempio: se non c'è neanche quello il riquadro non esiste per questo giocatore
		if (!moving() || !p.measure(font, true)) {
			return false;
		}
		p.ghost = true;
		p.w = Math.max(Panel.TEXT + font.width(SettingsScreen.name(p)) + 8, 6 + font.width(EMPTY) + 6);
		p.h = 36;
		return true;
	}

	private static final String EMPTY = "Empty right now";

	private static void layout() {
		Screen s = screen();
		List<Panel> right = new ArrayList<>();
		List<Panel> left = new ArrayList<>();
		List<Group> open = new ArrayList<>();
		boolean settings = s instanceof SettingsScreen || showing(s);
		Font font = Look.font();
		List<Group> list = new ArrayList<>();
		List<Panel> seen = new ArrayList<>();
		for (Panel first : Panel.ALL) {
			if (seen.contains(first)) {
				continue;
			}
			List<List<Panel>> stack = stack(first);
			List<Panel> visible = new ArrayList<>();
			for (Panel p : flat(stack)) {
				seen.add(p);
				p.room = Integer.MAX_VALUE;
				p.grouped = false;
				if (p.spot().show && measure(p, font, settings)) {
					visible.add(p);
				}
			}
			if (visible.isEmpty()) {
				continue;
			}
			for (Panel p : visible) {
				if (visible.size() > 1 || merge != null && merge.has(p) && (merge.in || merge.p > 0)) {
					p.grouped = true;
					measure(p, font, settings);
				}
			}
			Group group = new Group(stack, visible);
			group.s = visible.getFirst().spot().size / 100f;
			int room = screenH() - 4;
			int c = group.column(Panel.PIN);
			if (c >= 0 && group.colH[c] * group.s > room && !Panel.PIN.ghost) {
				// le righe del pin che non entrano si scorrono con la rotella
				Panel.PIN.room = (int) (room / group.s) - (group.colH[c] - Panel.PIN.h);
				Panel.PIN.measure(fontOf(Panel.PIN), settings);
				group.measure();
			}
			fit(group);
			position(group);
			if (!onScreen(s) && DialogueBox.covers(group.x, group.y, group.w * group.s, group.h * group.s)) {
				// mentre un NPC parla la sua finestra ha la precedenza
				continue;
			}
			if (!hidden(group)) {
				list.add(group);
				continue;
			}
			if (Preview.hides(group.x, group.x + group.w * group.s, screenW() / 2f)) {
				continue;
			}
			boolean side = group.x + group.w * group.s / 2 > screenW() / 2f;
			for (Panel p : visible) {
				if (p == Panel.PIN && Config.get().pinInMenus) {
					// la ricetta fissata resta aperta, dov'è nel suo gruppo
					Group pin = new Group(stack, List.of(p));
					pin.s = p.spot().size / 100f;
					if (pin.h * pin.s > screenH() - JEI_TOP - JEI_BOTTOM) {
						p.room = (int) ((screenH() - JEI_TOP - JEI_BOTTOM) / pin.s);
						p.measure(fontOf(p), settings);
						pin.measure();
					}
					fit(pin);
					position(pin);
					if (!(s instanceof VaultScreen vaults && vaults.covers(pin.x, pin.y, pin.w * pin.s, pin.h * pin.s))) {
						open.add(pin);
					}
				} else if (Config.get().inMenus == 0 && p != Panel.BOARD) {
					(side ? right : left).add(p);
				}
			}
		}
		List<Tab> all = new ArrayList<>();
		tabs(right, left, list, all);
		tabs = all;
		open.forEach(Dock::beside);
		open(font, open, list);
		list.addAll(open);
		groups = list;
	}

	/** Quante icone stanno in una fila. */
	private static int rows() {
		return Math.max(1, (screenH() - JEI_TOP - JEI_BOTTOM) / TAB_H);
	}

	private static Tab at(Panel p, boolean right, int slot) {
		int row = slot / rows();
		return new Tab(p, right, slot, right ? screenW() - TAB_W * (row + 1) : TAB_W * row, JEI_TOP + slot % rows() * TAB_H);
	}

	/**
	 * Le icone una sotto l'altra sul bordo; se non ci stanno, un'altra fila verso l'interno. Prima quelle che si stanno
	 * trascinando, poi quelle spostate dal giocatore (Config.icons), poi le altre nei primi posti liberi.
	 */
	private static void tabs(List<Panel> right, List<Panel> left, List<Group> open, List<Tab> out) {
		int last = rows() - 1;
		List<Panel> all = new ArrayList<>(right);
		all.addAll(left);
		if (iconMoved && all.contains(icon)) {
			boolean side = mouseX() > screenW() / 2f;
			int by = slot(mouseY()) - iconFrom.get(icon).slot;
			int min = iconFrom.values().stream().mapToInt(Tab::slot).min().orElse(0);
			int max = iconFrom.values().stream().mapToInt(Tab::slot).max().orElse(0);
			by = max > last && iconFrom.size() > 1 ? 0 : Math.clamp(by, -min, Math.max(-min, last - max));
			for (Tab from : iconFrom.values()) {
				if (all.remove(from.panel)) {
					put(from.panel, side, iconFrom.size() == 1 ? slot(mouseY()) : from.slot + by, open, out);
				}
			}
		}
		for (Panel p : List.copyOf(all)) {
			Config.Icon saved = Config.get().icons.get(p.id);
			if (saved == null) {
				continue;
			}
			all.remove(p);
			int slot = Math.round(saved.y * last);
			boolean side = saved.right;
			Tab from = iconMoved ? iconFrom.get(icon) : null;
			if (from != null && iconFrom.size() == 1 && taken(side, slot, out)) {
				// prende il posto di quella che le è stata messa sopra
				side = from.right;
				slot = from.slot;
			}
			put(p, side, slot, open, out);
		}
		for (Panel p : all) {
			int slot = 0;
			while (!free(p, right.contains(p), slot, open, out)) {
				slot++;
			}
			out.add(at(p, right.contains(p), slot));
		}
	}

	private static int slot(double y) {
		return Math.clamp((int) Math.floor((y - JEI_TOP) / TAB_H), 0, rows() - 1);
	}

	private static boolean taken(boolean right, int slot, List<Tab> out) {
		return out.stream().anyMatch(t -> t.right == right && t.slot == slot);
	}

	/** Libero da altre icone e dai riquadri aperti; oltre tre file ci si sovrappone. */
	private static boolean free(Panel p, boolean right, int slot, List<Group> open, List<Tab> out) {
		if (taken(right, slot, out)) {
			return false;
		}
		Tab t = at(p, right, slot);
		return slot >= rows() * 3 || open.stream().noneMatch(group -> group.touches(t.x, t.y, TAB_W, TAB_H));
	}

	/** Nel posto voluto, o in quello libero più vicino. */
	private static void put(Panel p, boolean right, int slot, List<Group> open, List<Tab> out) {
		for (int d = 0; d < rows(); d++) {
			for (int s : new int[] {slot + d, slot - d}) {
				if (s >= 0 && s < rows() && free(p, right, s, open, out)) {
					out.add(at(p, right, s));
					return;
				}
			}
		}
		int s = taken(right, slot, out) ? rows() : slot;
		while (taken(right, s, out)) {
			s++;
		}
		out.add(at(p, right, s));
	}

	/** Lasciata un'icona: un clic apre o chiude il suo riquadro, altrimenti resta dov'è adesso. */
	private static void dropIcon() {
		if (iconMoved) {
			int last = Math.max(1, rows() - 1);
			for (Tab t : tabs) {
				if (iconFrom.containsKey(t.panel) || Config.get().icons.containsKey(t.panel.id)) {
					Config.get().icons.put(t.panel.id, new Config.Icon(t.right, Math.min(1, t.slot / (float) last)));
				}
			}
			Config.save();
		} else {
			keep(icon);
		}
		leaveIcon();
	}

	private static void leaveIcon() {
		icon = null;
		iconMoved = false;
		iconFrom.clear();
	}

	/** Un clic tiene aperto il riquadro, anche riaprendo il menu; un altro lo chiude. */
	private static void keep(Panel panel) {
		List<String> open = Config.get().openIcons;
		fly = null;
		if (open.remove(panel.id)) {
			fresh.remove(panel);
			muted = panel;
		} else {
			open.add(panel.id);
			fresh.add(panel);
		}
		Config.save();
	}

	/** La ricetta fissata lascia libere le icone e le righe di JEI in alto e in basso. */
	private static void beside(Group pin) {
		for (Tab t : tabs) {
			if (pin.touches(t.x, t.y, TAB_W, TAB_H)) {
				pin.x = t.right ? Math.max(0, t.x - pin.w * pin.s) : t.x + TAB_W;
			}
		}
		pin.y = Math.clamp(pin.y, JEI_TOP, Math.max(JEI_TOP, screenH() - JEI_BOTTOM - pin.h * pin.s));
	}

	/** Un riquadro da aprire e l'altezza a cui vorrebbe stare: quella della sua icona. */
	private record Entry(Panel panel, float y) {
	}

	/** Sotto a questa distanza due riquadri aperti dalle icone si uniscono. */
	private static final int CLOSE = 8;

	/**
	 * I riquadri aperti dalle icone. Quelli con le icone attaccate tra loro si aprono uniti; gli altri accanto alla loro
	 * icona, ma se si toccherebbero si uniscono. Fa lo stesso con la ricetta fissata, se è lì in mezzo (pins).
	 */
	private static void open(Font font, List<Group> pins, List<Group> list) {
		opened.clear();
		flying = null;
		if (screen() != freshIn) {
			freshIn = screen();
			fresh.clear();
		}
		for (int side = 0; side < 2; side++) {
			boolean right = side == 1;
			kept[side] = false;
			List<List<Entry>> blocks = new ArrayList<>();
			int before = -2;
			boolean linked = false;
			for (Tab t : tabs.stream().filter(t -> t.right == right).sorted(java.util.Comparator.comparingInt(Tab::slot)).toList()) {
				linked &= t.slot == before + 1;
				before = t.slot;
				if (Config.get().openIcons.contains(t.panel.id)) {
					if (!linked) {
						blocks.add(new ArrayList<>());
					}
					blocks.getLast().add(new Entry(t.panel, t.y));
					linked = true;
				}
			}
			for (Group group : join(blocks, right, font, pins)) {
				if (screen() instanceof VaultScreen vaults && group.panels.stream().noneMatch(fresh::contains) && vaults.covers(group.x, group.y, group.w * group.s, group.h * group.s)) {
					continue;
				}
				kept[side] = true;
				opened.add(group);
			}
			if (!kept[side] && fly != null) {
				Tab tab = tabs.stream().filter(t -> t.panel == fly && t.right == right).findFirst().orElse(null);
				if (tab != null) {
					flying = build(List.of(new Entry(tab.panel, tab.y)), right, font);
					opened.add(flying);
				}
			}
		}
		if (flying == null) {
			fly = null;
		}
		list.addAll(opened);
	}

	/** Unisce i blocchi che si toccherebbero, finché ognuno ha il suo spazio. */
	private static List<Group> join(List<List<Entry>> blocks, boolean right, Font font, List<Group> pins) {
		while (true) {
			List<Group> built = new ArrayList<>();
			for (List<Entry> block : blocks) {
				built.add(build(block, right, font));
			}
			int a = -1;
			for (int i = 0; i + 1 < built.size() && a < 0; i++) {
				if (built.get(i + 1).y < built.get(i).y + built.get(i).h * built.get(i).s + CLOSE) {
					a = i;
				}
			}
			if (a >= 0) {
				blocks.get(a).addAll(blocks.remove(a + 1));
				continue;
			}
			Group pin = null;
			for (int i = 0; i < built.size() && pin == null; i++) {
				Group b = built.get(i);
				pin = pins.stream().filter(p -> p.touches(b.x, b.y - CLOSE, b.w * b.s, b.h * b.s + CLOSE * 2)).findFirst().orElse(null);
				a = i;
			}
			if (pin == null) {
				return built;
			}
			pins.remove(pin);
			for (Panel p : pin.panels) {
				blocks.get(a).add(new Entry(p, pin.y));
			}
			blocks.get(a).sort(java.util.Comparator.comparingDouble(Entry::y));
		}
	}

	/** Metà di un menu a cassa, più un margine. */
	private static final int MENU = 92;

	/** In al massimo n colonne, nell'ordine, le più basse possibile. */
	private static List<List<Panel>> split(List<Panel> panels, int n) {
		for (int limit = Math.max(height(panels) / n, panels.stream().mapToInt(p -> p.h).max().orElse(1));; limit += 4) {
			List<List<Panel>> cols = new ArrayList<>();
			for (Panel p : panels) {
				if (cols.isEmpty() || height(cols.getLast()) + p.h > limit) {
					cols.add(new ArrayList<>());
				}
				cols.getLast().add(p);
			}
			if (cols.size() <= n) {
				return cols;
			}
		}
	}

	/** Un blocco di riquadri uniti, accanto alle icone; se non ci sta continua in un'altra colonna o si rimpicciolisce. */
	private static Group build(List<Entry> block, boolean right, Font font) {
		List<Panel> panels = block.stream().map(Entry::panel).toList();
		int space = screenH() - JEI_TOP - JEI_BOTTOM;
		float s = panels.getFirst().spot().size / 100f;
		for (Panel p : panels) {
			p.grouped = panels.size() > 1;
			p.room = Integer.MAX_VALUE;
			measure(p, font, false);
		}
		if (panels.contains(Panel.PIN) && height(panels) * s > space) {
			// le righe della ricetta che non entrano si scorrono con la rotella
			Panel.PIN.room = Math.max(90, (int) (space / s) - height(panels) + Panel.PIN.h);
			measure(Panel.PIN, font, false);
		}
		int edge = tabs.stream().filter(t -> t.right == right).mapToInt(t -> right ? t.x : t.x + TAB_W).reduce(right ? Integer::min : Integer::max).orElse(right ? screenW() : 0);
		// senza coprire il menu in mezzo allo schermo: una colonna o più, come restano più grandi
		float wide = Math.max(40, (right ? edge - screenW() / 2f : screenW() / 2f - edge) - MENU - FLY_GAP);
		List<List<Panel>> cols = List.of(panels);
		float best = Math.min(s, Math.min(space / (float) height(panels), wide / width(panels)));
		for (int n = 2; n <= panels.size() && best < s; n++) {
			List<List<Panel>> split = split(panels, n);
			int w = split.stream().mapToInt(Dock::width).sum();
			int h = split.stream().mapToInt(Dock::height).max().orElse(1);
			float fits = Math.min(s, Math.min(space / (float) h, wide / w));
			if (fits > best) {
				best = fits;
				cols = split;
			}
		}
		cols = new ArrayList<>(cols);
		if (right) {
			// la prima colonna è quella vicina alle icone
			java.util.Collections.reverse(cols);
		}
		Group group = new Group(cols, panels, true);
		group.s = best;
		group.x = right ? edge - group.w * group.s - FLY_GAP : edge + FLY_GAP;
		group.y = Math.clamp(block.getFirst().y, JEI_TOP, Math.max(JEI_TOP, screenH() - JEI_BOTTOM - group.h * group.s));
		return group;
	}

	/** Apre il riquadro dell'icona sotto il mouse; si chiude poco dopo che il mouse se ne va. Se da quel lato ce n'è già uno tenuto aperto serve un clic. */
	private static void hover(boolean mouse) {
		if (!mouse || tabs.isEmpty() || iconMoved) {
			fly = null;
			muted = null;
			return;
		}
		Tab at = tab();
		if (at == null || at.panel != muted) {
			muted = null;
		}
		long now = System.currentTimeMillis();
		if (at != null && muted == null && !kept[at.right ? 1 : 0]) {
			fly = at.panel;
			flySeen = now;
		} else if (flying != null && flying.covers(mouseX(), mouseY())) {
			flySeen = now;
		} else if (now - flySeen > 250) {
			fly = null;
		}
	}

	private static Tab tab() {
		return tabs.stream().filter(t -> t.covers(mouseX(), mouseY())).findFirst().orElse(null);
	}

	private static void tabs(GuiGraphicsExtractor g) {
		Tab over = drag == Drag.NONE && icon == null ? tab() : null;
		long now = System.currentTimeMillis();
		for (Tab t : tabs) {
			if (iconMoved && iconFrom.containsKey(t.panel)) {
				// il posto in cui andrà
				g.nextStratum();
				Look.fill(g, t.x, t.y, t.x + TAB_W, t.y + TAB_H, 0x8055DDFF);
				continue;
			}
			Shown at = iconAt.get(t.panel);
			if (at == null || now - at.time > 200 || !Config.get().animations) {
				at = new Shown(t.x, t.y, now);
			} else {
				double keep = Math.exp((at.time - now) / 50.0);
				at = new Shown(t.x + (at.x - t.x) * keep, t.y + (at.y - t.y) * keep, now);
			}
			iconAt.put(t.panel, at);
			tab(g, t, (int) Math.round(at.x), (int) Math.round(at.y), t == over || t.panel == fly || t.panel == icon || Config.get().openIcons.contains(t.panel.id));
		}
		if (iconMoved) {
			for (Tab from : iconFrom.values()) {
				boolean right = mouseX() > screenW() / 2f;
				int x = (int) Math.round(mouseX() - iconX + from.x);
				int y = (int) Math.round(mouseY() - iconY + from.y);
				tab(g, new Tab(from.panel, right, -1, x, y), x, y, true);
				iconAt.put(from.panel, new Shown(x, y, now));
			}
		}
	}

	private static void tab(GuiGraphicsExtractor g, Tab t, int x, int y, boolean on) {
		g.nextStratum();
		Look.fill(g, x, y, x + TAB_W, y + TAB_H, on ? 0xF03C3C45 : 0xE0121216);
		int line = line(0);
		// una linea sola tra un'icona e l'altra
		boolean last = y != t.y || t.slot < 0 || tabs.stream().noneMatch(o -> o.x == t.x && o.y == t.y + TAB_H);
		Look.fill(g, x, y, x + TAB_W, y + 1, line);
		if (last) {
			Look.fill(g, x, y + TAB_H, x + TAB_W, y + TAB_H + 1, line);
		}
		Look.fill(g, t.right ? x : x + TAB_W - 1, y, t.right ? x + 1 : x + TAB_W, y + TAB_H, line);
		if (t.panel.accent() != 0) {
			Look.fill(g, t.right ? x : x + TAB_W - 2, y + 1, t.right ? x + 2 : x + TAB_W, y + TAB_H, t.panel.accent());
		}
		SettingsScreen.icon(g, t.panel, t.right ? x + 4 : x + 1, y + 2);
	}

	/** Mai più grande dello schermo. */
	private static void fit(Group group) {
		group.s = Math.min(group.s, Math.min((screenH() - 4) / (float) group.h, screenW() / (float) group.w));
	}

	/** Config.hideInMenus */
	static final String[] HIDE = {"Right Side", "Left Side", "Both Sides"};
	/** Config.inMenus */
	static final String[] IN_MENUS = {"Icons", "Hidden", "Stay Open"};

	/** Con un menu aperto (non la chat né le impostazioni) i riquadri di quel lato lasciano libero JEI: diventano icone o spariscono. */
	private static boolean hidden(Group group) {
		Screen s = screen();
		if (!onScreen(s) || s instanceof ChatScreen || s instanceof SettingsScreen || s instanceof MoveScreen || showing(s) || drag != Drag.NONE && group.panels.contains(held)) {
			return false;
		}
		boolean right = group.x + group.w * group.s / 2 > screenW() / 2f;
		if (Preview.hides(group.x, group.x + group.w * group.s, screenW() / 2f)) {
			return true;
		}
		if (s instanceof VaultScreen vaults && vaults.covers(group.x, group.y, group.w * group.s, group.h * group.s)) {
			return true;
		}
		if (Config.get().inMenus == 2) {
			return false;
		}
		return switch (Config.get().hideInMenus) {
			case 0 -> right;
			case 1 -> !right;
			case 2 -> true;
			default -> false;
		};
	}

	private static Group group(Panel panel) {
		for (Group group : groups) {
			if (group.panels.contains(panel)) {
				return group;
			}
		}
		return null;
	}

	private static Group under(double mx, double my) {
		Screen s = screen();
		// mentre si sceglie una disposizione i riquadri si guardano soltanto
		if (!onScreen(s) || showing(s) || s instanceof SettingsScreen settings && settings.covers(mx, my)
				|| s instanceof MoveScreen move && move.covers(mx, my)) {
			return null;
		}
		for (int i = groups.size() - 1; i >= 0; i--) {
			if (groups.get(i).covers(mx, my)) {
				return groups.get(i);
			}
		}
		return null;
	}

	/** Spazio coperto dai riquadri: JEI sposta i suoi oggetti (JeiLink). */
	static List<net.minecraft.client.renderer.Rect2i> areas() {
		// mentre se ne trascina uno la lista di JEI non deve saltare di continuo
		if (drag == Drag.NONE && !iconMoved || areas.isEmpty()) {
			List<net.minecraft.client.renderer.Rect2i> list = new ArrayList<>();
			for (Tab t : tabs) {
				list.add(new net.minecraft.client.renderer.Rect2i(t.x, t.y, TAB_W, TAB_H));
			}
			for (Group p : groups) {
				// quello aperto solo passando su un'icona sta sopra a JEI, che così non si muove
				for (int c = 0; c < p.cols.size() && p != flying; c++) {
					list.add(new net.minecraft.client.renderer.Rect2i((int) (p.x + p.colX[c] * p.s), (int) (p.y + p.colY[c] * p.s), (int) Math.ceil(p.colW[c] * p.s) + 1, (int) Math.ceil(p.colH[c] * p.s) + 1));
				}
			}
			// una colonna alta di riquadri toglierebbe a JEI quasi tutte le righe: meglio che si sposti di lato tutto intero
			float tall = 0;
			float left = screenW();
			for (Group p : opened) {
				if (p != flying && p.x > screenW() / 2f) {
					tall += p.h * p.s;
					left = Math.min(left, p.x);
				}
			}
			if (tall > 0.3f * (screenH() - JEI_TOP - JEI_BOTTOM) && left - screenW() / 2f > JEI_ROOM) {
				list.add(new net.minecraft.client.renderer.Rect2i((int) left, 0, screenW() - (int) left, screenH()));
			}
			areas = list;
		}
		List<net.minecraft.client.renderer.Rect2i> all = new java.util.ArrayList<>(areas);
		all.addAll(Preview.area());
		return all;
	}

	/** Il mouse è su un riquadro: il menu sotto non lo vede. */
	public static boolean hovered() {
		return drag != Drag.NONE || icon != null || under(mouseX(), mouseY()) != null || tab() != null;
	}

	/** Sposta in su o in giù y finché un avviso di w × h non copre più un riquadro visibile. */
	static int free(int x, int y, int w, int h, boolean down) {
		for (int tries = 0; tries < groups.size(); tries++) {
			for (Group p : groups) {
				if (p.touches(x, y, w, h)) {
					y = (int) (down ? p.y + p.h * p.s + 4 : p.y - h - 4);
				}
			}
		}
		return y;
	}

	// ----------------------------------------------------------------- disegno

	static void draw(GuiGraphicsExtractor g, boolean mouse) {
		long now = System.nanoTime();
		float ms = Math.min(100, (now - last) / 1e6f);
		last = now;
		if (!mouse) {
			drag = Drag.NONE;
			merge = null;
			leaveIcon();
		}
		if (icon != null && !iconMoved) {
			iconMoved = Math.abs(mouseX() - iconX) + Math.abs(mouseY() - iconY) > 4;
		}
		layout();
		if (icon != null && tabs.stream().noneMatch(t -> t.panel == icon)) {
			leaveIcon();
		}
		hover(mouse && onScreen(screen()));
		if (drag != Drag.NONE && group(held) == null) {
			drag = Drag.NONE;
			merge = null;
		}
		if (drag != Drag.NONE) {
			guideX = null;
			guideY = null;
			follow();
			layout();
		}
		if (merge != null) {
			advance(ms);
		}
		float keep = (float) Math.exp(-ms / 70);
		lagX = Math.abs(lagX) < 0.5f ? 0 : lagX * keep;
		lagY = Math.abs(lagY) < 0.5f ? 0 : lagY * keep;
		Group top = held == null || drag == Drag.NONE ? null : group(held);
		for (Group group : groups) {
			settle(group, 1 - keep);
			if (group != top && (merge == null || group.panels.stream().noneMatch(merge::has))) {
				draw(g, group, mouse, 0);
			}
		}
		if (merge != null && merge.flat) {
			merge.draw(g, mouse);
		} else if (merge != null) {
			join(g, merge, mouse);
		} else if (top != null) {
			draw(g, top, mouse, 0);
		}
		tabs(g);
		guides(g);
	}

	private static void advance(float ms) {
		if (!merge.released) {
			Group t = group(merge.target.getFirst());
			Group d = group(held);
			if (drag != Drag.MOVE || t == null || d == null || !t.panels.equals(merge.target) || !d.panels.equals(merge.moving)) {
				merge = null;
				return;
			}
			merge.t = new MergeAnim.Geo(t.x, t.y, t.s, t.w, t.h);
			merge.d = new MergeAnim.Geo(d.x + lagX, d.y + lagY, d.s, d.w, d.h);
			merge.tg = t;
			merge.dg = d;
			merge.mg = merged(t, d);
			merge.m = new MergeAnim.Geo(merge.mg.x, merge.mg.y, merge.mg.s, merge.mg.w, merge.mg.h);
		}
		merge.advance(ms);
		if (merge.released && merge.p >= 1 && merge.glow() <= 0 || !merge.in && merge.p <= 0 && merge.pre <= 0) {
			merge = null;
			settle = 0;
		}
	}

	/** Le colonne di tutti e due i gruppi, con quello trascinato al suo posto; nascosti compresi. */
	private static List<List<Panel>> joined() {
		List<List<Panel>> stack = new ArrayList<>(stack(merge.target.getFirst()).stream().map(col -> (List<Panel>) new ArrayList<>(col)).toList());
		List<List<Panel>> moving = stack(held);
		List<List<Panel>> cols = merge.tg.cols;
		if (merge.side) {
			int at = merge.index < cols.size() ? full(stack, cols.get(merge.index).getFirst()) : stack.size();
			stack.addAll(at, moving);
		} else {
			List<Panel> seen = cols.get(merge.col);
			List<Panel> col = stack.get(full(stack, seen.getFirst()));
			col.addAll(merge.index < seen.size() ? col.indexOf(seen.get(merge.index)) : col.size(), flat(moving));
		}
		return stack;
	}

	private static int full(List<List<Panel>> stack, Panel panel) {
		for (int c = 0; c < stack.size(); c++) {
			if (stack.get(c).contains(panel)) {
				return c;
			}
		}
		return stack.size();
	}

	/** Il gruppo come sarà: il riquadro fermo resta dov'è. */
	private static Group merged(Group t, Group d) {
		List<Panel> visible = new ArrayList<>(t.panels);
		visible.addAll(d.panels);
		// l'anchor e lo spazio sono quelli del gruppo fermo
		Panel other = explicit(d.stack);
		List<Panel> moving = flat(d.stack);
		List<Boolean> gaps = moving.stream().map(p -> p.spot().gap).toList();
		moving.forEach(p -> p.spot().gap = t.gap);
		if (other != null) {
			other.spot().anchor = false;
		}
		Group m = new Group(joined(), visible);
		for (int i = 0; i < moving.size(); i++) {
			moving.get(i).spot().gap = gaps.get(i);
		}
		if (other != null) {
			other.spot().anchor = true;
		}
		m.s = t.s;
		fit(m);
		float[] was = t.point();
		float[] now = {m.left(t.panels.getFirst()), m.top(t.panels.getFirst())};
		if (t.anchor != null) {
			now = m.point();
		}
		m.x = Math.clamp(t.x + was[0] * t.s - now[0] * m.s, 0, Math.max(0, screenW() - m.w * m.s));
		m.y = Math.clamp(t.y + was[1] * t.s - now[1] * m.s, 0, Math.max(0, screenH() - m.h * m.s));
		return m;
	}

	/** Unione di lato, in una colonna o con lo spazio in mezzo: i riquadri scorrono al loro posto. */
	private static void join(GuiGraphicsExtractor g, MergeAnim a, boolean mouse) {
		if (a.p >= 1) {
			settle(a.mg, 1);
			draw(g, a.mg, mouse, a.glow());
			return;
		}
		if (a.p <= 0) {
			draw(g, a.tg, mouse, 0);
			if (a.pre > 0) {
				g.nextStratum();
				int color = Math.round(255 * a.pre) << 24 | LIGHT;
				Group t = a.tg;
				if (a.side) {
					boolean end = a.index == t.cols.size();
					int x = Math.round(t.x + (end ? t.w : t.colX[a.index]) * t.s);
					int c = end ? a.index - 1 : a.index;
					Look.fill(g, x - 1, Math.round(t.y + t.colY[c] * t.s), x + 1, Math.round(t.y + (t.colY[c] + t.colH[c]) * t.s), color);
				} else {
					int y = Math.round(t.y + t.row(a.col, a.index) * t.s);
					Look.fill(g, Math.round(t.x + t.colX[a.col] * t.s), y - 1, Math.round(t.x + (t.colX[a.col] + t.colW[a.col]) * t.s), y + 1, color);
				}
			}
			draw(g, a.dg, mouse, 0);
			return;
		}
		float q = a.p * a.p * (3 - 2 * a.p);
		for (Group from : List.of(a.tg, a.dg)) {
			float ox = from == a.dg ? a.d.x() - from.x : 0;
			float oy = from == a.dg ? a.d.y() - from.y : 0;
			for (Panel p : from.panels) {
				float s = from.s + (a.mg.s - from.s) * q;
				float x0 = from.x + ox + from.left(p) * from.s;
				float y0 = from.y + oy + from.top(p) * from.s;
				float x1 = a.mg.x + a.mg.left(p) * a.mg.s;
				float y1 = a.mg.y + a.mg.top(p) * a.mg.s;
				int w0 = from.colW[from.column(p)];
				int w = Math.round(w0 + (a.mg.colW[a.mg.column(p)] - w0) * q);
				g.nextStratum();
				g.pose().pushMatrix();
				g.pose().translate(x0 + (x1 - x0) * q, y0 + (y1 - y0) * q);
				g.pose().scale(s, s);
				section(g, p, w, 1, false, frame(g, w, p.h, mouse, 0.4f * (1 - q), from == a.dg ? 1 - q : 0));
				g.pose().popMatrix();
			}
		}
	}

	/** I riquadri scorrono verso il loro posto nel gruppo. */
	private static void settle(Group group, float step) {
		boolean smooth = drag == Drag.ITEM || System.currentTimeMillis() < settle;
		for (int c = 0; c < group.cols.size(); c++) {
			for (int i = 0; i < group.cols.get(c).size(); i++) {
				Panel p = group.cols.get(c).get(i);
				boolean lifted = drag == Drag.ITEM && p == held;
				float s = smooth ? step : 1;
				if (!lifted) {
					p.off = near(p.off, group.row(c, i), s);
					p.ox = near(p.ox, group.colX[c], s);
				}
				p.lift = lifted ? near(p.lift, 1, step) : near(p.lift, 0, s) < 0.04f ? 0 : near(p.lift, 0, s);
				p.vw = near(p.vw, group.colW[c], s);
				p.vh = near(p.vh, group.gap ? p.h : group.colH[c], s);
			}
		}
	}

	private static float near(float now, float to, float step) {
		float next = now + (to - now) * step;
		return Math.abs(to - next) < 0.02f || step >= 1 ? to : next;
	}

	private static void draw(GuiGraphicsExtractor g, Group group, boolean mouse, float glow) {
		boolean dragged = drag == Drag.MOVE && group.panels.contains(held);
		boolean over = mouse && (drag == Drag.NONE || drag == Drag.PRESSED) && under(mouseX(), mouseY()) == group;
		boolean corner = over && movable() && group.corner(mouseX(), mouseY());
		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().translate(group.x + (dragged ? lagX : 0), group.y + (dragged ? lagY : 0));
		g.pose().scale(group.s, group.s);
		boolean many = group.panels.size() > 1;
		Panel lifted = null;
		for (Panel p : group.panels) {
			lifted = p.lift > 0 ? p : lifted;
		}
		glow = Math.max(glow, lifted == null ? 0 : 0.25f * lifted.lift);
		for (int c = 0; c < group.cols.size(); c++) {
			int line = 0;
			if (!group.gap) {
				// una cornice sola per tutta la colonna
				Panel first = group.cols.get(c).getFirst();
				g.pose().pushMatrix();
				g.pose().translate(group.colX[c], group.colY[c]);
				line = frame(g, Math.round(first.vw), Math.round(first.vh), mouse, glow, opened.contains(group) ? 1 : 0);
				g.pose().popMatrix();
			}
			for (Panel p : group.cols.get(c)) {
				p.over = over && !corner && inside(group, p);
				p.my = (mouseY() - group.y) / group.s - group.top(p);
				p.mx = (mouseX() - group.x) / group.s - group.colX[c];
				if (p.lift <= 0) {
					g.pose().pushMatrix();
					g.pose().translate(p.ox, p.off);
					int w = Math.round(p.vw);
					if (group.gap) {
						line = frame(g, w, Math.round(p.vh), mouse, glow, 0);
					}
					section(g, p, w, many ? 1 : 0, !group.gap && p.off > group.colY[c] + 0.5f, line);
					g.pose().popMatrix();
				}
			}
		}
		if (lifted != null) {
			int w = Math.round(lifted.vw);
			dashed(g, group.left(lifted), group.top(lifted), w, lifted.h, Math.round(200 * lifted.lift) << 24 | LIGHT);
			g.nextStratum();
			g.pose().pushMatrix();
			g.pose().translate(lifted.ox, lifted.off);
			int bright = frame(g, w, lifted.h, mouse, 0.9f * lifted.lift, lifted.lift);
			section(g, lifted, w, 1, false, bright);
			g.pose().popMatrix();
		}
		if (over && movable() || drag == Drag.SIZE && group.panels.contains(held)) {
			g.nextStratum();
			corner(g, group, corner || drag == Drag.SIZE);
		}
		g.pose().popMatrix();
	}

	private static boolean inside(Group group, Panel p) {
		double mx = (mouseX() - group.x) / group.s - group.left(p);
		double my = (mouseY() - group.y) / group.s - group.top(p);
		// lo spazio in mezzo è del riquadro sopra
		return mx >= 0 && my >= 0 && mx < group.colW[group.column(p)] && my < p.h + (group.gap ? SPACE : 0);
	}

	/** Un riquadro dentro a un gruppo, da (0, 0) e largo w. */
	private static void section(GuiGraphicsExtractor g, Panel p, int w, float band, boolean separator, int line) {
		if (Look.ore() && p.headed()) {
			Look.panelHead(g, w, p.h);
		} else if (band > 0.02f && !Look.ore()) {
			g.fill(1, 1, w - 1, 21, Look.linear() ? Math.round(14 * band) << 24 | 0xFFFFFF : Math.round(95 * band) << 24 | 0x5C5C68);
		}
		if (separator) {
			Look.fill(g, 0, 0, w, 1, line);
		}
		if (Config.get().accents && p.accent() != 0) {
			Look.accent(g, separator ? 1 : 0, p.h, p.ghost ? 0xFF3A3A42 : p.accent());
		}
		if (p.ghost) {
			Font font = Look.font();
			SettingsScreen.icon(g, p, 4, 3);
			g.text(font, SettingsScreen.name(p), Panel.TEXT, 7, GHOST, true);
			g.text(font, EMPTY, 6, 24, GHOST, true);
			g.nextStratum();
			Look.fill(g, 4, 3, 20, 19, 0x9018181C);
			return;
		}
		int own = p.w;
		p.w = w;
		Look.begin(g);
		String was = Anim.owner(p.id);
		p.content(g, Look.font(), line);
		Anim.owner(was);
		p.w = own;
	}

	private static final int GHOST = 0xFF787882;

	/** In MoveScreen: contorno e dimensione del riquadro sotto il mouse o trascinato. */
	static void outline(GuiGraphicsExtractor g, Font font) {
		Group group = drag == Drag.NONE ? under(mouseX(), mouseY()) : group(held);
		if (group == null || drag == Drag.ITEM || merge != null && merge.in) {
			return;
		}
		int x = Math.round(group.x + (drag == Drag.MOVE ? lagX : 0));
		int y = Math.round(group.y + (drag == Drag.MOVE ? lagY : 0));
		int w = Math.round(group.w * group.s);
		int h = Math.round(group.h * group.s);
		g.nextStratum();
		Look.outline(g, x - 2, y - 2, w + 4, h + 4, Panel.WHITE);
		String size = Math.round(group.s * 100) + "%";
		int tw = font.width(size) + 8;
		int tx = x + w + 4 + tw <= screenW() ? x + w + 4 : x - 4 - tw;
		int ty = Math.clamp(y - 2, 0, screenH() - 13);
		Look.box(g, tx, ty, tw, 13, 0xFF1A1A1E, 0xFF4E4E58);
		g.text(font, size, tx + 4, ty + 3, Panel.WHITE, true);
	}

	/** Nelle impostazioni: il riquadro della pagina aperta in verde, quello sotto il mouse in bianco con il nome. */
	static void pick(GuiGraphicsExtractor g, Font font, Panel open, boolean compass) {
		if (drag != Drag.NONE && drag != Drag.PRESSED || merge != null) {
			return;
		}
		Group at = open == null ? null : group(open);
		if (at != null) {
			pick(g, font, at, open, 0xFF55FF55, false);
		}
		Group over = under(mouseX(), mouseY());
		if (over != null && !over.corner(mouseX(), mouseY())) {
			for (Panel p : over.panels) {
				if (inside(over, p)) {
					pick(g, font, over, p, Panel.WHITE, true);
				}
			}
		} else if (compass) {
			label(g, font, "Compass", (int) mouseX() + 8, (int) mouseY() + 8);
		}
	}

	private static void pick(GuiGraphicsExtractor g, Font font, Group group, Panel p, int color, boolean name) {
		int x0 = Math.round(group.x + group.left(p) * group.s);
		int y0 = Math.round(group.y + group.top(p) * group.s);
		int x1 = Math.round(group.x + (group.left(p) + group.colW[group.column(p)]) * group.s);
		int y1 = Math.round(group.y + (group.top(p) + p.h) * group.s);
		g.nextStratum();
		Look.outline(g, x0 - 1, y0 - 1, x1 - x0 + 2, y1 - y0 + 2, color);
		if (name) {
			label(g, font, SettingsScreen.name(p), x0 - 1, y0 >= 15 ? y0 - 15 : y1 + 2);
		}
	}

	private static void label(GuiGraphicsExtractor g, Font font, String text, int x, int y) {
		int w = font.width(text) + 7;
		x = Math.clamp(x, 0, Math.max(0, screenW() - w));
		g.nextStratum();
		Look.box(g, x, y, w, 13, 0xFF1A1A1E, Panel.WHITE);
		g.text(font, text, x + 4, y + 3, Panel.WHITE, true);
	}

	/** Più riquadri uno sotto l'altro, senza la cornice; band = quanto si vede la fascia dei titoli. */
	static void content(GuiGraphicsExtractor g, List<Panel> panels, int w, float band, int line) {
		int top = 0;
		for (Panel p : panels) {
			g.pose().pushMatrix();
			g.pose().translate(0, top);
			section(g, p, w, band, top > 0, line);
			g.pose().popMatrix();
			top += p.h;
		}
	}

	/** Colore del bordo e delle linee; glow = quanto è acceso. */
	static int line(float glow) {
		Config config = Config.get();
		int base = !config.border || !Look.classic() && config.borderColor.equals(Config.GRAY) ? Look.panelLine() : config.borderRgb();
		int color = 0xFF;
		for (int shift = 16; shift >= 0; shift -= 8) {
			int a = base >> shift & 0xFF;
			int b = LIGHT >> shift & 0xFF;
			color = color << 8 | Math.round(a + (b - a) * Math.clamp(glow, 0f, 1f));
		}
		return color;
	}

	/** Colore dello sfondo; solid = 1 per un riquadro sollevato, che copre quelli sotto. */
	static int background(float solid) {
		float alpha = Config.get().background / 100f;
		return Math.round((alpha + (Math.max(alpha, 0.94f) - alpha) * Math.clamp(solid, 0f, 1f)) * 255) << 24 | Look.panelBack();
	}

	static void back(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, boolean mouse, int color) {
		int blur = Config.get().blur;
		if (blur > 0) {
			PanelBlur.draw(g, blur, x0, y0, x1, y1);
			if (mouse && !(screen() instanceof ChatScreen || screen() instanceof SettingsScreen || showing(screen()) || moving())) {
				// i menu scuriscono il mondo: lo stesso per la parte sfocata
				g.fillGradient(x0, y0, x1, y1, 0xC0101010, 0xD0101010);
			}
		}
		Look.fill(g, x0, y0, x1, y1, color);
	}

	/** Sfocatura, sfondo e bordo, uguali per tutti i riquadri. @return colore delle linee */
	static int frame(GuiGraphicsExtractor g, int w, int h, boolean mouse, float glow, float solid) {
		if (Look.linear()) {
			// angoli tondi: la sfocatura li lascia fuori
			int color = background(solid);
			back(g, 4, 0, w - 4, h, mouse, 0);
			back(g, 0, 4, 4, h - 4, mouse, 0);
			back(g, w - 4, 4, w, h - 4, mouse, 0);
			g.nextStratum();
			Look.round(g, 0, 0, w, h, 5, color, 0);
			g.nextStratum();
			int line = line(glow);
			if (Config.get().border || glow > 0.1f) {
				Look.round(g, 0, 0, w, h, 5, line, 0.34f);
			}
			return line;
		}
		back(g, 0, 0, w, h, mouse, background(solid));
		// a dimensioni non intere il gioco sbaglia l'ingombro dello sfondo e il bordo destro o in basso finiva sotto
		g.nextStratum();
		int line = line(glow);
		if (Config.get().border || glow > 0.1f) {
			g.outline(0, 0, w, h, line);
		}
		return line;
	}

	/** Posto vuoto in cui entra un riquadro. */
	static void dashed(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		int x0 = x + 4;
		int y0 = y + 3;
		int x1 = x + w - 4;
		int y1 = y + h - 3;
		if (y1 - y0 < 3) {
			return;
		}
		for (int i = x0; i < x1; i += 5) {
			Look.fill(g, i, y0, Math.min(x1, i + 3), y0 + 1, color);
			Look.fill(g, i, y1 - 1, Math.min(x1, i + 3), y1, color);
		}
		for (int i = y0 + 1; i < y1 - 1; i += 5) {
			Look.fill(g, x0, i, x0 + 1, Math.min(y1 - 1, i + 3), color);
			Look.fill(g, x1 - 1, i, x1, Math.min(y1 - 1, i + 3), color);
		}
	}

	/** Angolo per ridimensionare. */
	private static void corner(GuiGraphicsExtractor g, Group group, boolean active) {
		int color = active ? Panel.WHITE : ARROW;
		int x = group.handleX();
		int y = group.handleY();
		boolean right = group.handleRight();
		boolean bottom = group.handleBottom();
		for (int[] dot : new int[][] {{0, 0}, {2, 0}, {4, 0}, {0, 2}, {0, 4}, {2, 2}}) {
			int px = right ? x - 3 - dot[0] : x + 2 + dot[0];
			int py = bottom ? y - 3 - dot[1] : y + 2 + dot[1];
			Look.fill(g, px, py, px + 1, py + 1, color);
		}
	}

	// ------------------------------------------------------------------- mouse

	/** Con la chat aperta: sotto il mouse c'è un testo da cliccare? La chat sta sopra ai riquadri. */
	private static boolean chatLink() {
		Minecraft mc = Minecraft.getInstance();
		if (!(screen() instanceof ChatScreen)) {
			return false;
		}
		var finder = new net.minecraft.client.gui.ActiveTextCollector.ClickableStyleFinder(Look.font(), (int) mouseX(), (int) mouseY());
		mc.gui.hud.getChat().captureClickableText(finder, screenH(), mc.gui.hud.getGuiTicks(),
				net.minecraft.client.gui.components.ChatComponent.DisplayMode.FOREGROUND);
		return finder.result() != null && finder.result().getClickEvent() != null;
	}

	/** @return true se il clic era su un riquadro: il menu sotto non lo riceve */
	public static boolean button(int button, boolean pressed) {
		if (!pressed) {
			if (icon != null) {
				if (button == 0) {
					dropIcon();
				}
				return true;
			}
			if (drag == Drag.NONE) {
				return false;
			}
			if (button == 0) {
				release();
			}
			return true;
		}
		// con un oggetto sul cursore il clic resta del menu
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && !mc.player.containerMenu.getCarried().isEmpty()) {
			return false;
		}
		if (drag != Drag.NONE || icon != null) {
			return true;
		}
		Tab tab = tab();
		if (tab != null) {
			if (button != 0) {
				keep(tab.panel);
				return true;
			}
			icon = tab.panel;
			iconX = mouseX();
			iconY = mouseY();
			for (Tab t : tabs) {
				if (t == tab || mc.hasShiftDown() && t.right == tab.right) {
					iconFrom.put(t.panel, t);
				}
			}
			return true;
		}
		Group group = under(mouseX(), mouseY());
		if (group == null || chatLink()) {
			return false;
		}
		Panel p = group.panels.getFirst();
		for (Panel q : group.panels) {
			p = inside(group, q) ? q : p;
		}
		p.my = (mouseY() - group.y) / group.s - group.top(p);
		p.mx = (mouseX() - group.x) / group.s - group.left(p);
		if (button != 0) {
			if (screen() instanceof SettingsScreen settings) {
				settings.open(p);
			} else if (!moving()) {
				p.clicked(button);
			}
			return true;
		}
		merge = null;
		held = p;
		pressX = mouseX();
		pressY = mouseY();
		startX = group.x;
		startY = group.y;
		startTop = group.top(p);
		startLeft = group.left(p);
		float[] fixed = group.point();
		fixX = group.x + fixed[0] * group.s;
		fixY = group.y + fixed[1] * group.s;
		startSize = p.spot().size;
		armed = true;
		lagX = 0;
		lagY = 0;
		drag = movable() && group.corner(pressX, pressY) ? Drag.SIZE : Drag.PRESSED;
		return true;
	}

	public static boolean scroll(double amount) {
		if (drag != Drag.NONE) {
			return true;
		}
		Group group = under(mouseX(), mouseY());
		if (group == null && wheeled != null && onScreen(screen()) && mouseX() == wheelX && mouseY() == wheelY
				&& System.currentTimeMillis() - wheelTime < 1500) {
			group = group(wheeled);
		}
		if (group == null) {
			return false;
		}
		for (Panel p : group.panels) {
			// sul titolo cambia sempre la dimensione, anche se le righe si possono scorrere
			if (!moving() && inside(group, p) && (mouseY() - group.y) / group.s - group.top(p) >= TITLE && p.scrolled(amount)) {
				return true;
			}
		}
		if (opened.contains(group)) {
			return true;
		}
		if (wheel * amount < 0) {
			wheel = 0;
		}
		wheel += amount;
		int steps = (int) wheel;
		wheel -= steps;
		if (steps != 0) {
			wheeled = group.panels.getFirst();
			wheelX = mouseX();
			wheelY = mouseY();
			wheelTime = System.currentTimeMillis();
			zoom(group, steps);
		}
		return true;
	}

	/** Ingrandisce o rimpicciolisce un gruppo del 5% a scatto; il punto sotto al mouse resta fermo, e chi tocca un bordo dello schermo ci resta. */
	private static void zoom(Group group, int steps) {
		int now = group.panels.getFirst().spot().size;
		int seen = Math.round(group.s * 100);
		if (seen < now) {
			// più alto dello schermo: si vede già alla dimensione massima che ci sta
			if (steps > 0) {
				return;
			}
			now = Math.max(50, seen / 5 * 5 + 5);
		}
		int size = Math.clamp(now + steps * 5, 50, 200);
		if (size == group.panels.getFirst().spot().size) {
			return;
		}
		float k = size / 100f / group.s;
		resize(group.panels.getFirst(), size);
		if (group.anchor != null) {
			// resta fermo l'anchor
			layout();
			Config.save();
			return;
		}
		place(group.stack, zoomed(group.x, group.w * group.s, screenW(), mouseX(), k), zoomed(group.y, group.h * group.s, screenH(), mouseY(), k));
		layout();
		// il posto vero, dentro allo schermo
		Group after = group(group.panels.getFirst());
		if (after != null) {
			place(after.stack, after.x, after.y);
		}
		Config.save();
	}

	private static float zoomed(float at, float size, int screen, double mouse, float k) {
		if (at <= 1) {
			return at;
		}
		if (at + size >= screen - 1) {
			return at + size - size * k;
		}
		return (float) (mouse - (mouse - at) * k);
	}

	private static void release() {
		Drag was = drag;
		drag = Drag.NONE;
		if (was == Drag.PRESSED) {
			// nello schermo per spostarli i riquadri non aprono niente
			if (screen() instanceof SettingsScreen settings) {
				// nelle impostazioni un clic apre le sue opzioni
				settings.open(held);
			} else if (screen() instanceof MoveScreen move) {
				move.select(held);
			} else if (Math.hypot(mouseX() - pressX, mouseY() - pressY) < 6) {
				// chi prova a trascinarlo in un menu non apre niente
				held.clicked(0);
			}
			return;
		}
		if (screen() instanceof MoveScreen move) {
			move.dropped(held);
		}
		if (was == Drag.ITEM) {
			settle = System.currentTimeMillis() + 700;
		}
		if (merge != null) {
			if (merge.in) {
				commit();
			} else {
				merge = null;
			}
		}
		// ricava le distanze dell'anchor prima di salvare
		layout();
		Config.save();
	}

	/** I riquadri uniti diventano un gruppo; l'animazione finisce da sola. */
	private static void commit() {
		List<List<Panel>> stack = joined();
		Config.Spot target = merge.target.getFirst().spot();
		int size = target.size;
		boolean gap = target.gap;
		flat(merge.dg.stack).forEach(p -> p.spot().anchor = false);
		save(stack);
		for (Panel p : flat(stack)) {
			p.spot().size = size;
			p.spot().gap = gap;
		}
		if (merge.tg.anchor == null) {
			place(stack, merge.mg.x, merge.mg.y);
		} else {
			flat(stack).forEach(p -> p.spot().moved = false);
		}
		merge.pre = 1;
		merge.released = true;
		lagX = 0;
		lagY = 0;
	}

	private static void follow() {
		float dx = (float) (mouseX() - pressX);
		float dy = (float) (mouseY() - pressY);
		Group group = group(held);
		if (drag == Drag.PRESSED && movable() && Math.hypot(dx, dy) > 3) {
			boolean title = group.panels.indexOf(held) > 0 && (pressY - group.y) / group.s - startTop < TITLE;
			drag = title && Config.get().mergePanels ? Drag.ITEM : Drag.MOVE;
		}
		switch (drag) {
			case MOVE -> move(group, startX + dx, startY + dy);
			case ITEM -> item(group, dx, dy);
			case SIZE -> {
				double wanted = Math.max(ratio(pressX - fixX, pressY - fixY, dx), ratio(pressY - fixY, pressX - fixX, dy));
				resize(held, Math.clamp(Math.round(startSize * wanted / 5) * 5, 50, 200));
			}
			default -> {
			}
		}
	}

	/** Di quanto cresce; un lato molto più corto dell'altro non conta, altrimenti basta un pixel per ingrandire troppo. */
	private static double ratio(double size, double other, float moved) {
		return Math.abs(size) < 0.4 * Math.abs(other) ? 0 : (size + moved) / size;
	}

	private static void move(Group d, float x, float y) {
		x = Math.clamp(x, 0, Math.max(0, screenW() - d.w * d.s));
		y = Math.clamp(y, 0, Math.max(0, screenH() - d.h * d.s));
		if (Config.get().alignPanels) {
			float free = y;
			y = align(d, y, x, false);
			x = align(d, x, free, true);
		}
		place(d.stack, x, y);
		if (!Config.get().mergePanels) {
			return;
		}
		Group best = null;
		int index = 0;
		int col = 0;
		boolean side = false;
		float distance = Float.MAX_VALUE;
		float w = d.w * d.s;
		float h = d.h * d.s;
		for (Group t : groups) {
			if (t == d) {
				continue;
			}
			// sopra, sotto o in mezzo a una colonna; più colonne insieme si uniscono solo di lato
			for (int c = 0; c < t.cols.size() && d.cols.size() == 1; c++) {
				float left = t.x + t.colX[c] * t.s;
				float right = left + t.colW[c] * t.s;
				float off = Math.min(Math.abs(x - left), Math.min(Math.abs(x + w - right), Math.abs(x + w / 2 - (left + right) / 2)));
				for (int i = 0; i <= t.cols.get(c).size(); i++) {
					float gap = Math.abs((i == 0 ? y + h : y) - t.y - t.row(c, i) * t.s);
					float now = stay(t, c, i, false, (float) Math.hypot(Math.max(0, off - 20), gap));
					if (now < distance) {
						best = t;
						index = i;
						col = c;
						side = false;
						distance = now;
					}
				}
			}
			// di lato
			for (int i = 0; i <= t.cols.size(); i++) {
				int c = Math.min(i, t.cols.size() - 1);
				float edge = t.x + (i == t.cols.size() ? t.w : t.colX[i]) * t.s;
				float from = t.y + t.colY[c] * t.s;
				float to = from + t.colH[c] * t.s;
				float shared = Math.min(y + h, to) - Math.max(y, from);
				float miss = Math.max(0, Math.min(h, to - from) * 0.4f - shared);
				float now = stay(t, 0, i, true, (float) Math.hypot(miss, (i == 0 ? x + w : x) - edge));
				if (now < distance) {
					best = t;
					index = i;
					col = 0;
					side = true;
					distance = now;
				}
			}
		}
		if (!armed) {
			armed = distance > AWAY;
		}
		if (best == null || !armed || distance > NEAR) {
			if (merge != null) {
				merge.in = false;
				merge.pre = 0;
			}
			return;
		}
		if (merge == null || !merge.same(best.panels, col, index, side)) {
			// prima finisce di staccarsi dal posto di prima
			if (merge != null && merge.p > 0) {
				merge.in = false;
				return;
			}
			merge = new MergeAnim(best.panels, d.panels, index);
			merge.col = col;
			merge.side = side;
			merge.flat = !side && best.cols.size() == 1 && d.cols.size() == 1 && !best.gap;
		}
		merge.in = distance < SNAP;
		merge.pre = Math.clamp(1 - (distance - SNAP) / (NEAR - SNAP), 0f, 1f);
	}

	/** Già unito: si stacca solo tirando di più. */
	private static float stay(Group t, int col, int index, boolean side, float distance) {
		return merge != null && merge.in && merge.same(t.panels, col, index, side) ? Math.max(0, distance - (AWAY - SNAP)) : distance;
	}

	/** Il bordo più vicino degli altri riquadri o dello schermo, se è abbastanza vicino. */
	private static float align(Group d, float at, float other, boolean horizontal) {
		float size = (horizontal ? d.w : d.h) * d.s;
		float across = (horizontal ? d.h : d.w) * d.s;
		float screen = horizontal ? screenW() : screenH();
		float best = ALIGN;
		float out = at;
		float[] guide = null;
		float[][] mine = {{at, 0}, {at + size, size}};
		for (float[] m : mine) {
			float edge = m[1] == 0 ? 0 : screen;
			if (Math.abs(m[0] - edge) < best) {
				best = Math.abs(m[0] - edge);
				out = edge - m[1];
				guide = null;
			}
		}
		if (Math.abs(at + size / 2 - screen / 2) < best) {
			best = Math.abs(at + size / 2 - screen / 2);
			out = screen / 2 - size / 2;
			guide = new float[] {screen / 2, 0, horizontal ? screenH() : screenW()};
		}
		for (Group t : groups) {
			if (t == d) {
				continue;
			}
			float from = horizontal ? t.x : t.y;
			float length = (horizontal ? t.w : t.h) * t.s;
			float start = horizontal ? t.y : t.x;
			float end = start + (horizontal ? t.h : t.w) * t.s;
			for (float line : new float[] {from, from + length}) {
				for (float[] m : mine) {
					if (Math.abs(m[0] - line) < best) {
						best = Math.abs(m[0] - line);
						out = line - m[1];
						guide = new float[] {line, Math.min(start, other), Math.max(end, other + across)};
					}
				}
			}
		}
		if (horizontal) {
			guideX = guide;
		} else {
			guideY = guide;
		}
		return out;
	}

	private static void guides(GuiGraphicsExtractor g) {
		// uniti o quasi: si vede già l'animazione
		if (drag != Drag.MOVE || merge != null && merge.in) {
			return;
		}
		g.nextStratum();
		if (guideX != null) {
			int at = Math.min(Math.round(guideX[0]), screenW() - 1);
			Look.fill(g, at, (int) guideX[1] - 6, at + 1, (int) guideX[2] + 6, GUIDE);
		}
		if (guideY != null) {
			int at = Math.min(Math.round(guideY[0]), screenH() - 1);
			Look.fill(g, (int) guideY[1] - 6, at, (int) guideY[2] + 6, at + 1, GUIDE);
		}
	}

	/** Un titolo che non è il primo: in su e in giù cambia posto, di lato si stacca. */
	private static void item(Group group, float dx, float dy) {
		float top = startTop + dy / group.s;
		int c = group.column(held);
		// da solo nella sua colonna non ha un ordine da cambiare: si stacca subito
		boolean alone = group.cols.get(c).size() == 1 && Math.hypot(dx, dy) > 12;
		if (alone || Math.abs(dx) > PULL || top + held.h < group.colY[c] - 6 || top > group.colY[c] + group.colH[c] + 6) {
			detach(group, dx, dy);
			return;
		}
		held.off = top;
		held.ox = group.colX[c] + dx / 2 / group.s;
		List<Panel> rest = new ArrayList<>(group.cols.get(c));
		int was = rest.indexOf(held);
		rest.remove(held);
		int at = 0;
		int y = group.colY[c];
		for (Panel p : rest) {
			if (top + 11 > y + p.h / 2f) {
				at++;
			}
			y += p.h + (group.gap ? SPACE : 0);
		}
		if (at != was) {
			List<List<Panel>> stack = new ArrayList<>(group.stack.stream().map(col -> (List<Panel>) new ArrayList<>(col)).toList());
			List<Panel> col = stack.get(full(stack, held));
			col.remove(held);
			col.add(at < rest.size() ? col.indexOf(rest.get(at)) : col.size(), held);
			save(stack);
		}
	}

	private static void detach(Group group, float dx, float dy) {
		float seenX = group.x + held.ox * group.s;
		float seenY = group.y + held.off * group.s;
		if (group.anchor == null) {
			place(group.stack, group.x, group.y);
		}
		leave(held);
		held.grouped = false;
		held.measure(fontOf(held), screen() instanceof SettingsScreen);
		// il mouse resta sul titolo anche se da solo è più stretto
		startX += startLeft * group.s;
		startX = (float) pressX - Math.min((float) pressX - startX, (held.w - 12) * group.s);
		startY += startTop * group.s;
		lagX = seenX - startX - dx;
		lagY = seenY - startY - dy;
		held.off = 0;
		held.ox = 0;
		held.vh = held.h;
		armed = false;
		drag = Drag.MOVE;
		settle = System.currentTimeMillis() + 700;
		place(List.of(List.of(held)), startX + dx, startY + dy);
	}

	// ----------------------------------------------------------------- esempio

	/** Riquadro finto per l'esempio nelle impostazioni. */
	private static final class Sample extends Panel {
		private final String title;
		private final ItemStack icon;
		private final Consumer<Drawer> row;

		private record Drawer(GuiGraphicsExtractor g, Font font, int right) {
		}

		Sample(String title, ItemStack icon, int height, Consumer<Drawer> row) {
			super("", -1);
			this.title = title;
			this.icon = icon;
			this.row = row;
			w = 132;
			h = height;
		}

		@Override
		protected Config.Spot spot() {
			return new Config.Spot();
		}

		@Override
		protected boolean measure(Font font, boolean settings) {
			return true;
		}

		@Override
		protected void content(GuiGraphicsExtractor g, Font font, int line) {
			g.item(icon, 4, 3);
			g.text(font, title, TEXT, 7, WHITE, true);
			Look.fill(g, 4, 21, w - 4, 22, line);
			row.accept(new Drawer(g, font, w - 5));
		}

		@Override
		protected void reset() {
		}
	}

	/** Il riquadro p com'è in gioco, al centro di uno spazio di w × h (impostazioni). @return false se non c'è niente da mostrare */
	static boolean sample(GuiGraphicsExtractor g, Panel p, int x, int y, int w, int h, boolean top) {
		int pw = p.w;
		int ph = p.h;
		int room = p.room;
		boolean grouped = p.grouped;
		boolean over = p.over;
		p.room = h;
		p.grouped = false;
		p.over = false;
		boolean any = p.measure(fontOf(p), true);
		if (any) {
			float s = Math.min(1, Math.min(w / (float) p.w, h / (float) p.h));
			g.pose().pushMatrix();
			g.pose().translate(x + Math.round((w - p.w * s) / 2), top ? y : y + Math.round((h - p.h * s) / 2));
			g.pose().scale(s, s);
			section(g, p, p.w, 0, false, frame(g, p.w, p.h, true, 0, 0));
			g.pose().popMatrix();
		}
		p.w = pw;
		p.h = ph;
		p.room = room;
		p.grouped = grouped;
		p.over = over;
		return any;
	}

	private static List<Panel> samples;
	private static MergeAnim sample;
	private static long sampleStart;
	private static int sampleStyle;

	/** L'animazione scelta, in un riquadro di w × h, che ricomincia da sola. */
	static void example(GuiGraphicsExtractor g, int x, int y, int w, int h, float ms) {
		if (samples == null) {
			samples = List.of(new Sample("Commissions", PinData.model(Items.PAPER, "menu_commissions"), 45, d -> {
				d.g.text(d.font, "Mine any node", 6, 26, Panel.WHITE, true);
				d.g.text(d.font, "3/8", d.right - d.font.width("3/8"), 26, Panel.YELLOW, true);
				Look.bar(d.g, 6, 37, d.right - 6, 3, 0.375, 0xFF2E2E35, Panel.GREEN);
			}), new Sample("Timers", PinData.model(Items.RAW_GOLD, "weather_rich_veins"), 38, d -> {
				d.g.text(d.font, "Rich Veins", 6, 26, Panel.WHITE, true);
				d.g.text(d.font, "3:12", d.right - d.font.width("3:12"), 26, Panel.YELLOW, true);
			}));
		}
		long now = System.currentTimeMillis();
		if (sample == null || sampleStyle != Config.get().mergeAnimation || now - sampleStart > 3600) {
			sample = new MergeAnim(samples.subList(0, 1), samples.subList(1, 2), 1);
			sampleStyle = Config.get().mergeAnimation;
			sampleStart = now;
		}
		float s = 0.7f;
		Panel a = samples.get(0);
		Panel b = samples.get(1);
		float tx = x + 6;
		float ty = y + 5;
		float time = Math.clamp((now - sampleStart - 350) / 900f, 0f, 1f);
		time = time * time * (3 - 2 * time);
		float dx = (x + w - b.w * s - 4 - tx - 3) * (1 - time) + 3;
		float dy = a.h * s + 7 + (h - 5 - b.h * s - a.h * s - 7) * (1 - time);
		sample.t = new MergeAnim.Geo(tx, ty, s, a.w, a.h);
		sample.d = new MergeAnim.Geo(tx + dx, ty + dy, s, b.w, b.h);
		sample.m = new MergeAnim.Geo(tx, ty, s, a.w, a.h + b.h);
		sample.pre = Math.clamp((time - 0.45f) / 0.5f, 0f, 1f);
		sample.in = time >= 1;
		sample.advance(ms);
		g.enableScissor(x, y, x + w, y + h);
		sample.draw(g, true);
		g.disableScissor();
	}
}
