package caveqol.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import caveqol.client.mixin.GameRendererAccessor;

/**
 * Barra della vita sopra ai mob, al posto della scritta "Nome 10/10❤" del
 * server (EntityRendererMixin). Si disegna nell'interfaccia, nel punto dello
 * schermo in cui sta la testa del mob: così è sempre nitida e non dipende dagli
 * shader. La vita la sa già il client; il server manda solo i nomi (riga
 * "mobs"), per l'icona.
 */
public final class MobBars {
	/** Config.barStyle */
	static final String[] STYLES = {"Simple", "Notched", "Panel", "Minimal"};
	private static final double RANGE = 32;
	/** Blocchi per pixel della barra: come le scritte sopra le teste, un po' meno. */
	private static final double SCALE = 0.021;
	private static final Pattern NAME = Pattern.compile("^(.*?) ?([\\d.,]+)/([\\d.,]+)❤$");
	private static final int BLACK = 0xFF0A0A0D;
	private static final int INNER = 0xFF2C2C34;
	private static final int LOST = 0xFFFFF4D6;
	private static final int RED = 0xFFFF5555;
	private static final int WHITE = 0xFFFFFFFF;

	/** Quello che si vede di un mob: hp e max in cuori. */
	static final class State {
		String name = "";
		int color = WHITE;
		/** Drop del minerale per l'icona mob_<drop>, o null. */
		String icon;
		float hp = -1;
		float max = 1;
		/** Vita prima dell'ultimo colpo: la parte persa resta chiara per un momento. */
		private float from;
		long hit;
		boolean ours;
		private boolean seen = true;
		private long checked;
		private float dim = 1;
		private long used;

		void set(float health, float maxHealth, long now) {
			max = Math.max(0.5f, maxHealth);
			if (hp >= 0 && health < hp - 0.001f) {
				from = lost(now);
				hit = now;
			}
			hp = health;
		}

		float lost(long now) {
			float t = Math.clamp((now - hit - 250) / 400f, 0f, 1f);
			return Math.max(hp, hp + (from - hp) * (1 - t * t * (3 - 2 * t)));
		}
	}

	private static final Map<Integer, State> STATES = new HashMap<>();
	/** Nome del mob → drop del suo minerale. */
	private static final Map<String, String> ICONS = new HashMap<>();

	private MobBars() {
	}

	static void reset() {
		STATES.clear();
		MobSpawn.reset();
		MobKill.reset();
		Trails.reset();
		BossFx.reset();
		MobMoves.reset();
		ICONS.clear();
	}

	/** "drop|Nome ;; drop|Nome" */
	static void handle(String line) {
		ICONS.clear();
		for (String part : line.split(" ;; ")) {
			String[] p = part.split("\\|", 2);
			if (p.length == 2) {
				ICONS.put(p[1].trim(), p[0].trim());
			}
		}
	}

	/** Icona di un mob dei minerali dal suo nome, o null (BossBars, per i giganti). */
	static net.minecraft.world.item.ItemStack icon(String name) {
		String ore = ICONS.get(name);
		return ore == null ? null : PinData.model(Items.LEATHER_CHESTPLATE, "mob_" + ore);
	}

	/** Mob del server, con la vita scritta nel nome. */
	private static boolean ours(Entity e) {
		return e instanceof Mob && e.getCustomName() != null && NAME.matcher(e.getCustomName().getString()).matches();
	}

	/** Drop del minerale di questo mob del server, o null. */
	static String ore(Entity e) {
		if (!(e instanceof Mob) || e.getCustomName() == null) {
			return null;
		}
		Matcher m = NAME.matcher(e.getCustomName().getString());
		return m.matches() ? ICONS.get(m.group(1).trim()) : null;
	}

	/** Altezza della testa: i modelli nuovi e le teste di minerale del pack sono più alti del mob del gioco. */
	static double top(Mob mob) {
		MobModels.Look look = MobModels.of(mob);
		if (look != null) {
			return look.top() * mob.getScale() + 0.1;
		}
		return mob.getBbHeight() + (ore(mob) != null && !mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? 0.75 : 0.25);
	}

	/** La scritta del server non serve: al suo posto c'è la barra. */
	public static boolean hidesName(Entity e) {
		return Config.get().mobBars && ours(e) && CaveQol.onCaveServer();
	}

	private static int color(Component name) {
		Optional<Integer> color = name.visit((Style style, String text) -> style.getColor() == null || text.isBlank() ? Optional.empty()
				: Optional.of(style.getColor().getValue()), Style.EMPTY);
		int rgb = color.orElse(0xFFFFFF);
		// il blu dei rari si legge male sul buio
		return 0xFF000000 | (rgb == 0x5555FF ? 0x6C7BFF : rgb);
	}

	private record Seen(State state, float x, float y, float scale, double distance) {
	}

	/** Da coordinate del mondo a (x, y) dell'interfaccia; z = pixel dell'interfaccia per blocco. */
	static final class View {
		private final Matrix4f matrix;
		final Vec3 camera;
		private final int width;
		private final int height;
		private final float zoom;

		View(GuiGraphicsExtractor g) {
			var renderer = Minecraft.getInstance().gameRenderer;
			CameraRenderState c = renderer.gameRenderState().levelRenderState.cameraRenderState;
			// come GameRenderer.renderLevel: anche il dondolio della camminata e dei colpi
			PoseStack bob = new PoseStack();
			((GameRendererAccessor) renderer).caveqol$bobHurt(c, bob);
			if (Minecraft.getInstance().options.bobView().get()) {
				((GameRendererAccessor) renderer).caveqol$bobView(c, bob);
			}
			matrix = new Matrix4f(c.projectionMatrix).mul(bob.last().pose()).mul(c.viewRotationMatrix);
			camera = c.pos;
			width = g.guiWidth();
			height = g.guiHeight();
			zoom = Math.abs(c.projectionMatrix.m11()) * height / 2f;
		}

		/** @return null se è dietro alla telecamera */
		float[] at(Vec3 p) {
			Vector4f v = matrix.transform(new Vector4f((float) (p.x - camera.x), (float) (p.y - camera.y), (float) (p.z - camera.z), 1));
			if (v.w <= 0.1f) {
				return null;
			}
			return new float[] {(v.x / v.w + 1) * width / 2f, (1 - v.y / v.w) * height / 2f, zoom / v.w};
		}

		/** Dimensione delle scritte in quel punto: con la distanza, ma sempre leggibile. */
		static float scale(float perBlock, int percent) {
			return Math.clamp((float) (perBlock * SCALE), 0.45f, 1.3f) * percent / 100f;
		}
	}

	static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		Config c = Config.get();
		if (mc.level == null || mc.player == null || !c.mobBars && !c.damageNumbers || !CaveQol.onCaveServer()) {
			return;
		}
		long now = System.currentTimeMillis();
		View view = new View(g);
		float partial = delta.getGameTimeDeltaPartialTick(true);
		if (c.mobBars) {
			List<Seen> list = new ArrayList<>();
			for (Entity e : mc.level.entitiesForRendering()) {
				if (e instanceof Mob mob && !mob.isInvisible() && mob.distanceToSqr(view.camera) < RANGE * RANGE) {
					Seen seen = see(mob, view, partial, now);
					if (seen != null) {
						list.add(seen);
					}
				}
			}
			STATES.values().removeIf(s -> now - s.used > 5000);
			// i più vicini sopra
			list.sort(Comparator.comparingDouble(Seen::distance).reversed());
			for (Seen s : list) {
				g.nextStratum();
				g.pose().pushMatrix();
				g.pose().translate(s.x, s.y);
				g.pose().scale(s.scale, s.scale);
				bar(g, mc.font, c.barStyle, s.state, now, s.state.dim);
				g.pose().popMatrix();
			}
		}
		if (c.damageNumbers) {
			DamageNumbers.draw(g, view, partial, now);
		}
	}

	private static Seen see(Mob mob, View view, float partial, long now) {
		if (MobSpawn.of(mob.getUUID()) != null) {
			return null;
		}
		State s = STATES.computeIfAbsent(mob.getId(), id -> new State());
		s.used = now;
		s.ours = ours(mob);
		float hp = mob.getHealth() / 2;
		float max = mob.getMaxHealth() / 2;
		// il client si ferma a 512 cuori: oltre vale quello scritto nel nome
		if (s.ours && max > 511) {
			Matcher life = NAME.matcher(mob.getCustomName().getString());
			if (life.matches()) {
				hp = Float.parseFloat(life.group(2).replace(",", ""));
				max = Float.parseFloat(life.group(3).replace(",", ""));
			}
		}
		s.set(hp, max, now);
		// gli altri mob (senza vita nel nome) solo quando sono feriti
		if (!s.ours && (s.hp >= s.max - 0.01f || mob.isInvulnerable())) {
			return null;
		}
		Component name = mob.getCustomName() == null ? mob.getType().getDescription() : mob.getCustomName();
		Matcher m = NAME.matcher(name.getString());
		s.name = m.matches() ? m.group(1).trim() : name.getString();
		s.color = color(name);
		s.icon = ICONS.get(s.name);
		Vec3 top = mob.getPosition(partial).add(0, top(mob), 0);
		float[] p = view.at(top);
		if (p == null) {
			return null;
		}
		if (now - s.checked > 150) {
			s.checked = now;
			var level = Minecraft.getInstance().level;
			s.seen = false;
			for (double part : new double[] {0.95, 0.5}) {
				HitResult hit = level.clip(new ClipContext(view.camera, mob.position().add(0, mob.getBbHeight() * part, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mob));
				s.seen |= hit.getType() == HitResult.Type.MISS;
			}
		}
		// dietro a un muro resta appena visibile, come le scritte del gioco
		s.dim = s.seen ? 1 : 0.3f;
		return new Seen(s, p[0], p[1], View.scale(p[2], Config.get().barSize), mob.distanceToSqr(view.camera));
	}

	// ----------------------------------------------------------------- disegno

	static int fade(int color, float alpha) {
		return Math.round((color >>> 24) * Math.clamp(alpha, 0f, 1f)) << 24 | color & 0xFFFFFF;
	}

	/** Colore moltiplicato: sotto 1 più scuro. */
	private static int dark(int color, float k) {
		return color & 0xFF000000 | (int) ((color >> 16 & 255) * k) << 16 | (int) ((color >> 8 & 255) * k) << 8 | (int) ((color & 255) * k);
	}

	private static int light(int color) {
		int out = color & 0xFF000000;
		for (int shift = 0; shift <= 16; shift += 8) {
			int v = color >> shift & 255;
			out |= (int) (v + (255 - v) * 0.35f) << shift;
		}
		return out;
	}

	/** Rettangolo con misure non intere. */
	static void rect(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
		if (w <= 0 || h <= 0 || color >>> 24 == 0) {
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w, h);
		g.fill(0, 0, 1, 1, color);
		g.pose().popMatrix();
	}

	/** Con meno di 4 di trasparenza il gioco scrive a colore pieno. */
	static void text(GuiGraphicsExtractor g, Font font, String text, float x, float y, int color, float alpha) {
		if (alpha < 0.05f) {
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.text(font, text, 0, 0, fade(color, alpha), true);
		g.pose().popMatrix();
	}

	static String number(float n) {
		float v = Math.round(n * 10) / 10f;
		return v == (long) v ? String.valueOf((long) v) : String.valueOf(v);
	}

	/** Vita rimasta: mai "0" se è ancora vivo. */
	private static String health(State s) {
		return number(s.hp > 0 ? Math.max(0.1f, s.hp) : 0);
	}

	private static int life(float part) {
		return part > 0.5f ? 0xFF54D66C : part > 0.25f ? 0xFFF5C542 : 0xFFE5484D;
	}

	private static void bar(GuiGraphicsExtractor g, float x, float y, float w, float h, float part, float lost, int color, float a) {
		rect(g, x - 1, y - 1, w + 2, h + 2, fade(BLACK, a));
		rect(g, x, y, w, h, fade(INNER, a));
		rect(g, x + w * part, y, w * (lost - part), h, fade(LOST, a));
		rect(g, x, y, w * part, h, fade(color, a));
		rect(g, x, y, w * part, 1, fade(light(color), a));
		if (h > 2) {
			rect(g, x, y + h - 1, w * part, 1, fade(dark(color, 0.75f), a));
		}
	}

	/** La barra con il centro in basso in (0, 0), cioè sopra la testa. */
	static void bar(GuiGraphicsExtractor g, Font font, int style, State s, long now, float a) {
		float part = Math.clamp(s.hp / s.max, 0f, 1f);
		float lost = Math.clamp(s.lost(now) / s.max, part, 1f);
		int life = life(part);
		String hp = health(s);
		// chi è appena stato colpito trema un attimo
		long since = now - s.hit;
		float shake = s.hit > 0 && since < 200 ? (float) Math.sin(since / 200f * Math.PI * 4) * (1 - since / 200f) * 1.6f : 0;
		g.pose().translate(shake, 0);
		switch (style) {
			case 1 -> {
				int cells = 10;
				float w = cells * 6 + 1;
				float x = -w / 2;
				rect(g, x - 1, -13, w + 2, 12, fade(BLACK, a));
				for (int i = 0; i < cells; i++) {
					float cx = x + 1 + i * 6;
					rect(g, cx, -12, 5, 10, fade(INNER, a));
					rect(g, cx, -12, 5 * Math.clamp(lost * cells - i, 0f, 1f), 10, fade(LOST, a));
					float full = 5 * Math.clamp(part * cells - i, 0f, 1f);
					rect(g, cx, -12, full, 10, fade(dark(s.color, 0.5f), a));
					rect(g, cx, -12, full, 1, fade(dark(s.color, 0.8f), a));
				}
				String text = hp + "/" + number(s.max);
				text(g, font, text, -font.width(text) / 2f, -11, WHITE, a);
				text(g, font, s.name, -font.width(s.name) / 2f, -24, s.color, a);
			}
			case 2 -> {
				boolean icon = s.icon != null;
				int left = icon ? 21 : 5;
				float w = Math.max(84, left + font.width(s.name) + 10 + font.width(number(s.max) + "❤") + 4);
				float x = -w / 2;
				float y = -25;
				rect(g, x, y, w, 23, fade(0xE60E0E12, a));
				rect(g, x, y, w, 1, fade(s.color, a));
				rect(g, x, y + 22, w, 1, fade(s.color, a));
				rect(g, x, y + 1, 1, 21, fade(s.color, a));
				rect(g, x + w - 1, y + 1, 1, 21, fade(s.color, a));
				// un oggetto non si può sfumare: dietro a un muro non c'è
				if (icon && a > 0.9f) {
					g.pose().pushMatrix();
					g.pose().translate(x + 3, y + 3);
					g.item(PinData.model(Items.LEATHER_CHESTPLATE, "mob_" + s.icon), 0, 0);
					g.pose().popMatrix();
				}
				text(g, font, s.name, x + left, y + 4, s.color, a);
				float hx = x + w - 4 - font.width(hp + "❤");
				text(g, font, hp, hx, y + 4, life, a);
				text(g, font, "❤", hx + font.width(hp), y + 4, RED, a);
				bar(g, x + left, y + 16, w - left - 5, 3, part, lost, life, a);
			}
			case 3 -> {
				bar(g, -17, -4, 34, 2, part, lost, life, a);
				float show = s.hit == 0 ? 0 : Math.clamp((1700 - since) / 400f, 0f, 1f) * a;
				String text = s.name + "  ";
				float x = -font.width(text + hp + "❤") / 2f;
				text(g, font, text, x, -16, s.color, show);
				text(g, font, hp, x + font.width(text), -16, life, show);
				text(g, font, "❤", x + font.width(text + hp), -16, RED, show);
			}
			default -> {
				bar(g, -20, -6, 40, 4, part, lost, life, a);
				text(g, font, s.name, -font.width(s.name) / 2f, -18, s.color, a);
				g.pose().pushMatrix();
				g.pose().translate(24, -7);
				g.pose().scale(0.75f, 0.75f);
				text(g, font, hp, 0, 0, WHITE, a);
				text(g, font, "❤", font.width(hp), 0, RED, a);
				g.pose().popMatrix();
			}
		}
	}
}
