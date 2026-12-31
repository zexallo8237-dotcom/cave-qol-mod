package caveqol.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Timer (righe "timers" di qol_panels.sk): elenco con i nomi o striscia di icone. Un clic su un timer apre il suo menu. */
public final class TimersPanel extends Panel {
	/** Stile in Config.timerStyle. */
	static final String[] STYLES = {"Strip", "List"};
	private static final int ROW = 18;
	private static final int MIN_CELL = 34;

	/** kind: a = bonus attivo, w = attesa, r = attesa e poi pronto. */
	private record Row(String icon, char kind, long end, Component name) {
		private long left() {
			return Math.max(0, (end - System.currentTimeMillis() + 999) / 1000);
		}

		String time() {
			return kind == 'r' && left() == 0 ? "Ready" : clock(left());
		}

		int color() {
			return kind == 'a' ? YELLOW : kind == 'r' && left() == 0 ? GREEN : WHITE;
		}
	}

	private List<Row> received = List.of();
	private List<Row> rows = List.of();

	TimersPanel() {
		super("timers", SettingsScreen.TIMERS);
	}

	@Override
	protected Config.Spot spot() {
		return Config.get().timers;
	}

	@Override
	protected void reset() {
		received = List.of();
	}

	private static Row row(String icon, char kind, long seconds, String name) {
		return new Row(icon, kind, System.currentTimeMillis() + seconds * 1000, PinData.legacy(name));
	}

	/** "icona|tipo|secondi|nome ;; ..." o "-" */
	void handle(String line) {
		List<Row> now = new ArrayList<>();
		for (String part : line.split(" ;; ")) {
			String[] p = part.split("\\|", 4);
			if (p.length == 4) {
				now.add(row(p[0], p[1].charAt(0), Long.parseLong(p[2].trim()), p[3]));
			}
		}
		received = List.copyOf(now);
	}

	private static ItemStack stack(String key) {
		return switch (key) {
			case "#weather" -> PinData.model(Items.RAW_GOLD, "weather_rich_veins");
			case "#guild" -> PinData.model(PinData.vanilla("purple_banner"), "menu_guild");
			case "#paper" -> PinData.model(Items.PAPER, "menu_commissions");
			case "#surge" -> PinData.model(Items.PLAYER_HEAD, "pet_copper_golem");
			default -> PinData.item(key);
		};
	}

	private static boolean strip() {
		return Config.get().timerStyle == 0;
	}

	private int cell(Font font) {
		int cell = MIN_CELL;
		for (Row r : rows) {
			cell = Math.max(cell, font.width(r.time()) + 10);
		}
		return cell;
	}

	@Override
	boolean headed() {
		return grouped || !strip();
	}

	@Override
	protected boolean measure(Font font, boolean settings) {
		rows = received.isEmpty() && settings ? List.of(row("#weather", 'a', 192, "&6Rich Veins"), row("#guild", 'w', 2480, "New guild quests"),
				row("#paper", 'r', 0, "Commission change"), row("#surge", 'w', 24, "Copper Surge")) : received;
		if (Panel.GUILD.showsTime()) {
			rows = rows.stream().filter(r -> !r.icon().equals("guild_menu")).toList();
		}
		if (rows.isEmpty()) {
			return false;
		}
		if (strip()) {
			w = 4 + rows.size() * cell(font);
			// in un gruppo serve un titolo da trascinare
			h = grouped ? HEAD + 30 : 32;
			w = grouped ? Math.max(w, 90) : w;
			return true;
		}
		w = 120;
		for (Row r : rows) {
			w = Math.max(w, TEXT + font.width(r.name()) + 14 + Math.max(font.width("00:00"), font.width(r.time())) + 5);
		}
		h = HEAD + rows.size() * ROW;
		return true;
	}

	@Override
	protected void content(GuiGraphicsExtractor g, Font font, int line) {
		if (grouped || !strip()) {
			icon(g, "timers", 4, 3);
			g.text(font, "Timers", TEXT, 7, WHITE, true);
			Look.fill(g, 4, 21, w - 4, 22, line);
		}
		if (strip()) {
			int top = grouped ? HEAD - 2 : 0;
			int cell = (w - 4) / rows.size();
			int xx = 2;
			int hover = over ? hovered() : -1;
			for (Row r : rows) {
				if (hover >= 0 && r == rows.get(hover)) {
					Look.fill(g, xx, top + 1, xx + cell, h - 1, 0x28FFFFFF);
				}
				rowIcon(g, r.icon(), xx + cell / 2 - 8, top + 3);
				String time = r.time();
				g.text(font, time, xx + (cell - font.width(time)) / 2, top + 21, r.color(), true);
				xx += cell;
			}
			return;
		}
		int yy = HEAD - 1;
		int hover = over ? hovered() : -1;
		for (Row r : rows) {
			if (hover >= 0 && r == rows.get(hover)) {
				Look.fill(g, 1, yy - 1, w - 1, yy + ROW - 1, 0x28FFFFFF);
			}
			rowIcon(g, r.icon(), 4, yy);
			g.text(font, r.name(), TEXT, yy + 4, WHITE, true);
			String time = r.time();
			g.text(font, time, w - 5 - font.width(time), yy + 4, r.color(), true);
			yy += ROW;
		}
	}

	/** Timer sotto il mouse, o -1. */
	private int hovered() {
		boolean strip = strip();
		if (grouped || !strip) {
			if (my < HEAD - 2) {
				return -1;
			}
		}
		int i = (int) Math.floor(strip ? (mx - 2) / ((w - 4) / rows.size()) : (my - (HEAD - 2)) / ROW);
		return i >= 0 && i < rows.size() ? i : -1;
	}

	/** Le abilità del piccone usano il disegno dell'albero senza la cornice, che qui uscirebbe dalla riga. */
	private void rowIcon(GuiGraphicsExtractor g, String icon, int x, int y) {
		if (icon.equals("t_throw") || icon.equals("t_rush") || icon.equals("t_hunt")) {
			g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/hotc/icon_ab_" + icon.substring(2) + ".png"),
					x + 3, y + 3, 0, 0, 10, 10, 16, 16);
		} else if (icon.startsWith("t_rod_")) {
			// abilità della canna: il nome dell'icona dell'albero
			g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/hotc/icon_" + icon.substring(6) + ".png"),
					x + 3, y + 3, 0, 0, 10, 10, 16, 16);
		} else {
			g.item(stack(icon), x, y);
		}
	}

	@Override
	protected void clicked(int button) {
		int i = hovered();
		if (i < 0 || button > 1) {
			return;
		}
		// un timer nuovo in qolTimers (qol_panels.sk) va aggiunto anche qui
		String icon = rows.get(i).icon();
		switch (icon) {
			case "guild_menu", "#guild" -> menu("Guild Quests", "guild quests");
			case "comm_menu", "#paper" -> menu("Commissions", "commissions");
			case "t_surge", "t_sonic", "#surge" -> menu("Pets", "pets");
			case "t_throw", "t_rush", "t_hunt" -> menu("Pickaxe Ability", "ability");
			case "t_seismic" -> menu("Armor Wardrobe", "wardrobe");
			default -> {
				if (icon.startsWith("t_rod_")) {
					menu("Rod Ability", "rodability");
				} else if (icon.startsWith("weather_") || icon.equals("#weather")) {
					menu("Cave Weather", "weathers");
				}
			}
		}
	}
}
