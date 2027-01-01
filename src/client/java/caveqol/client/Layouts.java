package caveqol.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.client.Minecraft;

/** Disposizioni dei riquadri già pronte (LayoutScreen) e il codice per passare la propria a un altro giocatore. */
final class Layouts {
	static final String[] NAMES = {"Simple", "Balanced", "Everything"};
	static final String[] HELP = {"Level, objectives and map.", "Also timers, bonuses and pet.", "Every panel there is."};
	static final int BALANCED = 1;
	private static final String BREAK = Dock.COLUMN;
	/** Gruppo a sinistra e a destra, dall'alto in basso. */
	static final String[][] LEFT = {{}, {"timers", "bonuses", "commissions"},
			{"timers", "bonuses", "commissions", BREAK, "guild", "collections", "goals", BREAK, "sack", "session"}};
	static final String[][] RIGHT = {{"map", "board", "mining", "pin", "objectives"}, {"map", "board", "mining", "pet", "party", "pin", "objectives"},
			{"map", "board", "mining", "pet", "party", "pin", "objectives"}};

	private Layouts() {
	}

	static void apply(int i) {
		Config c = Config.get();
		c.mergePanels = true;
		c.boardPanels = true;
		List<String> on = new ArrayList<>(List.of(LEFT[i]));
		on.addAll(List.of(RIGHT[i]));
		// anche i riquadri spenti hanno il loro posto nel gruppo: accendendoli dopo non coprono niente
		List<String> left = new ArrayList<>(List.of(LEFT[2]));
		for (Panel p : Panel.ALL) {
			Config.Spot s = p.spot();
			s.anchor = false;
			s.gap = false;
			if (p == Panel.BOT || p == Panel.CLAUDE) {
				// solo per gli owner: restano accesi o spenti come sono, in una colonna loro
				if (s.show && Panel.CLAUDE.allowed()) {
					if (p == Panel.BOT || !left.contains("bot")) {
						left.add(BREAK);
					}
					left.add(p.id);
				}
			} else {
				s.show = on.contains(p.id);
			}
		}
		List<String> right = List.of(RIGHT[2]);
		c.groups = new ArrayList<>(List.of(left, new ArrayList<>(right)));
		int size = size(left, right);
		place(left, 0, 0.01f, size);
		place(right, 2, 1f, size);
		c.fix();
	}

	private static Panel panel(String id) {
		return Panel.ALL.stream().filter(p -> p.id.equals(id)).findFirst().orElseThrow();
	}

	private static void place(List<String> ids, int corner, float x, int size) {
		boolean first = true;
		for (String id : ids) {
			if (id.equals(BREAK)) {
				continue;
			}
			Config.Spot s = panel(id).spot();
			s.x = x;
			s.y = 0.01f;
			s.size = size;
			s.anchor = first;
			s.corner = corner;
			s.dx = 4;
			s.dy = 4;
			first = false;
		}
	}

	/** La dimensione nitida più grande (mai oltre il 100%) con cui le colonne ci stanno; a sinistra in basso c'è la chat. */
	private static int size(List<String> left, List<String> right) {
		var window = Minecraft.getInstance().getWindow();
		int gui = window.getGuiScale();
		int high = window.getGuiScaledHeight();
		int best = 50;
		for (int n = gui; n * 2 >= gui; n--) {
			best = Math.max(50, Math.round(n * 100f / gui));
			if (tall(left, best) <= high * 0.66f && tall(right, best) <= high - 12) {
				break;
			}
		}
		return best;
	}

	private static float tall(List<String> ids, int size) {
		int most = 0;
		int sum = 0;
		for (String id : ids) {
			sum = id.equals(BREAK) ? 0 : panel(id).spot().show ? sum + Dock.tall(panel(id), size) : sum;
			most = Math.max(most, sum);
		}
		return most * size / 100f;
	}

	// ------------------------------------------------------------------ codice

	private static final String PREFIX = "CQOL-";
	private static final Pattern CODE = Pattern.compile(PREFIX + "([A-Za-z0-9_-]{8,400})");
	private static final int VERSION = 1;
	/** Numero di ogni riquadro nel codice: quelli nuovi si aggiungono solo in fondo (al massimo 29). */
	private static final List<String> IDS = List.of("board", "mining", "pet", "party", "objectives", "pin", "commissions", "guild", "sack", "collections",
			"timers", "bonuses", "session", "goals", "map", "bot", "claude");
	private static final int NEXT_COLUMN = 30;
	private static final int END = 31;

	/** Numeri di pochi bit, uno dopo l'altro. */
	private static final class Bits {
		byte[] data = new byte[320];
		int at;
		int end;

		void put(int value, int bits) {
			for (int i = bits - 1; i >= 0; i--, at++) {
				if ((value >> i & 1) != 0) {
					data[at / 8] |= (byte) (0x80 >> at % 8);
				}
			}
		}

		void put(boolean value) {
			put(value ? 1 : 0, 1);
		}

		int get(int bits) {
			int value = 0;
			for (int i = 0; i < bits; i++, at++) {
				if (at >= end) {
					throw new IllegalArgumentException("codice troppo corto");
				}
				value = value << 1 | data[at / 8] >> 7 - at % 8 & 1;
			}
			return value;
		}

		boolean flag() {
			return get(1) == 1;
		}
	}

	/** Le scelte con pochi valori, sempre nello stesso ordine: 4 bit l'una. */
	private static int[] choices(Config c) {
		return new int[] {c.style, c.inMenus, c.hideInMenus, c.timerStyle, c.bonusStyle, c.miniStyle, c.miniDirection, c.miniZoom, c.sessionStyle, c.goalStyle,
				c.healthMode, c.healthBar, c.healthOrb, c.orbExp, c.barStyle, c.damageStyle, c.compass};
	}

	private static void choices(Config c, int[] v) {
		c.style = v[0];
		c.inMenus = v[1];
		c.hideInMenus = v[2];
		c.timerStyle = v[3];
		c.bonusStyle = v[4];
		c.miniStyle = v[5];
		c.miniDirection = v[6];
		c.miniZoom = v[7];
		c.sessionStyle = v[8];
		c.goalStyle = v[9];
		c.healthMode = v[10];
		c.healthBar = v[11];
		c.healthOrb = v[12];
		c.orbExp = v[13];
		c.barStyle = v[14];
		c.damageStyle = v[15];
		c.compass = v[16];
	}

	static String code() {
		Config c = Config.get();
		Bits b = new Bits();
		b.put(VERSION, 4);
		for (int v : choices(c)) {
			b.put(v, 4);
		}
		for (boolean v : new boolean[] {c.border, c.accents, c.mergePanels, c.alignPanels, c.boardPanels}) {
			b.put(v);
		}
		b.put(c.background, 7);
		b.put(c.blur, 7);
		b.put(c.borderRgb(), 24);
		b.put(c.barSize, 8);
		b.put(c.damageSize, 8);
		b.put(IDS.size(), 5);
		for (String id : IDS) {
			b.put(panel(id).spot().show);
		}
		List<String> alone = new ArrayList<>(IDS);
		b.put(Math.min(15, c.groups.size()), 4);
		for (List<String> group : c.groups.subList(0, Math.min(15, c.groups.size()))) {
			Config.Spot spot = null;
			int fixed = END;
			for (String id : group) {
				b.put(id.equals(BREAK) ? NEXT_COLUMN : IDS.indexOf(id), 5);
				if (!id.equals(BREAK)) {
					alone.remove(id);
					Config.Spot s = panel(id).spot();
					if (spot == null || s.anchor) {
						spot = s;
						fixed = s.anchor ? IDS.indexOf(id) : END;
					}
				}
			}
			b.put(END, 5);
			spot(b, spot, fixed);
		}
		for (String id : alone) {
			Config.Spot s = panel(id).spot();
			if (s.show) {
				b.put(IDS.indexOf(id), 5);
				spot(b, s, s.anchor ? IDS.indexOf(id) : END);
			}
		}
		b.put(END, 5);
		byte[] out = Arrays.copyOf(b.data, (b.at + 7) / 8 + 2);
		int sum = check(out);
		out[out.length - 2] = (byte) (sum >> 8);
		out[out.length - 1] = (byte) sum;
		return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out);
	}

	/** Controllo scritto negli ultimi due byte: un codice copiato male non passa. */
	private static int check(byte[] data) {
		int sum = 7;
		for (int i = 0; i < data.length - 2; i++) {
			sum = sum * 31 + (data[i] & 0xFF);
		}
		return (sum ^ sum >>> 16) & 0xFFFF;
	}

	/** fixed = numero del riquadro fermo del gruppo, END = nessuno. */
	private static void spot(Bits b, Config.Spot s, int fixed) {
		b.put(s.size, 8);
		b.put(s.gap);
		b.put(fixed, 5);
		if (fixed != END) {
			b.put(s.corner, 4);
			b.put(Math.clamp(Math.round(s.dx), -2000, 2000) + 2048, 12);
			b.put(Math.clamp(Math.round(s.dy), -2000, 2000) + 2048, 12);
		} else {
			b.put(Math.round(s.x * 1000), 10);
			b.put(Math.round(s.y * 1000), 10);
		}
	}

	/** Il posto letto dal codice, uguale per tutti i riquadri di un gruppo. */
	private static void spot(Bits b, List<String> ids) {
		int size = b.get(8);
		boolean gap = b.flag();
		int fixed = b.get(5);
		int corner = fixed == END ? 0 : b.get(4);
		int a = b.get(fixed == END ? 10 : 12);
		int c = b.get(fixed == END ? 10 : 12);
		for (String id : ids) {
			if (id.equals(BREAK)) {
				continue;
			}
			Config.Spot s = panel(id).spot();
			s.size = size;
			s.gap = gap;
			s.anchor = fixed != END && IDS.indexOf(id) == fixed;
			s.corner = corner;
			if (fixed == END) {
				s.x = a / 1000f;
				s.y = c / 1000f;
			} else {
				s.dx = a - 2048;
				s.dy = c - 2048;
			}
		}
	}

	/** Mette la disposizione scritta nel testo, anche in mezzo ad altre parole. @return false se non c'è un codice valido: allora non cambia niente */
	static boolean read(String text) {
		Matcher m = CODE.matcher(text == null ? "" : text);
		if (!m.find()) {
			return false;
		}
		String before = Config.snapshot();
		try {
			byte[] data = Base64.getUrlDecoder().decode(m.group(1));
			if (data.length < 3 || ((data[data.length - 2] & 0xFF) << 8 | data[data.length - 1] & 0xFF) != check(data)) {
				return false;
			}
			Bits b = new Bits();
			b.data = data;
			b.end = (data.length - 2) * 8;
			if (b.get(4) != VERSION) {
				return false;
			}
			Config c = Config.get();
			int[] v = new int[choices(c).length];
			for (int i = 0; i < v.length; i++) {
				v[i] = b.get(4);
			}
			choices(c, v);
			c.border = b.flag();
			c.accents = b.flag();
			c.mergePanels = b.flag();
			c.alignPanels = b.flag();
			c.boardPanels = b.flag();
			c.background = b.get(7);
			c.blur = b.get(7);
			c.borderColor = String.format("%06X", b.get(24));
			c.barSize = b.get(8);
			c.damageSize = b.get(8);
			int known = b.get(5);
			for (int i = 0; i < known; i++) {
				boolean show = b.flag();
				if (i < IDS.size()) {
					panel(IDS.get(i)).spot().show = show;
				}
			}
			List<List<String>> groups = new ArrayList<>();
			for (int n = b.get(4); n > 0; n--) {
				List<String> ids = new ArrayList<>();
				for (int id = b.get(5); id != END; id = b.get(5)) {
					if (id == NEXT_COLUMN) {
						ids.add(BREAK);
					} else if (id < IDS.size()) {
						ids.add(IDS.get(id));
					}
				}
				spot(b, ids);
				groups.add(ids);
			}
			c.groups = groups;
			for (int id = b.get(5); id != END; id = b.get(5)) {
				spot(b, id < IDS.size() ? List.of(IDS.get(id)) : List.of());
			}
			c.fix();
			return true;
		} catch (RuntimeException e) {
			CaveQol.LOGGER.warn("Codice della disposizione non valido: {}", e.getMessage());
			Config.restore(before);
			return false;
		}
	}
}
