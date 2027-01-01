package caveqol.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * Tutte le statistiche su una schermata (/stats, qol_stats.sk): a sinistra le
 * categorie con i valori, a destra da dove arriva la statistica scelta. Passando
 * sopra a una fonte si legge il dettaglio, che è la descrizione dell'oggetto.
 */
public class StatsScreen extends Screen {
	private static final int COL = 148;
	private static final int SIDE = 224;
	private static final int TOP = 30;
	private static final int HEAD = 16;
	private static final int ROW = 17;
	private static final int SOURCE = 21;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int SUB = 0xFFA5A5AF;
	private static final int DIM = 0xFF6E6E78;
	private static final int BACK = 0xF01A1A1E;
	private static final int MID = 0xFF2E2E35;
	private static final int EDGE = 0xFF4E4E58;
	private static final int GOLD = 0xFFFFC83C;
	private static final int W = 12 + COL * 2 + 8 + 14 + SIDE + 12;

	/** Colori dei codici &0-&f. */
	private static final int[] COLORS = {0xFF000000, 0xFF0000AA, 0xFF00AA00, 0xFF00AAAA, 0xFFAA0000, 0xFFAA00AA, 0xFFFFAA00, 0xFFAAAAAA, 0xFF555555, 0xFF5555FF, 0xFF55FF55, 0xFF55FFFF, 0xFFFF5555, 0xFFFF55FF, 0xFFFFFF55, WHITE};

	private record Stat(String key, Component name, String value, String icon, int color) {
	}

	private record Category(Component name, String icon, int color, List<Stat> stats) {
	}

	private record Source(String icon, Component title, Component value, double number) {
	}

	/** Una risposta completa del server. */
	private static final class Data {
		final List<String> keys = new ArrayList<>();
		final List<Category> categories = new ArrayList<>();
		String selected = "";
		String description = "";
		final List<Source> sources = new ArrayList<>();
		final List<Component> lines = new ArrayList<>();
	}

	private static Data incoming;
	private static Data data;

	private float scale = 1;
	private int x;
	private int y;
	private int h;
	/** Prima fonte visibile (rotella). */
	private int from;
	/** Casella dello stat scelto subito, prima della risposta del server. */
	private String clicked = "";

	private StatsScreen() {
		super(Component.literal("Your Stats"));
	}

	static void handle(String line) {
		String[] head = line.split(" ", 2);
		String rest = head.length > 1 ? head[1] : "";
		if (head[0].equals("begin")) {
			incoming = new Data();
			return;
		}
		if (incoming == null) {
			return;
		}
		String[] p = rest.split("\\|", -1);
		switch (head[0]) {
			case "cat" -> {
				incoming.keys.add(p[0]);
				incoming.categories.add(new Category(PinData.legacy(p[1]), p[2], color(p[1]), new ArrayList<>()));
			}
			case "stat" -> incoming.categories.get(incoming.keys.indexOf(p[0])).stats().add(new Stat(p[1], PinData.legacy(p[2]), p[3], p[4], color(p[2])));
			case "sel" -> {
				incoming.selected = p[0];
				incoming.description = p[1];
			}
			case "src" -> incoming.sources.add(new Source(p[0], PinData.legacy(p[1]), PinData.legacy(p[2]), number(p[2])));
			case "line" -> incoming.lines.add(PinData.legacy(rest));
			case "end" -> {
				data = incoming;
				incoming = null;
				Minecraft mc = Minecraft.getInstance();
				if (mc.gui.screen() instanceof StatsScreen open) {
					open.from = 0;
					open.clicked = "";
				} else if (rest.equals("1")) {
					mc.gui.setScreen(new StatsScreen());
				}
			}
			default -> CaveQol.LOGGER.warn("Riga stats sconosciuta: {}", line);
		}
	}

	/** Colore del primo codice "&x". */
	private static int color(String text) {
		int code = text.length() > 1 && text.charAt(0) == '&' ? "0123456789abcdef".indexOf(text.charAt(1)) : -1;
		return code < 0 ? WHITE : COLORS[code];
	}

	private static double number(String text) {
		var m = java.util.regex.Pattern.compile("[0-9][0-9.,]*").matcher(text.replaceAll("&.", ""));
		return m.find() ? Double.parseDouble(m.group().replace(",", "").replaceAll("\\.$", "")) : 0;
	}

	private static int height(Category c) {
		return HEAD + 2 + ROW * c.stats().size() + 6;
	}

	/** Colonna di ogni categoria: si riempie la prima, poi la seconda. */
	private int[] columns() {
		int total = data.categories.stream().mapToInt(StatsScreen::height).sum();
		int[] out = new int[data.categories.size()];
		int sum = 0;
		for (int i = 0; i < out.length; i++) {
			int own = height(data.categories.get(i));
			out[i] = sum + own / 2 <= total / 2 ? 0 : 1;
			sum += own;
		}
		return out;
	}

	private void layout() {
		int[] col = columns();
		int[] tall = new int[2];
		for (int i = 0; i < col.length; i++) {
			tall[col[i]] += height(data.categories.get(i));
		}
		h = TOP + 8 + Math.max(Math.max(tall[0], tall[1]), 190) + 22;
		scale = Math.min(1f, Math.min((width - 8f) / W, (height - 8f) / h));
		x = Math.round((width / scale - W) / 2);
		y = Math.round((height / scale - h) / 2);
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Look.fill(g, 0, 0, width, height, Anim.dim(this, 0x7D000000));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (data == null) {
			return;
		}
		layout();
		int mx = (int) (mouseX / scale);
		int my = (int) (mouseY / scale);
		g.pose().pushMatrix();
		g.pose().scale(scale, scale);
		Anim.open(g, this, width / scale / 2, height / scale / 2);
		Look.begin(scale);
		Look.box(g, x, y, W, h, BACK, EDGE);
		Look.head(g, x, y, W, 23);
		g.centeredText(Look.font(), getTitle().copy().withStyle(Look::title), x + W / 2, y + 11, WHITE);
		Look.fill(g, x + 1, y + TOP - 2, x + W - 1, y + TOP - 1, EDGE);
		each((c, stat, sx, sy) -> {
			if (stat == null) {
				if (Look.linear()) {
					Look.row(g, sx, sy, COL, HEAD, 0xFF26262C);
					Look.round(g, sx + 1, sy + 3, 2, HEAD - 6, 1, c.color(), 0);
				} else {
					Look.fill(g, sx, sy, sx + COL, sy + HEAD, MID);
					Look.fill(g, sx, sy, sx + 2, sy + HEAD, c.color());
				}
				icon(g, c.icon(), sx + 5, sy);
				g.text(Look.font(), c.name(), sx + 25, sy + 4, WHITE, true);
				return;
			}
			boolean on = stat.key().equals(clicked.isEmpty() ? data.selected : clicked);
			if (on || in(mx, my, sx, sy, COL, ROW)) {
				Look.row(g, sx, sy, COL, ROW, on ? 0xFF383C4A : 0xFF26262C);
			}
			if (on) {
				Look.outline(g, sx, sy, COL, ROW, GOLD);
			}
			icon(g, stat.icon(), sx + 5, sy);
			g.text(Look.font(), net.minecraft.ChatFormatting.stripFormatting(stat.name().getString()), sx + 25, sy + 5, on ? WHITE : 0xFFD7D7DE, true);
			g.text(Look.font(), stat.value(), sx + COL - 5 - Look.font().width(stat.value()), sy + 5, stat.value().startsWith("0") && number(stat.value()) == 0 ? DIM : WHITE, true);
		});
		ItemStack tip = side(g, mx, my);
		boolean over = done(mx, my);
		int bx = x + W - 12 - 70;
		int by = y + h - 24;
		Look.primary(g, bx, by, 70, 16, over);
		g.centeredText(Look.font(), "Done", bx + 35, by + 4, WHITE);
		g.pose().popMatrix();
		super.extractRenderState(g, mouseX, mouseY, delta);
		if (!tip.isEmpty()) {
			g.setTooltipForNextFrame(font, tip, mouseX, mouseY);
		}
	}

	private boolean done(double mx, double my) {
		return in(mx, my, x + W - 82, y + h - 24, 70, 16);
	}

	private interface Cell {
		void at(Category c, Stat stat, int x, int y);
	}

	/** Titoli delle categorie (stat = null) e statistiche, con il loro posto. */
	private void each(Cell cell) {
		int[] col = columns();
		int[] yy = {y + TOP + 6, y + TOP + 6};
		for (int i = 0; i < col.length; i++) {
			Category c = data.categories.get(i);
			int k = col[i];
			int sx = x + 12 + k * (COL + 8);
			cell.at(c, null, sx, yy[k]);
			int sy = yy[k] + HEAD + 2;
			for (Stat s : c.stats()) {
				cell.at(c, s, sx, sy);
				sy += ROW;
			}
			yy[k] = sy + 6;
		}
	}

	private static void icon(GuiGraphicsExtractor g, String key, int x, int y) {
		ItemStack stack = PinData.item(key);
		if (!stack.isEmpty()) {
			g.item(stack, x, y);
		}
	}

	/** Quante fonti ci stanno sopra alle righe in fondo. */
	private int visible(int lines) {
		return Math.max(1, (h - TOP - 44 - 30 - (lines > 0 ? lines * 11 + 8 : 0)) / SOURCE);
	}

	private List<FormattedCharSequence> lines() {
		List<FormattedCharSequence> out = new ArrayList<>();
		for (Component c : data.lines) {
			out.addAll(Look.font().split((FormattedText) c, SIDE - 12));
		}
		return out;
	}

	/** @return l'oggetto sotto il mouse, per la sua descrizione */
	private ItemStack side(GuiGraphicsExtractor g, int mx, int my) {
		int a = x + 12 + COL * 2 + 8 + 14;
		int right = a + SIDE;
		Look.fill(g, a - 8, y + TOP - 1, a - 7, y + h - 1, EDGE);
		Stat stat = null;
		for (Category c : data.categories) {
			for (Stat s : c.stats()) {
				if (s.key().equals(data.selected)) {
					stat = s;
				}
			}
		}
		if (stat == null) {
			return ItemStack.EMPTY;
		}
		int yy = y + TOP + 6;
		g.pose().pushMatrix();
		g.pose().translate(a, yy);
		g.pose().scale(1.5f, 1.5f);
		icon(g, stat.icon(), 0, 0);
		g.pose().popMatrix();
		g.text(Look.font(), stat.name().copy().withStyle(Look::title), a + 30, yy + 1, WHITE, true);
		int vw = Look.font().width(stat.value()) * 3 / 2;
		g.pose().pushMatrix();
		g.pose().translate(right - vw, yy);
		g.pose().scale(1.5f, 1.5f);
		g.text(Look.font(), stat.value(), 0, 0, WHITE, true);
		g.pose().popMatrix();
		int dy = yy + 13;
		for (var part : Look.font().split((FormattedText) Component.literal(data.description), SIDE - 30)) {
			g.text(Look.font(), part, a + 30, dy, SUB, true);
			dy += 10;
		}
		yy = y + TOP + 44;
		List<FormattedCharSequence> lines = lines();
		int room = visible(lines.size());
		from = Math.clamp(from, 0, Math.max(0, data.sources.size() - room));
		double most = Math.max(0.001, data.sources.stream().mapToDouble(Source::number).max().orElse(1));
		ItemStack tip = ItemStack.EMPTY;
		if (data.sources.isEmpty()) {
			g.text(Look.font(), "Nothing gives you this stat right now.", a, yy + 4, DIM, true);
		}
		for (int i = from; i < Math.min(data.sources.size(), from + room); i++) {
			Source s = data.sources.get(i);
			boolean over = in(mx, my, a - 3, yy, SIDE + 3, SOURCE);
			if (over) {
				Look.fill(g, a - 3, yy, right, yy + SOURCE - 1, 0xFF26262C);
				tip = PinData.item(s.icon());
			}
			icon(g, s.icon(), a, yy + 2);
			g.text(Look.font(), s.title(), a + 22, yy + 2, WHITE, true);
			g.text(Look.font(), s.value(), right - 3 - Look.font().width(s.value()), yy + 2, WHITE, true);
			if (s.number() > 0) {
				int bar = SIDE - 25;
				Look.bar(g, a + 22, yy + 13, bar, 3, Math.max(1.0 / bar, s.number() / most), MID, stat.color());
			}
			yy += SOURCE;
		}
		if (data.sources.size() > room) {
			String more = (from + room) + " of " + data.sources.size() + " - scroll for more";
			g.text(Look.font(), more, a, y + h - 20, DIM, true);
		}
		if (!lines.isEmpty()) {
			int top = y + h - 30 - lines.size() * 11 - 6;
			Look.fill(g, a, top, right, top + lines.size() * 11 + 6, MID);
			int ly = top + 4;
			for (FormattedCharSequence line : lines) {
				g.text(Look.font(), line, a + 6, ly, WHITE, true);
				ly += 11;
			}
		}
		return tip;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (data == null) {
			return false;
		}
		double mx = event.x() / scale;
		double my = event.y() / scale;
		if (done(mx, my)) {
			click();
			onClose();
			return true;
		}
		String[] hit = {null};
		each((c, stat, sx, sy) -> {
			if (stat != null && in(mx, my, sx, sy, COL, ROW)) {
				hit[0] = stat.key();
			}
		});
		if (hit[0] == null) {
			return super.mouseClicked(event, doubled);
		}
		// uno alla volta: il server espelle chi manda troppi comandi
		if (clicked.isEmpty() && !hit[0].equals(data.selected)) {
			clicked = hit[0];
			click();
			minecraft.getConnection().sendCommand("cavepin stat " + clicked);
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
		from -= (int) Math.signum(dy);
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
