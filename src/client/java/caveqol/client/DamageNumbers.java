package caveqol.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Danni fatti dal giocatore (righe "hit" di damage_indicators.sk), al posto delle scritte rosse del server. */
public final class DamageNumbers {
	/** Config.damageStyle */
	static final String[] STYLES = {"Bounce", "Punch", "Sum", "Shards"};
	private static final int PUNCH = 1;
	private static final int SUM = 2;
	/** Le animazioni contano in passi da 50 ms. */
	private static final float STEP = 50;
	private static final int[] LIFE = {24, 18, 26, 22};
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GOLD = 0xFFFFAA00;
	/** Colpo critico: più grande, di questo colore e con il "!". */
	private static final int CRIT = 0xFFFF5CDC;
	private static final float CRIT_SCALE = 1.4f;
	private static final int DARK = 0xFF0C0808;
	private static final int[] SUM_COLORS = {0xFFFFFF55, GOLD, 0xFFFF8A2A, 0xFFFF5A3C};
	private static final int[] SHARD_COLORS = {WHITE, 0xFFFFFF55, GOLD, 0xFFFF5555};
	/** Punch: il numero cade a caso qui attorno alla testa (metà larghezza, più in alto, più in basso). */
	private static final int PUNCH_WIDE = 42;
	private static final int PUNCH_TOP = 13;
	private static final int PUNCH_LOW = 50;
	private static final int MAX = 40;

	static final class Hit {
		float amount;
		int hits = 1;
		boolean crit;
		long time;
		/** Per alternare i lati. */
		final int index;
		final long seed;
		/** Punch: dove compare. */
		float x;
		float y;
		private final UUID target;
		private Vec3 top;

		Hit(float amount, long time, int index, UUID target) {
			this.amount = amount;
			this.time = time;
			this.index = index;
			this.seed = index * 31L + time;
			this.target = target;
		}
	}

	private static final List<Hit> HITS = new ArrayList<>();
	private static int count;

	private DamageNumbers() {
	}

	static void reset() {
		HITS.clear();
	}

	/** "<uuid del mob> <danno in cuori> [crit]" */
	static void handle(String line) {
		String[] p = line.split(" ");
		UUID target = UUID.fromString(p[0]);
		Hit hit = new Hit(Float.parseFloat(p[1].trim().replace(",", "")), System.currentTimeMillis(), count++, target);
		hit.crit = p.length > 2 && p[2].equals("crit");
		Entity e = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(target);
		if (e == null || !Config.get().damageNumbers) {
			return;
		}
		hit.top = e.position().add(0, height(e), 0);
		add(HITS, hit, Config.get().damageStyle);
		if (HITS.size() > MAX) {
			HITS.removeFirst();
		}
	}

	/** Dove comincia la barra della vita: i numeri cadono sotto, sul mob. */
	private static double height(Entity e) {
		return e instanceof net.minecraft.world.entity.Mob mob ? MobBars.top(mob) : e.getBbHeight();
	}

	/** Con Sum i colpi vicini sullo stesso mob diventano un numero solo. */
	static void add(List<Hit> list, Hit hit, int style) {
		if (style == SUM) {
			for (Hit h : list) {
				if (h.target.equals(hit.target) && hit.time - h.time < LIFE[SUM] * STEP) {
					h.amount += hit.amount;
					h.hits++;
					h.crit |= hit.crit;
					h.time = hit.time;
					return;
				}
			}
		}
		if (style == PUNCH) {
			place(list, hit);
		}
		list.add(hit);
	}

	/**
	 * Punch: il primo punto a caso che non copre un numero ancora visibile. Non il più lontano:
	 * così finivano a turno agli angoli, uno a destra e uno a sinistra.
	 */
	private static void place(List<Hit> list, Hit hit) {
		Random random = new Random(hit.seed * 0x9E3779B97F4A7C15L);
		for (int i = 0; i < 8; i++) {
			hit.x = (random.nextFloat() * 2 - 1) * PUNCH_WIDE;
			hit.y = PUNCH_TOP + random.nextFloat() * (PUNCH_LOW - PUNCH_TOP);
			if (list.stream().noneMatch(h -> h.target.equals(hit.target) && hit.time - h.time < LIFE[PUNCH] * STEP
					&& Math.abs(h.x - hit.x) < 24 && Math.abs(h.y - hit.y) < 11)) {
				return;
			}
		}
	}

	static void draw(GuiGraphicsExtractor g, MobBars.View view, float partial, long now) {
		Minecraft mc = Minecraft.getInstance();
		int style = Config.get().damageStyle;
		HITS.removeIf(h -> now - h.time > LIFE[style] * STEP);
		for (Hit h : HITS) {
			Entity e = mc.level.getEntity(h.target);
			if (e != null) {
				// se il mob muore il numero resta dov'era
				h.top = e.getPosition(partial).add(0, height(e), 0);
			}
			float[] p = view.at(h.top);
			if (p == null) {
				continue;
			}
			float s = MobBars.View.scale(p[2], Config.get().damageSize);
			g.nextStratum();
			g.pose().pushMatrix();
			g.pose().translate(p[0], p[1]);
			g.pose().scale(s, s);
			draw(g, mc.font, style, h, now);
			g.pose().popMatrix();
		}
	}

	/** Un numero; (0, 0) è la cima della testa. */
	static void draw(GuiGraphicsExtractor g, Font font, int style, Hit h, long now) {
		float q = (now - h.time) / STEP;
		if (q < 0 || q >= LIFE[style]) {
			return;
		}
		int side = h.index % 2 == 0 ? 1 : -1;
		String text = MobBars.number(h.amount) + (h.crit ? "!" : "");
		float big = h.crit ? CRIT_SCALE : 1;
		int yellow = h.crit ? CRIT : 0xFFFFFF55;
		int gold = h.crit ? CRIT : GOLD;
		switch (style) {
			case 0 -> number(g, font, text, yellow, side * (15 + q * 1.47f), 18.4f - 3.17f * q + 0.207f * q * q, big * 1.33f * Math.min(1, 0.5f + q * 0.2f), (24 - q) / 7);
			case PUNCH -> {
				float k = Math.max(0, 1 - q / 4);
				number(g, font, text, q < 1.5f ? WHITE : gold, h.x, h.y, big * 1.67f * (1 + 1.1f * k * k), (18 - q) / 7);
			}
			case SUM -> {
				float a = (26 - q) / 7;
				number(g, font, text, h.crit ? CRIT : SUM_COLORS[Math.min(h.hits, SUM_COLORS.length) - 1], 40.7f, 21.7f, big * 1.67f * (1 + 0.45f * Math.max(0, 1 - q / 5)), a);
				if (h.hits > 1) {
					number(g, font, h.hits + " hits", WHITE, 40.7f, 33.7f, 1, a);
				}
			}
			default -> {
				Random random = new Random(h.seed);
				float x = side * 8.7f;
				for (int i = 0; i < (h.crit ? 24 : 12); i++) {
					float vx = (random.nextFloat() * 2 - 1) * 2.7f * big;
					float vy = -0.5f - random.nextFloat() * 2;
					int color = SHARD_COLORS[random.nextInt(SHARD_COLORS.length)];
					if (h.crit && i % 2 == 0) {
						color = CRIT;
					}
					if (q < 15) {
						MobBars.rect(g, x + vx * q, 16.7f + vy * q + 0.14f * q * q, 3, 3, MobBars.fade(color, 1 - q / 15));
					}
				}
				number(g, font, text, q < 1.5f ? WHITE : gold, x, 15 - 4.67f * (1 - (float) Math.pow(0.8, q)), big * 1.67f * (1 + 0.5f * Math.max(0, 1 - q / 4)), (22 - q) / 9);
			}
		}
	}

	/** Numero in grassetto con il bordo scuro, centrato in (x, y). */
	private static void number(GuiGraphicsExtractor g, Font font, String text, int color, float x, float y, float scale, float alpha) {
		float a = Math.min(1, alpha);
		if (a < 0.05f) {
			return;
		}
		Component c = Component.literal(text).withStyle(s -> s.withBold(true));
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		g.pose().translate(-font.width(c) / 2f, -4);
		// sfumando, il bordo sparisce prima: otto copie insieme restano più scure
		int dark = MobBars.fade(DARK, a >= 1 ? 1 : a * a * 0.5f);
		if (dark >>> 24 > 12) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					if (dx != 0 || dy != 0) {
						g.text(font, c, dx, dy, dark, false);
					}
				}
			}
		}
		g.text(font, c, 0, 0, MobBars.fade(color, a), false);
		g.pose().popMatrix();
	}

	// ------------------------------------------------------------ impostazioni

	private static final float[][] EXAMPLE = {{600, 6}, {1300, 6}, {2000, 6}, {2700, 15}};
	private static final int LOOP = 4600;
	private static final UUID NOBODY = new UUID(0, 0);

	/** Esempio delle impostazioni: un mob colpito quattro volte, da capo ogni volta. */
	static void example(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h) {
		Config c = Config.get();
		long now = System.currentTimeMillis();
		long start = now - now % LOOP;
		MobBars.State s = new MobBars.State();
		s.name = "Iron Minotaur";
		s.icon = "iron_ingot";
		s.set(40, 40, start);
		List<Hit> hits = new ArrayList<>();
		for (int i = 0; i < EXAMPLE.length; i++) {
			long at = start + (long) EXAMPLE[i][0];
			if (at <= now) {
				s.set(s.hp - EXAMPLE[i][1], 40, at);
				Hit hit = new Hit(EXAMPLE[i][1], at, i, NOBODY);
				// l'ultimo colpo dell'esempio è critico
				hit.crit = i == EXAMPLE.length - 1;
				add(hits, hit, c.damageStyle);
			}
		}
		g.enableScissor(x, y, x + w, y + h);
		g.pose().pushMatrix();
		g.pose().translate(x + w / 2f, y + 32);
		// la faccia del mob al posto del mob
		g.pose().pushMatrix();
		g.pose().translate(-24, -4);
		g.pose().scale(3, 3);
		g.item(PinData.model(net.minecraft.world.item.Items.LEATHER_CHESTPLATE, "mob_iron_ingot"), 0, 0);
		g.pose().popMatrix();
		g.nextStratum();
		if (c.mobBars) {
			g.pose().pushMatrix();
			g.pose().scale(c.barSize / 100f, c.barSize / 100f);
			MobBars.bar(g, font, c.barStyle, s, now, 1);
			g.pose().popMatrix();
		}
		if (c.damageNumbers) {
			for (Hit hit : hits) {
				g.nextStratum();
				g.pose().pushMatrix();
				g.pose().scale(c.damageSize / 100f, c.damageSize / 100f);
				draw(g, font, c.damageStyle, hit, now);
				g.pose().popMatrix();
			}
		}
		g.pose().popMatrix();
		g.disableScissor();
	}
}
