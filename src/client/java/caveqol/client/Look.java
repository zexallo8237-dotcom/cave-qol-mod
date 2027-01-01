package caveqol.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;

import caveqol.client.mixin.FontAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/**
 * Lo stile di tutta la mod (Config.style): Classic, Linear o Ore UI.
 * Le schermate disegnano con i colori di Classic passando da qui: negli altri due stili ogni
 * colore, riquadro, pulsante e carattere diventa quello giusto. In Classic non cambia niente.
 */
public final class Look {
	static final String[] NAMES = {"Classic", "Linear", "Ore UI"};
	static final int CLASSIC = 0;
	static final int LINEAR = 1;
	static final int ORE = 2;

	private static final int BLACK = 0xFF000000;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int VIOLET = 0xFF5E6AD2;
	private static final int LILAC = 0xFF8A94F0;

	private Look() {
	}

	static int style() {
		return Math.clamp(Config.get().style, 0, 2);
	}

	static boolean classic() {
		return style() == CLASSIC;
	}

	static boolean linear() {
		return style() == LINEAR;
	}

	static boolean ore() {
		return style() == ORE;
	}

	// ----------------------------------------------------------------- colori

	/** Colori di Classic e gli stessi in Linear e in Ore UI. */
	private static final int[][] COLORS = {
			{0x1A1A1E, 0x0F1012, 0x313233}, {0x1A1A1F, 0x0F1012, 0x313233}, {0x18181C, 0x0B0C0D, 0x1E1E1F}, {0x16161B, 0x0B0C0D, 0x1E1E1F},
			{0x2E2E35, 0x1D1E22, 0x48494A}, {0x2E2E34, 0x1D1E22, 0x48494A}, {0x2E2E36, 0x1D1E22, 0x48494A}, {0x34343C, 0x222328, 0x48494A},
			{0x3C3C45, 0x2A2B31, 0x5A5B5D}, {0x383C4A, 0x20222C, 0x4F5052}, {0x2C2C33, 0x1D1E22, 0x48494A},
			{0x4E4E58, 0x26272B, 0x000000}, {0x5C5C68, 0x2B2C31, 0x000000}, {0x3A3A44, 0x232428, 0x000000},
			{0x25252B, 0x16171A, 0x3E3F41}, {0x26262C, 0x16171A, 0x3E3F41}, {0x1E1E23, 0x16171A, 0x3E3F41}, {0x1E1E24, 0x16171A, 0x3E3F41}, {0x242429, 0x131417, 0x353637},
			{0x101014, 0x17181B, 0x1E1E1F}, {0x24272C, 0x0A0B0C, 0x1E1E1F}, {0x3A3A42, 0x2A2B30, 0x1E1E1F}, {0x0E0E12, 0x0F1012, 0x313233}, {0x121216, 0x0F1012, 0x313233}, {0x18181B, 0x0F1012, 0x313233},
			{0xA5A5AF, 0x9CA0A8, 0xC6C6C8}, {0xAAAAAA, 0x9CA0A8, 0xC6C6C8}, {0x8C8C96, 0x868A93, 0xB1B2B5}, {0x787882, 0x70747D, 0x9B9CA0}, {0x6E6E78, 0x6B6F78, 0x929398},
			{0x8A8A98, 0x5A5D66, 0xD0D1D4}, {0x2E7D32, 0x5E6AD2, 0x3C8527}, {0x55FF55, 0x4CB782, 0x6CC349}, {0x46DC78, 0x4CB782, 0x6CC349}, {0xFFFF55, 0xF2C94C, 0xFFDA6B}, {0xFF5555, 0xEB5757, 0xFF7272}, {0xFFC83C, 0xF2C94C, 0xFFCB45},
			{0x555555, 0x6B6F78, 0x929398}, {0x55555E, 0x6B6F78, 0x929398}, {0x77777F, 0x80848D, 0x9B9CA0}, {0x4E505A, 0x6B6F78, 0x929398},
			{0x5555FF, 0x7F8BF5, 0x8C9BFF}, {0xAA00AA, 0xC26BE0, 0xD07CF0}, {0x00AAAA, 0x3DB9C4, 0x3CC4C4}, {0x0000AA, 0x6E7BF2, 0x8C9BFF}, {0xAA0000, 0xEB5757, 0xFF7272}, {0x00AA00, 0x4CB782, 0x6CC349}};
	private static final Map<Integer, int[]> MAP = new HashMap<>();

	static {
		for (int[] c : COLORS) {
			MAP.put(c[0], c);
		}
	}

	/** Un colore di Classic nello stile scelto; la trasparenza resta la sua. */
	static int color(int argb) {
		int style = style();
		if (style == CLASSIC) {
			return argb;
		}
		int[] c = MAP.get(argb & 0xFFFFFF);
		return c == null ? argb : argb & 0xFF000000 | c[style];
	}

	/** Segno della cosa scelta: verde, viola chiaro in Linear. */
	static int chosen(int green) {
		return linear() ? LILAC : green;
	}

	/** I colori di Minecraft scritti dentro ai testi che sugli sfondi nuovi si leggono male. */
	private static Style readable(Style style) {
		if (style.getColor() == null) {
			return style;
		}
		int[] c = MAP.get(style.getColor().getValue());
		if (c == null) {
			return style;
		}
		return style.withColor(c[style()]);
	}

	/** Grigi dei bordi e delle linee: negli altri stili diventano una riga sottile o nera. */
	private static boolean neutral(int argb) {
		return switch (argb & 0xFFFFFF) {
			case 0x4E4E58, 0x5C5C68, 0x3A3A44 -> true;
			default -> false;
		};
	}

	/** Bordo acceso solo perché ci passa sopra il mouse. */
	private static boolean hover(int argb) {
		return switch (argb & 0xFFFFFF) {
			case 0xA5A5AF, 0x787882, 0x8A8A98, 0xB4B4BE -> true;
			default -> false;
		};
	}

	private static int mix(int a, int b, float t) {
		int out = a & 0xFF000000;
		for (int s = 0; s <= 16; s += 8) {
			int x = a >> s & 0xFF;
			out |= Math.round(x + ((b >> s & 0xFF) - x) * t) << s;
		}
		return out;
	}

	private static int alpha(int argb, float a) {
		return argb & 0xFFFFFF | Math.round((argb >>> 24) * a) << 24;
	}

	// -------------------------------------------------------------- carattere

	private static final float[] SHARP = {1, 1.5f, 2, 2.5f, 3, 3.5f, 4, 5, 6, 8};
	private static final Font[] SMOOTH = new Font[SHARP.length];
	private static Font plain;
	private static Font base;
	private static float scale;
	private static final Identifier TITLE = Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "title");

	/** Quanto è ingrandita l'interfaccia dove si sta per scrivere: decide quanto è fitto il carattere liscio. */
	static void begin(GuiGraphicsExtractor g) {
		scale = px(g);
	}

	static void begin(float ingrandimento) {
		scale = ingrandimento * Minecraft.getInstance().getWindow().getGuiScale();
	}

	/** Il carattere dello stile: per Linear quello liscio, senza ombra. */
	static Font font() {
		Font game = Minecraft.getInstance().font;
		int style = style();
		if (style == CLASSIC) {
			return game;
		}
		if (base != game) {
			base = game;
			plain = null;
			java.util.Arrays.fill(SMOOTH, null);
		}
		if (style == ORE) {
			if (plain == null) {
				plain = new Styled(((FontAccessor) game).caveqol$provider(), true);
			}
			return plain;
		}
		float want = scale > 0 ? scale : Minecraft.getInstance().getWindow().getGuiScale();
		int best = 0;
		for (int i = 1; i < SHARP.length; i++) {
			if (Math.abs(SHARP[i] - want) < Math.abs(SHARP[best] - want)) {
				best = i;
			}
		}
		if (SMOOTH[best] == null) {
			String name = "_" + Math.round(SHARP[best] * 10);
			FontDescription text = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "smooth" + name));
			FontDescription title = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "smooth_title" + name));
			Font.Provider game2 = ((FontAccessor) game).caveqol$provider();
			SMOOTH[best] = new Styled(new Font.Provider() {
				@Override
				public GlyphSource glyphs(FontDescription font) {
					boolean bold = font instanceof FontDescription.Resource r && r.id().equals(TITLE);
					return game2.glyphs(bold ? title : font.equals(FontDescription.DEFAULT) ? text : font);
				}

				@Override
				public EffectGlyph effect() {
					return game2.effect();
				}
			}, false);
		}
		return SMOOTH[best];
	}

	/** Titoli: grassetto, o il peso più forte del carattere liscio. Da usare con withStyle. */
	static Style title(Style style) {
		return linear() ? style.withFont(new FontDescription.Resource(TITLE)) : style.withBold(true);
	}

	/** Carattere che scrive con i colori dello stile. */
	private static final class Styled extends Font {
		private final boolean shadow;

		Styled(Font.Provider provider, boolean shadow) {
			super(provider);
			this.shadow = shadow;
		}

		@Override
		public PreparedText prepareText(String text, float x, float y, int color, boolean drop, int back) {
			return super.prepareText(text, x, y, color(color), drop && shadow, back);
		}

		@Override
		public PreparedText prepareText(FormattedCharSequence text, float x, float y, int color, boolean drop, boolean empty, int back) {
			return super.prepareText(sink -> text.accept((i, style, c) -> sink.accept(i, readable(style), c)), x, y, color(color), drop && shadow, empty, back);
		}

		private static int color(int argb) {
			return Look.color(argb);
		}
	}

	// ----------------------------------------------------------------- forme

	/** Pixel dello schermo per ogni pixel dell'interfaccia, qui e adesso. */
	private static float px(GuiGraphicsExtractor g) {
		return Math.max(0.5f, Math.abs(g.pose().m00()) * Minecraft.getInstance().getWindow().getGuiScale());
	}

	private static final Map<Integer, Identifier> ROUND = new HashMap<>();

	/** Cerchio bianco di raggio r pixel, pieno (line = 0) o solo il bordo spesso line pixel, con il contorno morbido. */
	private static Identifier disc(int r, int line) {
		return ROUND.computeIfAbsent(r * 100 + line, k -> {
			int n = r * 2;
			NativeImage image = new NativeImage(n, n, true);
			for (int i = 0; i < n; i++) {
				for (int j = 0; j < n; j++) {
					double d = Math.hypot(i + 0.5 - r, j + 0.5 - r);
					double a = Math.clamp(r - d + 0.5, 0, 1) - (line == 0 ? 0 : Math.clamp(r - line - d + 0.5, 0, 1));
					image.setPixel(i, j, (int) Math.round(a * 255) << 24 | 0xFFFFFF);
				}
			}
			Identifier id = Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "look/round_" + r + "_" + line);
			Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "caveqol round " + r + " " + line, image));
			return id;
		});
	}

	/** Rettangolo con gli angoli tondi; line > 0 = solo il bordo, spesso line pixel dello schermo. */
	static void round(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int color, float line) {
		if ((color & 0xFF000000) == 0 || w <= 0 || h <= 0) {
			return;
		}
		float k = px(g);
		int x0 = Math.round(x * k);
		int y0 = Math.round(y * k);
		int x1 = Math.round((x + w) * k);
		int y1 = Math.round((y + h) * k);
		int r = Math.min(Math.round(radius * k), Math.min(x1 - x0, y1 - y0) / 2);
		int t = line <= 0 ? 0 : Math.max(1, Math.round(line * k));
		g.pose().pushMatrix();
		g.pose().scale(1 / k, 1 / k);
		if (t == 0) {
			g.fill(x0 + r, y0, x1 - r, y1, color);
			if (r > 0) {
				g.fill(x0, y0 + r, x0 + r, y1 - r, color);
				g.fill(x1 - r, y0 + r, x1, y1 - r, color);
			}
		} else {
			g.fill(x0 + r, y0, x1 - r, y0 + t, color);
			g.fill(x0 + r, y1 - t, x1 - r, y1, color);
			g.fill(x0, y0 + r, x0 + t, y1 - r, color);
			g.fill(x1 - t, y0 + r, x1, y1 - r, color);
		}
		if (r > 0) {
			Identifier id = disc(r, t);
			g.blit(RenderPipelines.GUI_TEXTURED, id, x0, y0, 0, 0, r, r, r, r, r * 2, r * 2, color);
			g.blit(RenderPipelines.GUI_TEXTURED, id, x1 - r, y0, r, 0, r, r, r, r, r * 2, r * 2, color);
			g.blit(RenderPipelines.GUI_TEXTURED, id, x0, y1 - r, 0, r, r, r, r, r, r * 2, r * 2, color);
			g.blit(RenderPipelines.GUI_TEXTURED, id, x1 - r, y1 - r, r, r, r, r, r, r, r * 2, r * 2, color);
		}
		g.pose().popMatrix();
	}

	/** Come round, disegnato sopra a quello che c'è già. */
	private static void edge(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int color, float line) {
		g.nextStratum();
		round(g, x, y, w, h, radius, color, line);
	}

	/** Pezzo in rilievo di Ore UI: bordo nero, luce in alto e a sinistra, scalino scuro sotto. */
	private static void face(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, int border, int step) {
		int r = x + w - 1;
		int b = y + h - 1 - step;
		g.fill(x, y, x + w, y + h, border);
		g.fill(x + 1, y + 1, r, b, color);
		int light = mix(color, WHITE, 0.2f);
		g.fill(x + 1, y + 1, r, y + 2, light);
		g.fill(x + 1, y + 2, x + 2, b, light);
		int soft = mix(color, WHITE, 0.07f);
		g.fill(x + 2, b - 1, r, b, soft);
		g.fill(r - 1, y + 2, r, b - 1, soft);
		if (step > 0) {
			g.fill(x + 1, b, r, b + step, mix(color, BLACK, 0.4f));
		}
	}

	// ------------------------------------------------- quello che usano le schermate

	/** Come g.fill, con i colori dello stile. Le righe grigie in Linear sono sottili un pixel dello schermo. */
	static void fill(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		if (linear() && neutral(color) && (y1 - y0 == 1) != (x1 - x0 == 1)) {
			float k = px(g);
			int t = Math.max(1, Math.round(k / 3));
			g.pose().pushMatrix();
			g.pose().scale(1 / k, 1 / k);
			boolean flat = y1 - y0 == 1;
			int at = Math.round((flat ? y0 : x0) * k);
			g.fill(flat ? Math.round(x0 * k) : at, flat ? at : Math.round(y0 * k), flat ? Math.round(x1 * k) : at + t, flat ? at + t : Math.round(y1 * k), alpha(WHITE, 0.11f));
			g.pose().popMatrix();
			return;
		}
		g.fill(x0, y0, x1, y1, color(color));
	}

	/** Come g.outline: gli angoli seguono lo stile. */
	static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (linear()) {
			round(g, x, y, w, h, radius(h), neutral(color) ? alpha(WHITE, 0.12f) : hover(color) ? alpha(WHITE, 0.3f) : color(color), neutral(color) || hover(color) ? 0.34f : 0.67f);
		} else {
			g.outline(x, y, w, h, color(color));
		}
	}

	private static float radius(int h) {
		return h > 90 ? 7 : h > 36 ? 5 : h > 11 ? 4 : 2.5f;
	}

	/** Riquadro pieno con il bordo: finestre, schede, pulsanti e caselle, riconosciuti dal colore. */
	static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int edge) {
		switch (style()) {
			case LINEAR -> {
				float r = radius(h);
				round(g, x, y, w, h, r, color(fill), 0);
				boolean plain = neutral(edge) || hover(edge);
				edge(g, x, y, w, h, r, plain ? alpha(WHITE, hover(edge) ? 0.24f : 0.11f) : color(edge), plain ? 0.34f : 0.67f);
			}
			case ORE -> {
				int border = neutral(edge) || hover(edge) ? BLACK : color(edge);
				switch (fill & 0xFFFFFF) {
					case 0x2E2E35, 0x34343C, 0x3C3C45, 0x2C2C33, 0x347A42, 0x46464E -> face(g, x, y, w, h, color(fill), border, h > 11 && h < 26 ? 2 : 0);
					case 0x101014 -> {
						g.outline(x, y, w, h, hover(edge) ? 0xFF8C8D90 : border);
						g.fill(x + 1, y + 1, x + w - 1, y + h - 1, color(fill));
						g.fill(x + 1, y + 1, x + w - 1, y + 3, 0xFF131314);
					}
					default -> {
						// il riempimento può essere trasparente: il bordo non deve vedersi sotto
						g.outline(x, y, w, h, border);
						g.fill(x + 1, y + 1, x + w - 1, y + h - 1, color(fill));
						g.fill(x + 1, y + 1, x + w - 1, y + 2, mix(color(fill), WHITE, hover(edge) ? 0.3f : 0.1f));
					}
				}
			}
			default -> {
				g.fill(x, y, x + w, y + h, fill);
				g.outline(x, y, w, h, edge);
			}
		}
	}

	/** Pulsante normale. */
	static void button(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean over) {
		box(g, x, y, w, h, over ? 0xFF3C3C45 : 0xFF2E2E35, over ? 0xFFA5A5AF : 0xFF4E4E58);
	}

	/** Pulsante principale: viola in Linear, verde in Ore UI. */
	static void primary(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean over) {
		switch (style()) {
			case LINEAR -> {
				round(g, x, y, w, h, radius(h), over ? 0xFF6C78E0 : VIOLET, 0);
				edge(g, x, y, w, h, radius(h), alpha(WHITE, 0.18f), 0.34f);
			}
			case ORE -> face(g, x, y, w, h, over ? 0xFF4A9A33 : 0xFF3C8527, over ? WHITE : BLACK, 2);
			default -> button(g, x, y, w, h, over);
		}
	}

	/** Riga accesa sotto al mouse o scelta. */
	static void row(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (linear()) {
			round(g, x + 1, y, w - 2, h, 3.5f, alpha(WHITE, (color & 0xFFFFFF) == 0x26262C ? 0.05f : 0.09f), 0);
		} else {
			g.fill(x, y, x + w, y + h, color(color));
		}
	}

	/** Barra di avanzamento, che si riempie piano. part da 0 a 1. */
	static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, double part, int back, int color) {
		part = Math.clamp(part, 0, 1);
		line(g, x, y, w, h, Anim.value(x, y, w, part, Anim.fromZero() ? 0 : part, 90), back, color);
	}

	/** La stessa barra, ferma: cursori che seguono il mouse. */
	static void line(GuiGraphicsExtractor g, int x, int y, int w, int h, double part, int back, int color) {
		int filled = (int) Math.round(w * Math.clamp(part, 0, 1));
		switch (style()) {
			case LINEAR -> {
				float t = Math.min(h, 2);
				float top = y + (h - t) / 2;
				round(g, x, top, w, t, t / 2, alpha(WHITE, 0.13f), 0);
				if (filled > 0) {
					g.nextStratum();
					round(g, x, top, Math.max(filled, t), t, t / 2, soft(color), 0);
				}
			}
			case ORE -> {
				g.fill(x - 1, y - 1, x + w + 1, y + h + 1, BLACK);
				g.fill(x, y, x + w, y + h, 0xFF1E1E1F);
				if (filled > 0) {
					int c = (color & 0xFFFFFF) == 0x55FF55 ? 0xFF3C8527 : color(color);
					g.fill(x, y, x + filled, y + h, c);
					g.fill(x, y, x + filled, y + 1, mix(c, WHITE, 0.25f));
				}
			}
			default -> {
				g.fill(x, y, x + w, y + h, back);
				g.fill(x, y, x + filled, y + h, color);
			}
		}
	}

	/** I colori accesi delle sezioni, meno forti in Linear. */
	private static int soft(int color) {
		int c = color(color);
		return c == color ? mix(color, 0xFF8A8FA0, 0.18f) : c;
	}

	/** Interruttore con il lato destro in right e il centro in mid; senza font non c'è la scritta. */
	static void toggle(GuiGraphicsExtractor g, Font font, int right, int mid, boolean on) {
		toggle(g, font, right, mid, on, slid(right, mid, on));
	}

	/** Dove si trova la levetta, da 0 = spento a 1 = acceso. */
	private static float slid(int right, int mid, boolean on) {
		return (float) Anim.value(right, mid, -1, on ? 1 : 0, on ? 1 : 0, 45);
	}

	private static void toggle(GuiGraphicsExtractor g, Font font, int right, int mid, boolean on, float t) {
		switch (style()) {
			case LINEAR -> {
				round(g, right - 18, mid - 5, 18, 10, 5, mix(0xFF2C2E33, VIOLET, t), 0);
				g.nextStratum();
				round(g, right - 16.7f + 8 * t, mid - 3.7f, 7.4f, 7.4f, 3.7f, mix(0xFFA0A4AC, WHITE, t), 0);
			}
			case ORE -> {
				int x = right - 28;
				g.fill(x, mid - 6, right, mid + 6, BLACK);
				g.fill(x + 1, mid - 5, right - 1, mid + 5, on ? 0xFF3C8527 : 0xFF8C8D90);
				g.fill(x + 1, mid - 5, right - 1, mid - 4, on ? 0xFF639D52 : 0xFFB1B2B5);
				if (on) {
					g.fill(x + 7, mid - 3, x + 8, mid + 3, WHITE);
				} else {
					g.fill(right - 10, mid - 3, right - 4, mid + 3, WHITE);
					g.fill(right - 9, mid - 2, right - 5, mid + 2, 0xFF8C8D90);
				}
				face(g, x + Math.round(14 * t), mid - 7, 14, 14, 0xFFD0D1D4, BLACK, 2);
			}
			default -> {
				if (font != null) {
					String text = on ? "On" : "Off";
					g.text(font, text, right - 22 - font.width(text), mid - 4, on ? 0xFF55FF55 : 0xFF787882, true);
				}
				g.fill(right - 18, mid - 5, right, mid + 5, 0xFF2E2E35);
				g.outline(right - 18, mid - 5, 18, 10, 0xFF4E4E58);
				int at = right - 17 + Math.round(8 * t);
				g.fill(at, mid - 4, at + 8, mid + 4, on ? 0xFF55FF55 : 0xFF787882);
			}
		}
	}

	/** Manopola del cursore di Linear e Ore UI. */
	static void knob(GuiGraphicsExtractor g, int x, int mid) {
		if (linear()) {
			round(g, x - 4, mid - 4, 8, 8, 4, WHITE, 0);
		} else {
			face(g, x - 4, mid - 6, 8, 12, 0xFFD0D1D4, BLACK, 2);
		}
	}

	/** Larghezza dell'interruttore di un elenco con righe alte row. */
	static int switchW(int row) {
		return ore() ? row < 16 ? 19 : 28 : 18;
	}

	/** Lo stesso interruttore per un elenco: senza scritta e, se la riga è bassa, più piccolo. */
	static void toggle(GuiGraphicsExtractor g, int right, int ry, int row, boolean on) {
		int mid = ry + row / 2;
		if (ore() && row < 16) {
			// circa due terzi, ma sempre su pixel interi
			float px = px(g);
			float s = Math.max(1, Math.round(px * 2 / 3)) / px;
			g.pose().pushMatrix();
			g.pose().translate(right, ry + row / 2f);
			g.pose().scale(s, s);
			toggle(g, null, 0, 0, on, slid(right, ry, on));
			g.pose().popMatrix();
		} else {
			toggle(g, null, right, mid, on);
		}
	}

	/** Barra di scorrimento larga w. */
	static void scroll(GuiGraphicsExtractor g, int x, int top, int w, int h, int at, int size, boolean hot) {
		if (linear()) {
			round(g, x, at, w, size, w / 2f, alpha(WHITE, hot ? 0.4f : 0.2f), 0);
			return;
		}
		fill(g, x, top, x + w, top + h, ore() ? 0xFF1E1E1F : 0xFF26262C);
		fill(g, x, at, x + w, at + size, ore() ? hot ? WHITE : 0xFFB1B2B5 : hot ? 0xFFA5A5AF : 0xFF787882);
	}

	// -------------------------------------------------------------- finestre

	/** Fascia in alto di una finestra di Ore UI, alta h. */
	static void head(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (ore()) {
			g.fill(x + 1, y + 1, x + w - 1, y + h, 0xFF48494A);
			g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFF6A6C70);
			g.fill(x + 1, y + h - 1, x + w - 1, y + h, 0xFF3A3B3D);
			g.fill(x + 1, y + h, x + w - 1, y + h + 1, BLACK);
		}
	}

	// --------------------------------------------------------------- riquadri

	/** Sfondo dei riquadri, senza la trasparenza. */
	static int panelBack() {
		return color(0xFF0E0E12) & 0xFFFFFF;
	}

	/** Colore del bordo dei riquadri quando non è stato cambiato nelle impostazioni. */
	static int panelLine() {
		return linear() ? 0x3A3B40 : ore() ? 0x000000 : 0x5C5C68;
	}

	/** Titolo di un riquadro: una fascia in Ore UI. */
	static void panelHead(GuiGraphicsExtractor g, int w, int h) {
		if (ore()) {
			int b = Math.min(21, h - 1);
			g.fill(1, 1, w - 1, b, 0xFF48494A);
			g.fill(1, 1, w - 1, 2, 0xFF6A6C70);
			if (h > 22) {
				g.fill(1, b, w - 1, b + 1, BLACK);
			}
		}
	}

	/** Striscia colorata a sinistra. */
	static void accent(GuiGraphicsExtractor g, int top, int h, int color) {
		if (linear()) {
			round(g, 0, top + 6, 1.67f, Math.min(10, h - 10), 0.8f, soft(color), 0);
		} else if (ore()) {
			g.fill(1, Math.max(1, top), 3, h - 1, color);
		} else {
			g.fill(0, top, 2, h, color);
		}
	}

	// ---------------------------------------------------------------- alberi

	/** Nodo di un albero (non in Classic). state come i nomi delle texture: mega_, locked, on, max, off. */
	static void node(GuiGraphicsExtractor g, int cx, int cy, int half, String state) {
		boolean mega = state.startsWith("mega_");
		String s = mega ? state.substring(5) : state;
		boolean locked = s.equals("locked");
		boolean max = s.equals("max");
		boolean off = s.equals("off");
		int x = cx - half;
		int y = cy - half;
		int n = half * 2;
		if (linear()) {
			int c = max ? 0xFFF2C94C : LILAC;
			round(g, x, y, n, n, 8, 0xFF0F1012, 0);
			round(g, x, y, n, n, 8, locked || off ? 0xFF1A1B1E : alpha(max ? 0xFFF2C94C : VIOLET, max ? 0.17f : 0.3f), 0);
			edge(g, x, y, n, n, 8, locked ? alpha(WHITE, 0.14f) : off ? alpha(c, 0.5f) : c, locked ? 0.34f : mega ? 1.34f : 0.67f);
			return;
		}
		int c = max ? 0xFF8A5F12 : locked ? 0xFF353637 : off ? 0xFF48494A : 0xFF3C8527;
		face(g, x, y, n, n, c, BLACK, 3);
		if (max || mega) {
			g.outline(x + 1, y + 1, n - 2, n - 5, max ? 0xFFFFCB45 : locked ? 0xFF6A6C70 : off ? 0xFF8C8D90 : 0xFF8BE06A);
		}
	}

	/** Collegamenti tra i nodi (non in Classic): prima il contorno, poi la linea. */
	static void rail(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, boolean on, boolean border) {
		if (linear()) {
			if (!border) {
				g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, on ? LILAC : 0xFF3A3D44);
			}
			return;
		}
		int r = border ? 4 : 2;
		g.fill(x0 - r, y0 - r, x1 + r, y1 + r, border ? BLACK : on ? 0xFF6CC349 : 0xFF58585A);
	}

	/** Icona bianca di una categoria delle impostazioni, 16 × 16 (textures/look/icons_N, dal più al meno fitto). */
	static void symbol(GuiGraphicsExtractor g, int index, int x, int y, int color) {
		float k = px(g);
		int n = k < 2.5f ? 2 : k < 3.5f ? 3 : 4;
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/look/icons_" + n + ".png"), x, y, index * 16 * n, 0, 16, 16, 16 * n, 16 * n, 7 * 16 * n, 16 * n, color);
	}
}
