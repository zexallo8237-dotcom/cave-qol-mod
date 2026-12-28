package caveqol.client;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Cosa sta facendo CaveBot, il bot di prova (righe "bot", bot_panel.sk; solo per gli
 * owner): l'ultimo obiettivo fatto, quello attuale con la barra, i due dopo e, sotto,
 * l'extra. Arancione = aspetta qualcosa, per esempio una collezione.
 */
public final class BotPanel extends Panel {
	private static final int WIDTH = 168;
	private static final int MAX_WIDTH = 220;
	/** Il bot scrive almeno ogni 20 secondi: senza notizie da più di così è uscito. */
	private static final long LOST_MILLIS = 90_000;
	private static final int BLUE = 0xFF55DDFF;
	private static final int ORANGE = 0xFFFFAA00;
	private static final int BAR = 0xFF46DC78;
	private static final int ROW = 22;
	private static final int NOW_ROW = 33;
	private static final int LEFT = 26;

	/** key è la chiave di PinData.item, "-" = niente; name solo se non è un oggetto. */
	private record Goal(String key, String name, int percent, String needs, boolean waiting, boolean active) {
		boolean none() {
			return key.equals("-");
		}
	}

	private record Data(String now, String done, Goal goal, List<String> next, Goal extra) {
	}

	private static final Data EXAMPLE = new Data("Mining Coal", "hardstone_pickaxe", new Goal("coal_pickaxe", "-", 62, "Coal 1,060/1,709", false, true),
			List.of("large_mining_sack", "collier_helmet"), new Goal("#hotc", "Iron Grip 4", 35, "Cobblestone 890/2,560", false, true));

	private Data received;
	private long seen;
	private Data shown = EXAMPLE;

	BotPanel() {
		super("bot", SettingsScreen.BOT);
	}

	@Override
	protected Config.Spot spot() {
		return Config.get().bot;
	}

	@Override
	protected void reset() {
		received = null;
	}

	/** "off" o i 13 campi di bot_panel.sk */
	void handle(String line) {
		String[] p = line.split(" ;; ", -1);
		if (p.length < 13) {
			received = null;
			return;
		}
		received = new Data(p[0], p[1], new Goal(p[2], "-", Integer.parseInt(p[3]), p[4], p[5].equals("1"), true),
				List.of(p[6], p[7]).stream().filter(k -> !k.equals("-")).toList(),
				new Goal(p[8], p[9], Integer.parseInt(p[10]), p[11], false, p[12].equals("1")));
		seen = System.currentTimeMillis();
	}

	private boolean visible() {
		return received != null && System.currentTimeMillis() - seen < LOST_MILLIS;
	}

	private ItemStack item(String key) {
		if (shown == EXAMPLE) {
			return switch (key) {
				case "hardstone_pickaxe", "coal_pickaxe" -> PinData.model(Items.STONE_PICKAXE, key);
				case "large_mining_sack" -> PinData.model(Items.PLAYER_HEAD, key);
				case "collier_helmet" -> PinData.model(Items.LEATHER_HELMET, key);
				default -> PinData.model(Items.HEART_OF_THE_SEA, "menu_hotc");
			};
		}
		return PinData.item(key);
	}

	/** Nome dell'oggetto; dalla chiave negli esempi o se l'oggetto non è ancora arrivato. */
	private String name(String key) {
		if (key.equals("-")) {
			return shown.goal().needs();
		}
		ItemStack stack = shown == EXAMPLE ? ItemStack.EMPTY : PinData.item(key);
		if (!stack.isEmpty()) {
			return stack.getHoverName().getString();
		}
		StringBuilder out = new StringBuilder();
		for (String word : key.split("_")) {
			out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
		}
		return out.toString();
	}

	private String name(Goal g) {
		return g.name().equals("-") ? name(g.key()) : g.name();
	}

	private static String needs(Goal g) {
		return g.waiting() ? "Needs " + g.needs() : g.needs();
	}

	@Override
	protected boolean measure(Font font, boolean settings) {
		if (!Panel.CLAUDE.allowed() || !visible() && !settings) {
			return false;
		}
		shown = visible() ? received : EXAMPLE;
		w = Math.max(WIDTH, TEXT + font.width("CaveBot") + 12 + font.width(shown.now()) + 5);
		if (!shown.done().equals("-")) {
			w = Math.max(w, LEFT + font.width(name(shown.done())) + 18);
		}
		w = Math.max(w, LEFT + Math.max(font.width(name(shown.goal())), font.width(needs(shown.goal()))) + 5);
		for (String k : shown.next()) {
			w = Math.max(w, LEFT + font.width(name(k)) + 5);
		}
		if (!shown.extra().none()) {
			w = Math.max(w, LEFT + Math.max(font.width(name(shown.extra())) + 8 + font.width("Extra"), font.width(shown.extra().needs())) + 5);
		}
		w = Math.min(w, MAX_WIDTH);
		h = HEAD - 1 + (shown.done().equals("-") ? 0 : ROW) + NOW_ROW + shown.next().size() * ROW - 3 + (shown.extra().none() ? 0 : 6 + (shown.extra().active() ? 27 : 21));
		return true;
	}

	@Override
	protected void content(GuiGraphicsExtractor g, Font font, int line) {
		int right = w - 5;
		icon(g, "bot", 4, 3);
		g.text(font, "CaveBot", TEXT, 7, WHITE, true);
		g.text(font, shown.now(), right - font.width(shown.now()), 7, BLUE, true);
		g.fill(4, 21, w - 4, 22, line);
		int y = HEAD - 1;
		if (!shown.done().equals("-")) {
			g.item(item(shown.done()), 5, y);
			text(g, font, name(shown.done()), y + 4, right - 14, GRAY);
			check(g, right - 8, y + 4);
			g.fill(12, y + 17, 13, y + ROW - 1, line);
			y += ROW;
		}
		goal(g, font, shown.goal(), y, right);
		if (!shown.next().isEmpty()) {
			g.fill(12, y + 17, 13, y + NOW_ROW - 1, line);
		}
		y += NOW_ROW;
		for (int i = 0; i < shown.next().size(); i++) {
			String k = shown.next().get(i);
			g.item(item(k), 5, y);
			text(g, font, name(k), y + 4, right, WHITE);
			if (i < shown.next().size() - 1) {
				g.fill(12, y + 17, 13, y + ROW - 1, line);
			}
			y += ROW;
		}
		Goal x = shown.extra();
		if (x.none()) {
			return;
		}
		y -= 3;
		g.fill(4, y, w - 4, y + 1, line);
		y += 5;
		g.text(font, "Extra", right - font.width("Extra"), y, GRAY, true);
		if (x.active()) {
			goal(g, font, x, y, right);
		} else {
			g.item(item(x.key()), 5, y);
			text(g, font, name(x), y, right - font.width("Extra") - 6, WHITE);
			text(g, font, x.needs(), y + 10, right, GRAY);
		}
	}

	/** Icona, nome, barra e cosa manca. */
	private void goal(GuiGraphicsExtractor g, Font font, Goal o, int y, int right) {
		g.item(o.none() ? ItemStack.EMPTY : item(o.key()), 5, y);
		text(g, font, name(o), y, right - (o == shown.extra() ? font.width("Extra") + 6 : 0), YELLOW);
		if (o.none()) {
			return;
		}
		g.fill(LEFT, y + 11, right, y + 14, 0xFF3A3A42);
		g.fill(LEFT, y + 11, LEFT + (right - LEFT) * o.percent() / 100, y + 14, o.waiting() ? ORANGE : BAR);
		text(g, font, needs(o), y + 17, right, o.waiting() ? ORANGE : WHITE);
	}

	private static void text(GuiGraphicsExtractor g, Font font, String s, int y, int right, int color) {
		g.text(font, font.plainSubstrByWidth(s, right - LEFT), LEFT, y, color, true);
	}

	private static void check(GuiGraphicsExtractor g, int x, int y) {
		int[] dy = {3, 4, 5, 4, 3, 2, 1};
		for (int i = 0; i < dy.length; i++) {
			g.fill(x + i, y + dy[i], x + i + 1, y + dy[i] + 2, GREEN);
		}
	}
}
