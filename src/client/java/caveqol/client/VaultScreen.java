package caveqol.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import caveqol.client.mixin.SlotAccessor;

/**
 * I PV su una schermata sola (/pv), con i comandi di un terminale di Applied Energistics: oggetti
 * uguali uniti oltre 64, ricerca, ordinamento, righe a scelta. Sotto c'è l'inventario vero (lo
 * gestisce il gioco) e accanto gli slot delle sack. Disegno nostro, colori vanilla.
 */
public class VaultScreen extends AbstractContainerScreen<ChestMenu> {
	private static final boolean JEI = FabricLoader.getInstance().isModLoaded("jei");
	static final String[] SORTS = {"Amount", "Name", "JEI Order"};
	static final String[] HEIGHTS = {"Small", "Medium", "Tall", "Full"};
	private static final int COLS = 9;
	private static final int W = 199;
	/** Altezza della parte dell'inventario. */
	private static final int IH = 97;
	private static final int GX = 7;
	private static final int GY = 18;
	/** Barra di scorrimento e slot delle sack: una colonna sola. */
	private static final int BAR = 174;
	/** Quanto sporgono le linguette sopra alla finestra. */
	private static final int TAB = 15;
	/** Griglia di crafting: altezza, angolo della griglia (y da craftY), freccine e risultato (26x26). */
	private static final int CH = 61;
	private static final int CX = 43;
	private static final int OUT = CX + 90;
	private static final int DARK = 0xFF373737;
	private static final int TEXT = 0xFF404040;
	private static final int GREEN = 0xFF55C840;
	private static final int BLUE = 0xFF4AA8D8;

	private static String search = "";

	/** Colori della finestra chiara e, nello stesso ordine, dei tre toni scuri (blu notte). */
	private static final int[][] THEMES = {
			{0xC6C6C6, 0x8B8B8B, 0xFFFFFF, 0x555555, 0x373737, 0x404040, 0xB4B4B4, 0xA2A2A2, 0x7E7E7E, 0x6E6E6E, 0x6A6A6A, 0xA8A8A8, 0x3A3A3A, 0xD6D6F0, 0xB8B8D0, 0xA0A0A0},
			{0x858994, 0x5F636E, 0xB4B8C4, 0x3B3E48, 0x272932, 0x191B22, 0x7B7F8A, 0x6D717C, 0x565A65, 0x4B4F59, 0x424650, 0x747884, 0x1F2129, 0x9CA2B8, 0x8489A0, 0x3B3E48},
			{0x444855, 0x2F323D, 0x686D7D, 0x22242D, 0x15171E, 0xD2D6E2, 0x414552, 0x363A46, 0x2B2E39, 0x252832, 0x20222B, 0x434754, 0x868B9B, 0x5C627A, 0x50566C, 0x686D7D},
			{0x1E2029, 0x14161D, 0x363A47, 0x0C0D12, 0x08090D, 0xC6CAD8, 0x20222B, 0x191B23, 0x14161C, 0x101218, 0x0D0E13, 0x252833, 0x6A6F80, 0x363B50, 0x2C3042, 0x363A47},
			// gli stili Linear e Ore UI (Look)
			{0x0F1012, 0x16171A, 0x26272C, 0x0A0B0C, 0x26272C, 0xE2E4E7, 0x1C1D21, 0x17181B, 0x121316, 0x0C0D0E, 0x0A0B0C, 0x1C1D21, 0x6B6F78, 0x2A2B31, 0x222328, 0x2B2C31},
			{0x313233, 0x1E1E1F, 0x5A5B5D, 0x242526, 0x000000, 0xFFFFFF, 0x48494A, 0x3E3F41, 0x2A2B2C, 0x2A2B2C, 0x1E1E1F, 0x48494A, 0xA0A1A4, 0x5A5B5D, 0x525355, 0x000000}};
	private static final String[] THEME_NAMES = {"Light", "Dusk", "Night", "Midnight"};
	/** Disegni del pulsante: sole, mezza luna, luna. */
	private static final String[][] SKY = {
			{"....#....", ".#..#..#.", "...###...", "..#####..", "#########", "..#####..", "...###...", ".#..#..#.", "....#...."},
			{"..#####..", ".###...#.", "####....#", "####....#", "####....#", "####....#", "####....#", ".###...#.", "..#####.."},
			{"...###...", "..##.....", ".###.....", ".###.....", ".###.....", ".####...#", "..######.", "...####..", "........."}};
	private static final int[] SKY_COLORS = {0xFFE8A010, 0xFFF0CC70, 0xFFC8D4FF, 0xFF8F9FE8};

	private static int theme() {
		return Look.classic() ? Math.clamp(Config.get().vaultDark, 0, 3) : 3 + Look.style();
	}

	/** Un colore della finestra chiara nel tono scelto. */
	private static int c(int light) {
		int[] from = THEMES[0];
		for (int i = 0; i < from.length; i++) {
			if (from[i] == (light & 0xFFFFFF)) {
				return 0xFF000000 | THEMES[theme()][i];
			}
		}
		return light;
	}

	/** Disegni dei pulsanti: scuri sul chiaro, chiari sullo scuro. */
	private static int ink() {
		return theme() == 0 ? DARK : c(TEXT);
	}

	private final List<VaultData.Entry> shown = new ArrayList<>();
	private EditBox box;
	private int rows;
	/** Altezza fino all'inventario. */
	private int top;
	/** Inizio della griglia di crafting, -1 = nascosta. */
	private int craftY = -1;
	private int scroll;
	private boolean dragBar;
	private int seen = -1;
	private String sorted = "";
	/** L'ultimo clic è partito dalla griglia: il rilascio non deve arrivare alle caselle. */
	private boolean gridClick;

	private VaultScreen(ChestMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	private static ChestMenu current;

	/** Il menu aperto è quello dei PV, anche con JEI davanti. */
	static boolean isOpen() {
		Minecraft mc = Minecraft.getInstance();
		return current != null && mc.player != null && mc.player.containerMenu == current;
	}

	/** @return false se non è la schermata dei PV: si apre la cassa normale */
	public static boolean open(MenuType<?> type, int id, Component title) {
		if (type != MenuType.GENERIC_9x1 || !VaultData.ready || !title.getString().equals("Vaults")) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		ChestMenu menu = MenuType.GENERIC_9x1.create(id, mc.player.getInventory());
		mc.player.containerMenu = menu;
		current = menu;
		mc.gui.setScreen(new VaultScreen(menu, mc.player.getInventory(), title));
		return true;
	}

	// ---- disposizione -----------------------------------------------------------------------

	private static boolean crafting() {
		return Config.get().vaultCraft && VaultData.crafting;
	}

	private static int rows(int height) {
		int max = Math.max(2, (height - GY - 4 - (crafting() ? CH : 0) - IH - TAB - 6) / 18);
		return switch (Config.get().vaultRows) {
			case 0 -> Math.min(3, max);
			case 1 -> Math.min(6, max);
			case 2 -> Math.min(9, max);
			default -> max;
		};
	}

	@Override
	protected void init() {
		super.init();
		rows = rows(height);
		craftY = crafting() ? GY + rows * 18 + 4 + 3 : -1;
		top = GY + rows * 18 + 4 + (crafting() ? CH : 0);
		leftPos = (width - W) / 2;
		topPos = (height - top - IH + TAB) / 2;
		for (Slot slot : menu.slots) {
			int i = slot.index - COLS;
			SlotAccessor at = (SlotAccessor) slot;
			// le 9 caselle della cassa sono la griglia di crafting
			if (i < 0) {
				at.caveqol$x(craftY < 0 ? -5000 : CX + 1 + slot.index % 3 * 18);
				at.caveqol$y(craftY < 0 ? -5000 : craftY + 1 + slot.index / 3 * 18);
				continue;
			}
			at.caveqol$x(GX + 1 + i % 9 * 18);
			at.caveqol$y(top + (i < 27 ? 15 + i / 9 * 18 : 73));
		}
		box = new EditBox(Look.font(), leftPos + 82, topPos + 6, 86, 10, Component.literal("Search"));
		box.setBordered(false);
		box.setMaxLength(60);
		box.setValue(search);
		box.setHint(Component.literal("Search...").withColor(0x787882));
		box.setResponder(text -> {
			search = text;
			scroll = 0;
			seen = -1;
		});
		addRenderableWidget(box);
		seen = -1;
	}

	/** Oggetti da mostrare; con Shift premuto l'ordine resta fermo, come in Applied Energistics. */
	private void refresh() {
		Config c = Config.get();
		String now = c.vaultSort + "/" + c.vaultDown + "/" + search;
		if (seen == VaultData.version && now.equals(sorted)) {
			return;
		}
		boolean still = seen >= 0 && now.equals(sorted) && minecraft.hasShiftDown();
		seen = still ? seen : VaultData.version;
		sorted = now;
		if (still) {
			return;
		}
		shown.clear();
		String filter = search.strip().toLowerCase(Locale.ROOT);
		for (VaultData.Entry e : VaultData.ENTRIES.values()) {
			if (filter.isEmpty() || MenuSearch.matches(e.item, filter)) {
				shown.add(e);
			}
		}
		Comparator<VaultData.Entry> name = Comparator.<VaultData.Entry, String>comparing(e -> e.name).thenComparingInt(e -> e.id);
		Comparator<VaultData.Entry> by = switch (c.vaultSort) {
			case 0 -> Comparator.<VaultData.Entry>comparingInt(e -> -e.count).thenComparing(name);
			case 2 -> JEI ? Comparator.<VaultData.Entry>comparingInt(e -> caveqol.client.jei.SkriptJeiPlugin.order(e.key)).thenComparing(name) : name;
			default -> name;
		};
		shown.sort(c.vaultDown ? by : by.reversed());
		scroll = Math.clamp(scroll, 0, maxScroll());
	}

	private int maxScroll() {
		return Math.max(0, (shown.size() + COLS - 1) / COLS - rows);
	}

	private boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= leftPos + x && mx < leftPos + x + w && my >= topPos + y && my < topPos + y + h;
	}

	private boolean inGrid(double mx, double my) {
		return in(mx, my, GX, GY, COLS * 18, rows * 18);
	}

	private VaultData.Entry at(double mx, double my) {
		if (!inGrid(mx, my)) {
			return null;
		}
		int i = scroll * COLS + ((int) mx - leftPos - GX) / 18 + ((int) my - topPos - GY) / 18 * COLS;
		return i < shown.size() ? shown.get(i) : null;
	}

	/** Il sesto, il crafting, solo se il server ce l'ha. */
	private static int buttons() {
		return VaultData.crafting ? 6 : 5;
	}

	private static final int CRAFTING = 5;
	/** Il pulsante dei colori, a destra della finestra. */
	private static final int THEME = 9;

	private boolean inResult(double mx, double my) {
		return craftY >= 0 && in(mx, my, OUT, craftY + 14, 26, 26);
	}

	/** Freccine accanto alla griglia: 0 = nei PV, 1 = nell'inventario, -1 = nessuna. */
	private int clearAt(double mx, double my) {
		return craftY < 0 ? -1 : in(mx, my, CX + 58, craftY, 10, 10) ? 0 : in(mx, my, CX + 69, craftY, 10, 10) ? 1 : -1;
	}

	private int button(double mx, double my) {
		for (int i = 0; i < buttons(); i++) {
			if (in(mx, my, -21, 2 + i * 20, 18, 18)) {
				return i;
			}
		}
		if (Look.classic() && in(mx, my, W + 3, 2, 18, 18)) {
			return THEME;
		}
		return -1;
	}

	private int sackAt(double mx, double my) {
		return in(mx, my, BAR, top + 1, 18, 90) ? ((int) my - topPos - top - 1) / 18 : -1;
	}

	private static int tabX(int i) {
		return i == 0 ? 6 : 35 + (i - 1) * 26;
	}

	private static int tabW(int i) {
		return i == 0 ? 28 : 25;
	}

	/** Linguetta sotto al mouse: 0 = tutti i vault, -1 = nessuna. */
	private int tabAt(double mx, double my) {
		for (int i = 0; i <= 5; i++) {
			if (in(mx, my, tabX(i), -TAB, tabW(i), TAB)) {
				return i;
			}
		}
		return -1;
	}

	/** I riquadri della mod che finirebbero sopra alla finestra spariscono finché è aperta. */
	boolean covers(float x, float y, float w, float h) {
		for (Rect2i r : extra()) {
			if (x < r.getX() + r.getWidth() && x + w > r.getX() && y < r.getY() + r.getHeight() && y + h > r.getY()) {
				return true;
			}
		}
		return false;
	}

	/** Per JEI: pulsanti e slot delle sack. */
	public List<Rect2i> extra() {
		List<Rect2i> all = new ArrayList<>();
		all.add(new Rect2i(leftPos - 21, topPos + 2, 20, buttons() * 20));
		all.add(new Rect2i(leftPos, topPos - TAB, W, TAB + top + IH));
		all.add(new Rect2i(leftPos + W, topPos + 2, 22, 18));
		return all;
	}

	/** Per JEI: l'oggetto della griglia sotto al mouse e la sua casella. */
	public ItemStack under(double mx, double my) {
		VaultData.Entry e = at(mx, my);
		int s = sackAt(mx, my);
		if (inResult(mx, my)) {
			return VaultData.result;
		}
		return e != null ? e.item : s >= 0 ? VaultData.SACKS[s] : ItemStack.EMPTY;
	}

	// ---- clic -------------------------------------------------------------------------------

	private static boolean space() {
		return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), InputConstants.KEY_SPACE);
	}

	private void click() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		double mx = event.x();
		double my = event.y();
		boolean right = event.button() == 1;
		gridClick = false;
		if (in(mx, my, 80, 4, 90, 12)) {
			if (right) {
				box.setValue("");
			}
			setFocused(box);
			box.setFocused(true);
			return right || super.mouseClicked(event, twice);
		}
		box.setFocused(false);
		setFocused(null);
		if (event.button() > 1) {
			return super.mouseClicked(event, twice);
		}
		int b = button(mx, my);
		if (b >= 0) {
			gridClick = true;
			click();
			Config c = Config.get();
			int step = right ? -1 : 1;
			if (b == 0) {
				c.vaultSort = Math.floorMod(c.vaultSort + step, JEI ? 3 : 2);
			} else if (b == 1) {
				c.vaultDown = !c.vaultDown;
			} else if (b == 3) {
				VaultData.sackFirst = !VaultData.sackFirst;
				VaultData.send(VaultData.SACK_FIRST, VaultData.sackFirst ? 1 : 0);
			} else if (b == THEME) {
				c.vaultDark = Math.floorMod(theme() + step, THEME_NAMES.length);
			} else if (b == 4) {
				VaultData.send(VaultData.FILL_SACKS, 0);
			} else if (b == CRAFTING) {
				c.vaultCraft = !c.vaultCraft;
				if (!c.vaultCraft) {
					// nascosta non deve tenere oggetti
					VaultData.send(VaultData.GRID_CLEAR, 0);
				}
				rebuildWidgets();
			} else {
				c.vaultRows = Math.floorMod(c.vaultRows + step, HEIGHTS.length);
				rebuildWidgets();
			}
			Config.save();
			return true;
		}
		if (in(mx, my, BAR, GY, 18, rows * 18)) {
			gridClick = true;
			dragBar = true;
			bar(my);
			return true;
		}
		int tab = tabAt(mx, my);
		if (tab >= 0) {
			gridClick = true;
			if (tab > VaultData.unlocked) {
				minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.VILLAGER_NO, 1));
			} else if (tab != VaultData.number) {
				click();
				scroll = 0;
				VaultData.send(VaultData.VIEW, tab);
			}
			return true;
		}
		int out = clearAt(mx, my);
		if (out >= 0) {
			gridClick = true;
			click();
			VaultData.send(VaultData.GRID_CLEAR, out);
			return true;
		}
		if (inResult(mx, my)) {
			gridClick = true;
			if (!VaultData.result.isEmpty()) {
				VaultData.send(VaultData.CRAFT, event.hasShiftDown() ? 1 : 0);
			}
			return true;
		}
		int s = sackAt(mx, my);
		if (s >= 0) {
			gridClick = true;
			VaultData.send(event.hasShiftDown() ? VaultData.SACK_MOVE : VaultData.SACK, s + 1);
			return true;
		}
		if (inGrid(mx, my)) {
			gridClick = true;
			VaultData.Entry e = at(mx, my);
			boolean holding = !menu.getCarried().isEmpty();
			if (e != null && space()) {
				VaultData.send(VaultData.MOVE_ALL, e.id);
			} else if (e != null && event.hasShiftDown() && !right) {
				VaultData.send(VaultData.MOVE, e.id);
			} else if (holding) {
				VaultData.send(right ? VaultData.PUT_ONE : VaultData.PUT_ALL, 0);
			} else if (e != null) {
				VaultData.send(!right ? VaultData.STACK : event.hasShiftDown() ? VaultData.HALF : VaultData.ONE, e.id);
			}
			return true;
		}
		return super.mouseClicked(event, twice);
	}

	private void bar(double my) {
		int max = maxScroll();
		int h = rows * 18 - 2;
		int len = handle();
		scroll = max == 0 || h == len ? 0 : Math.clamp((int) Math.round((my - topPos - GY - 1 - len / 2.0) / (h - len) * max), 0, max);
	}

	private int handle() {
		int h = rows * 18 - 2;
		int all = Math.max(rows, (shown.size() + COLS - 1) / COLS);
		return Math.max(12, h * rows / all);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragBar) {
			bar(event.y());
			return true;
		}
		return gridClick || super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragBar = false;
		if (gridClick) {
			gridClick = false;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (dy != 0 && inGrid(mx, my) && minecraft.hasShiftDown()) {
			// su = un oggetto dentro, giù = uno in mano
			VaultData.Entry e = at(mx, my);
			if (dy > 0) {
				VaultData.send(VaultData.PUT_ONE, 0);
			} else if (e != null) {
				VaultData.send(VaultData.ONE, e.id);
			}
			return true;
		}
		if (dy != 0 && in(mx, my, 0, 0, W, GY + rows * 18 + 4)) {
			scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, maxScroll());
			return true;
		}
		return super.mouseScrolled(mx, my, dx, dy);
	}

	/** Shift sull'inventario: lo mette nei PV il server, il gioco non sposta niente da solo. */
	@Override
	protected void slotClicked(Slot slot, int id, int button, ContainerInput input) {
		if (slot != null && (input == ContainerInput.QUICK_MOVE || input == ContainerInput.PICKUP && space())) {
			if (slot.hasItem() && slot.index < COLS) {
				VaultData.send(VaultData.GRID_OUT, slot.index);
			} else if (slot.hasItem() && slot.container instanceof Inventory) {
				VaultData.send(space() ? VaultData.DEPOSIT_ALL : VaultData.DEPOSIT, slot.getContainerSlot());
			}
			return;
		}
		super.slotClicked(slot, id, button, input);
	}

	@Override
	protected boolean hasClickedOutside(double mx, double my, int left, int up) {
		return !in(mx, my, -22, -TAB, W + 44, TAB + top + IH);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (box.isFocused() && !event.isEscape()) {
			if (event.key() == InputConstants.KEY_RETURN) {
				box.setFocused(false);
				setFocused(null);
				return true;
			}
			box.keyPressed(event);
			return true;
		}
		return super.keyPressed(event);
	}

	// ---- disegno ----------------------------------------------------------------------------

	private static void raised(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill) {
		if (!Look.classic()) {
			Look.button(g, x, y, w, h, fill == c(0xFFD6D6F0));
			return;
		}
		g.fill(x, y, x + w, y + h, 0xFF000000);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, c(0xFF555555));
		g.fill(x + 1, y + 1, x + w - 2, y + h - 2, c(0xFFFFFFFF));
		g.fill(x + 2, y + 2, x + w - 2, y + h - 2, fill);
	}

	private static void well(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill) {
		if (Look.linear() && h > 5) {
			// caselle: solo una riga sottile
			g.fill(x, y, x + w, y + h, 0xFF232428);
			g.fill(x + 1, y + 1, x + w, y + h, fill);
			return;
		}
		g.fill(x, y, x + w, y + h, c(0xFFFFFFFF));
		g.fill(x, y, x + w - 1, y + h - 1, c(DARK));
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
	}

	private void window(GuiGraphicsExtractor g, int x, int y) {
		int h = top + IH;
		if (!Look.classic()) {
			Look.box(g, x, y, W, h, 0xFF1A1A1E, 0xFF4E4E58);
			int line = y + top - 1;
			Look.fill(g, x + (craftY < 0 ? 1 : 171), line, x + W - 1, line + 1, 0xFF4E4E58);
			Look.fill(g, x + 171, line, x + 172, line + 92, 0xFF4E4E58);
			return;
		}
		g.fill(x + 1, y, x + W - 1, y + h, 0xFF000000);
		g.fill(x, y + 1, x + W, y + h - 1, 0xFF000000);
		g.fill(x + 1, y + 1, x + W - 1, y + h - 1, c(0xFFFFFFFF));
		g.fill(x + 3, y + 3, x + W - 1, y + h - 1, c(0xFF555555));
		g.fill(x + 3, y + 3, x + W - 3, y + h - 3, c(0xFFC6C6C6));
		g.fill(x + W - 3, y + 1, x + W - 2, y + 3, c(0xFFC6C6C6));
		g.fill(x + W - 2, y + 1, x + W - 1, y + 2, c(0xFF555555));
		g.fill(x + 1, y + h - 3, x + 3, y + h - 2, c(0xFFC6C6C6));
		// scanalature tra vault, inventario e sack
		int iy = y + top;
		// con il crafting aperto la finestra è una sola: resta la scanalatura intorno alle sack
		int from = craftY < 0 ? 3 : 171;
		g.fill(x + from, iy - 2, x + W - 3, iy - 1, c(0xFF8B8B8B));
		g.fill(x + from, iy - 1, x + W - 3, iy, c(0xFFFFFFFF));
		g.fill(x + 171, iy - 1, x + 172, iy + 92, c(0xFF8B8B8B));
		g.fill(x + 172, iy - 1, x + 173, iy + 92, c(0xFFFFFFFF));
	}

	/** All, 1..5: quella aperta è unita alla finestra, quelle bloccate hanno il lucchetto. */
	private void tabs(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int over = tabAt(mouseX, mouseY);
		for (int i = 0; i <= 5; i++) {
			boolean open = i == VaultData.number;
			boolean locked = i > VaultData.unlocked;
			int x = leftPos + tabX(i);
			int w = tabW(i);
			int y = topPos - (open ? TAB : TAB - 2);
			int fill = open ? c(0xFFC6C6C6) : locked ? c(0xFF7E7E7E) : over == i ? c(0xFFB8B8D0) : c(0xFFA2A2A2);
			if (!Look.classic()) {
				if (Look.linear()) {
					Look.round(g, x + 0.5f, y, w - 1, topPos - y - 2, 4, open ? 0xFF2A2B31 : over == i && !locked ? 0xFF1D1E22 : 0xE00F1012, 0);
				} else if (open) {
					Look.primary(g, x, y, w, topPos - y, false);
				} else {
					Look.button(g, x, y, w, topPos - y, over == i && !locked);
				}
				g.nextStratum();
				String text = i == 0 ? "All" : "" + i;
				g.text(Look.font(), text, locked ? x + 4 : x + (w - Look.font().width(text) + 1) / 2, y + (locked ? 3 : 4), locked ? c(0xFF3A3A3A) : 0xFFFFFFFF, false);
				if (locked) {
					lock(g, x + 10, y);
				}
				continue;
			}
			g.fill(x + 1, y, x + w - 1, topPos, 0xFF000000);
			g.fill(x, y + 1, x + w, topPos, 0xFF000000);
			g.fill(x + 1, y + 1, x + w - 1, topPos, locked ? c(0xFFA8A8A8) : c(0xFFFFFFFF));
			g.fill(x + 2, y + 2, x + w - 1, topPos, c(0xFF555555));
			g.fill(x + 2, y + 2, x + w - 2, topPos, fill);
			if (open) {
				g.fill(x + 1, topPos, x + w - 1, topPos + 3, c(0xFFC6C6C6));
				g.fill(x + 1, topPos, x + 2, topPos + 2, c(0xFFFFFFFF));
			}
			String name = i == 0 ? "All" : "" + i;
			if (locked) {
				g.text(Look.font(), name, x + 4, y + 3, c(0xFF3A3A3A), false);
				lock(g, x + 10, y);
			} else {
				g.text(Look.font(), name, x + (w - Look.font().width(name) + 1) / 2, y + 4, c(TEXT), false);
			}
		}
	}

	/** Il lucchetto, 12x12. */
	private static void lock(GuiGraphicsExtractor g, int x, int y) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(.75f, .75f);
		g.item(PinData.model(PinData.vanilla("barrier"), "craft_locked"), 0, 0);
		g.pose().popMatrix();
	}

	private static void icon(GuiGraphicsExtractor g, int x, int y, int button) {
		Config c = Config.get();
		if (button == 0) {
			if (c.vaultSort == 0) {
				for (int i = 0; i < 3; i++) {
					g.fill(x + 4, y + 4 + i * 4, x + 14 - i * 3, y + 6 + i * 4, ink());
				}
			} else if (c.vaultSort == 1) {
				small(g, "Az", x + 9 - Minecraft.getInstance().font.width("Az") / 2, y + 5, ink(), 1);
			} else {
				// griglia, come la lista di JEI
				for (int i = 0; i < 9; i++) {
					g.fill(x + 4 + i % 3 * 4, y + 4 + i / 3 * 4, x + 6 + i % 3 * 4, y + 6 + i / 3 * 4, ink());
				}
			}
		} else if (button == 1) {
			boolean down = c.vaultDown;
			g.fill(x + 8, y + 4, x + 10, y + 14, ink());
			for (int i = 0; i < 4; i++) {
				int yy = down ? y + 13 - i : y + 4 + i;
				g.fill(x + 8 - i, yy, x + 10 + i, yy + 1, ink());
			}
		} else if (button == CRAFTING) {
			g.item(PinData.model(PinData.vanilla("crafting_table"), "guide_craft"), x + 1, y + 1);
		} else if (button >= 3) {
			// Sack of Sacks: spunta o X = prima nelle sack, freccia = sposta adesso
			String name = button == 4 ? "sacks_move" : VaultData.sackFirst ? "sacks_on" : "sacks_off";
			g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/icon/" + name + ".png"), x, y, 0, 0, 18, 18, 18, 18);
		} else {
			g.fill(x + 4, y + 4, x + 10, y + 14, ink());
			for (int i = 0; i < 3; i++) {
				g.fill(x + 5, y + 5 + i * 3, x + 9, y + 7 + i * 3, i <= c.vaultRows - 1 || c.vaultRows == 0 && i == 0 ? c(0xFFFFFFFF) : c(0xFF8B8B8B));
			}
			g.fill(x + 12, y + 5, x + 14, y + 13, ink());
			g.fill(x + 11, y + 6, x + 15, y + 7, ink());
			g.fill(x + 11, y + 11, x + 15, y + 12, ink());
			g.fill(x + 12, y + 4, x + 14, y + 5, ink());
			g.fill(x + 12, y + 13, x + 14, y + 14, ink());
		}
	}

	private static void small(GuiGraphicsExtractor g, String text, float x, float y, int color, float scale) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		g.text(Minecraft.getInstance().font, text, 0, 0, color, color == 0xFFFFFFFF);
		g.pose().popMatrix();
	}

	private static void gauge(GuiGraphicsExtractor g, int x, int y, int w, double part, int color) {
		well(g, x, y, w, 5, c(0xFF6A6A6A));
		int n = (int) Math.ceil((w - 2) * Math.clamp(part, 0, 1));
		g.fill(x + 1, y + 1, x + 1 + n, y + 4, part >= 1 ? 0xFFFF5555 : color);
	}

	/** 999, 1.2k, 10.8k, 1.3M: sempre per difetto. */
	static String brief(long n) {
		if (n < 1000) {
			return "" + n;
		}
		String unit = n < 1_000_000 ? "k" : "M";
		double v = Math.floor(n / (n < 1_000_000 ? 100.0 : 100_000.0)) / 10;
		return (v >= 100 || v == Math.floor(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.1f", v)) + unit;
	}

	/** Come sopra ma al più vicino: 17,280 = 17.3k. */
	private static String about(long n) {
		return brief(n < 1000 ? n : n < 1_000_000 ? n + 50 : n + 50_000);
	}

	private static String full(long n) {
		return String.format(Locale.US, "%,d", n);
	}

	/** Oggetti nei PV: uno che non si impila vale 64. */
	private static long items() {
		long n = 0;
		for (VaultData.Entry e : VaultData.ENTRIES.values()) {
			n += (long) (e.count - e.sack) * 64 / e.perSlot();
		}
		return n;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractBackground(g, mouseX, mouseY, delta);
		// i pulsanti di ClientSort finirebbero sulla barra e sugli slot delle sack
		for (var child : List.copyOf(children())) {
			if (child.getClass().getName().contains("clientsort")) {
				removeWidget(child);
			}
		}
		if (crafting() != craftY >= 0) {
			rebuildWidgets();
		}
		refresh();
		int x = leftPos;
		int y = topPos;
		window(g, x, y);
		tabs(g, mouseX, mouseY);
		g.text(Look.font(), VaultData.number == 0 ? "All Vaults" : "Vault " + VaultData.number, x + 8, y + 6, c(TEXT), false);
		if (Look.classic()) {
			g.fill(x + 80, y + 4, x + 170, y + 16, c(0xFFA0A0A0));
			g.fill(x + 81, y + 5, x + 169, y + 15, 0xFF000000);
		} else {
			Look.box(g, x + 80, y + 4, 90, 12, 0xFF101014, 0xFF4E4E58);
		}
		for (int i = 0; i < buttons(); i++) {
			raised(g, x - 21, y + 2 + i * 20, 18, 18, button(mouseX, mouseY) == i || i == CRAFTING && craftY >= 0 ? c(0xFFD6D6F0) : c(0xFFB4B4B4));
			icon(g, x - 21, y + 2 + i * 20, i);
		}
		// i toni di grigio valgono solo in stile Classic
		if (Look.classic()) {
			raised(g, x + W + 3, y + 2, 18, 18, button(mouseX, mouseY) == THEME ? c(0xFFD6D6F0) : c(0xFFB4B4B4));
			String[] sky = SKY[Math.min(theme(), 2)];
			for (int i = 0; i < 81; i++) {
				if (sky[i / 9].charAt(i % 9) == '#') {
					g.fill(x + W + 7 + i % 9, y + 6 + i / 9, x + W + 8 + i % 9, y + 7 + i / 9, SKY_COLORS[theme()]);
				}
			}
		}
		// griglia
		for (int i = 0; i < rows * COLS; i++) {
			int sx = x + GX + i % COLS * 18;
			int sy = y + GY + i / COLS * 18;
			well(g, sx, sy, 18, 18, c(0xFF8B8B8B));
			int n = scroll * COLS + i;
			if (n < shown.size()) {
				VaultData.Entry e = shown.get(n);
				// con Shift premuto quelli finiti restano al loro posto, vuoti
				if (VaultData.ENTRIES.get(e.id) == e) {
					g.fakeItem(e.item, sx + 1, sy + 1);
				}
			}
			if (mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18) {
				g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x80FFFFFF);
			}
		}
		// barra di scorrimento
		well(g, x + BAR, y + GY, 18, rows * 18, c(0xFF8B8B8B));
		int len = handle();
		int max = maxScroll();
		int by = y + GY + 1 + (max == 0 ? 0 : (rows * 18 - 2 - len) * scroll / max);
		boolean hot = dragBar || in(mouseX, mouseY, BAR, GY, 18, rows * 18) && max > 0;
		g.fill(x + BAR + 1, by, x + BAR + 17, by + len, c(0xFF555555));
		g.fill(x + BAR + 1, by, x + BAR + 16, by + len - 1, c(0xFFFFFFFF));
		g.fill(x + BAR + 2, by + 1, x + BAR + 16, by + len - 1, hot ? c(0xFFD6D6F0) : c(0xFFC6C6C6));
		for (int i = 0; i < 3; i++) {
			g.fill(x + BAR + 5, by + len / 2 - 4 + i * 3, x + BAR + 13, by + len / 2 - 3 + i * 3, c(0xFF555555));
			g.fill(x + BAR + 5, by + len / 2 - 3 + i * 3, x + BAR + 13, by + len / 2 - 2 + i * 3, c(0xFFFFFFFF));
		}
		if (craftY >= 0) {
			crafting(g, x, y + craftY, mouseX, mouseY);
		}
		// inventario e capienza
		int iy = y + top;
		g.text(Look.font(), "Inventory", x + 8, iy + 4, c(TEXT), false);
		long items = items();
		long most = VaultData.size * 64L;
		String a = "Slots " + VaultData.used + "/" + VaultData.size;
		String b = "Items " + about(items) + "/" + about(most);
		small(g, a, x + 80, iy + 2, c(TEXT), .5f);
		small(g, b, x + 125, iy + 2, c(TEXT), .5f);
		gauge(g, x + 80, iy + 7, 43, VaultData.used / (double) Math.max(1, VaultData.size), GREEN);
		gauge(g, x + 125, iy + 7, 43, items / (double) Math.max(1, most), BLUE);
		for (Slot slot : menu.slots) {
			if (slot.index >= COLS || craftY >= 0) {
				well(g, x + slot.x - 1, y + slot.y - 1, 18, 18, c(0xFF8B8B8B));
			}
		}
		for (int i = 0; i < VaultData.SLOTS; i++) {
			int sx = x + BAR;
			int sy = iy + 1 + i * 18;
			boolean open = i < VaultData.sackSlots;
			well(g, sx, sy, 18, 18, open ? c(0xFF8B8B8B) : c(0xFF6E6E6E));
			ItemStack s = VaultData.SACKS[i];
			if (s != null && !s.isEmpty()) {
				g.fakeItem(s, sx + 1, sy + 1);
			} else if (!open) {
				lock(g, sx + 3, sy);
			}
			if (sackAt(mouseX, mouseY) == i) {
				g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x80FFFFFF);
			}
		}
		// i numeri sopra agli oggetti
		g.nextStratum();
		if (craftY >= 0 && VaultData.result.getCount() > 1) {
			String n = "" + VaultData.result.getCount();
			g.text(Look.font(), n, x + OUT + 22 - Look.font().width(n), y + craftY + 28, 0xFFFFFFFF, true);
		}
		if (craftY >= 0 && !VaultData.resultLock.isEmpty()) {
			lock(g, x + OUT + 14, y + craftY + 27);
		}
		for (int i = VaultData.sackSlots; i < VaultData.SLOTS; i++) {
			if (VaultData.SACKS[i] == null || VaultData.SACKS[i].isEmpty()) {
				String level = "" + (i + 1) * 10;
				small(g, level, x + BAR + 9.5f - Look.font().width(level) / 4f, iy + 13.5f + i * 18, 0xFFFFFFFF, .5f);
			}
		}
		for (int i = 0; i < rows * COLS && scroll * COLS + i < shown.size(); i++) {
			VaultData.Entry e = shown.get(scroll * COLS + i);
			if (e.count > 1 && VaultData.ENTRIES.get(e.id) == e) {
				String n = brief(e.count);
				small(g, n, x + GX + i % COLS * 18 + 17.5f - Look.font().width(n) / 2f, y + GY + i / COLS * 18 + 12.5f, 0xFFFFFFFF, .5f);
			}
		}
	}

	/** Freccine, freccia e risultato; le caselle le disegna il ciclo degli slot. */
	private void crafting(GuiGraphicsExtractor g, int x, int y, int mouseX, int mouseY) {
		for (int i = 0; i < 2; i++) {
			int bx = x + CX + 58 + i * 11;
			raised(g, bx, y, 10, 10, clearAt(mouseX, mouseY) == i ? c(0xFFD6D6F0) : c(0xFFB4B4B4));
			g.fill(bx + 4, y + 2, bx + 6, y + 8, ink());
			for (int k = 0; k < 3; k++) {
				int yy = i == 0 ? y + 2 + k : y + 7 - k;
				g.fill(bx + 4 - k, yy, bx + 6 + k, yy + 1, ink());
			}
		}
		int arrow = theme() == 0 ? 0xFF8B8B8B : theme() == 1 ? 0xFF5F636E : 0xFF8B90A0;
		int ax = x + CX + 61;
		int ay = y + 20;
		g.fill(ax, ay + 5, ax + 14, ay + 9, arrow);
		for (int k = 0; k < 7; k++) {
			g.fill(ax + 14 + k, ay + k, ax + 15 + k, ay + 14 - k, arrow);
		}
		well(g, x + OUT, y + 14, 26, 26, c(0xFF8B8B8B));
		if (!VaultData.result.isEmpty()) {
			g.fakeItem(VaultData.result, x + OUT + 5, y + 19);
		}
		if (inResult(mouseX, mouseY)) {
			g.fill(x + OUT + 1, y + 15, x + OUT + 25, y + 39, 0x80FFFFFF);
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
	}

	@Override
	protected void extractTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (!menu.getCarried().isEmpty()) {
			return;
		}
		VaultData.Entry e = at(mouseX, mouseY);
		int s = sackAt(mouseX, mouseY);
		int b = button(mouseX, mouseY);
		List<Component> lines = new ArrayList<>();
		if (inResult(mouseX, mouseY)) {
			if (VaultData.result.isEmpty()) {
				return;
			}
			lines.addAll(getTooltipFromContainerItem(VaultData.result));
			lines.add(Component.literal(" "));
			if (VaultData.resultLock.isEmpty()) {
				lines.add(PinData.legacy("&eClick to craft!"));
				lines.add(PinData.legacy("&bShift-Click to craft max!"));
			} else {
				lines.add(PinData.legacy("&c&lLOCKED"));
				lines.add(PinData.legacy(VaultData.resultLock));
			}
		} else if (clearAt(mouseX, mouseY) >= 0) {
			boolean up = clearAt(mouseX, mouseY) == 0;
			lines.add(PinData.legacy("&fEmpty the grid"));
			lines.add(PinData.legacy(up ? "&7Items go back into the vaults." : "&7Items go to your inventory."));
		} else if (b == CRAFTING) {
			lines.add(PinData.legacy("&fCrafting: " + (craftY >= 0 ? "&aShown" : "&cHidden")));
			lines.add(PinData.legacy("&7The &a+&7 in JEI fills the grid with"));
			lines.add(PinData.legacy("&7your vaults, sacks and inventory."));
		} else if (e != null) {
			if (VaultData.ENTRIES.get(e.id) != e) {
				return;
			}
			lines.addAll(getTooltipFromContainerItem(e.item));
			lines.add(Component.literal(" "));
			lines.add(PinData.legacy("&7Stored: &f" + full(e.count) + (e.slots() > 0 ? " &8(" + e.slots() + (e.slots() == 1 ? " slot)" : " slots)") : "")));
			if (e.sack > 0) {
				lines.add(PinData.legacy("&7In your sacks: &f" + full(e.sack)));
			}
		} else if (s >= 0) {
			ItemStack sack = VaultData.SACKS[s];
			if (sack != null && !sack.isEmpty()) {
				lines.addAll(getTooltipFromContainerItem(sack));
			} else if (s < VaultData.sackSlots) {
				lines.add(PinData.legacy("&aSack Slot"));
				lines.add(PinData.legacy("&7A sack in here works as if it"));
				lines.add(PinData.legacy("&7was in your inventory."));
			} else {
				lines.add(PinData.legacy("&cSack Slot"));
				lines.add(PinData.legacy("&7Requires &eMining " + (s + 1) * 10 + "&7."));
			}
		} else if (tabAt(mouseX, mouseY) >= 0) {
			int tab = tabAt(mouseX, mouseY);
			if (tab > VaultData.unlocked) {
				lines.add(PinData.legacy("&cVault " + tab));
				lines.add(PinData.legacy("&7Unlocks at &eMining " + tab * 10));
				lines.add(PinData.legacy("&7You are Mining " + VaultData.mining));
			} else {
				lines.add(PinData.legacy(tab == 0 ? "&aAll Vaults" : "&aVault " + tab));
				lines.add(PinData.legacy(tab == 0 ? "&7Everything you keep, together." : "&7Only what is in this vault."));
			}
		} else if (b == 0) {
			lines.add(PinData.legacy("&fSort by: &e" + SORTS[Config.get().vaultSort]));
		} else if (b == 1) {
			lines.add(PinData.legacy("&fOrder: &e" + (Config.get().vaultDown ? "Normal" : "Reversed")));
		} else if (b == 2) {
			lines.add(PinData.legacy("&fHeight: &e" + HEIGHTS[Config.get().vaultRows] + " &7(" + rows + " rows)"));
		} else if (b == THEME) {
			lines.add(PinData.legacy("&fColors: &e" + THEME_NAMES[theme()]));
			lines.add(PinData.legacy(theme() == 3 ? "&7Click to go back to light." : "&7Click to make it darker."));
		} else if (b == 4) {
			lines.add(PinData.legacy("&fMove to sacks"));
			lines.add(PinData.legacy("&7Takes the items your sacks accept"));
			lines.add(PinData.legacy("&7out of the vault and into them."));
			if (System.currentTimeMillis() - VaultData.movedAt < 10_000) {
				lines.add(Component.literal(" "));
				lines.add(PinData.legacy(VaultData.moved.isEmpty() ? "&7Nothing to move." : "&aMoved:"));
				for (int i = 0; i < Math.min(8, VaultData.moved.size()); i++) {
					VaultData.Moved m = VaultData.moved.get(i);
					lines.add(PinData.legacy(" &a+" + full(m.count()) + " ").copy().append(m.item().getHoverName()));
				}
				if (VaultData.moved.size() > 8) {
					lines.add(PinData.legacy(" &8and " + (VaultData.moved.size() - 8) + " more"));
				}
			}
		} else if (b == 3) {
			lines.add(PinData.legacy("&fSacks first: " + (VaultData.sackFirst ? "&aOn" : "&cOff")));
			lines.add(PinData.legacy("&7What you put in here goes into"));
			lines.add(PinData.legacy("&7your sacks first, then the vault."));
		} else if (in(mouseX, mouseY, 79, top + 1, 91, 12)) {
			long items = items();
			long most = VaultData.size * 64L;
			lines.add(PinData.legacy("&7Slots: &f" + full(VaultData.used) + "&7/" + full(VaultData.size)));
			lines.add(PinData.legacy("&7Free slots: &a" + full(VaultData.size - VaultData.used)));
			lines.add(Component.literal(" "));
			lines.add(PinData.legacy("&7Items: &f" + full(items) + "&7/" + full(most)));
			lines.add(PinData.legacy("&7Still fits: &aabout " + full(most - items)));
			lines.add(PinData.legacy("&8An item that doesn't stack counts as 64."));
		} else {
			super.extractTooltip(g, mouseX, mouseY);
			return;
		}
		g.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
	}
}
