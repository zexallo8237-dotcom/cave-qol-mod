package caveqol.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * /menu su una schermata (qol_menu.sk): a sinistra il giocatore con i suoi livelli, a destra una casella per
 * pagina. Un pallino dorato dice dove c'è qualcosa da fare; il resto è nella descrizione, passandoci sopra.
 */
public final class MenuScreen extends Screen {
	private static final int SIDE = 100;
	private static final int TILE = 96;
	private static final int TILE_H = 42;
	private static final int GAP = 4;
	private static final int COLUMNS = 4;
	private static final int TOP = 24;
	private static final int W = 8 + SIDE + 8 + COLUMNS * TILE + (COLUMNS - 1) * GAP + 8;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int SUB = 0xFFA5A5AF;
	private static final int EDGE = 0xFF4E4E58;
	private static final int GREEN = 0xFF55FF55;
	private static final int GOLD = 0xFFFFC83C;
	/** Le impostazioni della mod: l'unica casella che non viene dal server. */
	private static final String MOD = "mod";

	private record Level(String name, int level, double xp, double need) {
	}

	private record Stat(Component name, String value) {
	}

	private record Tile(String key, Component name, Component note, boolean dot) {
	}

	private static final class Data {
		Component name = Component.empty();
		final List<Level> levels = new ArrayList<>();
		final List<Stat> stats = new ArrayList<>();
		final List<Tile> tiles = new ArrayList<>();
	}

	private static Data incoming;
	private static Data data;

	private float s = 1;
	private int x;
	private int y;
	private int h;
	/** Una casella è stata premuta: il server sta aprendo la sua pagina. */
	private boolean waiting;

	private MenuScreen() {
		super(Component.literal("Menu"));
	}

	static void handle(String line) {
		String[] head = line.split(" ", 2);
		String[] p = (head.length > 1 ? head[1] : "").split("\\|", -1);
		if (head[0].equals("begin")) {
			incoming = new Data();
			return;
		}
		if (incoming == null) {
			return;
		}
		switch (head[0]) {
			case "name" -> incoming.name = PinData.legacy(p[0]);
			case "level" -> incoming.levels.add(new Level(p[0], Integer.parseInt(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3])));
			case "stat" -> incoming.stats.add(new Stat(PinData.legacy(p[0]), p[1]));
			case "tile" -> incoming.tiles.add(new Tile(p[0], PinData.legacy(p[1]), PinData.legacy(p[2]), p[3].equals("1")));
			case "end" -> {
				data = incoming;
				incoming = null;
				data.tiles.add(new Tile(MOD, PinData.legacy("&bMod Settings"), PinData.legacy("&7Panels and style"), false));
				// anche da un menu del server (Go Back)
				TreeData.show(new MenuScreen());
			}
			default -> CaveQol.LOGGER.warn("Riga menu sconosciuta: {}", line);
		}
	}

	@Override
	protected void init() {
		int rows = (data.tiles.size() + COLUMNS - 1) / COLUMNS;
		h = TOP + 8 + rows * (TILE_H + GAP) - GAP + 8;
		s = Math.min(1f, Math.min((width - 4f) / W, (height - 4f) / h));
		x = Math.round((width / s - W) / 2);
		y = Math.round((height / s - h) / 2);
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private int tileX(int i) {
		return x + 8 + SIDE + 8 + i % COLUMNS * (TILE + GAP);
	}

	private int tileY(int i) {
		return y + TOP + 8 + i / COLUMNS * (TILE_H + GAP);
	}

	private boolean overStats(double mx, double my) {
		return in(mx, my, x + 8, y + h - 26, SIDE, 18);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Look.fill(g, 0, 0, width, height, Anim.dim(this, 0x7D000000));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		double mx = mouseX / s;
		double my = mouseY / s;
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		Anim.open(g, this, x + W / 2f, y + h / 2f);
		Look.begin(s);
		Look.box(g, x, y, W, h, 0xF01A1A1E, EDGE);
		Look.head(g, x, y, W, TOP);
		g.centeredText(Look.font(), getTitle().copy().withStyle(Look::title), x + W / 2, y + 9, WHITE);
		if (!Look.ore()) {
			Look.fill(g, x + 1, y + TOP, x + W - 1, y + TOP + 1, EDGE);
		}
		ItemStack tip = ItemStack.EMPTY;
		for (int i = 0; i < data.tiles.size(); i++) {
			Tile t = data.tiles.get(i);
			int tx = tileX(i);
			int ty = tileY(i);
			boolean over = in(mx, my, tx, ty, TILE, TILE_H);
			Look.box(g, tx, ty, TILE, TILE_H, over ? 0xFF383C4A : 0xFF25252B, over ? SUB : 0xFF3A3A44);
			ItemStack icon = t.key().equals(MOD) ? modIcon() : PinData.item("menu_" + t.key());
			g.item(icon, tx + TILE / 2 - 8, ty + 3);
			g.centeredText(Look.font(), t.name(), tx + TILE / 2, ty + 21, WHITE);
			note(g, t.note(), tx + TILE / 2, ty + 31);
			if (t.dot()) {
				dot(g, tx + TILE - 9, ty + 5);
			}
			if (over && !t.key().equals(MOD)) {
				tip = icon;
			}
		}
		side(g, mouseX, mouseY, mx, my);
		g.pose().popMatrix();
		super.extractRenderState(g, mouseX, mouseY, delta);
		if (!tip.isEmpty()) {
			g.setTooltipForNextFrame(font, tip, mouseX, mouseY);
		}
	}

	/** La riga sotto al nome, tagliata se è troppo lunga (nomi di guild e pet). */
	private static void note(GuiGraphicsExtractor g, Component text, int cx, int y) {
		if (Look.font().width(text) <= TILE - 6) {
			g.centeredText(Look.font(), text, cx, y, SUB);
			return;
		}
		List<FormattedCharSequence> lines = Look.font().split(text, TILE - 12);
		g.centeredText(Look.font(), lines.getFirst(), cx, y, SUB);
	}

	/** Pallino dorato che pulsa piano. */
	static void dot(GuiGraphicsExtractor g, int x, int y) {
		double wave = Config.get().animations ? 0.5 + 0.5 * Math.sin(System.nanoTime() / 1e9 * 3) : 1;
		g.nextStratum();
		Look.round(g, x - 1.33f, y - 1.33f, 7.67f, 7.67f, 3.83f, (int) (40 + 60 * wave) << 24 | GOLD & 0xFFFFFF, 0);
		Look.round(g, x, y, 5, 5, 2.5f, GOLD, 0);
	}

	private static ItemStack mod;

	static ItemStack modIcon() {
		if (mod == null) {
			mod = PinData.model(PinData.vanilla("map"), "opt_bar");
		}
		return mod;
	}

	private void side(GuiGraphicsExtractor g, int mouseX, int mouseY, double mx, double my) {
		int a = x + 8;
		int top = y + TOP + 8;
		int room = h - TOP - 16;
		// sotto al modello: nome, livelli, statistiche e pulsante
		int below = 14 + data.levels.size() * 18 + data.stats.size() * 10 + 4 + 22;
		int tall = Math.max(40, room - below);
		Look.box(g, a, top, SIDE, tall, 0xFF101014, 0xFF3A3A44);
		if (minecraft.player != null) {
			g.nextStratum();
			InventoryScreen.extractEntityInInventoryFollowsMouse(g, Math.round((a + 1) * s), Math.round((top + 1) * s), Math.round((a + SIDE - 1) * s), Math.round((top + tall - 1) * s),
					Math.round(tall * 0.42f * s), 0.0625f, mouseX, mouseY, minecraft.player);
		}
		int yy = top + tall + 4;
		g.centeredText(Look.font(), data.name, a + SIDE / 2, yy, WHITE);
		yy += 12;
		for (Level l : data.levels) {
			g.text(Look.font(), l.name(), a, yy, SUB, true);
			String level = "" + l.level();
			g.text(Look.font(), level, a + SIDE - Look.font().width(level), yy, WHITE, true);
			Look.bar(g, a + 1, yy + 11, SIDE - 2, 2, l.need() <= 0 ? 1 : l.xp() / l.need(), 0xFF2E2E35, l.need() <= 0 ? GOLD : Look.linear() ? 0xFF5E6AD2 : GREEN);
			yy += 18;
		}
		for (Stat stat : data.stats) {
			g.text(Look.font(), stat.name(), a, yy, WHITE, true);
			g.text(Look.font(), stat.value(), a + SIDE - Look.font().width(stat.value()), yy, WHITE, true);
			yy += 10;
		}
		Look.button(g, a, y + h - 26, SIDE, 18, overStats(mx, my));
		g.centeredText(Look.font(), "All Stats", a + SIDE / 2, y + h - 21, WHITE);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		double mx = event.x() / s;
		double my = event.y() / s;
		if (waiting || event.button() != 0) {
			return true;
		}
		if (overStats(mx, my)) {
			press("stats");
			return true;
		}
		for (int i = 0; i < data.tiles.size(); i++) {
			if (in(mx, my, tileX(i), tileY(i), TILE, TILE_H)) {
				press(data.tiles.get(i).key());
				return true;
			}
		}
		return true;
	}

	private void press(String key) {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
		if (key.equals(MOD)) {
			minecraft.gui.setScreen(new SettingsScreen(this));
			return;
		}
		// uno solo: il server espelle chi manda troppi comandi
		waiting = true;
		minecraft.getConnection().sendCommand("cavepin menu " + key);
	}

	/** Il tasto dell'inventario chiude, come nelle casse. */
	@Override
	public boolean keyPressed(KeyEvent event) {
		if (minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
