package caveqol.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Bonus temporanei attivi (riga "bonus" di qol_bonus.sk): elenco con le barre, striscia di icone o sommati per statistica. */
public final class BonusPanel extends Panel {
	/** Config.bonusStyle */
	static final String[] STYLES = {"List", "Strip", "Totals"};
	private static final int GOLD = 0xFFFFAA00;
	private static final int DARK = 0xFF8A8A92;
	private static final int TRACK = 0xFF34343C;
	private static final int ROW = 16;

	/** stat: s = Mining Speed, f = Mining Fortune, o = altro (la parola è nel valore); total 0 = non scade. */
	private record Row(String icon, String name, char stat, String value, String stacks, long end, long total) {
		boolean timed() {
			return total > 0;
		}

		float left() {
			return timed() ? Math.clamp((end - System.currentTimeMillis()) / (float) total, 0, 1) : 1;
		}

		/** Accumuli, altrimenti il tempo che resta. */
		String side() {
			if (!stacks.isEmpty()) {
				return stacks;
			}
			if (!timed()) {
				return "";
			}
			long s = Math.max(0, (end - System.currentTimeMillis() + 999) / 1000);
			return s >= 60 ? clock(s) : s + "s";
		}

		int color() {
			return switch (icon) {
				case "ab_rush" -> 0xFFFF9A2E;
				case "ab_hunt", "damage" -> 0xFFFF5555;
				case "momentum" -> 0xFF5C9BFF;
				case "luck" -> 0xFF46DC78;
				case "tide" -> 0xFF3FE0D8;
				case "steady" -> 0xFFB478FF;
				case "lightning" -> 0xFFE08B5A;
				case "weather" -> 0xFFFFD25A;
				default -> 0xFFA0A0A8;
			};
		}
	}

	private List<Row> received = List.of();
	private List<Row> rows = List.of();
	private int speed;
	private int fortune;

	BonusPanel() {
		super("bonuses", SettingsScreen.BONUSES);
	}

	@Override
	protected Config.Spot spot() {
		return Config.get().bonuses;
	}

	@Override
	protected void reset() {
		received = List.of();
	}

	private static Row row(String icon, String name, char stat, String value, String stacks, double left, double total) {
		return new Row(icon, name, stat, value, stacks.equals("-") ? "" : stacks, System.currentTimeMillis() + Math.round(left * 1000), Math.round(total * 1000));
	}

	void handle(String line) {
		List<Row> now = new ArrayList<>();
		for (String part : line.split(" ;; ")) {
			String[] p = part.split("\\|");
			if (p.length == 2) {
				speed = (int) Double.parseDouble(p[0]);
				fortune = (int) Double.parseDouble(p[1]);
			} else if (p.length == 7) {
				now.add(row(p[0], p[1], p[2].charAt(0), p[3], p[4], Double.parseDouble(p[5]), Double.parseDouble(p[6])));
			}
		}
		received = List.copyOf(now);
	}

	private static int style() {
		return Config.get().bonusStyle;
	}

	private int valueWidth(Font font, Row r) {
		return font.width(r.value()) + (r.stat() == 'o' ? 0 : 12);
	}

	private static String shortValue(Row r) {
		int i = r.value().indexOf(' ');
		return i < 0 ? r.value() : r.value().substring(0, i);
	}

	private int cell(Font font) {
		int cell = 29;
		for (Row r : rows) {
			String side = r.stacks().isEmpty() ? r.side() : r.stacks().substring(0, r.stacks().indexOf('/'));
			cell = Math.max(cell, Math.max(font.width(shortValue(r)), font.width(side)) + 6);
		}
		return cell;
	}

	private List<Row> of(char stat) {
		return rows.stream().filter(r -> r.stat() == stat).toList();
	}

	@Override
	boolean headed() {
		return grouped || Config.get().bonusStyle != 1;
	}

	@Override
	protected boolean measure(Font font, boolean settings) {
		long now = System.currentTimeMillis();
		rows = received.stream().filter(r -> !r.timed() || r.end() > now).toList();
		if (rows.isEmpty() && settings) {
			rows = List.of(row("ab_rush", "Overdrive", 's', "+160%", "-", 11, 15), row("momentum", "Momentum", 's', "+20", "50/50", 8.5, 10),
					row("steady", "Side by Side", 's', "+8%", "2/2", 0, 0), row("luck", "Warm Hands", 'f', "+28", "14/20", 1.4, 3), row("weather", "Rich Veins", 'o', "+50% drops", "-", 192, 300));
			speed = 336;
			fortune = 28;
		}
		if (rows.isEmpty()) {
			return false;
		}
		if (style() == 1) {
			w = 4 + rows.size() * cell(font);
			h = grouped ? HEAD + 38 : 42;
			w = grouped ? Math.max(w, 100) : w;
			return true;
		}
		w = 130;
		for (Row r : rows) {
			w = Math.max(w, TEXT - 4 + font.width(r.name()) + 5 + font.width(r.side()) + 12 + valueWidth(font, r) + 5);
		}
		if (style() == 0) {
			h = HEAD + rows.size() * ROW + 1;
			return true;
		}
		h = HEAD;
		for (char stat : new char[] {'s', 'f', 'o'}) {
			int n = of(stat).size();
			h += n == 0 ? 0 : 12 + n * 11 + 3;
		}
		return true;
	}

	private static void icon10(GuiGraphicsExtractor g, String name, int x, int y) {
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/hotc/icon_" + name + ".png"), x, y, 0, 0, 10, 10, 16, 16);
	}

	private void value(GuiGraphicsExtractor g, Font font, Row r, int right, int y) {
		if (r.stat() != 'o') {
			icon10(g, r.stat() == 's' ? "speed" : "luck", right - 10, y - 1);
			right -= 12;
		}
		g.text(font, r.value(), right - font.width(r.value()), y, GOLD, true);
	}

	private static void bar(GuiGraphicsExtractor g, Row r, int x, int y, int width) {
		Look.bar(g, x, y, width, 2, r.left(), TRACK, r.color());
	}

	@Override
	protected void content(GuiGraphicsExtractor g, Font font, int line) {
		if (grouped || style() != 1) {
			icon10(g, "frenzy", 7, 6);
			g.text(font, "Bonuses", TEXT, 7, WHITE, true);
			Look.fill(g, 4, 21, w - 4, 22, line);
		}
		switch (style()) {
			case 1 -> strip(g, font);
			case 2 -> totals(g, font);
			default -> {
				int yy = HEAD;
				for (Row r : rows) {
					icon10(g, r.icon(), 6, yy);
					g.text(font, r.name(), TEXT - 4, yy + 1, WHITE, true);
					g.text(font, r.side(), TEXT + 1 + font.width(r.name()), yy + 1, GRAY, true);
					value(g, font, r, w - 5, yy + 1);
					bar(g, r, TEXT - 4, yy + 11, w - 5 - TEXT + 4);
					yy += ROW;
				}
			}
		}
	}

	private void strip(GuiGraphicsExtractor g, Font font) {
		int top = grouped ? HEAD - 3 : 0;
		int cell = (w - 4) / rows.size();
		int xx = 2;
		for (Row r : rows) {
			int mid = xx + cell / 2;
			String side = r.stacks().isEmpty() ? r.side() : r.stacks().substring(0, r.stacks().indexOf('/'));
			icon10(g, r.icon(), mid - 5, top + 5);
			g.text(font, shortValue(r), mid - font.width(shortValue(r)) / 2, top + 18, GOLD, true);
			g.text(font, side, mid - font.width(side) / 2, top + 28, GRAY, true);
			bar(g, r, xx + 3, top + 38, cell - 6);
			xx += cell;
		}
	}

	private void totals(GuiGraphicsExtractor g, Font font) {
		int yy = HEAD;
		for (char stat : new char[] {'s', 'f', 'o'}) {
			List<Row> group = of(stat);
			if (group.isEmpty()) {
				continue;
			}
			icon10(g, stat == 's' ? "speed" : stat == 'f' ? "luck" : "magic", 6, yy);
			g.text(font, stat == 's' ? "Mining Speed" : stat == 'f' ? "Mining Fortune" : "Other", TEXT - 4, yy + 1, WHITE, true);
			if (stat != 'o') {
				String total = "+" + String.format(java.util.Locale.ROOT, "%,d", stat == 's' ? speed : fortune);
				g.text(font, total, w - 5 - font.width(total), yy + 1, GOLD, true);
			}
			yy += 12;
			for (Row r : group) {
				g.text(font, r.name(), TEXT, yy + 1, GRAY, true);
				g.text(font, r.side(), TEXT + 5 + font.width(r.name()), yy + 1, DARK, true);
				g.text(font, r.value(), w - 5 - font.width(r.value()), yy + 1, DARK, true);
				yy += 11;
			}
			yy += 3;
		}
	}
}
