package caveqol.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.joml.Matrix3x2f;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Animazioni di due riquadri che si uniscono (Dock). Tutto è disegnato nelle
 * misure del riquadro fermo: (0, 0) è il suo angolo in alto a sinistra.
 */
final class MergeAnim {
	/** Config.mergeAnimation */
	static final String[] NAMES = {"Slot", "Magnet", "Drop", "Zipper", "Pixels", "Bounce", "Lightning", "None"};
	/** Durata in millisecondi. */
	private static final int[] TIMES = {280, 320, 480, 750, 800, 850, 420, 1};
	private static final int SLOT = 0;
	private static final int MAGNET = 1;
	private static final int DROP = 2;
	private static final int ZIPPER = 3;
	private static final int PIXELS = 4;
	private static final int BOUNCE = 5;
	private static final int LIGHTNING = 6;
	private static final int ZIP_GAP = 11;
	private static final float ZIP_SLOPE = 0.16f;

	/** Posto sullo schermo: angolo, scala e misure senza la scala. */
	record Geo(float x, float y, float s, int w, int h) {
	}

	/** Riquadri fermi. */
	final List<Panel> target;
	/** Riquadri trascinati. */
	final List<Panel> moving;
	/** Posto in cui entrano: 0 = sopra a tutti. */
	final int index;
	/** Colonna in cui entrano; se side è vero, index è il posto di una colonna nuova. */
	int col;
	boolean side;
	/** Una colonna sola sotto o sopra a un'altra: valgono le animazioni di questa classe, altrimenti Dock.join. */
	boolean flat = true;
	Dock.Group tg;
	Dock.Group dg;
	Dock.Group mg;
	Geo t;
	Geo d;
	Geo m;
	/** Quanto è vicino, da 0 a 1. */
	float pre;
	/** Quanto si è unito, da 0 a 1. */
	float p;
	/** È nel punto in cui si unisce. */
	boolean in;
	/** Lasciato: la config è già cambiata, l'animazione finisce da sola. */
	boolean released;
	/** Da quando l'unione è completa (ms), 0 = non ancora. */
	private long doneAt;

	MergeAnim(List<Panel> target, List<Panel> moving, int index) {
		this.target = List.copyOf(target);
		this.moving = List.copyOf(moving);
		this.index = index;
	}

	boolean has(Panel panel) {
		return target.contains(panel) || moving.contains(panel);
	}

	boolean same(List<Panel> target, int col, int index, boolean side) {
		return this.target.equals(target) && this.col == col && this.index == index && this.side == side;
	}

	private int style() {
		// in mezzo a un gruppo si apre sempre il posto
		return index > 0 && index < target.size() ? SLOT : Config.get().mergeAnimation;
	}

	void advance(float ms) {
		float step = ms / TIMES[flat ? style() : Config.get().mergeAnimation == NAMES.length - 1 ? NAMES.length - 1 : SLOT];
		p = Math.clamp(in ? p + step : p - step * 2, 0f, 1f);
		if (p < 1) {
			doneAt = 0;
		} else if (doneAt == 0) {
			doneAt = System.currentTimeMillis();
		}
	}

	float glow() {
		return doneAt == 0 ? 0 : Math.max(0, 1 - (System.currentTimeMillis() - doneAt) / 350f);
	}

	/** Lista dei riquadri uniti. */
	List<Panel> all() {
		List<Panel> list = new ArrayList<>(target);
		list.addAll(Math.min(index, list.size()), moving);
		return list;
	}

	// ----------------------------------------------------------------- disegno

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static float smooth(float t) {
		t = Math.clamp(t, 0f, 1f);
		return t * t * (3 - 2 * t);
	}

	/** Arriva un po' oltre e torna indietro. */
	private static float back(float t) {
		float k = Math.clamp(t, 0f, 1f) - 1;
		return 1 + 2.2f * k * k * k + 1.2f * k * k;
	}

	private static int alpha(int rgb, float a) {
		return Math.round(Math.clamp(a, 0f, 1f) * 255) << 24 | rgb & 0xFFFFFF;
	}

	void draw(GuiGraphicsExtractor g, boolean mouse) {
		int style = style();
		boolean above = index == 0;
		int th = Dock.height(target);
		int dh = Dock.height(moving);
		g.nextStratum();
		if (p >= 1) {
			g.pose().pushMatrix();
			g.pose().translate(m.x, m.y);
			g.pose().scale(m.s, m.s);
			whole(g, mouse, glow());
			if (style == LIGHTNING && glow() > 0.35f) {
				int y = above ? dh : th;
				g.fill(0, y - 1, m.w, y + 2, alpha(0xBEEBFF, (glow() - 0.35f) / 0.65f));
			}
			g.pose().popMatrix();
			return;
		}
		float q = switch (style) {
			case MAGNET -> back(p);
			case ZIPPER -> smooth(p / 0.3f);
			case PIXELS -> smooth(p / 0.5f);
			case BOUNCE -> smooth(p / 0.22f);
			default -> smooth(p);
		};
		float s = lerp(t.s, m.s, q);
		float x = lerp(t.x, m.x, Math.min(1, q));
		float y = lerp(t.y, above ? m.y + dh * m.s : m.y, Math.min(1, q));
		int slot = above ? -dh : Dock.height(target.subList(0, index));
		int w = Math.round(lerp(t.w, m.w, Math.min(1, q)));
		Part part = new Part((d.x - x) / s, (d.y - y) / s, d.s / s, d.w);
		Part to = new Part(0, slot, 1, m.w);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(s, s);
		switch (style) {
			case SLOT -> slot(g, mouse, part.to(to, q), slot, w, th, dh);
			case MAGNET -> {
				still(g, mouse, w, th, p * p, 0);
				if (pre > 0) {
					int line = Math.round(w * smooth(pre));
					int ly = above ? 0 : th;
					g.fill((w - line) / 2, ly - 1, (w - line) / 2 + line, ly, alpha(Dock.LIGHT, pre));
					g.fill((w - line) / 2, ly, (w - line) / 2 + line, ly + 1, alpha(Dock.LIGHT, pre * 0.5f));
				}
				moved(g, mouse, part.to(to, q), p * p, 0, 0);
			}
			case DROP -> drop(g, mouse, part.to(to, q), w, th, dh);
			case ZIPPER -> zipper(g, mouse, part, to, slot, w, th, dh, above ? -1 : 1);
			case PIXELS -> pixels(g, mouse, part, slot, w, th, dh, above);
			case BOUNCE -> bounce(g, mouse, part, to, slot, w, th, dh, above ? -1 : 1);
			default -> {
				Part now = part.to(to, q);
				still(g, mouse, w, th, p * p, 0.7f * pre);
				moved(g, mouse, now, p * p, 0.7f * pre, 0);
				if (style == LIGHTNING && pre > 0.15f) {
					bolts(g, now, w, above ? 0 : th, above ? now.y + dh * now.r : now.y);
				}
			}
		}
		g.pose().popMatrix();
	}

	/** Posto del riquadro trascinato, nelle misure di quello fermo. */
	private record Part(float x, float y, float r, float w) {
		Part to(Part b, float q) {
			return new Part(lerp(x, b.x, q), lerp(y, b.y, q), lerp(r, b.r, q), lerp(w, b.w, Math.min(1, q)));
		}
	}

	/** Tutti uniti, da (0, 0). */
	private void whole(GuiGraphicsExtractor g, boolean mouse, float glow) {
		int line = Dock.frame(g, m.w, m.h, mouse, glow, 0);
		Dock.content(g, all(), m.w, 1, line);
	}

	private void still(GuiGraphicsExtractor g, boolean mouse, int w, int h, float band, float glow) {
		int line = Dock.frame(g, w, h, mouse, glow, 0);
		Dock.content(g, target, w, target.size() > 1 ? 1 : band, line);
	}

	private void moved(GuiGraphicsExtractor g, boolean mouse, Part at, float band, float glow, float solid) {
		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().translate(at.x, at.y);
		g.pose().scale(at.r, at.r);
		int w = Math.round(at.w);
		int line = Dock.frame(g, w, Dock.height(moving), mouse, glow, solid);
		Dock.content(g, moving, w, moving.size() > 1 ? 1 : band, line);
		g.pose().popMatrix();
	}

	private void slot(GuiGraphicsExtractor g, boolean mouse, Part now, int slot, int w, int th, int dh) {
		float open = p > 0 ? 1 : smooth(Math.min(1, pre * 1.6f));
		int gap = Math.round(dh * open);
		int top = index == 0 ? -gap : 0;
		g.pose().pushMatrix();
		g.pose().translate(0, top);
		int line = Dock.frame(g, w, th + gap, mouse, 0.4f * open, 0);
		g.pose().popMatrix();
		float band = target.size() > 1 ? 1 : p * p;
		Dock.content(g, target.subList(0, index), w, band, line);
		if (index < target.size()) {
			g.pose().pushMatrix();
			g.pose().translate(0, index == 0 ? 0 : slot + gap);
			if (index > 0) {
				g.fill(0, 0, w, 1, line);
			}
			Dock.content(g, target.subList(index, target.size()), w, band, line);
			g.pose().popMatrix();
		}
		if (open > 0.15f) {
			Dock.dashed(g, 0, index == 0 ? -gap : slot, w, gap, alpha(Dock.LIGHT, open * (1 - p)));
		}
		moved(g, mouse, now, p * p, 0.4f * open, open * (1 - p));
	}

	/** Due gocce: la forma è l'insieme dei punti vicini a tutti e due i riquadri. */
	private void drop(GuiGraphicsExtractor g, boolean mouse, Part now, int w, int th, int dh) {
		float bw = now.w * now.r;
		float bh = dh * now.r;
		int bx = Math.round(now.x);
		int by = Math.round(now.y);
		int x0 = Math.min(0, bx) - 24;
		int x1 = Math.max(w, Math.round(bx + bw)) + 24;
		int y0 = Math.min(0, by) - 4;
		int y1 = Math.max(th, Math.round(by + bh)) + 4;
		int cols = x1 - x0;
		int rows = y1 - y0;
		float centre = (Math.max(0, bx) + Math.min(w, bx + bw)) / 2;
		float force = 34 * pre * (1 - p * p * p);
		float wide = 16 + 26 * pre + 170 * (float) Math.pow(p, 1.5);
		float[] pull = new float[cols];
		for (int i = 0; i < cols; i++) {
			float far = (x0 + i + 0.5f - centre) / wide;
			pull[i] = force * (float) Math.exp(-far * far) + 1e-3f;
		}
		boolean[][] in = new boolean[rows][cols];
		for (int j = 0; j < rows; j++) {
			float yy = y0 + j + 0.5f;
			for (int i = 0; i < cols; i++) {
				float xx = x0 + i + 0.5f;
				float a = far(xx, yy, 0, 0, w, th);
				float b = far(xx, yy, bx, by, bw, bh);
				float near = Math.max(pull[i] - Math.abs(a - b), 0) / pull[i];
				in[j][i] = Math.min(a, b) - near * near * pull[i] / 4 < 0;
			}
		}
		int back = Dock.background(0);
		for (int j = 0; j < rows;) {
			int end = j + 1;
			while (end < rows && Arrays.equals(in[j], in[end])) {
				end++;
			}
			for (int i = 0; i < cols;) {
				int run = i;
				while (run < cols && in[j][run]) {
					run++;
				}
				if (run > i) {
					Dock.back(g, x0 + i, y0 + j, x0 + run, y0 + end, mouse, back);
				}
				i = run + 1;
			}
			j = end;
		}
		int line = Dock.line(0.55f * pre);
		if (Config.get().border) {
			for (int j = 0; j < rows; j++) {
				int from = -1;
				for (int i = 0; i <= cols; i++) {
					boolean edge = i < cols && in[j][i] && (j == 0 || j == rows - 1 || i == 0 || i == cols - 1
							|| !in[j - 1][i] || !in[j + 1][i] || !in[j][i - 1] || !in[j][i + 1]);
					if (edge && from < 0) {
						from = i;
					} else if (!edge && from >= 0) {
						g.fill(x0 + from, y0 + j, x0 + i, y0 + j + 1, line);
						from = -1;
					}
				}
			}
		}
		Dock.content(g, target, w, target.size() > 1 ? 1 : p * p, line);
		g.pose().pushMatrix();
		g.pose().translate(bx, by);
		g.pose().scale(now.r, now.r);
		Dock.content(g, moving, Math.round(now.w), moving.size() > 1 ? 1 : p * p, line);
		g.pose().popMatrix();
	}

	/** Distanza dal bordo di un rettangolo, negativa dentro. */
	private static float far(float px, float py, float x, float y, float w, float h) {
		float dx = Math.abs(px - x - w / 2) - w / 2;
		float dy = Math.abs(py - y - h / 2) - h / 2;
		return (float) Math.hypot(Math.max(dx, 0), Math.max(dy, 0)) + Math.min(Math.max(dx, dy), 0);
	}

	/** side = 1 se il riquadro arriva da sotto, -1 da sopra. */
	private void zipper(GuiGraphicsExtractor g, boolean mouse, Part part, Part to, int slot, int w, int th, int dh, int side) {
		float closed = Math.max(0, (p - 0.3f) / 0.7f);
		still(g, mouse, w, th, closed, 0.4f * pre);
		if (closed <= 0) {
			moved(g, mouse, part.to(new Part(0, slot + side * ZIP_GAP, 1, to.w), smooth(p / 0.3f)), 0, 0.4f * pre, 0);
			return;
		}
		// a sinistra già chiuso, poi il pezzo inclinato, poi ancora staccato
		int run = Math.round(closed * (w + 6));
		int flat = run + Math.round(ZIP_GAP / ZIP_SLOPE);
		int[][] pieces = {{0, run}, {run, flat}, {flat, w}};
		for (int i = 0; i < 3; i++) {
			int from = Math.min(w, pieces[i][0]);
			int until = Math.min(w, pieces[i][1]);
			if (until <= from) {
				continue;
			}
			g.enableScissor(from, slot - ZIP_GAP - 2, until, slot + dh + ZIP_GAP + 2);
			g.pose().pushMatrix();
			if (i == 1) {
				g.pose().mul(new Matrix3x2f(1, side * ZIP_SLOPE, 0, 1, 0, -side * ZIP_SLOPE * run));
			} else if (i == 2) {
				g.pose().translate(0, side * ZIP_GAP);
			}
			moved(g, mouse, to, closed, 0.4f, 0);
			g.pose().popMatrix();
			g.disableScissor();
		}
		g.nextStratum();
		int y = side > 0 ? th : 0;
		int light = alpha(Dock.LIGHT, 0.9f);
		for (int c = 0; c < Math.min(w - 3, run); c += 6) {
			g.fill(c, y - (c % 12 == 0 ? 0 : 1), c + 3, y + (c % 12 == 0 ? 1 : 0), light);
		}
		int head = Math.min(w - 4, run);
		g.fill(head - 2, y - 3, head + 4, y + 3, 0xFFBEEBFF);
		g.fill(head - 4, y - 1, head + 6, y + 1, 0xA0BEEBFF);
	}

	private void pixels(GuiGraphicsExtractor g, boolean mouse, Part part, int slot, int w, int th, int dh, boolean above) {
		if (p <= 0) {
			still(g, mouse, w, th, 0, 0.5f * pre);
			moved(g, mouse, part, 0, 0.5f * pre, 0);
			return;
		}
		int grown = Math.round(dh * smooth(p / 0.5f));
		g.pose().pushMatrix();
		g.pose().translate(0, above ? -grown : 0);
		int line = Dock.frame(g, w, th + grown, mouse, 0.5f, 0);
		g.pose().popMatrix();
		Dock.content(g, target, w, target.size() > 1 ? 1 : p, line);
		float seen = (p - 0.5f) / 0.5f;
		if (seen > 0) {
			// il contenuto esce dal buio
			g.pose().pushMatrix();
			g.pose().translate(0, slot);
			Dock.content(g, moving, w, 1, line);
			g.nextStratum();
			g.fill(1, 1, w - 1, dh - 1, alpha(0x0E0E12, 1 - seen));
			g.pose().popMatrix();
		}
		g.nextStratum();
		Random random = new Random(4);
		int size = 5;
		for (int i = 0; i < w; i += size) {
			for (int j = 0; j < dh; j += size) {
				float k = random.nextFloat();
				float swing = random.nextFloat() * 52 - 26;
				float u = Math.clamp((p - k * 0.35f) / 0.55f, 0f, 1f);
				float arc = (float) Math.sin(u * Math.PI);
				float fade = 1 - Math.max(0, (u - 0.7f) / 0.3f);
				if (k < 0.25f || fade < 0.05f) {
					continue;
				}
				float q = smooth(u);
				float x = lerp(part.x + i * part.w / w * part.r, i, q) + arc * swing;
				float y = lerp(part.y + j * part.r, slot + j, q) - arc * 16 * k;
				float z = lerp(size - 1, 2.4f, arc);
				int color = k < 0.7f ? 0x3C4250 : k > 0.88f ? Dock.LIGHT : 0x5C6880;
				g.pose().pushMatrix();
				g.pose().translate(x, y);
				g.pose().scale(z, z);
				g.fill(0, 0, 1, 1, alpha(color, 0.88f * fade));
				g.pose().popMatrix();
			}
		}
	}

	private void bounce(GuiGraphicsExtractor g, boolean mouse, Part part, Part to, int slot, int w, int th, int dh, int side) {
		float pull = 0.22f;
		float hit = 0.42f;
		if (p < hit) {
			Part far = new Part(0, slot + side * 32, 1, to.w);
			float fall = Math.max(0, (p - pull) / (hit - pull));
			still(g, mouse, w, th, 0, 0.4f * pre);
			moved(g, mouse, p < pull ? part.to(far, smooth(p / pull)) : far.to(to, fall * fall), 0, 0.4f * pre, 0);
			return;
		}
		float time = (p - hit) * 1.04f;
		float squash = 1 - 0.16f * (float) (Math.exp(-5.5 * time) * Math.cos(time * 21));
		int h = th + dh;
		g.pose().pushMatrix();
		// resta fermo il lato lontano dal colpo
		g.pose().translate(w / 2f, side > 0 ? 0 : th);
		g.pose().scale(1 - (squash - 1) * 0.35f, squash);
		g.pose().translate(-w / 2f, side > 0 ? 0 : -h);
		whole(g, mouse, Math.max(0, 1 - time * 2.4f));
		g.pose().popMatrix();
		float fade = 1 - time * 3;
		if (fade > 0.05f) {
			float y = side > 0 ? th * squash : 0;
			for (int i = 0; i < 7; i++) {
				float out = w / 2f + 3 + time * (30 + 14 * i);
				g.pose().pushMatrix();
				g.pose().translate(w / 2f + (i % 2 == 0 ? out : -out), y + (i - 3) * (2 + time * 26));
				g.fill(0, 0, 2, 2, alpha(0xBEEBFF, fade));
				g.pose().popMatrix();
			}
		}
	}

	private void bolts(GuiGraphicsExtractor g, Part now, int w, float from, float to) {
		if (Math.abs(to - from) < 1.5f) {
			return;
		}
		g.nextStratum();
		Random random = new Random(System.currentTimeMillis() / 80);
		float right = Math.min(w, now.x + now.w * now.r) - 6;
		float left = Math.max(0, now.x) + 6;
		int count = 1 + Math.round(pre * 3);
		for (int b = 0; b < count; b++) {
			float a = 14 + random.nextFloat() * (w - 28);
			float z = Math.clamp(a + random.nextFloat() * 32 - 16, left, Math.max(left, right));
			float px = a;
			float py = from;
			for (int i = 1; i <= 5; i++) {
				float nx = lerp(a, z, i / 5f) + (i < 5 ? random.nextFloat() * 12 - 6 : 0);
				float ny = lerp(from, to, i / 5f);
				int steps = Math.max(2, Math.round(Math.max(Math.abs(nx - px), Math.abs(ny - py))));
				for (int k = 0; k < steps; k++) {
					int x = Math.round(lerp(px, nx, k / (float) steps));
					int y = Math.round(lerp(py, ny, k / (float) steps));
					g.fill(x - 1, y, x + 2, y + 1, alpha(Dock.LIGHT, 0.35f));
					g.fill(x, y, x + 1, y + 1, 0xFFBEEBFF);
				}
				px = nx;
				py = ny;
			}
		}
	}
}
