package caveqol.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/**
 * Vita ed esperienza al posto di cuori e barra vanilla: otto barre o otto sfere (scelte
 * dall'utente, 27/12/2026). Le texture delle sfere le scrive tools/health_export.py: tre caselle
 * da 96 (vuota, piena, superficie) con il centro della sfera in mezzo, e in <nome>_flow.png i 32
 * fotogrammi del liquido che si muove (caselle da 60, 8 x 4). Qui si taglia il liquido
 * alla sua altezza, una colonna alla volta, così la superficie si muove.
 * I disegni di riferimento sono in tools/health_final.py e health_bars2.py.
 */
final class HealthHud {
	static final String[] MODES = {"Hearts", "Bar", "Orbs"};
	static final String[] BARS = {"Two Bars", "Panel", "Thin Lines", "Minecraft", "Tall Panel", "Stacked Lines", "Diamond", "Stacked Minecraft"};
	static final String[] ORBS = {"Glass", "Gold Ring", "Glow", "Bubbles", "Health Ring", "Carved Stone", "Geode", "Kraken"};
	static final String[] EXP = {"Orb", "Minecraft"};
	private static final String[] FILES = {"glass", "gold", "glow", "bubbles", "ring", "stone", "geode", "kraken"};
	private static final int[] RADIUS = {28, 26, 26, 27, 24, 27, 23, 26};
	/** Distanza del centro dagli oggetti e dal fondo dello schermo. */
	private static final int[] SIDE = {36, 36, 36, 36, 36, 39, 37, 38};
	private static final int[] UP = {32, 32, 32, 32, 32, 33, 32, 34};
	/** Quanto sale ogni barra sopra al fondo dello schermo, testo compreso: sotto ci vanno le bolle d'aria. */
	private static final int[] TOP = {34, 40, 39, 41, 51, 41, 43, 44};
	private static final int CELL = 96;
	private static final int FLOW = 60;
	private static final int FRAMES = 32;
	/** Durata di un fotogramma del liquido: un giro dura circa 5 secondi. */
	private static final int FRAME_MS = 150;
	/** Bolle che salgono nel liquido, per stile. */
	private static final int[] BUBBLES = {0, 0, 0, 13, 0, 0, 6, 0};
	private static final int[] RED = {0x3A0508, 0x6E0A10, 0xA8141A, 0xD8262A, 0xFF5A4A, 0xFFA08C};
	private static final int[] GREEN = {0x10260A, 0x23500F, 0x3C8A1A, 0x5CC22A, 0x96F04A, 0xD8FFA0};
	private static final int WHITE = 0xFFFFFFFF;
	private static final int BLACK = 0xFF0C0C0E;
	private static final int PANEL = 0xC8141418;
	private static final int EDGE = 0xFF4E4E58;
	private static final Identifier HEART = Identifier.withDefaultNamespace("hud/heart/full");
	private static final Identifier HEART_BACK = Identifier.withDefaultNamespace("hud/heart/container");
	private static final Identifier XP = Identifier.withDefaultNamespace("hud/experience_bar_progress");
	private static final Identifier XP_BACK = Identifier.withDefaultNamespace("hud/experience_bar_background");
	private static final Identifier RED_XP = texture("xp_fg");
	private static final Identifier RED_XP_BACK = texture("xp_bg");

	/** Valori mostrati: seguono quelli veri in un attimo, invece di saltare. */
	private static float health = -1;
	private static float exp = -1;
	private static long drawn;

	private HealthHud() {
	}

	private static Identifier texture(String name) {
		return Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/health/" + name + ".png");
	}

	static void register() {
		HudElementRegistry.replaceElement(VanillaHudElements.HEALTH_BAR, vanilla -> (g, delta) -> {
			if (mode() == 0) {
				vanilla.extractRenderState(g, delta);
			}
		});
		HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, vanilla -> (g, delta) -> {
			if (!ownExp()) {
				vanilla.extractRenderState(g, delta);
			}
			draw(g);
		});
		HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, vanilla -> (g, delta) -> {
			if (!ownExp()) {
				vanilla.extractRenderState(g, delta);
			}
		});
		// le bolle d'aria stanno sempre sopra alla barra
		HudElementRegistry.replaceElement(VanillaHudElements.AIR_BAR, vanilla -> (g, delta) -> {
			int up = mode() == 1 ? Math.max(0, TOP[bar()] - 39) : 0;
			g.pose().pushMatrix();
			g.pose().translate(0, -up);
			vanilla.extractRenderState(g, delta);
			g.pose().popMatrix();
		});
		// l'ultima riga della chat non deve coprire la barra o la sfera; aperta la disegna la sua schermata
		HudElementRegistry.replaceElement(VanillaHudElements.CHAT, vanilla -> (g, delta) -> {
			int mode = mode();
			int up = mode == 2 ? 26 : mode == 1 ? Math.max(0, TOP[bar()] - 38) : 0;
			g.pose().pushMatrix();
			g.pose().translate(0, -up);
			vanilla.extractRenderState(g, delta);
			g.pose().popMatrix();
		});
	}

	private static int bar() {
		return Math.clamp(Config.get().healthBar, 0, BARS.length - 1);
	}

	private static int orb() {
		return Math.clamp(Config.get().healthOrb, 0, ORBS.length - 1);
	}

	/** 0 = cuori: anche in creativa, da spettatori e negli altri server. */
	private static int mode() {
		Minecraft mc = Minecraft.getInstance();
		if (!CaveQol.onCaveServer() || mc.player == null || mc.gameMode == null || !mc.gameMode.canHurtPlayer()) {
			return 0;
		}
		return Math.clamp(Config.get().healthMode, 0, 2);
	}

	private static boolean ownExp() {
		int mode = mode();
		return mode == 1 || mode == 2 && Config.get().orbExp == 0;
	}

	private static void draw(GuiGraphicsExtractor g) {
		int mode = mode();
		if (mode == 0) {
			health = -1;
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		Player player = mc.player;
		float max = Math.max(1, player.getMaxHealth());
		float now = Math.clamp(player.getHealth() / max, 0, 1);
		long time = System.currentTimeMillis();
		float ease = health < 0 ? 1 : 1 - (float) Math.exp(-Math.min(200, time - drawn) / 90.0);
		drawn = time;
		health += (now - health) * ease;
		// salendo di livello la barra riparte da capo, senza tornare indietro piano
		exp = exp < 0 || player.experienceProgress < exp - 0.3f ? player.experienceProgress : exp + (player.experienceProgress - exp) * ease;
		int x = g.guiWidth() / 2 - 91;
		int bottom = g.guiHeight();
		String life = number(player.getHealth()) + "/" + number(max);
		String level = String.valueOf(player.experienceLevel);
		g.nextStratum();
		if (mode == 1) {
			bar(g, mc.font, bar(), x, bottom - 24, health, exp, life, level);
			return;
		}
		// la mano secondaria sta tra la sfera e gli oggetti
		int off = player.getOffhandItem().isEmpty() ? 0 : 29;
		boolean left = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
		int o = orb();
		orb(g, mc.font, o, x - SIDE[o] - (left ? off : 0), bottom - UP[o], true, health, life);
		if (ownExp()) {
			orb(g, mc.font, o, x + 182 + SIDE[o] + (left ? 0 : off), bottom - UP[o], false, exp, level);
		}
	}

	private static String number(float v) {
		float r = Math.round(v * 10) / 10f;
		return r == (int) r ? String.valueOf((int) r) : String.valueOf(r);
	}

	/** Esempio nelle impostazioni, grande al massimo quanto lo spazio che c'è. */
	static void example(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h) {
		int mode = Config.get().healthMode;
		float t = (System.currentTimeMillis() % 6000) / 6000f;
		float k = 0.55f + 0.4f * (float) Math.sin(t * Math.PI * 2);
		String life = number(Math.round(k * 40) / 2f) + "/20";
		int need = mode == 2 ? 182 + 2 * 84 : 190;
		float s = Math.min(1, Math.min((float) w / need, h / 84f));
		g.pose().pushMatrix();
		g.pose().translate(x + w / 2f, y + h - 2);
		g.pose().scale(s, s);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("hud/hotbar"), -91, -22, 182, 22);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("hud/hotbar_selection"), -92, -23, 24, 23);
		g.nextStratum();
		boolean own = mode == 1 || mode == 2 && Config.get().orbExp == 0;
		if (!own) {
			g.blitSprite(RenderPipelines.GUI_TEXTURED, XP_BACK, -91, -29, 182, 5);
			g.blitSprite(RenderPipelines.GUI_TEXTURED, XP, 182, 5, 0, 0, -91, -29, 104, 5);
			g.centeredText(font, "62", 0, -35, 0xFF80FF20);
		}
		if (mode == 0) {
			for (int i = 0; i < 10; i++) {
				g.blitSprite(RenderPipelines.GUI_TEXTURED, HEART_BACK, -91 + i * 8, -39, 9, 9);
				if (i < Math.round(k * 10)) {
					g.blitSprite(RenderPipelines.GUI_TEXTURED, HEART, -91 + i * 8, -39, 9, 9);
				}
			}
		} else if (mode == 1) {
			bar(g, font, bar(), -91, -24, k, 0.57f, life, "62");
		} else {
			int o = orb();
			orb(g, font, o, -91 - SIDE[o], -UP[o], true, k, life);
			if (own) {
				orb(g, font, o, 91 + SIDE[o], -UP[o], false, 0.57f, "62");
			}
		}
		g.pose().popMatrix();
	}

	// ----------------------------------------------------------------- sfere

	private static void orb(GuiGraphicsExtractor g, Font font, int style, int cx, int cy, boolean life, float k, String text) {
		Identifier file = texture(FILES[style] + (life ? "_red" : "_green"));
		int x = cx - CELL / 2;
		int y = cy - CELL / 2;
		cell(g, file, x, y, 0, 0, 0, CELL, CELL);
		int r = RADIUS[style];
		if (style == 4) {
			arc(g, cx, cy, k, 0xFF000000 | (life ? RED : GREEN)[4]);
		}
		if (k > 0.001f) {
			double time = System.currentTimeMillis() % 1_000_000 / 1000.0;
			float top = CELL / 2f + r - 2 * r * k;
			Identifier flow = texture(FILES[style] + (life ? "_red_flow" : "_green_flow"));
			// le due sfere non vanno a tempo
			int frame = (int) ((System.currentTimeMillis() / FRAME_MS + (life ? 0 : 13)) % FRAMES);
			g.nextStratum();
			for (int i = CELL / 2 - r - 1; i <= CELL / 2 + r + 1; i++) {
				double wave = k > 0.995f ? -3 : 1.2 * Math.sin(i * 0.27 + time * 2.1) + 0.6 * Math.sin(i * 0.63 - time * 3.2);
				int from = Math.clamp((int) Math.round(top + wave), 0, CELL - 1);
				int edge = (CELL - FLOW) / 2;
				int v = Math.max(0, from - edge);
				if (i >= edge && i < CELL - edge && v < FLOW) {
					g.blit(RenderPipelines.GUI_TEXTURED, flow, x + i, y + edge + v, frame % 8 * FLOW + i - edge, frame / 8 * FLOW + v, 1, FLOW - v, FLOW * 8, FLOW * 4);
				}
				if (k <= 0.995f) {
					cell(g, file, x + i, y + from, 2, i, from, 1, 1);
				}
			}
			bubbles(g, cx, cy, r, BUBBLES[style], top - CELL / 2f, time, (life ? style == 6 ? 0xFFF0A0 : RED[5] : GREEN[5]), life ? 0 : 5);
		}
		g.nextStratum();
		g.text(font, text, cx - font.width(text) / 2, cy - 4, WHITE, true);
	}

	/** Bolle che salgono ondeggiando e spariscono in superficie; top = superficie, contata dal centro. */
	private static void bubbles(GuiGraphicsExtractor g, int cx, int cy, int r, int count, float top, double time, int color, int seed) {
		if (count == 0) {
			return;
		}
		g.nextStratum();
		for (int i = 0; i < count; i++) {
			double a = (i + seed) * 0.618034;
			double b = (i + seed) * 0.754878;
			double life = (time / (3.4 + 2.6 * (b % 1)) + a) % 1;
			double px = (((i + seed) * 0.569840) % 1 * 2 - 1) * (r - 6) + 1.4 * Math.sin(time * 2 + i * 1.7);
			double low = Math.sqrt(Math.max(0, (r - 3) * (r - 3) - px * px));
			double py = low - (low - top) * life;
			// sopra alla superficie o fuori dal vetro non si vede
			if (py < top + 2 || px * px + py * py > (r - 3) * (r - 3)) {
				continue;
			}
			int alpha = (int) (230 * Math.min(1, Math.min(life * 6, (1 - life) * 6)));
			int x = cx + (int) Math.floor(px);
			int y = cy + (int) Math.floor(py);
			g.fill(x, y, x + 1, y + 1, alpha << 24 | color);
			if (i % 3 != 0) {
				g.fill(x + 1, y, x + 2, y + 1, alpha * 2 / 3 << 24 | color);
				g.fill(x, y + 1, x + 1, y + 2, alpha * 2 / 3 << 24 | color);
				g.fill(x + 1, y + 1, x + 2, y + 2, alpha / 3 << 24 | color);
			}
		}
	}

	private static void cell(GuiGraphicsExtractor g, Identifier file, int x, int y, int cell, int u, int v, int w, int h) {
		g.blit(RenderPipelines.GUI_TEXTURED, file, x, y, cell * CELL + u, v, w, h, CELL * 3, CELL);
	}

	/** Anello acceso in senso orario, dall'alto, per la parte k. */
	private static void arc(GuiGraphicsExtractor g, int cx, int cy, float k, int color) {
		for (int j = -29; j <= 29; j++) {
			int from = 99;
			for (int i = -29; i <= 30; i++) {
				double d = Math.sqrt(i * i + j * j);
				double a = Math.atan2(i, -j) / (Math.PI * 2);
				boolean on = d > 25.35 && d <= 28.35 && (a < 0 ? a + 1 : a) <= k;
				if (on && from == 99) {
					from = i;
				} else if (!on && from != 99) {
					g.fill(cx + from, cy + j, cx + i, cy + j + 1, color);
					from = 99;
				}
			}
		}
	}

	// ----------------------------------------------------------------- barre

	/** Barra con la luce in alto e il bordo chiaro dove finisce. */
	private static void fill(GuiGraphicsExtractor g, int x, int y, int w, int h, int[] ramp, float k, boolean fromRight) {
		g.fill(x, y, x + w, y + h, 0xFF000000 | ramp[0]);
		int n = Math.round(w * k);
		if (n <= 0) {
			return;
		}
		int at = fromRight ? x + w - n : x;
		int[] shade = {4, 3, 3, 2, 2, 1};
		for (int j = 0; j < h; j++) {
			g.fill(at, y + j, at + n, y + j + 1, 0xFF000000 | ramp[shade[Math.min(5, j * 6 / h)]]);
		}
		if (n < w) {
			int e = fromRight ? at : at + n - 1;
			g.fill(e, y, e + 1, y + h, 0xFF000000 | ramp[5]);
		}
	}

	/** y = 24 pixel sopra al fondo, come Y0 nei disegni. */
	private static void bar(GuiGraphicsExtractor g, Font font, int style, int x, int y, float life, float exp, String text, String level) {
		int red = 0xFF000000 | RED[4];
		int green = 0xFF000000 | GREEN[4];
		int lw = font.width(level);
		switch (style) {
			case 0 -> {
				g.fill(x, y - 10, x + 90, y - 1, BLACK);
				g.fill(x + 92, y - 10, x + 182, y - 1, BLACK);
				fill(g, x + 1, y - 9, 88, 7, RED, life, false);
				fill(g, x + 93, y - 9, 88, 7, GREEN, exp, false);
				g.nextStratum();
				g.centeredText(font, text, x + 45, y - 10, WHITE);
				g.centeredText(font, "Lv " + level, x + 137, y - 10, WHITE);
			}
			case 1 -> {
				panel(g, x, y - 16, 14);
				g.fill(x + 180, y - 16, x + 182, y - 2, 0xFF000000 | GREEN[3]);
				g.fill(x + 91, y - 13, x + 92, y - 5, EDGE);
				int tw = font.width(text);
				fill(g, x + 10 + tw, y - 11, 76 - tw, 4, RED, life, false);
				fill(g, x + 96, y - 11, 76 - lw, 4, GREEN, exp, false);
				g.text(font, text, x + 6, y - 13, WHITE, true);
				g.text(font, level, x + 177 - lw, y - 13, green, true);
			}
			case 2 -> {
				g.fill(x, y - 5, x + 90, y - 1, BLACK);
				g.fill(x + 92, y - 5, x + 182, y - 1, BLACK);
				fill(g, x + 1, y - 4, 88, 2, RED, life, false);
				fill(g, x + 93, y - 4, 88, 2, GREEN, exp, true);
				g.text(font, text, x, y - 15, red, true);
				g.text(font, "Lv " + level, x + 182 - font.width("Lv " + level), y - 15, green, true);
			}
			case 3 -> {
				vanilla(g, x, y - 6, 90, life, true);
				vanilla(g, x + 92, y - 6, 90, exp, false);
				g.blitSprite(RenderPipelines.GUI_TEXTURED, HEART_BACK, x, y - 17, 9, 9);
				g.blitSprite(RenderPipelines.GUI_TEXTURED, HEART, x, y - 17, 9, 9);
				g.text(font, text, x + 11, y - 17, WHITE, true);
				g.text(font, level, x + 182 - lw, y - 17, 0xFF80FF20, true);
			}
			case 4 -> {
				panel(g, x, y - 27, 26);
				g.fill(x, y - 14, x + 2, y - 1, 0xFF000000 | GREEN[3]);
				int from = Math.max(48, 12 + Math.max(font.width(text), font.width("Lv " + level)));
				fill(g, x + from, y - 22, 176 - from, 5, RED, life, false);
				fill(g, x + from, y - 10, 176 - from, 5, GREEN, exp, false);
				g.text(font, text, x + 6, y - 24, WHITE, true);
				g.text(font, "Lv " + level, x + 6, y - 12, green, true);
			}
			case 5 -> {
				g.fill(x, y - 8, x + 182, y - 1, BLACK);
				fill(g, x + 1, y - 7, 180, 2, RED, life, false);
				fill(g, x + 1, y - 4, 180, 2, GREEN, exp, false);
				g.text(font, text, x, y - 17, red, true);
				g.text(font, level, x + 182 - lw, y - 17, green, true);
			}
			case 6 -> {
				g.fill(x, y - 9, x + 182, y - 1, BLACK);
				fill(g, x + 1, y - 8, 77, 6, RED, life, true);
				fill(g, x + 104, y - 8, 77, 6, GREEN, exp, false);
				g.nextStratum();
				for (int j = -9; j <= 9; j++) {
					diamond(g, x + 91, y - 6 + j, j, 9f, BLACK);
					diamond(g, x + 91, y - 6 + j, j, 8.2f, j < 0 ? 0xFFA2A8B8 : 0xFF666A78);
					diamond(g, x + 91, y - 6 + j, j, 7f, 0xFF1C1C22);
				}
				g.nextStratum();
				g.text(font, level, x + 92 - lw / 2 - lw % 2, y - 10, green, true);
				g.text(font, text, x, y - 19, red, true);
			}
			default -> {
				vanilla(g, x, y - 11, 182, life, true);
				vanilla(g, x, y - 5, 182, exp, false);
				g.text(font, text, x, y - 20, red, true);
				g.text(font, level, x + 182 - lw, y - 20, 0xFF80FF20, true);
			}
		}
	}

	private static void diamond(GuiGraphicsExtractor g, int cx, int y, int j, float size, int color) {
		int half = (int) Math.floor((size - Math.abs(j)) / 0.64f);
		if (size >= Math.abs(j)) {
			g.fill(cx - half, y, cx + half + 1, y + 1, color);
		}
	}

	private static void panel(GuiGraphicsExtractor g, int x, int y, int h) {
		g.fill(x, y, x + 182, y + h, PANEL);
		g.outline(x, y, 182, h, EDGE);
		g.nextStratum();
		g.fill(x, y, x + 2, y + (h == 26 ? 13 : h), 0xFF000000 | RED[3]);
	}

	/** La barra dell'esperienza di Minecraft, larga w; rossa per la vita. */
	private static void vanilla(GuiGraphicsExtractor g, int x, int y, int w, float k, boolean life) {
		int n = Math.round(w * k);
		if (life) {
			g.blit(RenderPipelines.GUI_TEXTURED, RED_XP_BACK, x, y, 0, 0, w, 5, 182, 5);
			if (n > 0) {
				g.blit(RenderPipelines.GUI_TEXTURED, RED_XP, x, y, 0, 0, n, 5, 182, 5);
			}
		} else {
			g.blitSprite(RenderPipelines.GUI_TEXTURED, XP_BACK, 182, 5, 0, 0, x, y, w, 5);
			if (n > 0) {
				g.blitSprite(RenderPipelines.GUI_TEXTURED, XP, 182, 5, 0, 0, x, y, n, 5);
			}
		}
	}
}
