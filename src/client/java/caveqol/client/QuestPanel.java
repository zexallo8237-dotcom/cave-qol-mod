package caveqol.client;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Righe con la barra: Commissions (righe "comms"), quest della guild ("guild") e Guild Sack ("gsack"). Un clic apre il menu. */
public final class QuestPanel extends Panel {
	private static final int ROW = 23;
	private static final int MIN_WIDTH = 150;
	private static final int BAR = 0xFF2E2E35;
	private static final int OFF = 0xFF74747E;
	/** Config.sackRows */
	static final String[] ROWS = {"3 Closest", "5 Closest", "All"};
	private static final int[] LIMITS = {3, 5, 0};

	/** Un incarico; icon è la chiave di PinData.item. */
	private record Row(String icon, long done, long total, Component text, boolean off) {
		String count(boolean sack) {
			if (sack) {
				return done >= total ? "MAX" : amount(done) + "/" + amount(total);
			}
			NumberFormat f = NumberFormat.getIntegerInstance(Locale.US);
			return f.format(done) + "/" + f.format(total);
		}
	}

	private final String title;
	private final String menu;
	private final String command;
	private final String icon;
	private final Item fallback;
	private final Supplier<Config.Spot> spot;
	private final List<Row> example;
	private final boolean timed;
	/** Righe da mostrare per la Guild Sack, le più vicine al prossimo livello (0 = tutte); null per gli incarichi. */
	private final IntSupplier limit;
	private List<Row> received = List.of();
	private List<Row> rows = List.of();
	/** Quando cambiano le quest (System.currentTimeMillis). */
	private long end;

	private QuestPanel(String id, int tab, String title, String menu, String command, String icon, Item fallback, boolean timed, IntSupplier limit, Supplier<Config.Spot> spot, List<Row> example) {
		super(id, tab);
		this.title = title;
		this.menu = menu;
		this.command = command;
		this.icon = icon;
		this.fallback = fallback;
		this.timed = timed;
		this.limit = limit;
		this.spot = spot;
		this.example = example;
	}

	private static Row row(String icon, long done, long total, String text) {
		// "!" davanti: adesso non può andare avanti (incarico del weather senza weather)
		boolean off = text.startsWith("!");
		return new Row(icon, done, total, PinData.legacy(off ? text.substring(1) : text), off);
	}

	static QuestPanel commissions() {
		return new QuestPanel("commissions", SettingsScreen.COMMISSIONS, "Commissions", "Commissions", "commissions", "comm_menu", Items.PAPER, false, null, () -> Config.get().commissions,
				List.of(row("#pick", 96, 150, "Mine Iron Ore"), row("#sword", 1, 3, "Kill Iron Husks")));
	}

	static QuestPanel guild() {
		return new QuestPanel("guild", SettingsScreen.GUILD, "Guild Quests", "Guild Quests", "guild quests", "guild_menu", PinData.vanilla("purple_banner"), true, null, () -> Config.get().guildQuests,
				List.of(row("#pick", 412, 600, "Mine any node"), row("#sword", 9, 15, "&9Kill ore mobs"), row("#paper", 2, 2, "Commissions")));
	}

	static QuestPanel sack() {
		return new QuestPanel("sack", SettingsScreen.SACK, "Guild Sack", "Guild Sack", "guild sack", "sack_menu", PinData.vanilla("purple_banner"), false, () -> LIMITS[Config.get().sackRows], () -> Config.get().guildSack,
				List.of(row("#iron", 8420, 10000, "Iron &7I ➜ II"), row("#coal", 61200, 100000, "Coal &7II ➜ III"), row("#gold", 310, 1000, "Gold &7➜ I")));
	}

	/** 8,420 → 8.4k, arrotondato per difetto: 9,999 non deve sembrare già 10k. */
	static String amount(long n) {
		if (n < 1000) {
			return String.valueOf(n);
		}
		double unit = n >= 1000000 ? 1000000 : 1000;
		double v = n / unit;
		v = v >= 100 ? Math.floor(v) : Math.floor(v * 10) / 10;
		return (v == (long) v ? String.valueOf((long) v) : String.valueOf(v)) + (unit > 1000 ? "M" : "k");
	}

	@Override
	protected Config.Spot spot() {
		return spot.get();
	}

	@Override
	protected void reset() {
		received = List.of();
	}

	/** "[secondi ;; ]icona|fatti|totale|testo ;; ..." o "-" */
	void handle(String line) {
		List<Row> now = new ArrayList<>();
		for (String part : line.split(" ;; ")) {
			String[] p = part.split("\\|", 4);
			if (p.length == 4) {
				now.add(row(p[0], Long.parseLong(p[1].trim()), Long.parseLong(p[2].trim()), p[3]));
			} else if (timed && !part.equals("-")) {
				end = System.currentTimeMillis() + Long.parseLong(part.trim()) * 1000;
			}
		}
		received = List.copyOf(now);
	}

	/** Le risorse più vicine al prossimo livello, quelle al massimo in fondo. */
	private static List<Row> closest(List<Row> rows, int limit) {
		return rows.stream().sorted(Comparator.comparingDouble(r -> r.done() >= r.total() ? 1 : -(double) r.done() / r.total())).limit(limit == 0 ? rows.size() : limit).toList();
	}

	private static ItemStack stack(String key) {
		return switch (key) {
			case "#pick" -> PinData.model(Items.STONE_PICKAXE, "guide_mining");
			case "#sword" -> PinData.model(Items.ROTTEN_FLESH, "guide_mobs");
			case "#iron" -> new ItemStack(Items.IRON_INGOT);
			case "#coal" -> new ItemStack(Items.COAL);
			case "#gold" -> new ItemStack(Items.GOLD_INGOT);
			case "#paper" -> PinData.model(Items.PAPER, "menu_commissions");
			default -> PinData.item(key);
		};
	}

	private String time() {
		if (!timed) {
			return "";
		}
		return rows == example ? "41:20" : clock(Math.max(0, (end - System.currentTimeMillis() + 999) / 1000));
	}

	@Override
	protected boolean measure(Font font, boolean settings) {
		// nelle impostazioni, senza incarichi, si vede un esempio
		rows = received.isEmpty() && settings ? example : received;
		if (limit != null && rows != example) {
			rows = closest(rows, limit.getAsInt());
		}
		if (rows.isEmpty()) {
			return false;
		}
		w = Math.max(MIN_WIDTH, TEXT + font.width(title) + (timed ? 12 + font.width("00:00") : 0) + 5);
		for (Row r : rows) {
			w = Math.max(w, TEXT + font.width(r.text()) + 10 + font.width(r.count(limit != null)) + 5);
		}
		h = HEAD + rows.size() * ROW;
		return true;
	}

	@Override
	protected void content(GuiGraphicsExtractor g, Font font, int line) {
		ItemStack head = PinData.item(icon);
		g.item(head.isEmpty() ? PinData.model(fallback, timed || limit != null ? "menu_guild" : "menu_commissions") : head, 4, 3);
		g.text(font, title, TEXT, 7, WHITE, true);
		int right = w - 5;
		String time = time();
		g.text(font, time, right - font.width(time), 7, GRAY, true);
		g.fill(4, 21, w - 4, 22, line);
		int yy = HEAD - 1;
		for (Row r : rows) {
			ItemStack stack = stack(r.icon());
			if (!stack.isEmpty()) {
				g.item(stack, 4, yy);
				if (r.off()) {
					g.nextStratum();
					g.fill(4, yy, 20, yy + 16, 0xB016161A);
				}
			}
			if (r.off()) {
				g.text(font, r.text().getString().replaceAll("§.", ""), TEXT, yy + 2, OFF, true);
			} else {
				g.text(font, r.text(), TEXT, yy + 2, WHITE, true);
			}
			String count = r.count(limit != null);
			g.text(font, count, right - font.width(count), yy + 2, r.off() ? OFF : r.done() >= r.total() ? GREEN : YELLOW, true);
			g.fill(TEXT, yy + 13, right, yy + 16, BAR);
			int filled = r.total() <= 0 ? 0 : (int) Math.min(right - TEXT, (right - TEXT) * r.done() / r.total());
			g.fill(TEXT, yy + 13, TEXT + filled, yy + 16, r.off() ? OFF : GREEN);
			yy += ROW;
		}
	}

	@Override
	protected void clicked(int button) {
		if (button == 0 || button == 1) {
			menu(menu, command);
		}
	}
}
