package caveqol.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * I pulsanti attaccati all'inventario (tasto E): linguette sopra e sotto, ognuna lancia un comando. Il +, al posto del ricettario, apre la
 * modifica: posto vuoto = nuovo pulsante (TabPicker), clic = cambia, trascinare = sposta, destro = toglie. Elenco in Config.invButtons.
 */
public final class InventoryTabs {
	/** Un pulsante. slot: 0-6 sopra, 7-13 sotto. key: nostra icona del pack sull'oggetto item, o vuoto. */
	public static class Tab {
		public int slot;
		public String command;
		public String name;
		public String item;
		public String key;
		/** Dove si vede ora, mentre scivola al suo posto. */
		transient float x = Float.NaN;
		transient float y;
		transient ItemStack icon;
		transient String iconOf;

		public Tab() {
		}

		Tab(int slot, String command, String name, String item, String key) {
			this.slot = slot;
			this.command = command;
			this.name = name;
			this.item = item;
			this.key = key;
		}

		ItemStack icon() {
			String of = item + "|" + key;
			if (icon == null || !of.equals(iconOf)) {
				icon = TabPicker.stack(item, key);
				iconOf = of;
			}
			return icon;
		}
	}

	private static final int H = 166;
	/** Sette posti per lato, larghi 24 pixel con uno in mezzo: 174 su 176, quindi il margine è 1 da tutte e due le parti. */
	static final int PER_SIDE = 7;
	private static final int SLOTS = PER_SIDE * 2;
	private static final int WIDE = 24;
	private static final int SIZE = 22;
	private static final int STEP = WIDE + 1;
	/** Il +, al centro sotto alla griglia di crafting e alto come la casella della mano secondaria. */
	private static final int PLUS = 18;
	private static final int PLUS_X = 106;
	private static final int PLUS_Y = 61;

	private static Screen last;
	private static boolean edit;
	private static Tab held;
	private static int heldFrom;
	private static boolean moved;
	private static double downX;
	private static double downY;
	private static long frame;

	private InventoryTabs() {
	}

	public static boolean on(Screen screen) {
		return screen instanceof InventoryScreen && Config.get().inventoryButtons && CaveQol.onCaveServer();
	}

	private static List<Tab> tabs() {
		return Config.get().invButtons;
	}

	private static Screen screen() {
		return Minecraft.getInstance().gui.screen();
	}

	private static int[] box(Screen screen) {
		return ((ItemLock.Hovered) screen).caveqol$box();
	}

	/** Comandi che hanno avuto un'icona loro dopo la 1.65.0: comando, icona di prima, oggetto e icona di adesso. */
	private static final String[][] RENEWED = {{"travel", "", "filled_map", "menu_travel"}, {"spawn", "", "beacon", "menu_spawn"}, {"party", "", "cake", "menu_party"},
			{"caveqol", "", "comparator", "menu_caveqol"}, {"resonance", "guide_gems", "amethyst_shard", "menu_resonance"}, {"guildsack", "menu_sack", "ender_chest", "menu_guildsack"},
			{"titles", "format_numbers", "name_tag", "menu_titles"}, {"stash", "guide_row_ready", "chest", "menu_stash"}, {"trash", "menu_close", "barrier", "menu_trash"},
			{"monsters", "guide_mobs", "rotten_flesh", "menu_monsters"}, {"rankstyle", "cos_tab_name", "paper", "rank_name"},
			{"drill", "guide_gems", "amethyst_shard", "menu_drill"}, {"ability", "stat_mining_speed", "golden_pickaxe", "menu_ability"}, {"top", "guide_level_3", "experience_bottle", "menu_top"},
			{"textures", "", "painting", "menu_textures"}};

	static void renew(Tab tab) {
		for (String[] r : RENEWED) {
			if (r[0].equals(tab.command) && r[1].equals(tab.key == null ? "" : tab.key)) {
				tab.item = r[2];
				tab.key = r[3];
			}
		}
	}

	static List<Tab> defaults() {
		return new ArrayList<>(List.of(new Tab(0, "menu", "Menu", "compass", "guide_menu"), new Tab(1, "pets", "Pets", "bone", "menu_pets"),
				new Tab(2, "wardrobe", "Wardrobe", "armor_stand", "menu_wardrobe"), new Tab(3, "pv", "Player Vault", "ender_chest", "menu_vault"),
				new Tab(4, "travel", "Fast Travel", "filled_map", "menu_travel"), new Tab(5, "guide", "Guide", "book", "menu_guide"),
				new Tab(6, "hotc", "Heart of the Cave", "heart_of_the_sea", "menu_hotc"), new Tab(7, "guild", "Guild", "purple_banner", "menu_guild")));
	}

	// ------------------------------------------------------------------ posti

	/** Angolo dell'icona (16x16) di un posto, dall'angolo dell'inventario. */
	private static int iconX(int slot) {
		return 1 + slot % PER_SIDE * STEP + 4;
	}

	private static int iconY(int slot) {
		return slot < PER_SIDE ? -18 : H + 2;
	}

	/** Posto sotto al mouse, o il più vicino entro tanti pixel dal suo centro; -1 = nessuno. */
	private static int slotAt(int[] b, double mx, double my, double reach) {
		int best = -1;
		double near = Double.MAX_VALUE;
		for (int s = 0; s < SLOTS; s++) {
			double dx = mx - b[0] - iconX(s) - 8;
			double dy = my - b[1] - iconY(s) - 8;
			if (reach == 0 ? Math.abs(dx) <= WIDE / 2.0 && Math.abs(dy) <= SIZE / 2.0 : Math.hypot(dx, dy) < Math.min(near, reach)) {
				near = Math.hypot(dx, dy);
				best = s;
			}
		}
		return best;
	}

	private static Tab at(int slot) {
		for (Tab t : tabs()) {
			if (t.slot == slot) {
				return t;
			}
		}
		return null;
	}

	/** Dove finisce ogni pulsante se quello preso va in target: gli altri del lato scalano verso il posto libero più vicino, o si scambiano. */
	private static Map<Tab, Integer> arrange(int target) {
		Map<Tab, Integer> out = new HashMap<>();
		Map<Integer, Tab> used = new HashMap<>();
		for (Tab t : tabs()) {
			out.put(t, t.slot);
			if (t != held) {
				used.put(t.slot, t);
			}
		}
		if (held == null || target < 0) {
			return out;
		}
		out.put(held, target);
		if (!used.containsKey(target)) {
			return out;
		}
		int side = target / PER_SIDE;
		int free = -1;
		for (int s = side * PER_SIDE; s < (side + 1) * PER_SIDE; s++) {
			// sullo stesso lato il posto che si libera è quello da cui è partito
			boolean better = free < 0 || Math.abs(s - target) < Math.abs(free - target);
			if (!used.containsKey(s) && (s == held.slot || held.slot / PER_SIDE != side && better)) {
				free = s;
			}
		}
		if (free < 0) {
			out.put(used.get(target), held.slot);
			return out;
		}
		int dir = free > target ? 1 : -1;
		for (int s = target; s != free; s += dir) {
			if (used.containsKey(s)) {
				out.put(used.get(s), s + dir);
			}
		}
		return out;
	}

	private static int target(int[] b) {
		return slotAt(b, Dock.mouseX(), Dock.mouseY(), 34);
	}

	private static boolean onPlus(int[] b) {
		double x = Dock.mouseX() - b[0] - PLUS_X;
		double y = Dock.mouseY() - b[1] - PLUS_Y;
		return x >= 0 && x < PLUS && y >= 0 && y < PLUS;
	}

	// ------------------------------------------------------------------ mouse e tasti

	/** Il mouse è su un pulsante o sulla finestrella: l'inventario sotto non lo vede. */
	public static boolean hovered() {
		Screen screen = screen();
		if (!on(screen)) {
			return false;
		}
		if (TabPicker.open() || held != null) {
			return true;
		}
		int[] b = box(screen);
		int slot = slotAt(b, Dock.mouseX(), Dock.mouseY(), 0);
		return onPlus(b) || slot >= 0 && (edit || at(slot) != null);
	}

	/** @return true se il clic era qui: l'inventario non lo riceve */
	public static boolean button(int button, boolean pressed) {
		Screen screen = screen();
		if (!on(screen)) {
			held = null;
			moved = false;
			return false;
		}
		sync(screen);
		int[] b = box(screen);
		if (!pressed) {
			if (held != null && button == 0) {
				drop(b);
				return true;
			}
			return TabPicker.open();
		}
		if (TabPicker.open()) {
			TabPicker.click(button);
			return true;
		}
		// con un oggetto sul cursore il clic resta del gioco, ma non deve buttarlo a terra
		if (!Minecraft.getInstance().player.containerMenu.getCarried().isEmpty()) {
			return hovered();
		}
		if (onPlus(b)) {
			edit = !edit;
			click();
			return true;
		}
		int slot = slotAt(b, Dock.mouseX(), Dock.mouseY(), 0);
		Tab tab = slot < 0 ? null : at(slot);
		// i pulsanti di altre mod appoggiati al bordo restano loro
		if (slot < 0 || tab == null && !edit || !edit && screen.getChildAt(Dock.mouseX(), Dock.mouseY()).isPresent()) {
			return false;
		}
		if (!edit) {
			if (button == 0) {
				click();
				Minecraft.getInstance().getConnection().sendCommand(tab.command);
			}
			return true;
		}
		if (tab == null) {
			if (button == 0) {
				click();
				TabPicker.create(slot);
			}
		} else if (button == 1) {
			click();
			tabs().remove(tab);
			Config.save();
		} else if (button == 0) {
			held = tab;
			heldFrom = slot;
			moved = false;
			downX = Dock.mouseX();
			downY = Dock.mouseY();
		}
		return true;
	}

	private static void drop(int[] b) {
		if (!moved) {
			click();
			TabPicker.change(held);
		} else {
			arrange(target(b)).forEach((t, s) -> t.slot = s);
			if (held.slot != heldFrom) {
				click();
			}
			Config.save();
		}
		held = null;
		moved = false;
	}

	public static boolean scroll(double amount) {
		return on(screen()) && TabPicker.open() && TabPicker.scroll(amount);
	}

	/** @return true se il tasto era per la finestrella o per uscire dalla modifica */
	public static boolean key(KeyEvent event) {
		if (!on(screen())) {
			return false;
		}
		if (TabPicker.open()) {
			TabPicker.key(event);
			return true;
		}
		if (edit && event.key() == InputConstants.KEY_ESCAPE) {
			edit = false;
			held = null;
			moved = false;
			return true;
		}
		return false;
	}

	public static boolean typed(CharacterEvent event) {
		if (!on(screen()) || !TabPicker.open()) {
			return false;
		}
		TabPicker.typed(event);
		return true;
	}

	static void click() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
	}

	/** Riaprendo l'inventario si riparte senza modifica. */
	private static void sync(Screen screen) {
		if (screen != last) {
			last = screen;
			edit = false;
			held = null;
			moved = false;
			TabPicker.close();
			tabs().forEach(t -> t.x = Float.NaN);
		}
	}

	/** Spazio coperto, per JEI. */
	static List<Rect2i> areas() {
		Screen screen = screen();
		if (!on(screen)) {
			return List.of();
		}
		int[] b = box(screen);
		List<Rect2i> out = new ArrayList<>();
		for (int s = 0; s < SLOTS; s++) {
			if (at(s) != null || edit && screen == last) {
				out.add(new Rect2i(b[0] + iconX(s) - 4, b[1] + iconY(s) - 3, WIDE, SIZE));
			}
		}
		return out;
	}

	// ------------------------------------------------------------------ disegno

	/** Sotto all'inventario: le linguette e il +. */
	public static void back(Screen screen, GuiGraphicsExtractor g) {
		if (!on(screen)) {
			return;
		}
		sync(screen);
		int[] b = box(screen);
		Look.begin(1);
		if (held != null && Math.hypot(Dock.mouseX() - downX, Dock.mouseY() - downY) > 3) {
			moved = true;
		}
		int over = TabPicker.open() || held != null ? -1 : slotAt(b, Dock.mouseX(), Dock.mouseY(), 0);
		Map<Tab, Integer> places = arrange(moved ? target(b) : -1);
		if (edit) {
			for (int s = 0; s < SLOTS; s++) {
				int slot = s;
				boolean taken = places.entrySet().stream().anyMatch(e -> e.getValue() == slot && (e.getKey() != held || !moved));
				if (!taken) {
					ghost(g, b[0] + iconX(s), b[1] + iconY(s), s < PER_SIDE, s == over || moved && s == places.get(held), TabPicker.slot() == s);
				}
			}
		}
		long now = System.nanoTime();
		float step = Config.get().animations ? 1 - (float) Math.exp(-(now - frame) / 45e6) : 1;
		frame = now;
		for (Tab t : tabs()) {
			int s = places.get(t);
			float x = iconX(s);
			float y = iconY(s);
			if (Float.isNaN(t.x) || Math.abs(t.x - x) + Math.abs(t.y - y) < 0.5f) {
				t.x = x;
				t.y = y;
			} else {
				t.x += (x - t.x) * step;
				t.y += (y - t.y) * step;
			}
			if (t != held || !moved) {
				tab(g, b[0] + Math.round(t.x), b[1] + Math.round(t.y), s < PER_SIDE, false, s == over, TabPicker.slot() == s, t.icon());
				corner(g, b, s, Math.round(t.x) == iconX(s) && Math.round(t.y) == iconY(s), TabPicker.slot() == s);
			}
		}
		plus(g, b[0] + PLUS_X, b[1] + PLUS_Y, !TabPicker.open() && held == null && onPlus(b));
	}

	/** Sopra a tutto: quello trascinato, le descrizioni e la finestrella. */
	public static void front(Screen screen, GuiGraphicsExtractor g) {
		if (!on(screen) || screen != last) {
			return;
		}
		int[] b = box(screen);
		if (held != null && moved) {
			g.nextStratum();
			int x = (int) Dock.mouseX() - 8;
			int y = (int) Dock.mouseY() - 8;
			held.x = x - b[0];
			held.y = y - b[1];
			tab(g, x, y, true, true, true, false, held.icon());
			return;
		}
		if (TabPicker.open()) {
			TabPicker.draw(g, b);
			return;
		}
		if (held != null || !Minecraft.getInstance().player.containerMenu.getCarried().isEmpty()) {
			return;
		}
		List<Component> tip = null;
		int slot = slotAt(b, Dock.mouseX(), Dock.mouseY(), 0);
		Tab tab = slot < 0 ? null : at(slot);
		if (onPlus(b)) {
			tip = edit ? List.of(PinData.legacy("&aDone")) : List.of(PinData.legacy("&fInventory Buttons"), PinData.legacy("&7Click to add, move or change them."));
		} else if (tab != null && edit) {
			tip = List.of(PinData.legacy("&f" + tab.name), PinData.legacy("&a/" + tab.command), PinData.legacy("&7Click: change. Drag: move."), PinData.legacy("&7Right-click: remove."));
		} else if (tab != null) {
			tip = List.of(PinData.legacy("&f" + tab.name), PinData.legacy("&a/" + tab.command));
		} else if (slot >= 0 && edit) {
			tip = List.of(PinData.legacy("&fAdd a Button"));
		}
		if (tip != null) {
			g.setTooltipForNextFrame(Minecraft.getInstance().font, tip.stream().map(Component::getVisualOrderText).toList(), (int) Dock.mouseX(), (int) Dock.mouseY());
		}
	}

	/**
	 * Una linguetta attorno a un'icona in (x, y), attaccata sotto (up) o sopra: è un pezzo unico con l'inventario, quindi copre il suo bordo e i
	 * colori continuano. loose = staccata, mentre la si trascina.
	 */
	private static void tab(GuiGraphicsExtractor g, int x, int y, boolean up, boolean loose, boolean over, boolean chosen, ItemStack icon) {
		int green = Look.chosen(0xFF6CC349);
		if (Look.linear()) {
			round(g, x, y, up, loose ? 0 : 1, loose, over ? 0xFF24262C : 0xFF0F1012, chosen ? green : over ? 0x60FFFFFF : 0x38FFFFFF);
		} else {
			int fill = MenuTheme.c(over ? 0xFFD6D6F0 : 0xFFC6C6C6);
			// in Classic il bordo dell'inventario è di tre pixel, in Ore UI di uno più la riga chiara in alto
			boolean classic = Look.classic();
			int light = chosen ? green : MenuTheme.c(0xFFFFFFFF);
			int dark = chosen ? green : classic ? MenuTheme.c(0xFF555555) : fill;
			shape(g, x - 4, up ? y - 4 : y - 2, up, loose ? 0 : classic ? 3 : up ? 2 : 1, fill, up ? light : dark, chosen || classic ? light : fill, dark);
			if (loose) {
				g.fill(x - 4, y + 18, x + 20, y + 19, 0xFF000000);
			}
		}
		g.item(icon, x, y);
	}

	/** Posto libero, mentre si modifica: la stessa linguetta, spenta e ancora staccata. */
	private static void ghost(GuiGraphicsExtractor g, int x, int y, boolean up, boolean over, boolean chosen) {
		int line = chosen ? Look.chosen(0xFF6CC349) : over ? 0xFFFFFFFF : 0xFF9A9BA0;
		if (Look.linear()) {
			round(g, x, y, up, 0, false, over || chosen ? 0xC02A2B31 : 0xA0090A0B, chosen ? line : over ? 0x80FFFFFF : 0x30FFFFFF);
		} else {
			int fill = over || chosen ? 0xFF404248 : 0xFF26272A;
			int edge = chosen ? line : over ? 0xFFB0B2B8 : fill;
			shape(g, x - 4, up ? y - 4 : y - 2, up, 0, fill, edge, edge, edge);
		}
		cross(g, x + 8, y + 8, 3, line);
	}

	/** Sagoma 24x22 chiusa da un bordo nero sui tre lati fuori, che entra di tanti pixel nell'inventario. tip, left, right: la riga chiara o scura lungo i lati. */
	private static void shape(GuiGraphicsExtractor g, int x, int y, boolean up, int into, int fill, int tip, int left, int right) {
		bar(g, x, x + WIDE, y, up, 0, SIZE, 0xFF000000);
		bar(g, x + 1, x + WIDE - 1, y, up, 1, SIZE + into, fill);
		bar(g, x + WIDE - 2, x + WIDE - 1, y, up, 1, SIZE + Math.max(0, into - 1), right);
		bar(g, x + 1, x + 2, y, up, 1, SIZE + Math.max(0, into - 1), left);
		bar(g, x + (up ? 1 : 2), x + WIDE - (up ? 2 : 1), y, up, 1, 2, tip);
	}

	/** Gli angoli dell'inventario sono smussati (Classic) o tondi (Linear): accanto alla prima e all'ultima linguetta il lato continua dritto. */
	private static void corner(GuiGraphicsExtractor g, int[] b, int slot, boolean still, boolean chosen) {
		int i = slot % PER_SIDE;
		boolean up = slot < PER_SIDE;
		if (Look.ore() || !still || i > 0 && i < PER_SIDE - 1) {
			return;
		}
		if (Look.linear()) {
			int x = b[0] + (i == 0 ? 1 : 171);
			int y = b[1] + (up ? 0 : H - 9);
			g.enableScissor(x, y, x + 4, y + 9);
			linear(g, b[0] + iconX(slot), b[1] + iconY(slot), up, chosen);
			g.disableScissor();
			return;
		}
		int y = b[1] + (up ? 0 : H - 3);
		int edge = chosen ? Look.chosen(0xFF6CC349) : MenuTheme.c(i == 0 ? 0xFFFFFFFF : 0xFF555555);
		int x = b[0] + (i == 0 ? 1 : 174);
		g.fill(x, y, x + 1, y + 3, 0xFF000000);
		x += i == 0 ? 1 : -1;
		g.fill(x, y, x + 1, y + 3, edge);
		if (up && i == 0) {
			g.fill(x + 1, y + 3, x + 2, y + 4, MenuTheme.c(0xFFC6C6C6));
		} else if (!up && i > 0) {
			g.fill(x - 1, y - 1, x, y, MenuTheme.c(0xFFC6C6C6));
		}
	}

	private static void linear(GuiGraphicsExtractor g, int x, int y, boolean up, boolean chosen) {
		int top = up ? y - 4 : y - 18;
		Look.round(g, x - 4, top, WIDE, SIZE + 16, 5, 0xFF0F1012, 0);
		Look.round(g, x - 4, top, WIDE, SIZE + 16, 5, chosen ? Look.chosen(0xFF6CC349) : 0x38FFFFFF, 0.34f);
	}

	private static void bar(GuiGraphicsExtractor g, int x0, int x1, int y, boolean up, int from, int to, int color) {
		if (up) {
			g.fill(x0, y + from, x1, y + to, color);
		} else {
			g.fill(x0, y + SIZE - to, x1, y + SIZE - from, color);
		}
	}

	/** La stessa sagoma in Linear: tonda fuori e tagliata dritta contro l'inventario. */
	private static void round(GuiGraphicsExtractor g, int x, int y, boolean up, int into, boolean loose, int fill, int line) {
		int top = up ? y - 4 : y - 2;
		if (!loose) {
			g.enableScissor(x - 4, up ? top : top - into, x + 20, up ? top + SIZE + into : top + SIZE);
		}
		int y0 = up || loose ? top : top - 8;
		int h = loose ? SIZE : SIZE + 8;
		Look.round(g, x - 4, y0, WIDE, h, 5, fill, 0);
		Look.round(g, x - 4, y0, WIDE, h, 5, line, 0.34f);
		if (!loose) {
			g.disableScissor();
		}
		g.nextStratum();
	}

	/** Un + largo r * 2 e spesso due pixel, con il centro esatto nell'angolo (x, y). */
	private static void cross(GuiGraphicsExtractor g, int x, int y, int r, int color) {
		g.fill(x - r, y - 1, x + r, y + 1, color);
		g.fill(x - 1, y - r, x + 1, y - 1, color);
		g.fill(x - 1, y + 1, x + 1, y + r, color);
	}

	/** Un quadrato uguale sui quattro lati; mentre si modifica ha la spunta. */
	private static void plus(GuiGraphicsExtractor g, int x, int y, boolean over) {
		if (Look.linear()) {
			Look.round(g, x, y, PLUS, PLUS, 4, over ? 0xFF6C78E0 : 0xFF5E6AD2, 0);
			g.nextStratum();
		} else {
			g.fill(x, y, x + PLUS, y + PLUS, 0xFF000000);
			g.fill(x + 1, y + 1, x + PLUS - 1, y + PLUS - 1, over ? 0xFF8FD070 : 0xFF63A84C);
			g.fill(x + 2, y + 2, x + PLUS - 2, y + PLUS - 2, over ? 0xFF4A9A33 : 0xFF3C8527);
		}
		if (!edit) {
			cross(g, x + PLUS / 2, y + PLUS / 2, 4, 0xFFFFFFFF);
			return;
		}
		for (int i = 0; i < 10; i++) {
			int j = y + 5 + (i < 3 ? 3 + i : 9 - i);
			g.fill(x + 4 + i, j, x + 5 + i, j + 2, 0xFFFFFFFF);
		}
	}
}
