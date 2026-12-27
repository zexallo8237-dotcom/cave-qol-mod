package caveqol.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Barra della pesca (righe "fish" di fishing.sk): verde, zona dorata e segno bianco che
 * scorre senza scatti. Le caselle sono tick: "&lt;caselle&gt; &lt;prima&gt; &lt;ultima&gt;" quando abbocca,
 * "at &lt;tick&gt;" ogni mezzo secondo (se il server rallenta il segno lo segue), poi
 * "perfect", "good", "lost" oppure "off".
 */
final class FishBar {
	private static final int WIDTH = 160;
	private static final int HEIGHT = 8;
	private static final double TICK = 50_000_000.0;
	/** Differenza dal server sopra la quale il segno si corregge, in tick. */
	private static final double SLACK = 2;
	private static final long FADE = 350_000_000L;
	private static final long TEXT = 1_100_000_000L;

	private static int cells;
	private static int from;
	private static int to;
	private static long start;
	/** Posizione al momento del clic, -1 mentre scorre. */
	private static double stopped = -1;
	private static long ended;
	private static String result = "";

	private FishBar() {
	}

	static void reset() {
		cells = 0;
		result = "";
	}

	static void handle(String line) {
		String[] p = line.trim().split(" ");
		long now = System.nanoTime();
		switch (p[0]) {
			case "off" -> reset();
			case "at" -> {
				double server = Integer.parseInt(p[1]) - 1;
				double diff = (now - start) / TICK - server;
				if (stopped < 0 && Math.abs(diff) > SLACK) {
					start += (long) (diff * TICK);
				}
			}
			case "perfect", "good", "lost" -> {
				if (cells > 0) {
					stopped = p[0].equals("lost") ? cells : Math.min(cells, (now - start) / TICK);
					// il server ha tolto il ping: il segno non si ferma mai fuori dalla zona per un pelo
					if (p[0].equals("perfect")) {
						stopped = Math.clamp(stopped, from - 0.5, to - 0.5);
					}
					ended = now;
					result = p[0];
				}
			}
			default -> {
				cells = Integer.parseInt(p[0]);
				from = Integer.parseInt(p[1]);
				to = Integer.parseInt(p[2]);
				start = now;
				stopped = -1;
				result = "";
			}
		}
	}

	/** Sotto il mirino: più in basso la coprirebbe la chat. */
	private static int top(GuiGraphicsExtractor g) {
		return g.guiHeight() / 2 + 26;
	}

	private static int alpha(int rgb, double a) {
		return (int) (Math.clamp(a, 0, 1) * 255) << 24 | rgb;
	}

	static void draw(GuiGraphicsExtractor g) {
		if (cells <= 0) {
			return;
		}
		long now = System.nanoTime();
		double pos = stopped >= 0 ? stopped : (now - start) / TICK;
		// il server non ha più risposto
		if (stopped < 0 && pos > cells + 40) {
			reset();
			return;
		}
		pos = Math.min(pos, cells);
		double a = stopped < 0 ? 1 : 1.6 - (now - ended) / (double) FADE;
		if (a > 0.03) {
			bar(g, pos, a);
		}
		if (stopped >= 0) {
			double t = (now - ended) / (double) TEXT;
			if (t >= 1) {
				reset();
				return;
			}
			text(g, t);
		}
	}

	private static void bar(GuiGraphicsExtractor g, double pos, double a) {
		int x = (g.guiWidth() - WIDTH) / 2;
		int y = top(g);
		double cell = WIDTH / (double) cells;
		int gold = x + (int) Math.round((from - 1) * cell);
		int goldEnd = x + (int) Math.round(to * cell);
		boolean inside = pos >= from - 1 && pos <= to;
		g.nextStratum();
		g.fill(x - 2, y - 2, x + WIDTH + 2, y + HEIGHT + 2, alpha(0x121216, a));
		g.outline(x - 2, y - 2, WIDTH + 4, HEIGHT + 4, alpha(0x9A9AA6, a));
		zone(g, x, y, x + WIDTH, 0x469650, 0x5DB568, 0x367A40, a);
		// dentro alla zona dorata si accende
		zone(g, gold, y, goldEnd, inside ? 0xFFD25A : 0xFFBE32, inside ? 0xFFF0B0 : 0xFFDC82, inside ? 0xF0A828 : 0xD2911E, a);
		g.nextStratum();
		int m = Math.clamp(x + (int) Math.round(pos * cell), x + 1, x + WIDTH - 1);
		g.fill(m - 2, y - 5, m + 2, y + HEIGHT + 5, alpha(0x121216, a));
		g.fill(m - 1, y - 4, m + 1, y + HEIGHT + 4, alpha(0xFFFFFF, a));
	}

	/** Una zona della barra, con la luce sopra e l'ombra sotto. */
	private static void zone(GuiGraphicsExtractor g, int x0, int y, int x1, int color, int light, int dark, double a) {
		g.fill(x0, y, x1, y + 2, alpha(light, a));
		g.fill(x0, y + 2, x1, y + HEIGHT - 2, alpha(color, a));
		g.fill(x0, y + HEIGHT - 2, x1, y + HEIGHT, alpha(dark, a));
	}

	/** @param t da 0 a 1 */
	private static void text(GuiGraphicsExtractor g, double t) {
		if (result.equals("good")) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		double a = Math.min(1, (1 - t) * 3);
		if (a < 0.05) {
			return;
		}
		g.nextStratum();
		if (result.equals("lost")) {
			g.centeredText(font, "It got away...", g.guiWidth() / 2, top(g) - 18, alpha(0xA5A5AF, a));
			return;
		}
		// la scritta entra un po' più grande e si assesta
		float size = (float) (2.5 + 1.2 * Math.max(0, 1 - t * 8));
		Component title = Component.literal("PERFECT!").withStyle(s -> s.withBold(true));
		g.pose().pushMatrix();
		g.pose().translate(g.guiWidth() / 2f, g.guiHeight() * 0.32f);
		g.pose().scale(size, size);
		g.centeredText(font, title, 0, -4, alpha(0xFFAA00, a));
		g.pose().popMatrix();
		g.centeredText(font, "+100% Fishing XP", g.guiWidth() / 2, Math.round(g.guiHeight() * 0.32f) + 16, alpha(0x55FFFF, a));
	}
}
