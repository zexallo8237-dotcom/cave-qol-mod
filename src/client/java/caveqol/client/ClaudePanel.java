package caveqol.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

/**
 * Cosa sta facendo Claude e a che passo è (righe "claude", claude_panel.sk). Il
 * server lo manda solo agli owner. Finito il lavoro sparisce dopo 5 minuti; se
 * aspetta una scelta resta. Gli agenti che lavorano insieme a lui sono rami che
 * partono dal passo attuale.
 */
public final class ClaudePanel extends Panel {
	private static final int WIDTH = 168;
	private static final int MAX_WIDTH = 220;
	private static final long DONE_MILLIS = 5 * 60_000;
	/** Un lavoro senza notizie da tanto si è interrotto. */
	private static final long LOST_MILLIS = 30 * 60_000;
	private static final int DIM = 0xFF787882;
	private static final int GOLD = 0xFFFFAA00;
	private static final int BLUE = 0xFF55DDFF;

	/** Colori dei robottini: chiaro (anche nome e ramo) e scuro. */
	private static final int[][] AGENT_COLORS = {{0xFFFF9ECF, 0xFFA84F7C}, {0xFF8FC4FF, 0xFF3F6FB0}, {0xFFFFD866, 0xFFA07820}, {0xFFC39BFF, 0xFF7048B0}, {0xFF7FE0B0, 0xFF3C8A66}};
	private static final int MAX_AGENTS = AGENT_COLORS.length;
	/** Nome più lungo di così: tagliato, per lasciare posto a quello che fa. */
	private static final int AGENT_NAME = 60;

	/** state: 'w' lavora, 'a' aspetta, 'd' finito. */
	private record Agent(String name, char state, String text, int color) {
	}

	private record Work(String state, int step, long start, long seen, String title, List<String> steps, List<String> lines, List<String> next, List<Agent> agents) {
	}

	private static final Work EXAMPLE = new Work("work", 3, 0, 0, "Enchanting screen",
			List.of("Read how menus work", "Draw the new screen", "Send data from server", "Test in the game"), List.of(), List.of("Mining rewards 20-60"), List.of());

	private boolean allowed;
	private Work received;
	private Work shown = EXAMPLE;
	private List<FormattedCharSequence> lines = List.of();

	ClaudePanel() {
		super("claude", SettingsScreen.CLAUDE);
	}

	/** Il giocatore è owner: il riquadro compare nelle impostazioni. */
	boolean allowed() {
		return allowed;
	}

	@Override
	protected Config.Spot spot() {
		return Config.get().claude;
	}

	@Override
	protected void reset() {
		allowed = false;
		received = null;
	}

	/** "owner" o "stato ;; passo ;; secondi dall'inizio ;; secondi dall'ultima notizia ;; titolo ;; S.. ;; M.. ;; N.. ;; A<nome>~<w|a|d>~<testo>" */
	void handle(String line) {
		allowed = true;
		String[] p = line.split(" ;; ");
		if (p.length < 5) {
			return;
		}
		long now = System.currentTimeMillis();
		List<String> steps = new ArrayList<>();
		List<String> lines = new ArrayList<>();
		List<String> next = new ArrayList<>();
		List<Agent> agents = new ArrayList<>();
		for (int i = 5; i < p.length; i++) {
			String text = p[i].strip();
			if (text.isEmpty()) {
				continue;
			}
			if (text.charAt(0) == 'A') {
				String[] a = text.substring(1).split("~", 3);
				if (a.length == 3 && !a[1].isEmpty() && agents.size() < MAX_AGENTS) {
					agents.add(new Agent(a[0], a[1].charAt(0), a[2], -1));
				}
			} else {
				(text.charAt(0) == 'S' ? steps : text.charAt(0) == 'M' ? lines : next).add(text.substring(1));
			}
		}
		agents = colored(agents);
		received = new Work(p[0], Integer.parseInt(p[1]), now - Long.parseLong(p[2]) * 1000, now - Long.parseLong(p[3]) * 1000, p[4],
				List.copyOf(steps), List.copyOf(lines), List.copyOf(next), List.copyOf(agents));
	}

	/** Un agente tiene il suo colore finché c'è, anche se ne spariscono altri. */
	private List<Agent> colored(List<Agent> agents) {
		int[] colors = new int[agents.size()];
		boolean[] used = new boolean[MAX_AGENTS];
		for (int i = 0; i < colors.length; i++) {
			colors[i] = -1;
			for (Agent old : received == null ? List.<Agent>of() : received.agents()) {
				if (old.name().equals(agents.get(i).name()) && !used[old.color()]) {
					colors[i] = old.color();
					used[old.color()] = true;
					break;
				}
			}
		}
		List<Agent> out = new ArrayList<>();
		for (int i = 0; i < colors.length; i++) {
			int c = colors[i];
			if (c < 0) {
				c = 0;
				while (used[c]) {
					c++;
				}
				used[c] = true;
			}
			Agent a = agents.get(i);
			out.add(new Agent(a.name(), a.state(), a.text(), c));
		}
		return out;
	}

	private boolean visible() {
		if (received == null) {
			return false;
		}
		long age = System.currentTimeMillis() - received.seen();
		return switch (received.state()) {
			case "ask" -> true;
			case "done" -> age < DONE_MILLIS;
			case "work" -> age < LOST_MILLIS;
			default -> false;
		};
	}

	private String status() {
		if (shown.state().equals("ask")) {
			return "Your turn";
		}
		if (shown.state().equals("done")) {
			return "Done";
		}
		if (shown == EXAMPLE) {
			return "2m 10s";
		}
		long s = Math.max(0, (System.currentTimeMillis() - shown.start()) / 1000);
		return s >= 3600 ? s / 3600 + "h " + s / 60 % 60 + "m" : s >= 60 ? s / 60 + "m " + s % 60 + "s" : s + "s";
	}

	private int finished() {
		return shown.state().equals("work") ? Math.max(0, shown.step() - 1) : shown.state().equals("done") ? shown.steps().size() : Math.min(shown.step(), shown.steps().size());
	}

	private boolean working() {
		return shown.state().equals("work");
	}

	@Override
	protected boolean measure(Font font, boolean settings) {
		if (!allowed || !visible() && !settings) {
			return false;
		}
		shown = visible() ? received : EXAMPLE;
		w = Math.max(WIDTH, 5 + font.width(shown.title()) + 14 + font.width("10/10") + 5);
		if (working()) {
			for (String s : shown.steps()) {
				w = Math.max(w, 16 + font.width(s) + 5);
			}
			for (Agent a : shown.agents()) {
				w = Math.max(w, agentText(font) + font.width(a.text()) + 14);
			}
		}
		for (String s : shown.next()) {
			w = Math.max(w, 5 + font.width(s) + 5);
		}
		w = Math.min(w, MAX_WIDTH);
		List<FormattedCharSequence> split = new ArrayList<>();
		for (String s : shown.lines()) {
			split.addAll(font.split((FormattedText) Component.literal(s), w - 10));
		}
		lines = split;
		h = HEAD + 18 + (working() ? shown.steps().size() + shown.agents().size() : lines.size()) * 11 + (shown.next().isEmpty() ? 0 : 17 + shown.next().size() * 11) + 1;
		return true;
	}

	@Override
	protected void content(GuiGraphicsExtractor g, Font font, int line) {
		int right = w - 5;
		icon(g, "claude", 4, 3);
		g.text(font, "Claude", TEXT, 7, WHITE, true);
		String status = status();
		g.text(font, status, right - font.width(status), 7, status.equals("Your turn") ? GOLD : status.equals("Done") ? GREEN : GRAY, true);
		Look.fill(g, 4, 21, w - 4, 22, line);
		int size = shown.steps().size();
		String count = (shown.state().equals("done") ? size : Math.min(shown.step(), size)) + "/" + size;
		g.text(font, count, right - font.width(count), HEAD, WHITE, true);
		g.text(font, font.plainSubstrByWidth(shown.title(), right - 5 - font.width(count) - 8), 5, HEAD, YELLOW, true);
		// un pezzo per passo
		int bar = right - 5;
		for (int i = 0; i < size; i++) {
			int from = 5 + (bar + 2) * i / size;
			int to = 5 + (bar + 2) * (i + 1) / size - 2;
			Look.fill(g, from, HEAD + 11, to, HEAD + 14, i < finished() ? 0xFF46DC78 : i == finished() && working() ? 0xFF5C9BFF : 0xFF3A3A42);
		}
		int yy = HEAD + 18;
		if (working()) {
			// il passo attuale; senza un passo in corso gli agenti vanno in fondo
			int from = Math.min(finished(), size - 1);
			if (size == 0) {
				yy = agents(g, font, yy, false, false);
			}
			for (int i = 0; i < size; i++) {
				int state = Integer.compare(i, finished());
				mark(g, 5, yy, state);
				g.text(font, font.plainSubstrByWidth(shown.steps().get(i), right - 16), 16, yy, state == 0 ? WHITE : state < 0 ? GRAY : DIM, true);
				yy += 11;
				if (i == from) {
					yy = agents(g, font, yy, true, i < size - 1);
				}
			}
		} else {
			for (FormattedCharSequence s : lines) {
				g.text(font, s, 5, yy, WHITE, true);
				yy += 11;
			}
		}
		if (!shown.next().isEmpty()) {
			Look.fill(g, 4, yy + 1, w - 4, yy + 2, line);
			g.text(font, "Up next", 5, yy + 6, GRAY, true);
			yy += 17;
			for (String s : shown.next()) {
				g.text(font, font.plainSubstrByWidth(s, right - 5), 5, yy, WHITE, true);
				yy += 11;
			}
		}
	}

	/** Dove comincia quello che fanno gli agenti: incolonnato dopo il nome più lungo. */
	private int agentText(Font font) {
		int name = 0;
		for (Agent a : shown.agents()) {
			name = Math.max(name, Math.min(AGENT_NAME, font.width(a.name())));
		}
		return 28 + name + 4;
	}

	/** Un ramo per agente, da y in giù; before/after = c'è un passo sopra/sotto a cui unire il tronco. @return la riga dopo */
	private int agents(GuiGraphicsExtractor g, Font font, int y, boolean before, boolean after) {
		List<Agent> agents = shown.agents();
		if (agents.isEmpty()) {
			return y;
		}
		int end = y + agents.size() * 11;
		Look.fill(g, 8, before ? y - 3 : y + 3, 9, after ? end : end - 8, 0xFF5C9BFF);
		int text = agentText(font);
		int mark = w - 13;
		for (Agent a : agents) {
			int color = AGENT_COLORS[a.color()][0];
			Look.fill(g, 8, y + 3, 15, y + 4, color);
			robot(g, 16, y, a);
			g.text(font, font.plainSubstrByWidth(a.name(), AGENT_NAME), 28, y, color, true);
			g.text(font, font.plainSubstrByWidth(a.text(), mark - 1 - text), text, y, a.state() == 'd' ? GRAY : a.state() == 'a' ? GOLD : WHITE, true);
			mark(g, mark, y, a.state() == 'd' ? -1 : a.state() == 'a' ? 2 : 0);
			y += 11;
		}
		return y;
	}

	/** Robottino 9×7: occhi azzurri = lavora, gialli socchiusi = aspetta, verdi contenti = finito. */
	private static void robot(GuiGraphicsExtractor g, int x, int y, Agent a) {
		int light = AGENT_COLORS[a.color()][0];
		Look.fill(g, x + 4, y, x + 5, y + 1, light);
		Look.fill(g, x + 1, y + 1, x + 8, y + 2, light);
		Look.fill(g, x, y + 2, x + 1, y + 6, light);
		Look.fill(g, x + 8, y + 2, x + 9, y + 6, light);
		Look.fill(g, x + 1, y + 2, x + 8, y + 6, 0xFF1A1A1F);
		Look.fill(g, x + 1, y + 6, x + 8, y + 7, AGENT_COLORS[a.color()][1]);
		for (int eye = x + 2; eye <= x + 5; eye += 3) {
			if (a.state() == 'd') {
				boolean left = eye == x + 2;
				Look.fill(g, left ? eye + 1 : eye, y + 3, left ? eye + 2 : eye + 1, y + 4, GREEN);
				Look.fill(g, left ? eye : eye + 1, y + 4, left ? eye + 1 : eye + 2, y + 5, GREEN);
			} else if (a.state() == 'a') {
				Look.fill(g, eye, y + 4, eye + 2, y + 5, GOLD);
			} else {
				Look.fill(g, eye, y + 3, eye + 2, y + 4, BLUE);
				Look.fill(g, eye, y + 4, eye + 2, y + 5, 0xFF3893AA);
			}
		}
	}

	/** Prima del passo: spunta (-1), freccia (0) o quadratino vuoto (1); pausa (2) per un agente che aspetta. */
	private static void mark(GuiGraphicsExtractor g, int x, int y, int state) {
		if (state < 0) {
			int[] dy = {3, 4, 5, 4, 3, 2, 1};
			for (int i = 0; i < dy.length; i++) {
				Look.fill(g, x + i, y + dy[i], x + i + 1, y + dy[i] + 2, GREEN);
			}
		} else if (state == 0) {
			for (int i = 0; i < 4; i++) {
				Look.fill(g, x + 1 + i, y + i, x + 2 + i, y + 7 - i, BLUE);
			}
		} else if (state == 2) {
			Look.fill(g, x + 1, y + 1, x + 3, y + 6, GOLD);
			Look.fill(g, x + 4, y + 1, x + 6, y + 6, GOLD);
		} else {
			Look.outline(g, x + 1, y + 1, 5, 5, 0xFF5C5C68);
		}
	}
}
