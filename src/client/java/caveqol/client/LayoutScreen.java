package caveqol.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Prima pagina: quanti riquadri vedere e in che stile, con gli esempi dei riquadri intorno alla finestra. Seconda:
 * come si vedono i menu del server, con un menu d'esempio a grandezza vera. Si apre da sola la prima volta che si
 * entra nel server, poi da Settings ➜ General.
 */
public final class LayoutScreen extends Screen {
	private static final int W = 346;
	/** Altezza delle due pagine: nella seconda ci sta un menu intero con l'inventario sotto. */
	private static final int[] HEIGHTS = {212, 264};
	private static final int CARD = 106;
	private static final int CARD_H = 92;
	private static final int STYLE_Y = 154;
	/** Elenco dei menu, a destra dell'esempio largo 176. */
	private static final int LIST = 192;
	private static final int ROW = 34;
	private static final String[] MENUS = {"Vanilla", "Polished", "Separate Inventory", "Attached Inventory"};
	private static final String[] MENU_HELP = {"The chests of Minecraft, as they always were.", "In the style of the mod. Your inventory shows only where it is needed.",
			"Polished, always with your inventory in a window below.", "Polished, always with your inventory as part of the menu."};
	private static final int WHITE = 0xFFFFFFFF;
	private static final int SUB = 0xFFA5A5AF;
	private static final int EDGE = 0xFF4E4E58;
	private static final int GREEN = 0xFF55FF55;
	private static final int RED = 0xFFFF5555;

	private record Button(String name, int x, int w) {
	}

	private final Screen parent;
	private final boolean first;
	/** Com'era tutto prima di aprirla: Cancel lo rimette. */
	private final String before = Config.snapshot();
	private int page;
	private int h = HEIGHTS[0];
	private int chosen = -1;
	private String note = "";
	private int noteColor = SUB;
	private float s = 1;
	private int x;
	private int y;

	/** first = si apre da sola al primo avvio */
	LayoutScreen(Screen parent, boolean first) {
		super(Component.literal(first ? "Welcome to Cave QoL" : "Panel Layouts"));
		this.parent = parent;
		this.first = first;
	}

	@Override
	protected void init() {
		if (first && chosen < 0) {
			chosen = Layouts.BALANCED;
			Layouts.apply(chosen);
		}
		h = HEIGHTS[page];
		s = Math.min(1f, Math.min((width - 6f) / W, (height - 6f) / h));
		x = Math.round((width / s - W) / 2);
		y = Math.round((height / s - h) / 2);
	}

	/** La finestra copre questo punto dello schermo. */
	boolean covers(double mx, double my) {
		return in(mx / s, my / s, x, y, W, h);
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private int cardX(int i) {
		return x + 10 + i * (CARD + 4);
	}

	private Button[] buttons() {
		int by = x + W - 10;
		if (page == 1) {
			return new Button[] {new Button("Back", x + LIST, 50), new Button("Done", by - 62, 62)};
		}
		return first ? new Button[] {new Button("Paste Code", x + 10, 70), new Button("Next", by - 62, 62)}
				: new Button[] {new Button("Copy My Code", x + 10, 80), new Button("Paste Code", x + 94, 70), new Button("Cancel", by - 112, 50), new Button("Next", by - 58, 58)};
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Look.fill(g, 0, 0, width, height, Anim.dim(this, 0x60000000));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int screenX, int screenY, float delta) {
		Look.begin(1);
		Dock.draw(g, false);
		g.nextStratum();
		double mx = screenX / s;
		double my = screenY / s;
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		Anim.open(g, this, x + W / 2f, y + h / 2f);
		Look.begin(s);
		Look.box(g, x, y, W, h, 0xFF1A1A1E, EDGE);
		Look.head(g, x, y, W, 23);
		g.centeredText(Look.font(), (page == 0 ? getTitle().copy() : Component.literal("Menus of the Server")).withStyle(Look::title), x + W / 2, y + 9, WHITE);
		g.text(Look.font(), (page + 1) + "/2", x + W - 10 - Look.font().width("2/2"), y + 9, SUB, false);
		if (page == 0) {
			panels(g, mx, my);
		} else {
			menus(g, mx, my);
		}
		for (Button b : buttons()) {
			boolean over = in(mx, my, b.x(), y + h - 32, b.w(), 16);
			if (b.name().equals("Done") || b.name().equals("Next")) {
				Look.primary(g, b.x(), y + h - 32, b.w(), 16, over);
			} else {
				Look.button(g, b.x(), y + h - 32, b.w(), 16, over);
			}
			g.centeredText(Look.font(), b.name(), b.x() + b.w() / 2, y + h - 28, WHITE);
		}
		if (first && page == 0) {
			g.centeredText(Look.font(), "You can change all of this later: press " + CaveQol.settingsKey() + ".", x + W / 2, y + h - 12, 0xFF787882);
		}
		g.pose().popMatrix();
		super.extractRenderState(g, screenX, screenY, delta);
	}

	private void panels(GuiGraphicsExtractor g, double mx, double my) {
		g.centeredText(Look.font(), "How much do you want to see while you play?", x + W / 2, y + 30, SUB);
		for (int i = 0; i < Layouts.NAMES.length; i++) {
			int cx = cardX(i);
			int cy = y + 43;
			boolean over = in(mx, my, cx, cy, CARD, CARD_H);
			Look.box(g, cx, cy, CARD, CARD_H, over ? 0xFF3C3C45 : 0xFF25252B, over ? SUB : 0xFF3A3A44);
			mini(g, i, cx + 5, cy + 5);
			g.centeredText(Look.font(), Component.literal(Layouts.NAMES[i]).withStyle(Look::title), cx + CARD / 2, cy + 64, WHITE);
			String count = count(i) + " panels";
			g.centeredText(Look.font(), count, cx + CARD / 2, cy + 77, SUB);
			if (i == chosen) {
				g.nextStratum();
				Look.outline(g, cx, cy, CARD, CARD_H, Look.chosen(GREEN));
			}
		}
		g.centeredText(Look.font(), note.isEmpty() && chosen >= 0 ? Layouts.HELP[chosen] : note, x + W / 2, y + 140, note.isEmpty() ? SUB : noteColor);
		for (int i = 0; i < Look.NAMES.length; i++) {
			int cx = cardX(i);
			Look.button(g, cx, y + STYLE_Y, CARD, 18, in(mx, my, cx, y + STYLE_Y, CARD, 18));
			g.centeredText(Look.font(), Look.NAMES[i], cx + CARD / 2, y + STYLE_Y + 5, WHITE);
			if (i == Look.style()) {
				g.nextStratum();
				Look.outline(g, cx, y + STYLE_Y, CARD, 18, Look.chosen(GREEN));
			}
		}
	}

	/** Passando sopra a una riga l'esempio la mostra, senza sceglierla. */
	private void menus(GuiGraphicsExtractor g, double mx, double my) {
		int shown = menus();
		for (int i = 0; i < MENUS.length; i++) {
			int ry = y + 46 + i * (ROW + 4);
			boolean over = in(mx, my, x + LIST, ry, W - LIST - 10, ROW);
			shown = over ? i : shown;
			Look.button(g, x + LIST, ry, W - LIST - 10, ROW, over);
			miniMenu(g, i, x + LIST + 7, ry + 6);
			g.text(Look.font(), MENUS[i], x + LIST + 32, ry + 13, WHITE, false);
			if (i == menus()) {
				g.nextStratum();
				Look.outline(g, x + LIST, ry, W - LIST - 10, ROW, Look.chosen(GREEN));
			}
		}
		g.text(Look.font(), "How should they look?", x + LIST, y + 31, SUB, false);
		g.textWithWordWrap(Look.font(), Component.literal(MENU_HELP[shown]), x + LIST, y + 46 + 4 * (ROW + 4) + 2, W - LIST - 10, SUB);
		g.pose().pushMatrix();
		g.pose().translate(x + 8, y + 25);
		ChestScreen.sample(g, "Menu", example(), shown == 0, shown != 1, shown == 2);
		g.pose().popMatrix();
	}

	private static List<ItemStack> sample;

	/** Il /menu con le sue icone. */
	private static List<ItemStack> example() {
		if (sample == null) {
			ItemStack[] all = new ItemStack[54];
			for (int i = 0; i < 54; i++) {
				all[i] = PinData.model(PinData.vanilla("black_stained_glass_pane"), i < 9 ? "menu_band_top" : i >= 45 ? "menu_band_bottom" : "menu_filler");
			}
			all[4] = PinData.model(Items.PLAYER_HEAD, "menu_stats");
			all[20] = PinData.model(Items.DIAMOND_SWORD, "menu_skills");
			all[21] = PinData.model(Items.PAINTING, "menu_collections");
			all[22] = PinData.model(Items.PAPER, "menu_commissions");
			all[23] = PinData.model(Items.HEART_OF_THE_SEA, "menu_hotc");
			all[24] = PinData.model(Items.BOOK, "menu_guide");
			all[29] = PinData.model(Items.BUNDLE, "menu_accessory_bag");
			all[30] = PinData.model(Items.ARMOR_STAND, "menu_wardrobe");
			all[31] = PinData.model(PinData.vanilla("purple_banner"), "menu_guild");
			all[32] = PinData.model(Items.BONE, "menu_pets");
			all[33] = PinData.model(Items.RAW_GOLD, "weather_rich_veins");
			all[47] = PinData.model(Items.SPECTRAL_ARROW, "menu_next_upgrades");
			all[48] = PinData.model(Items.COMPASS, "guide_menu");
			all[49] = PinData.model(Items.BARRIER, "menu_close");
			all[50] = PinData.model(Items.REDSTONE_TORCH, "menu_settings");
			all[51] = PinData.model(Items.BOOK, "guide_index");
			sample = List.of(all);
		}
		return sample;
	}

	/** Quale delle scelte MENUS vale adesso. */
	private static int menus() {
		Config c = Config.get();
		return !c.polishedMenus ? 0 : !c.menuInventory ? 1 : c.inventoryAttached ? 3 : 2;
	}

	/** Un menu in piccolo, 18 × 22, con o senza l'inventario sotto; quello vanilla è chiaro. */
	private static void miniMenu(GuiGraphicsExtractor g, int i, int x, int y) {
		int top = i == 1 ? y + 5 : y;
		int h = i == 0 || i == 3 ? 22 : 12;
		int frame = i == 0 ? 0xFFC6C6C6 : 0xFF6E6E78;
		g.fill(x, top, x + 18, top + h, frame);
		g.fill(x + 1, top + 3, x + 17, top + 11, i == 0 ? 0xFF8B8B8B : 0xFF15171C);
		for (int k = 0; k < 3; k++) {
			g.fill(x + 4 + k * 4, top + 6, x + 6 + k * 4, top + 8, k == 0 ? 0xFFFFC83C : k == 1 ? 0xFF55FF55 : 0xFFB48CFF);
		}
		if (i == 1) {
			return;
		}
		int low = i == 2 ? y + 13 : y + 12;
		if (i == 2) {
			g.fill(x, low, x + 18, low + 9, frame);
		}
		for (int k = 0; k < 10; k++) {
			g.fill(x + 2 + k % 5 * 3, low + 1 + k / 5 * 4, x + 4 + k % 5 * 3, low + 4 + k / 5 * 4, i == 0 ? 0xFF8B8B8B : 0xFF2A2A30);
		}
	}

	private static int count(int i) {
		return (int) java.util.stream.Stream.concat(java.util.Arrays.stream(Layouts.LEFT[i]), java.util.Arrays.stream(Layouts.RIGHT[i])).filter(id -> !id.equals(Dock.COLUMN)).count();
	}

	/** Lo schermo in piccolo, 96 × 54, con i riquadri al loro posto. */
	private static void mini(GuiGraphicsExtractor g, int i, int x, int y) {
		g.fill(x, y, x + 96, y + 54, 0xFF3B4252);
		g.fill(x, y + 30, x + 96, y + 54, 0xFF333A48);
		g.fill(x + 30, y + 50, x + 66, y + 53, 0xFF20242D);
		column(g, Layouts.LEFT[i], x + 2, y + 2, 1);
		column(g, Layouts.RIGHT[i], x + 94 - 15, y + 2, -1);
	}

	private static void column(GuiGraphicsExtractor g, String[] ids, int x, int y, int side) {
		int at = y;
		for (String id : ids) {
			if (id.equals(Dock.COLUMN)) {
				at = y;
				x += 16 * side;
				continue;
			}
			int h = switch (id) {
				case "map" -> 12;
				case "board" -> 3;
				case "commissions", "collections", "guild" -> 7;
				default -> 5;
			};
			int color = Panel.ALL.stream().filter(p -> p.id.equals(id)).findFirst().map(Panel::accent).orElse(WHITE);
			color = color == 0 ? 0xFF55FFFE : color;
			g.fill(x, at, x + 15, at + h, 0xFF15171C);
			g.fill(x, at, x + 1, at + h, color);
			if (id.equals("map")) {
				g.fill(x + 2, at + 2, x + 14, at + h - 1, 0xFF274B7A);
				g.fill(x + 7, at + 6, x + 9, at + 8, WHITE);
			} else {
				for (int line = at + 2; line < at + h - 1; line += 2) {
					g.fill(x + 3, line, x + (line % 4 == 0 ? 11 : 13), line + 1, line == at + 2 ? 0xFFD0D2D8 : 0xFF6B7080);
				}
			}
			at += h + 1;
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		double mx = event.x() / s;
		double my = event.y() / s;
		if (event.button() != 0) {
			return true;
		}
		for (int i = 0; i < 3 && page == 0; i++) {
			if (in(mx, my, cardX(i), y + 43, CARD, CARD_H)) {
				chosen = i;
				note = "";
				Layouts.apply(i);
				click();
				return true;
			}
			if (in(mx, my, cardX(i), y + STYLE_Y, CARD, 18)) {
				Config.get().style = i;
				click();
				return true;
			}
		}
		for (int i = 0; i < MENUS.length && page == 1; i++) {
			if (in(mx, my, x + LIST, y + 46 + i * (ROW + 4), W - LIST - 10, ROW)) {
				Config.get().polishedMenus = i > 0;
				Config.get().menuInventory = i > 1;
				Config.get().inventoryAttached = i == 3;
				click();
				return true;
			}
		}
		for (Button b : buttons()) {
			if (in(mx, my, b.x(), y + h - 32, b.w(), 16)) {
				click();
				press(b.name());
				return true;
			}
		}
		return true;
	}

	private void press(String name) {
		switch (name) {
			case "Copy My Code" -> {
				minecraft.keyboardHandler.setClipboard(Layouts.code());
				note = "Copied! Send it to a friend.";
				noteColor = GREEN;
			}
			case "Paste Code" -> {
				boolean ok = Layouts.read(minecraft.keyboardHandler.getClipboard());
				note = ok ? "Loaded the layout of the code!" : "Copy a code first: it starts with CQOL-";
				noteColor = ok ? GREEN : RED;
				chosen = ok ? -1 : chosen;
			}
			case "Next", "Back" -> {
				page = name.equals("Next") ? 1 : 0;
				init();
			}
			case "Cancel" -> {
				Config.restore(before);
				close();
			}
			default -> close();
		}
	}

	private void close() {
		Config.get().welcomed = true;
		Config.save();
		minecraft.gui.setScreen(first ? new TutorialScreen(parent) : parent);
	}

	private static void click() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
	}

	/** Esc: la prima volta tiene la scelta, poi annulla. */
	@Override
	public void onClose() {
		press(first ? "Done" : "Cancel");
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
