package caveqol.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Drop da cercare (righe "goals" di qol_panels.sk): quante uccisioni mancano al massimo. Un clic apre il Mob Index. */
public final class GoalsPanel extends Panel {
	/** Stile in Config.goalStyle: i primi due mostrano solo l'ultimo scelto. */
	static final String[] STYLES = {"List", "Full", "Compact"};
	private static final int ROW = 19;
	private static final int BAR = 0xFF2E2E35;
	private static final int GOLD = 0xFFFFAA00;

	private record Row(String icon, long done, long left, Component name, String mob) {
	}

	private List<Row> received = List.of();
	private List<Row> rows = List.of();

	GoalsPanel() {
		super("goals", SettingsScreen.GOALS);
	}

	@Override
	protected Config.Spot spot() {
		return Config.get().goals;
	}

	@Override
	protected void reset() {
		received = List.of();
	}

	private static Row row(String icon, long done, long left, String name, String mob) {
		return new Row(icon, done, left, PinData.legacy(name), mob);
	}

	/** "icona|fatte|mancanti|oggetto|mob ;; ..." o "-" */
	void handle(String line) {
		List<Row> now = new ArrayList<>();
		for (String part : line.split(" ;; ")) {
			String[] p = part.split("\\|", 5);
			if (p.length == 5) {
				now.add(row(p[0], Long.parseLong(p[1].trim()), Long.parseLong(p[2].trim()), p[3], p[4]));
			}
		}
		received = List.copyOf(now);
	}

	private static ItemStack stack(String key) {
		return switch (key) {
			case "#pearl" -> PinData.model(Items.PLAYER_HEAD, "abyssal_pearl");
			case "#gear" -> PinData.model(Items.PLAYER_HEAD, "rusted_gear");
			case "#fang" -> PinData.model(Items.PRISMARINE_SHARD, "zombie_fang");
			default -> PinData.item(key);
		};
	}

	private static int style() {
		return Config.get().goalStyle;
	}

	private boolean titled() {
		return grouped || style() == 0;
	}

	private static String left(Row r) {
		return r.left() <= 1 ? "Next kill!" : style() == 2 ? r.left() + " kills left" : r.left() + " left";
	}

	@Override
	boolean headed() {
		return titled();
	}

	@Override
	protected boolean measure(Font font, boolean settings) {
		rows = received.isEmpty() && settings ? List.of(row("#pearl", 146, 211, "&6Abyssal Pearl", "Drowned Keeper"),
				row("#gear", 130, 37, "&6Rusted Gear", "Iron Minotaur"), row("#fang", 15, 35, "&aStone Fang", "Mossy Golem")) : received;
		if (rows.isEmpty()) {
			return false;
		}
		Row r = rows.getFirst();
		int top = titled() ? HEAD - 2 : 0;
		w = titled() ? TEXT + font.width("Drop Goals") + 5 : 0;
		switch (style()) {
			case 1 -> {
				w = Math.max(w, Math.max(150, TEXT + Math.max(font.width(r.name()), font.width(r.mob())) + 5));
				h = top + 47;
			}
			case 2 -> {
				w = Math.max(w, Math.max(104, TEXT + font.width(left(r)) + 5));
				h = top + 22;
			}
			default -> {
				w = 150;
				h = top + 1 + rows.size() * ROW + 1;
			}
		}
		return true;
	}

	private static void bar(GuiGraphicsExtractor g, Row r, int x1, int x2, int y) {
		Look.bar(g, x1, y, x2 - x1, 4, (double) r.done() / Math.max(1, r.done() + r.left()), BAR, r.left() <= 1 ? GREEN : GOLD);
	}

	private static int color(Row r) {
		return r.left() <= 1 ? GREEN : YELLOW;
	}

	@Override
	protected void content(GuiGraphicsExtractor g, Font font, int line) {
		int top = 0;
		if (titled()) {
			g.item(PinData.model(Items.BOOK, "mob_index"), 4, 3);
			g.text(font, "Drop Goals", TEXT, 7, WHITE, true);
			Look.fill(g, 4, 21, w - 4, 22, line);
			top = HEAD - 2;
		}
		Row r = rows.getFirst();
		int right = w - 5;
		switch (style()) {
			case 1 -> {
				g.item(stack(r.icon()), 4, top + 4);
				g.text(font, r.name(), TEXT, top + 4, WHITE, true);
				g.text(font, r.mob(), TEXT, top + 14, GRAY, true);
				bar(g, r, 5, right, top + 27);
				String done = String.valueOf(r.done());
				g.text(font, done, 5, top + 35, WHITE, true);
				g.text(font, "/" + (r.done() + r.left()) + " kills", 5 + font.width(done), top + 35, GRAY, true);
				g.text(font, left(r), right - font.width(left(r)), top + 35, color(r), true);
			}
			case 2 -> {
				g.item(stack(r.icon()), 4, top + 3);
				g.text(font, left(r), TEXT, top + 4, color(r), true);
				bar(g, r, TEXT, right, top + 14);
			}
			default -> {
				int yy = top + 2;
				int bar = right - 58;
				for (Row one : rows) {
					g.item(stack(one.icon()), 4, yy);
					bar(g, one, TEXT, bar, yy + 6);
					String text = left(one);
					g.text(font, text, right - font.width(text), yy + 4, color(one), true);
					yy += ROW;
				}
			}
		}
	}

	@Override
	protected void clicked(int button) {
		if (button == 0 || button == 1) {
			menu("Mob Index", "mobindex");
		}
	}
}
