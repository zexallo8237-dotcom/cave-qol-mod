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
public final class FishBar {
	private static final int WIDTH = 160;
	private static final int HEIGHT = 8;
	private static final double TICK = 50_000_000.0;
	/** Differenza dal server sopra la quale il segno si corregge, in tick. */
	private static final double SLACK = 2;
	private static final long FADE = 350_000_000L;
	private static final long TEXT = 1_100_000_000L;

	private static int cells;
	/** Caselle a tick del segno (fishing.sk; il Kraken non lo manda: 1). */
	private static double speed = 1;
	/** Verde a ogni lato dell'oro (-1 = tutta la barra verde, come nel Kraken) e larghezza del centro azzurro. */
	private static double green = -1;
	private static double core;
	private static int from;
	private static int to;
	private static long start;
	/** Posizione al momento del clic, -1 mentre scorre. */
	private static double stopped = -1;
	/** Clic già mandato al server: il segno resta fermo lì finché non risponde. */
	private static double clicked = -1;
	private static long clickedAt;
	private static final long ANSWER = 700_000_000L;
	private static long ended;
	private static String result = "";

	private FishBar() {
	}

	static void reset() {
		cells = 0;
		result = "";
	}

	/**
	 * Clic destro con la canna: ferma il segno e dice al server la casella esatta. Prima il
	 * server la ricavava dal ping, con un errore largo quasi quanto la zona dorata.
	 */
	public static void press() {
		Minecraft mc = Minecraft.getInstance();
		if (cells <= 0 || stopped >= 0 || clicked >= 0 || mc.player == null || mc.getConnection() == null || mc.gui.screen() != null
				|| !(mc.player.getMainHandItem().getItem() instanceof net.minecraft.world.item.FishingRodItem)) {
			return;
		}
		long now = System.nanoTime();
		clicked = Math.min(cells, (now - start) / TICK * speed);
		clickedAt = now;
		mc.getConnection().sendCommand("cavepin fish " + String.format(java.util.Locale.ROOT, "%.2f", clicked));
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
			case "core", "perfect", "good", "lost" -> {
				if (cells > 0) {
					stopped = clicked >= 0 ? clicked : Math.min(cells, (now - start) / TICK * speed);
					// il server ha tolto il ping: il segno non si ferma mai fuori dalla zona per un pelo
					if (p[0].equals("perfect")) {
						stopped = Math.clamp(stopped, from - 0.5, to - 0.5);
					} else if (p[0].equals("core")) {
						double middle = (from - 1 + to) / 2.0;
						stopped = Math.clamp(stopped, middle - core / 2, middle + core / 2);
					} else if (p[0].equals("good") && green >= 0) {
						stopped = Math.clamp(stopped, from - 1 - green, to + green);
					}
					ended = now;
					result = p[0];
				}
			}
			default -> {
				cells = Integer.parseInt(p[0]);
				from = Integer.parseInt(p[1]);
				to = Integer.parseInt(p[2]);
				speed = p.length > 3 ? Double.parseDouble(p[3]) : 1;
				green = p.length > 4 ? Double.parseDouble(p[4]) : -1;
				core = p.length > 5 ? Double.parseDouble(p[5]) : 0;
				start = now;
				stopped = -1;
				clicked = -1;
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
		if (clicked >= 0 && stopped < 0 && now - clickedAt > ANSWER) {
			clicked = -1;
		}
		double pos = clicked >= 0 && stopped < 0 ? clicked : stopped >= 0 ? stopped : (now - start) / TICK * speed;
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
		if (green < 0) {
			zone(g, x, y, x + WIDTH, 0x469650, 0x5DB568, 0x367A40, a);
		} else {
			zone(g, x, y, x + WIDTH, 0x56565E, 0x6C6C76, 0x424248, a);
			zone(g, x + (int) Math.round((from - 1 - green) * cell), y, x + (int) Math.round((to + green) * cell), 0x469650, 0x5DB568, 0x367A40, a);
		}
		// dentro alla zona dorata si accende
		zone(g, gold, y, goldEnd, inside ? 0xFFD25A : 0xFFBE32, inside ? 0xFFF0B0 : 0xFFDC82, inside ? 0xF0A828 : 0xD2911E, a);
		if (core > 0) {
			// al centro esatto dell'oro
			int wide = Math.max(3, (int) Math.round(core * cell));
			int left = x + (int) Math.round((from - 1 + to) / 2.0 * cell - wide / 2.0);
			zone(g, left, y, left + wide, 0x46DCFF, 0xC8F8FF, 0x28A0DC, a);
		}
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
		boolean top = result.equals("core");
		// la scritta entra un po' più grande e si assesta
		float size = (float) (2.5 + 1.2 * Math.max(0, 1 - t * 8));
		Component title = Component.literal(top ? "FLAWLESS!" : "PERFECT!").withStyle(s -> s.withBold(true));
		g.pose().pushMatrix();
		g.pose().translate(g.guiWidth() / 2f, g.guiHeight() * 0.32f);
		g.pose().scale(size, size);
		g.centeredText(font, title, 0, -4, alpha(top ? 0x55E6FF : 0xFFAA00, a));
		g.pose().popMatrix();
		g.centeredText(font, top ? "+200% Fishing XP" : "+100% Fishing XP", g.guiWidth() / 2, Math.round(g.guiHeight() * 0.32f) + 16, alpha(0x55FFFF, a));
		if (green >= 0) {
			g.centeredText(font, top ? "+30 ☘ Fortune, next bite 30% faster" : "+15 ☘ Fishing Fortune", g.guiWidth() / 2, Math.round(g.guiHeight() * 0.32f) + 27, alpha(0x55FF55, a));
		}
	}
}
