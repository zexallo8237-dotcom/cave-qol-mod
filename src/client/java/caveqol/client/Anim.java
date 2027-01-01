package caveqol.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Piccoli movimenti (Config.animations): finestre che si aprono, barre che si riempiono, interruttori che scorrono.
 * Una barra o un interruttore si riconosce da chi lo disegna (owner) e dal suo posto.
 */
final class Anim {
	/** Quanto dura l'apertura di una finestra, in millisecondi. */
	private static final float OPEN = 170;

	private record Key(String owner, int x, int y, int w) {
	}

	private static final class Value {
		double now;
		long seen;
	}

	private static final Map<Key, Value> VALUES = new HashMap<>();
	private static String owner = "";
	private static long cleaned;

	private static Screen screen;
	/** Inizio dell'apertura della finestra e dello sfondo scuro, in nanosecondi. */
	private static long since;
	private static long dark;
	private static long drawn;

	private Anim() {
	}

	private static boolean on() {
		return Config.get().animations;
	}

	/** Chi sta disegnando adesso. @return chi disegnava prima, da rimettere alla fine */
	static String owner(String name) {
		String was = owner;
		owner = name;
		return was;
	}

	/** Le barre delle finestre partono da vuote, quelle dei riquadri sono già al loro posto. */
	static boolean fromZero() {
		return owner.isEmpty();
	}

	/** Da 0 a 1 verso target. start = da dove parte la prima volta che si vede. */
	static double value(int x, int y, int w, double target, double start, float speed) {
		if (!on()) {
			return target;
		}
		long now = System.nanoTime();
		if (now - cleaned > 5_000_000_000L) {
			cleaned = now;
			VALUES.values().removeIf(v -> now - v.seen > 1_000_000_000L);
		}
		Value v = VALUES.computeIfAbsent(new Key(owner, x, y, w), k -> new Value());
		float ms = (now - v.seen) / 1e6f;
		if (v.seen == 0 || ms > 400) {
			v.now = start;
		} else {
			v.now += (target - v.now) * (1 - Math.exp(-ms / speed));
			if (Math.abs(target - v.now) < 0.002) {
				v.now = target;
			}
		}
		v.seen = now;
		return v.now;
	}

	/** Un menu al posto di un altro che si vedeva ancora: la finestra non si riapre, anche se il gioco ha avuto uno scatto. */
	static void swap(Screen from, Screen to) {
		if (screen == from && window(from) && window(to)) {
			screen = to;
			drawn = System.nanoTime();
		}
	}

	private static boolean window(Screen s) {
		return s instanceof ChestScreen || s instanceof MenuScreen;
	}

	private static void look(Screen s) {
		long now = System.nanoTime();
		if (screen != s) {
			boolean close = now - drawn < 150_000_000L;
			// la stessa schermata rifatta (un altro pezzo, un'altra pagina) non si riapre
			if (!close || screen == null || screen.getClass() != s.getClass()) {
				since = now;
			}
			if (!close) {
				dark = now;
			}
			screen = s;
		}
		drawn = now;
	}

	private static float eased(long from) {
		float t = on() ? Math.clamp((System.nanoTime() - from) / 1e6f / OPEN, 0, 1) : 1;
		return 1 - (1 - t) * (1 - t) * (1 - t);
	}

	/** La finestra cresce appena si apre; cx e cy sono il suo centro. Dopo pushMatrix. */
	static void open(GuiGraphicsExtractor g, Screen s, float cx, float cy) {
		look(s);
		float k = 0.9f + 0.1f * eased(since);
		if (k < 1) {
			g.pose().translate(cx, cy);
			g.pose().scale(k, k);
			g.pose().translate(-cx, -cy);
		}
	}

	/** Il colore dello sfondo scuro dietro alla finestra, che arriva sfumando. */
	static int dim(Screen s, int color) {
		look(s);
		return color & 0xFFFFFF | Math.round((color >>> 24) * eased(dark)) << 24;
	}
}
