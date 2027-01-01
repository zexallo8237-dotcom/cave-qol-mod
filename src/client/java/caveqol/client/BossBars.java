package caveqol.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Le boss bar in alto, come riquadri: weather (caverna e laghi), penalità per la morte, boss e giganti.
 * Il server manda solo le boss bar di sempre e qui si riconoscono dal titolo, quindi la forma dei titoli non va cambiata:
 * "Nome - m:ss" (con "(Parrot)" o "(Guild)" per le code personali) in weather.sk e fishing_weather.sk, "Weakened - ... - m:ss" in
 * death_penalty.sk, "NOME | fase | vita/massimo❤" in boss.sk e giants.sk, "Nome 62%" per la seconda barra dei boss.
 * Un weather nuovo va aggiunto in WEATHERS e un boss nuovo in BOSSES, altrimenti restano senza riquadro o senza icona.
 */
public final class BossBars {
	static final String[] MODES = {"Panel", "Panel with Effect", "Vanilla"};
	private static final Pattern TITLE = Pattern.compile("(.+?)(?: (\\(\\w+\\)))? - (\\d+:\\d\\d)");
	private static final Pattern WEAK = Pattern.compile("(Weakened)(!)? - (.+) - (\\d+:\\d\\d)");
	private static final Pattern BOSS = Pattern.compile("(.+?) \\| (.+) \\| ([\\d,.]+)/([\\d,.]+)❤");
	private static final Pattern PART = Pattern.compile("(.+) (\\d+%)");
	private static final Map<String, Identifier> BOSSES = Map.of(
			"CHIMERA", Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/icon/boss_chimera.png"),
			"KRAKEN", Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/icon/boss_kraken.png"));
	private static final int BOSS_W = 220;
	private static final int LOST = 0xFFFFF0D0;
	private static final int TEXT = 25;

	/** Oggetto vanilla e icona del pack (MENU_ICONS in make_skill_pack.py), effetto come in weather.sk e fishing_weather.sk. */
	private record Weather(String item, String icon, String effect) {
	}

	private static final Map<String, Weather> WEATHERS = Map.of(
			"Rich Veins", new Weather("raw_gold", "weather_rich_veins", "\u00d71.5 drops"),
			"Blood Moon", new Weather("redstone", "weather_blood_moon", "\u00d73 rare mobs"),
			"Tremor", new Weather("rotten_flesh", "weather_tremor", "\u00d73 mobs"),
			"Seismic Surge", new Weather("golden_pickaxe", "weather_seismic_surge", "+25% Speed"),
			"Crystal Storm", new Weather("amethyst_shard", "weather_crystal_storm", "+1% Treasure"),
			"Shoaling", new Weather("cod", "weather_shoaling", "50% faster bites"),
			"Silver Rain", new Weather("ghast_tear", "weather_silver_rain", "\u00d72 rare fish"),
			"Twin Current", new Weather("nautilus_shell", "weather_twin_current", "+25 Fortune"),
			"Monster Tide", new Weather("rotten_flesh", "weather_monster_tide", "\u00d73 monsters"));
	private static final Map<String, ItemStack> ICONS = new HashMap<>();
	private static final ItemStack WEAKENED = PinData.model(Items.BONE, "menu_weakened");
	private static int bottom;
	private static long drawn;

	/** La vita appena tolta, che resta chiara per un attimo. */
	private static final class Lost {
		float shown;
		long since;
		long last;
	}

	private static final Map<UUID, Lost> LOSSES = new HashMap<>();

	/** La boss bar vanilla: la disegna il mixin, che ha i metodi del gioco. */
	public interface Vanilla {
		void draw(GuiGraphicsExtractor g, int x, int y, LerpingBossEvent event);
	}

	private BossBars() {
	}

	/** Una riga del riquadro; kind è una delle tre forme di titolo. */
	private record Row(LerpingBossEvent event, Matcher title, Pattern kind) {
		/** Senza il bordo di sotto, che è la linea che la divide dalla prossima. */
		int height() {
			return kind == BOSS ? 33 : kind == PART ? 15 : 21;
		}
	}

	private static Matcher weather(String title) {
		if (Config.get().weatherBar == 2) {
			return null;
		}
		Matcher m = TITLE.matcher(title);
		if (m.matches() && WEATHERS.containsKey(m.group(1))) {
			return m;
		}
		m = WEAK.matcher(title);
		return m.matches() ? m : null;
	}

	private static Matcher boss(String title) {
		Matcher m = BOSS.matcher(title);
		return Config.get().bossPanels && m.matches() ? m : null;
	}

	/** Ordine dall'alto: boss, la sua seconda barra, giganti, weather, penalità e in fondo quelle che restano vanilla. */
	private static int place(LerpingBossEvent event) {
		String title = event.getName().getString();
		if (BOSS.matcher(title).matches()) {
			return title.startsWith("Giant ") ? 2 : 0;
		}
		return PART.matcher(title).matches() ? 1 : WEAK.matcher(title).matches() ? 4 : TITLE.matcher(title).matches() ? 3 : 5;
	}

	/** @return true se le barre le ha disegnate la mod */
	public static boolean draw(GuiGraphicsExtractor g, Collection<LerpingBossEvent> events, Vanilla vanilla) {
		if (!CaveQol.onCaveServer()) {
			return false;
		}
		boolean boss = events.stream().anyMatch(e -> boss(e.getName().getString()) != null);
		if (!boss && events.stream().noneMatch(e -> weather(e.getName().getString()) != null)) {
			return false;
		}
		LOSSES.keySet().removeIf(id -> events.stream().noneMatch(e -> e.getId().equals(id)));
		List<Row> rows = new ArrayList<>();
		List<LerpingBossEvent> others = new ArrayList<>();
		for (LerpingBossEvent event : events.stream().sorted(Comparator.comparingInt(BossBars::place)).toList()) {
			String title = event.getName().getString();
			Matcher weather = weather(title);
			Matcher big = boss(title);
			Matcher part = boss ? PART.matcher(title) : null;
			if (big != null) {
				rows.add(new Row(event, big, BOSS));
			} else if (weather != null) {
				rows.add(new Row(event, weather, TITLE));
			} else if (part != null && part.matches()) {
				rows.add(new Row(event, part, PART));
			} else {
				others.add(event);
			}
		}
		g.nextStratum();
		Look.begin(1);
		Font font = Look.font();
		int limit = g.guiHeight() / 3;
		int cx = g.guiWidth() / 2;
		int top = 3;
		// quelle che non ci stanno in un terzo dello schermo restano fuori, come nel gioco
		int h = 1;
		int shown = 0;
		for (Row row : rows) {
			if (shown > 0 && top + h + 9 >= limit) {
				break;
			}
			h += row.height();
			shown++;
		}
		rows = rows.subList(0, shown);
		// una barra sola ha la sua misura; due o più sono un riquadro unico, con le scritte in colonna
		int w = rows.size() > 1 ? BOSS_W : 0;
		int x = rows.size() > 1 || rows.getFirst().kind == BOSS ? 28 : TEXT;
		for (Row row : rows) {
			w = Math.max(w, row.kind == TITLE ? timerWidth(font, row, x) : BOSS_W);
		}
		w += w & 1;
		g.pose().pushMatrix();
		g.pose().translate(cx - w / 2, top);
		int line = Dock.frame(g, w, h, false, 0, 0);
		int y = 0;
		for (Row row : rows) {
			if (y > 0) {
				Look.fill(g, 1, y, w - 1, y + 1, line);
			}
			Look.accent(g, y, y + row.height() + 1, color(row.event.getName(), 0));
			if (row.kind == BOSS) {
				boss(g, font, x, y, w, row);
			} else if (row.kind == PART) {
				part(g, font, x, y, w, row);
			} else {
				timer(g, font, x, y, w, row);
			}
			y += row.height();
		}
		g.pose().popMatrix();
		top += h + 2;
		Font plain = Minecraft.getInstance().font;
		for (LerpingBossEvent event : others) {
			if (top + 9 >= limit) {
				break;
			}
			vanilla.draw(g, cx - 91, top + 9, event);
			g.text(plain, event.getName(), cx - plain.width(event.getName()) / 2, top, 0xFFFFFFFF);
			top += 19;
		}
		bottom = top;
		drawn = System.currentTimeMillis();
		return true;
	}

	/** Dove finiscono le barre, per la bussola che sta sotto. */
	static int bottom(GuiGraphicsExtractor g, int bars) {
		return bars == 0 ? 4 : System.currentTimeMillis() - drawn < 100 ? bottom + 1 : Math.min(2 + 19 * bars, g.guiHeight() / 3 + 8);
	}

	/** Colore della lettera numero at del titolo. */
	private static int color(Component title, int at) {
		int[] left = {at};
		Optional<TextColor> color = title.visit((style, text) -> {
			left[0] -= text.length();
			return left[0] < 0 ? Optional.of(style.getColor() == null ? TextColor.fromRgb(0xFFFFFF) : style.getColor()) : Optional.empty();
		}, Style.EMPTY);
		int rgb = color.map(TextColor::getValue).orElse(0xFFFFFF);
		// il rosso e il viola scuri non si leggono sul riquadro
		return 0xFF000000 | (rgb == 0xAA0000 ? 0xFF4A4A : rgb == 0xAA00AA ? 0xD050D0 : rgb);
	}

	/** Barra piena con la luce in alto, come nelle anteprime; negli altri stili quella dei riquadri. */
	private static void gauge(GuiGraphicsExtractor g, int x, int y, int w, int h, float part, int color) {
		Look.line(g, x, y, w, h, part, 0xFF0A0A0C, color);
		int n = Math.round(w * Math.clamp(part, 0, 1));
		if (Look.classic() && n > 0) {
			g.fill(x, y, x + n, y + 1, 0x60FFFFFF);
			g.fill(x, y + h - 1, x + n, y + h, 0x48000000);
		}
	}

	private static float lost(LerpingBossEvent event) {
		float now = event.getProgress();
		long time = System.currentTimeMillis();
		Lost lost = LOSSES.computeIfAbsent(event.getId(), id -> {
			Lost l = new Lost();
			l.shown = now;
			return l;
		});
		if (now >= lost.shown) {
			lost.shown = now;
			lost.since = time;
		} else if (time - lost.since > 450) {
			float step = Math.min(time - lost.last, 100) / 1000f;
			lost.shown = Math.max(now, lost.shown - step * Math.max(0.05f, (lost.shown - now) * 4));
		}
		lost.last = time;
		return lost.shown;
	}

	private static void boss(GuiGraphicsExtractor g, Font font, int x, int y, int width, Row row) {
		LerpingBossEvent event = row.event;
		Matcher title = row.title;
		String name = title.group(1);
		int color = color(event.getName(), 0);
		int phase = color(event.getName(), title.start(2));
		Identifier face = BOSSES.get(name.toUpperCase(Locale.ROOT));
		if (face != null) {
			g.blit(RenderPipelines.GUI_TEXTURED, face, 6, y + 9, 0, 0, 16, 16, 16, 16);
		} else {
			ItemStack icon = MobBars.icon(name.replaceFirst("^Giant ", ""));
			if (icon != null) {
				g.item(icon, 6, y + 9);
			}
		}
		name = face != null ? name.toUpperCase(Locale.ROOT) : name;
		g.text(font, name, x, y + 5, color, true);
		// la vita massima solo se ci sta
		int right = width - 6 - font.width("❤");
		g.text(font, "❤", right, y + 5, 0xFFFF5555, true);
		String max = "/" + title.group(4);
		right -= 2;
		if (right - font.width(title.group(3) + max) > x + font.width(name) + 6) {
			right -= font.width(max);
			g.text(font, max, right, y + 5, 0xFF8A8A92, true);
		}
		g.text(font, title.group(3), right - font.width(title.group(3)), y + 5, 0xFFFFFFFF, true);
		int w = width - x - 6;
		float life = event.getProgress();
		gauge(g, x, y + 15, w, 5, life, phase);
		int from = x + Math.round(w * life);
		int to = x + Math.round(w * lost(event));
		if (to > from) {
			g.fill(from, y + (Look.linear() ? 17 : 15), to, y + (Look.linear() ? 19 : 20), LOST);
		}
		// tacche: quattro fasi per i boss, metà vita per i giganti
		int pieces = event.getOverlay() == BossEvent.BossBarOverlay.NOTCHED_12 ? 4 : event.getOverlay() == BossEvent.BossBarOverlay.NOTCHED_10 ? 2 : 1;
		for (int i = 1; i < pieces; i++) {
			int at = x + w * i / pieces;
			g.fill(at, y + 15, at + 1, y + 20, at < from ? 0xFF000000 : 0xFFE8E8F0);
		}
		g.text(font, title.group(2), x, y + 23, phase, true);
	}

	/** La seconda barra dei boss, sotto alla sua. */
	private static void part(GuiGraphicsExtractor g, Font font, int x, int y, int width, Row row) {
		int color = color(row.event.getName(), 0);
		g.text(font, row.title.group(1), x, y + 3, color, true);
		g.text(font, row.title.group(2), width - 6 - font.width(row.title.group(2)), y + 3, 0xFFFFFFFF, true);
		gauge(g, x, y + 12, width - x - 6, 2, row.event.getProgress(), color);
	}

	private static String effect(Matcher title) {
		Weather weather = WEATHERS.get(title.group(1));
		// la penalità dice sempre quanto toglie
		return weather == null ? title.group(3) : Config.get().weatherBar == 1 ? weather.effect() : null;
	}

	/** Larga sempre uguale, a meno che le scritte non ci stiano. */
	private static int timerWidth(Font font, Row row, int x) {
		Matcher title = row.title;
		String effect = effect(title);
		int w = x + font.width(title.group(1)) + 12 + font.width(title.group(title.groupCount())) + 6;
		w += title.group(2) == null ? 0 : font.width(title.group(2)) + 4;
		w += effect == null ? 0 : font.width(effect) + 4;
		return Math.max(w, effect == null ? 182 : 206);
	}

	/** Weather e penalità. */
	private static void timer(GuiGraphicsExtractor g, Font font, int x, int y, int width, Row row) {
		Matcher title = row.title;
		Weather weather = WEATHERS.get(title.group(1));
		int color = color(row.event.getName(), 0);
		g.item(weather == null ? WEAKENED : ICONS.computeIfAbsent(weather.icon(), k -> PinData.model(PinData.vanilla(weather.item()), k)), x == TEXT ? 5 : 6, y + 3);
		String time = title.group(title.groupCount());
		g.text(font, time, width - 6 - font.width(time), y + 5, 0xFFFFFFFF, true);
		gauge(g, x, y + 15, width - x - 6, 3, row.event.getProgress(), color);
		g.text(font, title.group(1), x, y + 5, color, true);
		x += font.width(title.group(1)) + 4;
		if (title.group(2) != null) {
			g.text(font, title.group(2), x, y + 5, 0xFF55FF55, true);
			x += font.width(title.group(2)) + 4;
		}
		String effect = effect(title);
		if (effect != null) {
			g.text(font, effect, x, y + 5, 0xFFA5A5AF, true);
		}
	}
}
