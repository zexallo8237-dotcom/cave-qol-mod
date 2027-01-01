package caveqol.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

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

/**
 * L'acquario dei pesci trofeo su una schermata (/aquarium, righe "aqua" di trophy_fish.sk): una
 * vasca sola, in alto il primo lago e in fondo il più buio. I pesci messi nuotano, quelli che
 * mancano sono ombre; a destra il pesce scelto, con le qualità, il bonus e come si prende.
 */
public class AquariumScreen extends Screen {
	private static final int W = 400;
	private static final int H = 250;
	private static final int TX = 12;
	private static final int TY = 26;
	private static final int TW = 260;
	private static final int LAYER = 64;
	private static final int TH = LAYER * 3;
	private static final int SIDE = 282;
	private static final int SW = 108;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int SUB = 0xFFA5A5AF;
	private static final int DIM = 0xFF6E6E78;
	private static final int BACK = 0xF01A1A1E;
	private static final int MID = 0xFF2E2E35;
	private static final int EDGE = 0xFF4E4E58;
	private static final int GOLD = 0xFFFFD25A;
	private static final int SHADOW = 0x960A0C18;
	private static final Identifier FISH = Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/aquarium/fish.png");
	/** Colonne dell'immagine. */
	private static final List<String> SPRITES = List.of("bell", "koi", "horse", "king", "puffer", "star", "sword", "dragon", "pike", "squid", "oracle", "abyss");
	private static final String[] QUALITY = {"Bronze", "Silver", "Gold", "Diamond"};
	private static final int[] QUALITY_COLOR = {0xFFC87F4A, 0xFFC9D4E2, 0xFFFFC83C, 0xFF6FF0F0};
	/** Colore dell'acqua in cima a ogni lago, e sul fondo. */
	private static final int[] WATER = {0xFF5C98B0, 0xFF3A9EA0, 0xFF2C3068, 0xFF0E0E26};

	/** Colori chiari dei nomi: quelli dei laghi sull'acqua non si leggono. */
	private static final int[] NAME = {0xFFFFC08A, 0xFFA0F5E4, 0xFFC4B0FF};

	private record Lake(String key, Component name, Component reward) {
	}

	private record Fish(String key, String lake, String name, int best, int held, String how, String odds, List<Component> bonus) {
	}

	private static final class Data {
		boolean open;
		String locked = "";
		int dust;
		final List<Lake> lakes = new ArrayList<>();
		final List<Fish> fish = new ArrayList<>();
	}

	private static Data incoming;
	private static Data data;
	private static String selected = "";

	private float scale = 1;
	private int x;
	private int y;
	/** Un comando alla volta, il server espelle chi ne manda troppi. */
	private boolean waiting;

	private AquariumScreen() {
		super(Component.literal("Aquarium"));
	}

	static void handle(String line) {
		String[] head = line.split(" ", 2);
		String[] p = (head.length > 1 ? head[1] : "").split("\\|", -1);
		if (head[0].equals("begin")) {
			incoming = new Data();
			incoming.open = p[0].equals("1");
			incoming.locked = p[1];
			incoming.dust = Integer.parseInt(p[2]);
			return;
		}
		if (incoming == null) {
			return;
		}
		switch (head[0]) {
			case "lake" -> incoming.lakes.add(new Lake(p[0], PinData.legacy(p[1]), PinData.legacy(p[2])));
			case "fish" -> {
				List<Component> bonus = new ArrayList<>();
				for (int i = 7; i < p.length; i++) {
					bonus.add(PinData.legacy(p[i]));
				}
				incoming.fish.add(new Fish(p[0], p[1], p[2], Integer.parseInt(p[3]), Integer.parseInt(p[4]), p[5], p[6], bonus));
			}
			case "end" -> {
				data = incoming;
				incoming = null;
				Minecraft mc = Minecraft.getInstance();
				if (mc.gui.screen() instanceof AquariumScreen open) {
					open.waiting = false;
				} else if (p[0].equals("1")) {
					choose();
					mc.gui.setScreen(new AquariumScreen());
				}
			}
			default -> CaveQol.LOGGER.warn("Riga aqua sconosciuta: {}", line);
		}
	}

	/** All'apertura: prima un pesce da mettere, poi quello di prima, poi il primo già messo. */
	private static void choose() {
		for (Fish f : data.fish) {
			if (f.held() > f.best()) {
				selected = f.key();
				return;
			}
		}
		if (fish(selected) == null) {
			selected = data.fish.stream().filter(f -> f.best() > 0).findFirst().orElse(data.fish.getFirst()).key();
		}
	}

	private static Fish fish(String key) {
		return data.fish.stream().filter(f -> f.key().equals(key)).findFirst().orElse(null);
	}

	private void layout() {
		scale = Math.min(1f, Math.min((width - 8f) / W, (height - 8f) / H));
		// se c'è posto si ingrandisce: più grandi i pesci, meglio si vedono
		scale = Math.max(scale, Math.min(1.5f, (float) Math.floor(Math.min((width - 8f) / W, (height - 8f) / H) * 4) / 4));
		x = Math.round((width / scale - W) / 2);
		y = Math.round((height / scale - H) / 2);
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private static double time() {
		return (System.currentTimeMillis() % 3_600_000L) / 1000.0;
	}

	/** Angolo in alto a sinistra del pesce (36x36) e verso in cui nuota. */
	private float[] place(int lake, int n) {
		double a = time() * 0.9 + n * 1.3 + lake * 1.7;
		float cell = TW / 4f;
		float cx = x + TX + n * cell + (cell - 36) / 2;
		return new float[] {(float) (cx + 13 * Math.sin(a)), (float) (y + TY + lake * LAYER + 17 + 3 * Math.sin(a * 2)), Math.cos(a) > 0 ? 1 : 0};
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
		Look.box(g, x, y, W, H, BACK, EDGE);
		Look.fill(g, x + 1, y + 17, x + W - 1, y + 18, EDGE);
		long placed = data.fish.stream().filter(f -> f.best() > 0).count();
		Component title = getTitle().copy().withStyle(Look::title).append(Component.literal("  " + placed + "/" + data.fish.size()).withStyle(s -> s.withBold(false).withColor(SUB & 0xFFFFFF)));
		g.centeredText(Look.font(), title, x + W / 2, y + 5, WHITE);
		tank(g);
		String over = hit(mx, my);
		for (int k = 0; k < data.lakes.size(); k++) {
			int n = 0;
			for (Fish f : data.fish) {
				if (f.lake().equals(data.lakes.get(k).key())) {
					float[] at = place(k, n++);
					sprite(g, f.key(), f.best(), at[0], at[1], 2, at[2] > 0);
					if (f.key().equals(selected) || f.key().equals(over)) {
						Look.outline(g, Math.round(at[0]) - 2, Math.round(at[1]) - 2, 40, 40, f.key().equals(selected) ? GOLD : 0x90FFFFFF);
					}
					if (f.held() > f.best()) {
						// uno migliore da mettere
						g.text(Look.font(), "!", Math.round(at[0]) + 34, Math.round(at[1]) - 1, 0xFF55FF55, true);
					}
				}
			}
		}
		// nomi dei laghi sopra ai pesci, così si leggono sempre
		for (int k = 0; k < data.lakes.size(); k++) {
			Lake lake = data.lakes.get(k);
			long n = data.fish.stream().filter(f -> f.lake().equals(lake.key()) && f.best() > 0).count();
			int ly = y + TY + k * LAYER + 4;
			String name = net.minecraft.ChatFormatting.stripFormatting(lake.name().getString());
			g.text(Look.font(), name, x + TX + 4, ly, NAME[Math.min(k, 2)], true);
			g.text(Look.font(), n + "/4", x + TX + 8 + Look.font().width(name), ly, WHITE, true);
			g.text(Look.font(), net.minecraft.ChatFormatting.stripFormatting(lake.reward().getString()), x + TX + TW - 4 - Look.font().width(lake.reward()), ly, n >= 4 ? 0xFF55FF55 : 0xFFB4C4CC, true);
		}
		side(g, mx, my);
		String all = data.dust > 0 ? "Place & Salvage (+" + data.dust + " Dust)" : "Place & Salvage";
		button(g, x + TX, y + H - 24, 170, all, mx, my, anything(), 0xFF34343C);
		button(g, x + W - 10 - 70, y + H - 24, 70, "Done", mx, my, true, 0xFF34343C);
		g.pose().popMatrix();
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	private boolean anything() {
		return data.open && (data.dust > 0 || data.fish.stream().anyMatch(f -> f.held() > f.best()));
	}

	private void button(GuiGraphicsExtractor g, int bx, int by, int w, String text, int mx, int my, boolean on, int color) {
		boolean over = on && in(mx, my, bx, by, w, 16);
		if (Look.classic()) {
			g.fill(bx, by, bx + w, by + 16, on ? over ? lighter(color) : color : 0xFF242429);
			g.outline(bx, by, w, 16, over ? SUB : EDGE);
		} else if (on && (color == 0xFF347A42 || text.equals("Done"))) {
			Look.primary(g, bx, by, w, 16, over);
		} else {
			Look.box(g, bx, by, w, 16, on ? over ? 0xFF3C3C45 : 0xFF2E2E35 : 0xFF242429, over ? SUB : EDGE);
		}
		g.centeredText(Look.font(), text, bx + w / 2, by + 4, on ? WHITE : DIM);
	}

	private static int lighter(int c) {
		return mix(c, WHITE, 0.15f);
	}

	private static int mix(int a, int b, float t) {
		int out = 0xFF000000;
		for (int s = 0; s <= 16; s += 8) {
			int p = a >> s & 255;
			out |= Math.round(p + ((b >> s & 255) - p) * t) << s;
		}
		return out;
	}

	/** Acqua a fasce di 3 pixel, raggi di luce, fondo con alghe e coralli, bolle. */
	private void tank(GuiGraphicsExtractor g) {
		int a = x + TX;
		int top = y + TY;
		for (int k = 0; k < 3; k++) {
			for (int i = 0; i < LAYER; i += 4) {
				Look.fill(g, a, top + k * LAYER + i, a + TW, top + k * LAYER + i + 4, mix(WATER[k], WATER[k + 1], i / (float) LAYER * (k < 2 ? 0.85f : 1f)));
			}
		}
		double t = time();
		for (int i = 0; i < 4; i++) {
			int rx = a + TW * (2 * i + 1) / 8 + (int) (5 * Math.sin(t * 0.7 + i * 2));
			for (int s = 0; s < 124; s += 4) {
				int from = Math.max(a, rx - s / 6);
				Look.fill(g, from, top + s, Math.min(a + TW, from + 9 + s / 16), top + s + 4, 0x0EFFFFFF);
			}
		}
		for (int i = 0; i < TW; i += 2) {
			int wave = (int) Math.round(1.2 * Math.sin(i / 6.0 + t * 2));
			Look.fill(g, a + i, top + 1 + Math.max(-1, wave), a + i + 2, top + 2 + Math.max(-1, wave), 0xFFD2ECF5);
		}
		for (int k = 1; k < 3; k++) {
			for (int i = 0; i < TW; i += 6) {
				Look.fill(g, a + i, top + k * LAYER, a + i + 3, top + k * LAYER + 1, 0x90AAC8D6);
			}
		}
		int bottom = top + TH;
		for (int i = 0; i < TW; i++) {
			int up = 7 + (int) (2 * Math.sin(i / 9.0 + 5));
			Look.fill(g, a + i, bottom - up, a + i + 1, bottom, i * 7 % 5 == 0 ? 0xFF403E54 : 0xFF545268);
		}
		Random r = new Random(5);
		int[] coral = {0xFFE0545C, 0xFFE8A046, 0xFFAA5AD2, 0xFF5096E6};
		for (int i = 0; i < 15; i++) {
			int px = a + 5 + i * 17 + r.nextInt(7) - 3;
			int tall = 10 + r.nextInt(18);
			int color = coral[r.nextInt(4)];
			if (r.nextInt(4) < 2) {
				for (int s = 0; s < tall; s++) {
					int wx = px + (int) Math.round(1.6 * Math.sin(s / 5.0 + t * 1.6 + i));
					Look.fill(g, wx, bottom - 8 - s, wx + 2, bottom - 7 - s, s / 3 % 2 == 0 ? 0xFF3E8C4A : 0xFF5AB05C);
				}
			} else {
				int[] h = {6, 10, 8, 11, 5};
				for (int s = 0; s < 5; s++) {
					Look.fill(g, px - 3 + s * 2, bottom - 8 - h[s], px - 2 + s * 2, bottom - 7, s % 2 == 0 ? color : mix(color, WHITE, 0.35f));
				}
			}
		}
		for (int i = 0; i < 7; i++) {
			int bx = a + 10 + r.nextInt(TW - 20);
			double f = (t * 0.09 + i / 7.0) % 1;
			int by = bottom - 14 - (int) (f * (TH - 22));
			Look.fill(g, bx, by, bx + 2, by + 2, 0x90FFFFFF);
		}
		Look.outline(g, a - 1, top - 1, TW + 2, TH + 2, 0xFF437766);
		Look.outline(g, a - 2, top - 2, TW + 4, TH + 4, 0xFF60AA8E);
		Look.outline(g, a - 3, top - 3, TW + 6, TH + 6, 0xFF355D4E);
	}

	/** quality 0 = ombra */
	private static void sprite(GuiGraphicsExtractor g, String key, int quality, float sx, float sy, float size, boolean flipped) {
		int col = SPRITES.indexOf(key);
		if (col < 0) {
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(sx, sy);
		g.pose().scale(size, size);
		g.blit(RenderPipelines.GUI_TEXTURED, FISH, 0, 0, col * 18, quality * 18 + (flipped ? 90 : 0), 18, 18, 216, 180, quality == 0 ? SHADOW : WHITE);
		g.pose().popMatrix();
	}

	private void side(GuiGraphicsExtractor g, int mx, int my) {
		Fish f = fish(selected);
		if (f == null) {
			return;
		}
		int a = x + SIDE;
		int mid = a + SW / 2;
		Look.fill(g, a, y + 24, a + SW, y + 66, MID);
		sprite(g, f.key(), f.best(), mid - 18, y + 27, 2, false);
		g.centeredText(Look.font(), f.name(), mid, y + 70, f.best() > 0 ? QUALITY_COLOR[f.best() - 1] : f.name().equals("???") ? 0xFFFF5555 : WHITE);
		for (Lake lake : data.lakes) {
			if (lake.key().equals(f.lake())) {
				g.centeredText(Look.font(), lake.name(), mid, y + 81, SUB);
			}
		}
		for (int q = 0; q < 4; q++) {
			int bx = a + 3 + q * 26;
			boolean has = q < f.best();
			Look.fill(g, bx, y + 93, bx + 24, y + 117, MID);
			Look.outline(g, bx, y + 93, 24, 24, has ? QUALITY_COLOR[q] : q == f.held() - 1 && q >= f.best() ? 0xFF55FF55 : EDGE);
			sprite(g, f.key(), has ? q + 1 : 0, bx + 3, y + 96, 1, false);
		}
		int yy = y + 122;
		if (f.best() > 0) {
			g.text(Look.font(), Component.literal("Bonus: ").append(f.bonus().get(f.best() - 1)), a + 2, yy, SUB, true);
			yy += 11;
		}
		if (f.best() < 4) {
			int next = Math.max(f.best(), f.held() - 1);
			g.text(Look.font(), Component.literal(QUALITY[next] + ": ").append(f.bonus().get(next)), a + 2, yy, QUALITY_COLOR[next], true);
		}
		boolean can = f.held() > f.best() && data.open;
		String label = f.held() > f.best() ? "Place " + QUALITY[f.held() - 1] : f.best() == 4 ? "Best quality!" : "None to place";
		if (!data.open) {
			label = "Harbor stage 5";
		}
		button(g, a, y + 146, SW, label, mx, my, can, 0xFF347A42);
		Look.fill(g, a, y + 168, a + SW, y + 169, EDGE);
		g.text(Look.font(), "How to catch it", a + 2, y + 173, GOLD, true);
		yy = y + 184;
		for (var part : Look.font().split((FormattedText) Component.literal(f.how()), SW - 2)) {
			g.text(Look.font(), part, a + 2, yy, 0xFFD7D7DE, true);
			yy += 10;
		}
		g.text(Look.font(), "1 in " + f.odds() + " catches", a + 2, yy, DIM, true);
	}

	/** Il pesce sotto il mouse, "" se nessuno. */
	private String hit(double mx, double my) {
		for (int k = 0; k < data.lakes.size(); k++) {
			int n = 0;
			for (Fish f : data.fish) {
				if (f.lake().equals(data.lakes.get(k).key())) {
					float[] at = place(k, n++);
					if (in(mx, my, Math.round(at[0]) - 2, Math.round(at[1]) - 2, 40, 40)) {
						return f.key();
					}
				}
			}
		}
		return "";
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (data == null) {
			return false;
		}
		double mx = event.x() / scale;
		double my = event.y() / scale;
		if (in(mx, my, x + W - 80, y + H - 24, 70, 16)) {
			click();
			onClose();
			return true;
		}
		Fish f = fish(selected);
		if (f != null && data.open && f.held() > f.best() && in(mx, my, x + SIDE, y + 146, SW, 16)) {
			send("place:" + f.key());
			return true;
		}
		if (anything() && in(mx, my, x + TX, y + H - 24, 170, 16)) {
			send("all");
			return true;
		}
		String over = hit(mx, my);
		if (!over.isEmpty()) {
			selected = over;
			click();
			return true;
		}
		return super.mouseClicked(event, doubled);
	}

	private void send(String what) {
		if (waiting) {
			return;
		}
		waiting = true;
		click();
		minecraft.getConnection().sendCommand("cavepin aqua " + what);
	}

	private static void click() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
