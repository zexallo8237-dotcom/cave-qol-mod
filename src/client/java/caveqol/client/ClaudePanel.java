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
 * aspetta una scelta resta.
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

	private record Work(String state, int step, long start, long seen, String title, List<String> steps, List<String> lines, List<String> next) {
	}

	private static final Work EXAMPLE = new Work("work", 3, 0, 0, "Enchanting screen",
			List.of("Read how menus work", "Draw the new screen", "Send data from server", "Test in the game"), List.of(), List.of("Mining rewards 20-60"));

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

	/** "owner" o "stato ;; passo ;; secondi dall'inizio ;; secondi dall'ultima notizia ;; titolo ;; S.. ;; M.. ;; N.." */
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
		for (int i = 5; i < p.length; i++) {
			String text = p[i].strip();
			if (!text.isEmpty()) {
				(text.charAt(0) == 'S' ? steps : text.charAt(0) == 'M' ? lines : next).add(text.substring(1));
			}
		}
		received = new Work(p[0], Integer.parseInt(p[1]), now - Long.parseLong(p[2]) * 1000, now - Long.parseLong(p[3]) * 1000, p[4],
				List.copyOf(steps), List.copyOf(lines), List.copyOf(next));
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
		h = HEAD + 18 + (working() ? shown.steps().size() : lines.size()) * 11 + (shown.next().isEmpty() ? 0 : 17 + shown.next().size() * 11) + 1;
		return true;
	}

	@Override
	protected void content(GuiGraphicsExtractor g, Font font, int line) {
		int right = w - 5;
		icon(g, "claude", 4, 3);
		g.text(font, "Claude", TEXT, 7, WHITE, true);
		String status = status();
		g.text(font, status, right - font.width(status), 7, status.equals("Your turn") ? GOLD : status.equals("Done") ? GREEN : GRAY, true);
		g.fill(4, 21, w - 4, 22, line);
		int size = shown.steps().size();
		String count = (shown.state().equals("done") ? size : Math.min(shown.step(), size)) + "/" + size;
		g.text(font, count, right - font.width(count), HEAD, WHITE, true);
		g.text(font, font.plainSubstrByWidth(shown.title(), right - 5 - font.width(count) - 8), 5, HEAD, YELLOW, true);
		// un pezzo per passo
		int bar = right - 5;
		for (int i = 0; i < size; i++) {
			int from = 5 + (bar + 2) * i / size;
			int to = 5 + (bar + 2) * (i + 1) / size - 2;
			g.fill(from, HEAD + 11, to, HEAD + 14, i < finished() ? 0xFF46DC78 : i == finished() && working() ? 0xFF5C9BFF : 0xFF3A3A42);
		}
		int yy = HEAD + 18;
		if (working()) {
			for (int i = 0; i < size; i++) {
				int state = Integer.compare(i, finished());
				mark(g, 5, yy, state);
				g.text(font, font.plainSubstrByWidth(shown.steps().get(i), right - 16), 16, yy, state == 0 ? WHITE : state < 0 ? GRAY : DIM, true);
				yy += 11;
			}
		} else {
			for (FormattedCharSequence s : lines) {
				g.text(font, s, 5, yy, WHITE, true);
				yy += 11;
			}
		}
		if (!shown.next().isEmpty()) {
			g.fill(4, yy + 1, w - 4, yy + 2, line);
			g.text(font, "Up next", 5, yy + 6, GRAY, true);
			yy += 17;
			for (String s : shown.next()) {
				g.text(font, font.plainSubstrByWidth(s, right - 5), 5, yy, WHITE, true);
				yy += 11;
			}
		}
	}

	/** Prima del passo: spunta (-1), freccia (0) o quadratino vuoto (1). */
	private static void mark(GuiGraphicsExtractor g, int x, int y, int state) {
		if (state < 0) {
			int[] dy = {3, 4, 5, 4, 3, 2, 1};
			for (int i = 0; i < dy.length; i++) {
				g.fill(x + i, y + dy[i], x + i + 1, y + dy[i] + 2, GREEN);
			}
		} else if (state == 0) {
			for (int i = 0; i < 4; i++) {
				g.fill(x + 1 + i, y + i, x + 2 + i, y + 7 - i, BLUE);
			}
		} else {
			g.outline(x + 1, y + 1, 5, 5, 0xFF5C5C68);
		}
	}
}
