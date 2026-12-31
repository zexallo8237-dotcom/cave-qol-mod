package caveqol.client;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;

/**
 * Dialoghi degli NPC (righe "dlg" di dialogues.sk): "&lt;numero&gt; ;; nome ;; testo ;; risposta ;; ..."
 * oppure "off". Il testo si scrive da solo, poi compaiono le risposte: rotella per
 * scegliere, il tasto per accovacciarsi per confermare. Non è una schermata: ci si può muovere.
 */
public final class DialogueBox {
	private static final int WIDTH = 240;
	private static final int PAD = 12;
	private static final int LINE = 11;
	/** Lettere al secondo. */
	private static final double SPEED = 48;
	private static final int EDGE = 0xFF0C0C10;
	private static final int LIGHT = 0xFF8A8A96;
	private static final int STONE = 0xFF5C5C67;
	private static final int DARK = 0xFF3A3A43;
	private static final int INSIDE = 0xF217171D;
	private static final int TEXT = 0xFFF0F0F6;
	private static final int DIM = 0xFFA0A0AA;
	private static final int ACCENT = 0xFFC39BFF;

	private static int id = -1;
	private static Component name = Component.empty();
	private static Component text = Component.empty();
	private static List<Component> answers = List.of();
	private static int selected;
	private static long start;
	private static long opened;
	/** Il testo è stato completato con il tasto. */
	private static boolean full;
	/** Risposta già mandata: si aspetta il server. */
	private static long sent;
	private static int length;
	private static double wheel;
	/** Sinistra, alto, destra, basso. */
	private static int[] area = new int[4];

	private DialogueBox() {
	}

	static void register() {
		// mentre un NPC parla la finestra prende il posto della hotbar e della vita
		for (Identifier part : List.of(VanillaHudElements.HOTBAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.FOOD_BAR,
				VanillaHudElements.AIR_BAR, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.OVERLAY_MESSAGE)) {
			HudElementRegistry.replaceElement(part, vanilla -> (g, delta) -> {
				if (!open()) {
					vanilla.extractRenderState(g, delta);
				}
			});
		}
		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "dialogue"), (g, delta) -> draw(g));
	}

	static void reset() {
		id = -1;
	}

	/** Con un menu aperto il dialogo aspetta. */
	private static boolean open() {
		return id >= 0 && !(Minecraft.getInstance().gui.screen() != null && !(Minecraft.getInstance().gui.screen() instanceof ChatScreen));
	}

	static void handle(String line) {
		if (line.trim().equals("off")) {
			reset();
			return;
		}
		String[] p = line.split(" ;; ", -1);
		if (id < 0) {
			opened = System.nanoTime();
		}
		id = Integer.parseInt(p[0].trim());
		name = PinData.legacy(p[1]);
		text = PinData.legacy(p[2]);
		List<Component> list = new ArrayList<>();
		for (int i = 3; i < p.length; i++) {
			list.add(PinData.legacy(p[i]));
		}
		answers = list;
		selected = 0;
		start = System.nanoTime();
		full = false;
		sent = 0;
		wheel = 0;
		length = Integer.MAX_VALUE;
		// uno Shift premuto prima non conta
		while (Minecraft.getInstance().options.keyShift.consumeClick()) {
		}
	}

	private static double shown() {
		return full ? Double.MAX_VALUE : (System.nanoTime() - start) / 1e9 * SPEED;
	}

	private static boolean written() {
		return shown() >= length;
	}

	/** Ogni tick: il tasto completa il testo, poi conferma. */
	static void tick(Minecraft mc) {
		if (!open()) {
			return;
		}
		boolean press = false;
		while (mc.options.keyShift.consumeClick()) {
			press = true;
		}
		if (!press || mc.gui.screen() != null || mc.getConnection() == null) {
			return;
		}
		if (!written()) {
			full = true;
		} else if (sent == 0 || System.nanoTime() - sent > 1_000_000_000L) {
			sent = System.nanoTime();
			mc.getConnection().sendCommand("cavepin talk " + id + ":" + (answers.isEmpty() ? 0 : selected + 1));
		}
	}

	/** La rotella sceglie la risposta invece di cambiare casella. */
	public static boolean scroll(double amount) {
		Minecraft mc = Minecraft.getInstance();
		if (!open() || mc.gui.screen() != null || answers.isEmpty()) {
			return false;
		}
		if (written()) {
			wheel = wheel * amount < 0 ? amount : wheel + amount;
			int steps = (int) wheel;
			wheel -= steps;
			if (steps != 0) {
				selected = Math.floorMod(selected - steps, answers.size());
				mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.7f, 0.12f));
			}
		}
		return true;
	}

	/** Posto della finestra e delle risposte: i riquadri che ci finiscono sotto spariscono finché è aperta (Dock). */
	static boolean covers(float x, float y, float w, float h) {
		return open() && area[2] > 0 && x < area[2] && x + w > area[0] && y < area[3] && y + h > area[1];
	}

	private static void draw(GuiGraphicsExtractor g) {
		if (!open()) {
			area = new int[4];
			return;
		}
		Look.begin(1);
		Font font = Look.font();
		int width = Math.min(WIDTH, g.guiWidth() - 8);
		List<FormattedCharSequence> lines = font.split(text, width - PAD * 2);
		int total = 0;
		for (FormattedCharSequence l : lines) {
			total += count(l);
		}
		length = total;
		int height = 29 + Math.max(3, lines.size()) * LINE;
		int wide = 0;
		for (Component a : answers) {
			wide = Math.max(wide, font.width(a) + 18);
		}
		// le risposte stanno a destra; su uno schermo stretto la finestra si sposta, o vanno sopra
		int x = (g.guiWidth() - width) / 2;
		boolean above = false;
		if (wide > 0 && x + width + 12 + wide > g.guiWidth() - 4) {
			x = g.guiWidth() - 4 - wide - 12 - width;
			above = x < 4;
			if (above) {
				x = (g.guiWidth() - width) / 2;
			}
		}
		int foot = g.guiHeight() - 30 - height;
		int stack = answers.size() * 19;
		area = new int[] {x - 8, foot - 12 - (above ? stack : 0), above || wide == 0 ? x + width + 4 : x + width + 12 + wide + 4, Math.max(foot + height, above ? 0 : foot + stack) + 20};
		// entra salendo di poco
		double in = Math.clamp((System.nanoTime() - opened) / 160_000_000.0, 0, 1);
		int y = foot + (int) Math.round((1 - in) * (1 - in) * 14);
		g.nextStratum();
		frame(g, x, y, width, height, 0);
		int tag = font.width(name) + 20;
		g.nextStratum();
		frame(g, x + PAD, y - 11, tag, 18, 0);
		g.text(font, name, x + PAD + 10, y - 6, 0xFFFFFFFF);
		double left = shown();
		for (int i = 0; i < lines.size() && left > 0; i++) {
			FormattedCharSequence l = lines.get(i);
			int n = count(l);
			g.text(font, left >= n ? l : cut(l, (int) left), x + PAD, y + 16 + i * LINE, TEXT);
			left -= n;
		}
		boolean done = written();
		if (done && !answers.isEmpty()) {
			for (int i = 0; i < answers.size(); i++) {
				Component a = answers.get(i);
				int w = font.width(a) + 18;
				int ax = above ? x + width - w : x + width + 12;
				int ay = above ? y - 14 - (answers.size() - i) * 19 : y - 1 + i * 19;
				boolean on = i == selected;
				frame(g, ax, ay, w, 17, on ? ACCENT : 0);
				g.text(font, a, ax + 9, ay + 5, on ? TEXT : DIM);
				if (on) {
					for (int j = 0; j < 7; j++) {
						Look.fill(g, ax - 7, ay + 5 + j, ax - 7 + 4 - Math.abs(3 - j), ay + 6 + j, Look.linear() ? 0xFF8A94F0 : Look.ore() ? 0xFFFFFFFF : ACCENT);
					}
				}
			}
		}
		hint(g, font, x + width / 2, y + height + 5, done);
	}

	private static void hint(GuiGraphicsExtractor g, Font font, int middle, int y, boolean done) {
		Component key = Minecraft.getInstance().options.keyShift.getTranslatedKeyMessage();
		String act = !done ? "Skip" : answers.isEmpty() ? "Continue" : "Confirm";
		boolean choose = done && answers.size() > 1;
		int k = font.width(key) + 8;
		int w = k + 4 + font.width(act) + (choose ? 14 + 9 + 4 + font.width("Choose") : 0);
		int x = middle - w / 2;
		Look.fill(g, x - 6, y - 2, x + w + 6, y + 14, 0x99000000);
		Look.fill(g, x, y, x + k, y + 12, EDGE);
		Look.fill(g, x + 1, y + 1, x + k - 1, y + 10, 0xFF5A5A66);
		Look.fill(g, x + 1, y + 1, x + k - 1, y + 2, 0xFF8E8E9A);
		Look.fill(g, x + 1, y + 10, x + k - 1, y + 11, 0xFF33333B);
		g.text(font, key, x + 4, y + 2, 0xFFFFFFFF);
		x += k + 4;
		g.text(font, act, x, y + 2, 0xFFFFFFFF);
		if (choose) {
			x += font.width(act) + 14;
			// la rotella del mouse
			Look.fill(g, x + 1, y, x + 8, y + 12, EDGE);
			Look.fill(g, x, y + 1, x + 9, y + 11, EDGE);
			Look.fill(g, x + 1, y + 1, x + 8, y + 11, 0xFFD8D8E0);
			Look.fill(g, x + 1, y + 5, x + 8, y + 6, 0xFF8A8A94);
			Look.fill(g, x + 4, y + 1, x + 5, y + 6, EDGE);
			Look.fill(g, x + 4, y + 2, x + 5, y + 5, 0xFFFFAA00);
			g.text(font, "Choose", x + 13, y + 2, 0xFFFFFFFF);
		}
	}

	/** Cornice di pietra. hot = colore del bordo di quella scelta, 0 = pietra. */
	private static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int hot) {
		if (!Look.classic()) {
			Look.box(g, x, y, w, h, h == 18 ? 0xFF2E2E35 : 0xFF1A1A1E, hot != 0 ? Look.linear() ? 0xFF8A94F0 : 0xFFFFFFFF : 0xFF4E4E58);
			return;
		}
		int r = x + w;
		int b = y + h;
		// contorno con gli angoli tagliati
		Look.fill(g, x + 1, y, r - 1, y + 1, EDGE);
		Look.fill(g, x + 1, b - 1, r - 1, b, EDGE);
		Look.fill(g, x, y + 1, x + 1, b - 1, EDGE);
		Look.fill(g, r - 1, y + 1, r, b - 1, EDGE);
		// pietra: luce in alto e a sinistra, ombra in basso e a destra
		int light = hot != 0 ? hot : LIGHT;
		int dark = hot != 0 ? hot : DARK;
		Look.fill(g, x + 1, y + 1, r - 1, y + 2, light);
		Look.fill(g, x + 1, y + 2, x + 2, b - 1, light);
		Look.fill(g, x + 2, b - 2, r - 1, b - 1, dark);
		Look.fill(g, r - 2, y + 2, r - 1, b - 2, dark);
		Look.fill(g, x + 2, y + 2, r - 2, y + 3, STONE);
		Look.fill(g, x + 2, b - 3, r - 2, b - 2, STONE);
		Look.fill(g, x + 2, y + 3, x + 3, b - 3, STONE);
		Look.fill(g, r - 3, y + 3, r - 2, b - 3, STONE);
		Look.fill(g, x + 3, y + 3, r - 3, y + 4, EDGE);
		Look.fill(g, x + 3, b - 4, r - 3, b - 3, EDGE);
		Look.fill(g, x + 3, y + 4, x + 4, b - 4, EDGE);
		Look.fill(g, r - 4, y + 4, r - 3, b - 4, EDGE);
		Look.fill(g, x + 4, y + 4, r - 4, b - 4, INSIDE);
	}

	private static int count(FormattedCharSequence line) {
		int[] n = {0};
		line.accept((i, style, c) -> {
			n[0]++;
			return true;
		});
		return n[0];
	}

	private static FormattedCharSequence cut(FormattedCharSequence line, int max) {
		return sink -> {
			int[] n = {0};
			line.accept((i, style, c) -> n[0]++ < max && sink.accept(i, style, c));
			return true;
		};
	}
}
