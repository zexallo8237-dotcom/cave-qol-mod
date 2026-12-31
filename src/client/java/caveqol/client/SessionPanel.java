package caveqol.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Statistiche da quando si è entrati (righe "sess" di qol_panels.sk). Il tempo
 * si ferma dopo un minuto senza scavare né uccidere, così i numeri all'ora non
 * scendono da soli. I numeri sono arrotondati (12.4k) e cambiano solo ogni
 * Config.sessionUpdate; i drop rari si vedono subito. Clic destro = si
 * ricomincia da capo.
 */
public final class SessionPanel extends Panel {
	/** Stile in Config.sessionStyle. */
	static final String[] STYLES = {"Short", "Full"};
	/** Config.sessionUpdate, in secondi. */
	static final String[] UPDATES = {"Live", "3s", "5s", "10s"};
	/** Config.sessionRate */
	static final String[] RATES = {"Per Hour", "Per Minute"};
	private static final int[] SECONDS = {0, 3, 5, 10};
	private static final long IDLE = 60_000;
	private static final int AQUA = 0xFF55FFFF;
	private static final int MAX_ITEMS = 4;
	private static final int MAX_RARE = 3;

	private record Line(String name, String value, int color) {
	}

	private record Got(ItemStack stack, Component name, String count) {
	}

	private static long nodes;
	private static double xp;
	private static final Map<String, Long> ITEMS_GOT = new LinkedHashMap<>();
	private static long active;
	private static long last;

	/** Quello che si vede: copia dei numeri veri, rifatta ogni tanto (refresh). */
	private static long shownNodes;
	private static double shownXp;
	private static long shownMillis;
	private static final Map<String, Long> SHOWN = new LinkedHashMap<>();
	private static long refreshed;

	private List<Line> lines = List.of();
	private List<Got> got = List.of();
	private boolean example;

	SessionPanel() {
		super("session", SettingsScreen.SESSION);
	}

	@Override
	protected Config.Spot spot() {
		return Config.get().session;
	}

	@Override
	protected void reset() {
		restart();
	}

	static void restart() {
		nodes = 0;
		xp = 0;
		active = 0;
		last = 0;
		refreshed = 0;
		ITEMS_GOT.clear();
	}

	/** "<nodi> <exp> <chiave*n,...>", guadagni dall'ultima riga; "!" = drop raro */
	void handle(String line) {
		String[] p = line.split(" ", 3);
		long now = System.currentTimeMillis();
		if (last > 0 && now - last < IDLE) {
			active += now - last;
		}
		last = now;
		nodes += Long.parseLong(p[0]);
		xp += Double.parseDouble(p[1]);
		for (String part : p[2].split(",")) {
			int star = part.lastIndexOf('*');
			if (star > 0) {
				String key = part.substring(0, star);
				long total = ITEMS_GOT.merge(key, Long.parseLong(part.substring(star + 1).trim()), Long::sum);
				if (key.startsWith("!")) {
					SHOWN.put(key, total);
				}
			}
		}
	}

	private static boolean idle() {
		return System.currentTimeMillis() - last >= IDLE;
	}

	private static long millis() {
		return active + (idle() ? 0 : System.currentTimeMillis() - last);
	}

	private static void refresh() {
		long now = System.currentTimeMillis();
		if (now - refreshed < SECONDS[Config.get().sessionUpdate] * 1000L) {
			return;
		}
		refreshed = now;
		shownNodes = nodes;
		shownXp = xp;
		shownMillis = millis();
		SHOWN.clear();
		SHOWN.putAll(ITEMS_GOT);
	}

	/** 850, 3.5k, 126k, 1.3M: sotto 1.000 il numero intero. */
	private static String number(double n) {
		String unit = "";
		if (n >= 999_500) {
			n /= 1_000_000;
			unit = "M";
		} else if (n >= 1000) {
			n /= 1000;
			unit = "k";
		} else {
			return String.valueOf(Math.min(999, Math.round(n)));
		}
		String text = String.format(Locale.US, n < 99.95 ? "%.1f" : "%.0f", n);
		return (text.endsWith(".0") ? text.substring(0, text.length() - 2) : text) + unit;
	}

	private static boolean minutes() {
		return Config.get().sessionRate == 1;
	}

	private static String speed(double n, long millis) {
		return millis < 30_000 ? "-" : number(minutes() ? n * 60_000 / millis : tens(n * 3_600_000 / millis));
	}

	/** All'ora sotto 1.000 si arrotonda alla decina. */
	private static double tens(double n) {
		return n < 1000 ? Math.round(n / 10) * 10 : n;
	}

	private String time(long millis) {
		long minutes = millis / 60_000;
		return minutes >= 60 ? minutes / 60 + "h " + minutes % 60 + "m" : minutes + "m";
	}

	private String time;

	@Override
	protected boolean measure(Font font, boolean settings) {
		example = last == 0 && settings;
		if (last == 0 && !settings) {
			return false;
		}
		boolean full = Config.get().sessionStyle == 1;
		if (!example) {
			refresh();
		}
		long millis = example ? 72 * 60_000 : shownMillis;
		double n = example ? 3480 : shownNodes;
		double e = example ? 26100 : shownXp;
		time = time(example ? millis : millis());
		String per = minutes() ? " per minute" : " per hour";
		List<Line> list = new ArrayList<>();
		if (full) {
			list.add(new Line("Blocks", number(n), WHITE));
		}
		list.add(new Line("Blocks" + per, speed(n, millis), GREEN));
		list.add(new Line("Mining XP" + per, speed(e, millis), AQUA));
		lines = list;
		got = !full ? List.of() : example ? List.of(new Got(new ItemStack(Items.IRON_INGOT), Component.literal("Iron Ingot"), "61.2k"),
				new Got(new ItemStack(Items.COPPER_INGOT), Component.literal("Copper Ingot"), "9.3k")) : got();
		w = Math.max(150, TEXT + font.width("This Session") + 14 + font.width(time) + 5);
		for (Line l : lines) {
			w = Math.max(w, 6 + font.width(l.name()) + 14 + font.width(l.value()) + 5);
		}
		for (Got i : got) {
			w = Math.max(w, TEXT + font.width(i.name()) + 14 + font.width(i.count()) + 5);
		}
		h = HEAD + lines.size() * 11 + 2 + (got.isEmpty() ? 0 : 5 + got.size() * 18);
		return true;
	}

	/** Le risorse più raccolte e poi i drop rari. */
	private static List<Got> got() {
		List<Got> list = new ArrayList<>();
		for (boolean rare : new boolean[] {false, true}) {
			SHOWN.entrySet().stream().filter(e -> e.getKey().startsWith("!") == rare)
					.sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(rare ? MAX_RARE : MAX_ITEMS).forEach(e -> {
						ItemStack stack = PinData.item(rare ? e.getKey().substring(1) : e.getKey());
						if (!stack.isEmpty()) {
							list.add(new Got(stack, stack.getHoverName(), number(e.getValue())));
						}
					});
		}
		return list;
	}

	@Override
	protected void content(GuiGraphicsExtractor g, Font font, int line) {
		int right = w - 5;
		icon(g, "session", 4, 3);
		g.text(font, "This Session", TEXT, 7, WHITE, true);
		// grigio scuro = tempo fermo
		g.text(font, time, right - font.width(time), 7, !example && idle() ? 0xFF6E6E78 : GRAY, true);
		Look.fill(g, 4, 21, w - 4, 22, line);
		int yy = HEAD + 1;
		for (Line l : lines) {
			g.text(font, l.name(), 6, yy, GRAY, true);
			g.text(font, l.value(), right - font.width(l.value()), yy, l.color(), true);
			yy += 11;
		}
		if (!got.isEmpty()) {
			Look.fill(g, 4, yy + 1, w - 4, yy + 2, line);
			yy += 4;
		}
		for (Got i : got) {
			g.item(i.stack(), 4, yy);
			g.text(font, i.name(), TEXT, yy + 4, WHITE, true);
			g.text(font, i.count(), right - font.width(i.count()), yy + 4, YELLOW, true);
			yy += 18;
		}
	}

	@Override
	protected void clicked(int button) {
		if (button == 1) {
			restart();
		}
	}
}
