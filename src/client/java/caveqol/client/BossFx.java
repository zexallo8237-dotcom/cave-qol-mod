package caveqol.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

/**
 * Effetti dei boss (boss_fx.sk) al posto delle particelle del gioco. Il server manda
 * "fx <tipo> <x> <y> <z> <numeri...>" (tipi e numeri in handle); chi non ha la mod, o
 * li spegne, vede le particelle vanilla. Tutto a cubetti, come MobSpawn e MobKill.
 */
final class BossFx {
	private static final int[] FIRE = {0xFFF6C0, 0xFFD23C, 0xFF8A1E, 0xDC4218, 0x6E2C22, 0x3C3436};
	private static final int[] SMOKE = {0x5A5254, 0x4A4446, 0x3A3638, 0x2C2A2C};
	private static final int[] WATER = {0xFFFFFF, 0xC4ECFF, 0x7CC4F4, 0x4688D0};
	private static final int[] INK = {0x5C3A8C, 0x3A225C, 0x22143A, 0x120C1E};
	private static final int[] SPARK = {0xFFFFFF, 0xB4F6FF, 0x5CD0FF, 0x3C78E0};
	private static final int[] GOLD = {0xFFFFE6, 0xFFE27A, 0xFFB832, 0xB46A1E};
	private static final int[] SOUL = {0xE6FFFF, 0x7CF0F0, 0x34AEC0, 0x1A5468};
	private static final int[] ROCK = {0x8C8A8C, 0x6E6C70, 0x545256, 0x403E42};
	private static final int[] EMBER = {0xFFE27A, 0xFF9A2C, 0xE0481A, 0x7A241A};
	private static final int[][] RAMPS = {FIRE, WATER, INK, SPARK, GOLD, SOUL, ROCK, EMBER, SMOKE};
	private static final int F = 0;
	private static final int W = 1;
	private static final int I = 2;
	private static final int S = 3;
	private static final int G = 4;
	private static final int O = 5;
	private static final int R = 6;
	private static final int E = 7;
	private static final int K = 8;
	private static final int MAX = 2600;
	private static final double FAR = 110 * 110;

	private static final List<Bit> BITS = new ArrayList<>();
	private static final List<Fx> ACTIVE = new ArrayList<>();
	private static final Random RANDOM = new Random();

	/** Pezzetto che vola: posizione, velocità al secondo, gravità, durata, misure in blocchi. */
	private record Bit(double x, double y, double z, float vx, float vy, float vz, float gravity, float drag, float life, float from, float to, int ramp, float yaw, float floor, long born) {
	}

	/** Effetto con una forma sua: anelli, saette, corde... n = i numeri della riga. */
	private static final class Fx {
		final String kind;
		final Vec3 at;
		final float[] n;
		final float life;
		final long born = System.nanoTime();
		final int seed = RANDOM.nextInt();

		Fx(String kind, Vec3 at, float life, float... n) {
			this.kind = kind;
			this.at = at;
			this.life = life;
			this.n = n;
		}

		float age() {
			return (System.nanoTime() - born) / 1e9f;
		}
	}

	private BossFx() {
	}

	static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(BossFx::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(BossFx::draw);
	}

	static void reset() {
		BITS.clear();
		ACTIVE.clear();
	}

	static void handle(String line) {
		String[] p = line.trim().split(" ");
		Minecraft mc = Minecraft.getInstance();
		if (p.length < 4 || mc.level == null || mc.player == null) {
			return;
		}
		try {
			Vec3 at = new Vec3(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]));
			float[] n = new float[8];
			for (int i = 4; i < p.length && i < 12; i++) {
				n[i - 4] = Float.parseFloat(p[i]);
			}
			if (at.distanceToSqr(mc.player.position()) < FAR) {
				start(p[0], at, n);
			}
		} catch (NumberFormatException e) {
			CaveQol.LOGGER.warn("Riga fx non valida: {}", line);
		}
	}

	private static void start(String kind, Vec3 at, float[] n) {
		float r = n[0];
		switch (kind) {
			// boom r: esplosione
			case "boom" -> {
				add("flash", at, 0.28f, r, 0xFFF0B4);
				add("shock", at, 0.55f, r * 0.3f, r * 1.7f, 0xFFB450);
				puff(at, Math.min(150, (int) (30 + r * 9)), r * 0.25f, r * 1.7f, r * 0.9f, F, 0.45f, 0.95f, 0.45f + r * 0.055f, -1.5f);
				puff(at, Math.min(60, (int) (14 + r * 3)), r * 0.3f, r * 0.7f, r * 0.55f, K, 1.1f, 2.1f, 0.6f + r * 0.06f, -1.2f);
				debris(at, Math.min(60, (int) (16 + r * 3)), r * 1.5f, 9 + r * 0.6f, R, 0.32f);
				debris(at, Math.min(70, (int) (20 + r * 3)), r * 2, 11 + r * 0.6f, E, 0.14f);
			}
			// stream x2 y2 z2 larghezza: getto di fuoco, una riga a tick
			case "stream" -> {
				Vec3 to = new Vec3(n[0], n[1], n[2]);
				Vec3 way = to.subtract(at);
				for (int i = 0; i < 9; i++) {
					float s = 3.2f + RANDOM.nextFloat() * 0.9f;
					float w = n[3] * s / 3.6f;
					bit(at, (float) way.x * s + side(w * 2), (float) way.y * s + side(w * 2), (float) way.z * s + side(w * 2), 0, 0.4f, 1 / s + 0.12f, 0.35f, 0.95f + RANDOM.nextFloat() * 0.5f, F, (float) to.y);
				}
				bit(at, (float) way.x * 2.4f + side(5), (float) way.y * 2.4f + 2, (float) way.z * 2.4f + side(5), 14, 0.5f, 0.9f, 0.16f, 0.05f, E, (float) to.y);
				flames(to, n[3] * 1.4f, 3, 1.1f);
			}
			// arc distanza direzione apertura quante: fiamme lungo un arco davanti al boss
			case "arc" -> {
				for (int i = 0; i < n[3]; i++) {
					double a = Math.toRadians(n[1] + side(2 * n[2]));
					float d = n[0] + side(3.6f);
					flames(at.add(-Math.sin(a) * d, 0.1, Math.cos(a) * d), 0.6f, 2, 1.25f);
				}
			}
			// flame r quanti: fiamme che salgono
			case "flame" -> flames(at, r, Math.max(1, (int) n[1]), 0.5f + r * 0.35f);
			// rim r1 r2: il bordo dell'arena che brucia, due volte al secondo
			case "rim" -> {
				for (int i = 0; i < 46; i++) {
					double a = RANDOM.nextDouble() * Math.PI * 2;
					float d = n[0] + RANDOM.nextFloat() * (n[1] - n[0]);
					Vec3 q = at.add(Math.cos(a) * d, 0, Math.sin(a) * d);
					flames(q, 0.7f, 2, 1.3f);
					if (i % 6 == 0) {
						bit(q, side(1), 3 + RANDOM.nextFloat() * 3, side(1), -0.5f, 0.4f, 2.2f, 0.13f, 0.03f, E, -999);
					}
				}
			}
			// bolt x2 y2 z2 larghezza: saetta
			case "bolt" -> {
				ACTIVE.add(new Fx("bolt", at, 0.42f, n));
				Vec3 to = new Vec3(n[0], n[1], n[2]);
				add("flash", to, 0.2f, 1.6f + n[3] * 3, 0xD2F8FF);
				add("shock", to, 0.4f, 0.4f, 3.2f + n[3] * 3, 0x78DCFF);
				debris(to, 26, 9, 9, S, 0.16f);
			}
			// sparks r quanti: scintille elettriche con piccole saette
			case "sparks" -> {
				add("arcs", at, 0.45f, r, n[1]);
				debris(at, Math.min(60, (int) (8 + n[1] * 3)), r * 1.6f, 5, S, 0.13f);
			}
			// wave r1 r2 tick tipo: onda sul terreno (0 fuoco, 1 acqua, 6 pietra)
			case "wave" -> ACTIVE.add(new Fx("wave", at, n[2] / 20, n));
			// crack r: crepe che brillano a terra
			case "crack" -> {
				add("crack", at, 2.4f, r);
				puff(at, 26, r * 0.4f, r * 1.1f, 1.2f, K, 0.6f, 1.2f, 0.6f, -0.6f);
				debris(at, 34, r * 1.1f, 9, R, 0.34f);
			}
			// dust r: polvere bassa
			case "dust" -> {
				puff(at, (int) (8 + r * 4), r * 0.4f, r * 1.4f, 1.1f, K, 0.5f, 1.1f, 0.5f, -0.4f);
				debris(at, (int) (4 + r * 3), r * 1.3f, 6, R, 0.24f);
			}
			// splash r: corona d'acqua
			case "splash" -> {
				add("shock", at, 0.8f, r * 0.4f, r * 1.8f, 0x96DCFF);
				crown(at, r, 44, 9 + r);
				puff(at.add(0, 0.4, 0), (int) (16 + r * 6), r * 0.35f, r * 0.8f, 5 + r, W, 0.5f, 1, 0.5f, 11);
			}
			// bubbles r altezza
			case "bubbles" -> {
				for (int i = 0; i < 9 + r * 2; i++) {
					bit(at.add(side(r * 2), RANDOM.nextFloat() * n[1], side(r * 2)), side(0.6f), 2 + RANDOM.nextFloat() * 2, side(0.6f), -1, 0.6f, 0.7f + RANDOM.nextFloat() * 0.6f, 0.1f, 0.24f, W, -999);
				}
			}
			// ink r: nuvola e schizzi d'inchiostro
			case "ink" -> {
				puff(at, Math.min(110, (int) (18 + r * 12)), r * 0.4f, r * 1.3f, r * 0.6f, I, 0.8f, 1.9f, 0.55f + r * 0.09f, 0.6f);
				debris(at, (int) (12 + r * 5), r * 2, 7, I, 0.24f);
				add("shock", at, 0.5f, r * 0.3f, r * 1.5f, 0x6A3CB4);
			}
			// circle r tick colore: cerchio luminoso a terra
			case "circle" -> ACTIVE.add(new Fx("circle", at, n[1] / 20, n));
			// zone r tick colore: zona pericolosa che si riempie
			case "zone" -> ACTIVE.add(new Fx("zone", at, n[1] / 20, n));
			// stars r altezza tick: stordito
			case "stars" -> ACTIVE.add(new Fx("stars", at, n[2] / 20, n));
			// rope x2 y2 z2: lenza tesa
			case "rope" -> ACTIVE.add(new Fx("rope", at, 0.26f, n));
			// gather r tick tipo [da a]: si carica, i pezzi volano verso il centro; da-a = quanto è già carico
			case "gather" -> ACTIVE.add(new Fx("gather", at, n[1] / 20, n));
			// vortex r1 r2 tick: acqua che gira e va al centro
			case "vortex" -> ACTIVE.add(new Fx("vortex", at, n[2] / 20, n));
			// soul: tomba di un giocatore a terra
			case "soul" -> {
				for (int i = 0; i < 7; i++) {
					bit(at.add(side(0.8f), 0.2, side(0.8f)), side(0.3f), 1.1f + RANDOM.nextFloat(), side(0.3f), -0.4f, 0.4f, 1 + RANDOM.nextFloat() * 0.5f, 0.2f, 0.04f, O, -999);
				}
			}
			// revive: un giocatore si rialza
			case "revive" -> {
				add("shock", at, 0.6f, 0.3f, 3, 0xFFE27A);
				debris(at.add(0, 0.6, 0), 60, 4, 8, G, 0.15f);
			}
			// phase altezza colore: cambio di fase
			case "phase" -> {
				add("pillar", at, 1.5f, r, n[1]);
				add("shock", at.add(0, 0.2, 0), 0.9f, 4, 34, n[1]);
				add("shock", at.add(0, 0.2, 0), 1.3f, 2, 26, n[1]);
				debris(at.add(0, r * 0.5, 0), 90, 22, 14, E, 0.22f);
			}
			// die altezza tipo: un colpo della morte del boss
			case "die" -> {
				Vec3 q = at.add(side(11), 1 + RANDOM.nextFloat() * r, side(11));
				start("boom", q, new float[] {3.2f});
				for (int i = 0; i < 2; i++) {
					double a = RANDOM.nextDouble() * Math.PI * 2;
					ACTIVE.add(new Fx("ray", at.add(0, r * 0.45, 0), 1.1f, (float) Math.cos(a), 0.15f + RANDOM.nextFloat() * 0.9f, (float) Math.sin(a), n[1]));
				}
			}
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ pezzetti

	private static void add(String kind, Vec3 at, float life, float... n) {
		ACTIVE.add(new Fx(kind, at, life, n));
	}

	private static float side(float w) {
		return (RANDOM.nextFloat() - 0.5f) * w;
	}

	private static void bit(Vec3 at, float vx, float vy, float vz, float gravity, float drag, float life, float from, float to, int ramp, float floor) {
		if (BITS.size() >= MAX) {
			BITS.removeFirst();
		}
		BITS.add(new Bit(at.x, at.y, at.z, vx, vy, vz, gravity, drag, life, from, to, ramp, RANDOM.nextInt(90), floor, System.nanoTime()));
	}

	/** Nuvola che si apre: raggio di partenza, velocità di lato e in su, durata, misura. */
	private static void puff(Vec3 at, int count, float spread, float speed, float up, int ramp, float life0, float life1, float size, float gravity) {
		for (int i = 0; i < count; i++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			float d = (float) Math.sqrt(RANDOM.nextFloat());
			float s = speed * (0.35f + 0.65f * RANDOM.nextFloat());
			float w = size * (0.6f + 0.8f * RANDOM.nextFloat());
			bit(at.add(Math.cos(a) * d * spread, RANDOM.nextFloat() * spread * 0.6, Math.sin(a) * d * spread), (float) Math.cos(a) * s, up * RANDOM.nextFloat() * 1.4f, (float) Math.sin(a) * s,
					gravity, 2.6f, life0 + RANDOM.nextFloat() * (life1 - life0), w, w * (ramp == K ? 1.5f : 0.25f), ramp, -999);
		}
	}

	/** Schegge che saltano e rimbalzano a terra. */
	private static void debris(Vec3 at, int count, float speed, float up, int ramp, float size) {
		for (int i = 0; i < count; i++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			float s = speed * (0.25f + 0.75f * RANDOM.nextFloat());
			float w = size * (0.6f + 0.9f * RANDOM.nextFloat());
			bit(at.add(0, 0.2, 0), (float) Math.cos(a) * s, up * (0.4f + 0.6f * RANDOM.nextFloat()), (float) Math.sin(a) * s, 22, 0.3f, 0.7f + RANDOM.nextFloat() * 0.8f, w, w * 0.4f, ramp, (float) at.y);
		}
	}

	private static void flames(Vec3 at, float r, int count, float size) {
		for (int i = 0; i < count; i++) {
			float w = size * (0.5f + 0.7f * RANDOM.nextFloat());
			bit(at.add(side(r * 2), RANDOM.nextFloat() * 0.3, side(r * 2)), side(0.5f), 1.6f + RANDOM.nextFloat() * 2.2f, side(0.5f), -1.5f, 0.5f, 0.45f + RANDOM.nextFloat() * 0.5f, w, w * 0.15f, F, -999);
		}
	}

	private static void crown(Vec3 at, float r, int count, float up) {
		for (int i = 0; i < count; i++) {
			double a = i * Math.PI * 2 / count;
			float s = 2.5f + RANDOM.nextFloat() * 2;
			bit(at.add(Math.cos(a) * r * 0.8, 0, Math.sin(a) * r * 0.8), (float) Math.cos(a) * s, up * (0.6f + 0.4f * RANDOM.nextFloat()), (float) Math.sin(a) * s, 20, 0.2f, 1.1f, 0.5f, 0.15f, W, (float) at.y);
		}
	}

	private static void tick(Minecraft mc) {
		if (mc.level == null) {
			reset();
			return;
		}
		if (mc.isPaused()) {
			return;
		}
		for (Fx fx : List.copyOf(ACTIVE)) {
			float u = fx.age() / fx.life;
			if (u >= 1) {
				continue;
			}
			switch (fx.kind) {
				case "wave" -> {
					// spuma, fiamme o schegge sulla cresta
					float r = fx.n[0] + (fx.n[1] - fx.n[0]) * u;
					int kind = (int) fx.n[3];
					for (int i = 0; i < 30; i++) {
						double a = RANDOM.nextDouble() * Math.PI * 2;
						float c = (float) Math.cos(a);
						float s = (float) Math.sin(a);
						float v = (fx.n[1] - fx.n[0]) / fx.life * 0.4f;
						bit(fx.at.add(c * r, 0.3 + RANDOM.nextFloat() * 0.5, s * r), c * v, 1.5f + RANDOM.nextFloat() * 4, s * v, kind == F ? -1 : 14, 1, 0.35f + RANDOM.nextFloat() * 0.4f, kind == F ? 0.75f : 0.42f, 0.1f, kind, (float) fx.at.y);
					}
				}
				case "gather" -> {
					for (int i = 0; i < 5 + 8 * u; i++) {
						double a = RANDOM.nextDouble() * Math.PI * 2;
						double b = (RANDOM.nextDouble() - 0.35) * Math.PI * 0.8;
						float d = fx.n[0] * (0.7f + 0.3f * RANDOM.nextFloat());
						float life = 0.45f;
						Vec3 q = new Vec3(Math.cos(a) * Math.cos(b) * d, Math.sin(b) * d, Math.sin(a) * Math.cos(b) * d);
						bit(fx.at.add(q), (float) -q.x / life, (float) -q.y / life, (float) -q.z / life, 0, 0, life, 0.12f, 0.35f, (int) fx.n[2], -999);
					}
				}
				case "vortex" -> {
					for (int i = 0; i < 12; i++) {
						double a = RANDOM.nextDouble() * Math.PI * 2;
						float d = fx.n[0] + (fx.n[1] - fx.n[0]) * RANDOM.nextFloat();
						float c = (float) Math.cos(a);
						float s = (float) Math.sin(a);
						float spin = 9 + 60 / d;
						bit(fx.at.add(c * d, 0.1 + RANDOM.nextFloat() * 0.5, s * d), -s * spin - c * 5, 0.3f + RANDOM.nextFloat(), c * spin - s * 5, 0, 0.3f, 0.7f, 0.36f, 0.08f, W, -999);
					}
				}
				case "stars" -> {
					if (RANDOM.nextInt(3) == 0) {
						bit(fx.at.add(side(fx.n[0] * 2), fx.n[1], side(fx.n[0] * 2)), 0, -0.8f, 0, 0, 0, 0.8f, 0.2f, 0.02f, G, -999);
					}
				}
				default -> {
				}
			}
		}
	}

	// ------------------------------------------------------------------ disegno

	private static void draw(LevelRenderContext context) {
		if (BITS.isEmpty() && ACTIVE.isEmpty()) {
			return;
		}
		long now = System.nanoTime();
		BITS.removeIf(b -> (now - b.born) / 1e9f >= b.life);
		ACTIVE.removeIf(f -> f.age() >= f.life);
		Vec3 eye = context.levelState().cameraRenderState.pos;
		List<MobSpawn.Bit> cubes = new ArrayList<>(BITS.size() + 64);
		for (Bit b : BITS) {
			cube(cubes, b, (now - b.born) / 1e9f, eye);
		}
		for (Fx fx : ACTIVE) {
			solid(cubes, fx, eye);
		}
		PoseStack stack = context.poseStack();
		stack.pushPose();
		if (!ACTIVE.isEmpty()) {
			List<Fx> glow = List.copyOf(ACTIVE);
			context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.lightning(), (at, out) -> glow.forEach(fx -> light(at, out, fx, eye)));
		}
		if (!cubes.isEmpty()) {
			stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
			Preview.bits(cubes, stack, context.submitNodeCollector());
		}
		stack.popPose();
	}

	private static void cube(List<MobSpawn.Bit> out, Bit b, float t, Vec3 eye) {
		// con la resistenza dell'aria lo spazio percorso è (1 - e^-kt) / k
		float go = b.drag < 0.01f ? t : (1 - (float) Math.exp(-b.drag * t)) / b.drag;
		float y = (float) (b.y + b.vy * go - b.gravity * t * t / 2);
		if (b.floor > -900 && y < b.floor + 0.02f) {
			// un rimbalzo piccolo, poi fermo
			y = b.floor + 0.02f;
		}
		float u = t / b.life;
		float size = (b.from + (b.to - b.from) * u) * Math.min(1, (1 - u) * 4) * Math.min(1, u * 8 + 0.4f);
		// un pezzo davanti agli occhi si rimpicciolisce, così non copre lo schermo
		double ex = b.x + b.vx * go - eye.x;
		double ey = y - eye.y;
		double ez = b.z + b.vz * go - eye.z;
		size *= (float) Math.min(1, Math.sqrt(ex * ex + ey * ey + ez * ez) / 5);
		if (size < 0.02f) {
			return;
		}
		int[] ramp = RAMPS[b.ramp];
		float at = u * (ramp.length - 1);
		int k = Math.min(ramp.length - 2, (int) at);
		out.add(new MobSpawn.Bit((float) (b.x + b.vx * go - eye.x) * 16, (float) (y - size / 2 - eye.y) * 16, (float) (b.z + b.vz * go - eye.z) * 16, size * 16, size * 16,
				MobSpawn.mix(ramp[k], ramp[k + 1], at - k), true, 0, b.yaw + t * 90, 0));
	}

	/** Pezzi pieni degli effetti con una forma. */
	private static void solid(List<MobSpawn.Bit> out, Fx fx, Vec3 eye) {
		float u = fx.age() / fx.life;
		float x = (float) (fx.at.x - eye.x) * 16;
		float y = (float) (fx.at.y - eye.y) * 16;
		float z = (float) (fx.at.z - eye.z) * 16;
		switch (fx.kind) {
			case "stars" -> {
				for (int i = 0; i < 7; i++) {
					double a = i * Math.PI * 2 / 7 + fx.age() * 2.4;
					float w = 13 * Math.min(1, Math.min(u * 12, (1 - u) * 8));
					float px = x + MobSpawn.cos(a) * fx.n[0] * 16;
					float pz = z + MobSpawn.sin(a) * fx.n[0] * 16;
					float py = y + fx.n[1] * 16 + MobSpawn.sin(a * 2 + fx.age() * 3) * 9;
					float turn = fx.age() * 160 + i * 50;
					// stella: due sbarre incrociate e il cuore chiaro
					out.add(new MobSpawn.Bit(px, py - w * 0.75f, pz, w * 0.42f, w * 1.5f, 0xFFC83C, true, 0, turn, 0));
					out.add(new MobSpawn.Bit(px + w * 0.75f, py, pz, w * 0.42f, w * 1.5f, 0xFFC83C, true, 0, 0, 90));
					out.add(new MobSpawn.Bit(px, py - w * 0.36f, pz, w * 0.72f, w * 0.72f, 0xFFF4B4, true, 0, turn, 0));
				}
			}
			case "rope" -> {
				float bx = (float) (fx.n[0] - eye.x) * 16;
				float by = (float) (fx.n[1] - eye.y) * 16;
				float bz = (float) (fx.n[2] - eye.z) * 16;
				int count = Math.max(8, (int) (Math.sqrt((bx - x) * (bx - x) + (bz - z) * (bz - z) + (by - y) * (by - y)) / 9));
				for (int i = 0; i <= count; i++) {
					float k = i / (float) count;
					MobSpawn.bit(out, x + (bx - x) * k, y + (by - y) * k - MobSpawn.sin(k * Math.PI) * 9, z + (bz - z) * k, 1.6f, i % 2 == 0 ? 0xF0F4F8 : 0xB4C0CC, true);
				}
			}
			default -> {
			}
		}
	}

	/** Parti luminose e trasparenti (si sommano al mondo dietro), in blocchi. */
	private static void light(PoseStack.Pose at, VertexConsumer out, Fx fx, Vec3 eye) {
		float u = Math.clamp(fx.age() / fx.life, 0f, 1f);
		float x = (float) (fx.at.x - eye.x);
		float y = (float) (fx.at.y - eye.y);
		float z = (float) (fx.at.z - eye.z);
		float[] n = fx.n;
		Random r = new Random(fx.seed);
		switch (fx.kind) {
			case "flash" -> {
				float k = 1 - u;
				float w = n[0] * (0.35f + 0.65f * u);
				ball(at, out, x, y, z, w, (int) n[1], (int) (150 * k * k));
				ball(at, out, x, y, z, w * 0.55f, 0xFFFFFF, (int) (200 * k * k));
			}
			case "shock" -> {
				float k = 1 - (1 - u) * (1 - u);
				float d = n[0] + (n[1] - n[0]) * k;
				ring(at, out, x, y + 0.12f, z, Math.max(0, d - 0.35f - n[1] * 0.16f * (1 - u)), d, (int) n[2], 0, (int) (210 * (1 - u)));
				wall(at, out, x, y, z, d, 0.2f + 0.9f * (1 - u), (int) n[2], (int) (130 * (1 - u)));
			}
			case "wave" -> {
				float d = n[0] + (n[1] - n[0]) * u;
				int color = (int) n[3] == W ? 0x78C8FF : (int) n[3] == F ? 0xFF8A28 : 0xC8B4A0;
				ring(at, out, x, y + 0.1f, z, Math.max(0, d - 3.2f), d, color, 0, 150);
				wall(at, out, x, y, z, d, 1.5f, color, 120);
			}
			case "circle" -> {
				float k = Math.min(1, Math.min(u * 6 + 0.35f, (1 - u) * 4));
				ring(at, out, x, y + 0.08f, z, n[0] - 0.5f, n[0], (int) n[2], 0, (int) (190 * k));
				wall(at, out, x, y, z, n[0], 0.5f, (int) n[2], (int) (90 * k));
			}
			case "zone" -> {
				// fondo leggero, riempimento che cresce fino al colpo, bordo che pulsa sempre più in fretta
				float beat = 0.6f + 0.4f * MobSpawn.sin(fx.age() * (6 + 22 * u));
				int color = (int) n[2];
				ring(at, out, x, y + 0.06f, z, 0, n[0], color, 26, 40);
				ring(at, out, x, y + 0.08f, z, 0, n[0] * u, color, 40, 105);
				ring(at, out, x, y + 0.1f, z, n[0] - 0.22f, n[0], color, 160, (int) (150 + 90 * beat));
				wall(at, out, x, y, z, n[0], 0.7f + 0.5f * u, color, (int) (70 + 60 * beat));
			}
			case "crack" -> {
				float k = Math.min(1, (1 - u) * 1.6f);
				for (int i = 0; i < 9; i++) {
					double a = i * Math.PI * 2 / 9 + r.nextFloat() * 0.5;
					float px = x;
					float pz = z;
					float len = n[0] * (0.6f + 0.5f * r.nextFloat()) * Math.min(1, u * 14);
					for (int j = 0; j < 5; j++) {
						a += (r.nextFloat() - 0.5f) * 1.1;
						float qx = px + MobSpawn.cos(a) * len / 5;
						float qz = pz + MobSpawn.sin(a) * len / 5;
						float w = 0.34f * (1 - j / 5.5f);
						strip(at, out, px, pz, qx, qz, y + 0.07f, w, 0xFF7A1E, (int) (170 * k));
						strip(at, out, px, pz, qx, qz, y + 0.085f, w * 0.4f, 0xFFEBAA, (int) (230 * k));
						px = qx;
						pz = qz;
					}
				}
			}
			case "bolt" -> {
				float k = 1 - u * u;
				bolt(at, out, new Random(fx.seed + (int) (fx.age() * 16)), x, y, z, (float) (n[0] - eye.x), (float) (n[1] - eye.y), (float) (n[2] - eye.z), n[3], k, 2);
			}
			case "arcs" -> {
				Random q = new Random(fx.seed + (int) (fx.age() * 18));
				for (int i = 0; i < 4 + n[1] / 2; i++) {
					double a = q.nextFloat() * Math.PI * 2;
					double b = a + 0.6 + q.nextFloat();
					float d = n[0] * (0.4f + 0.6f * q.nextFloat());
					float h = n[0] * 0.4f * q.nextFloat();
					bolt(at, out, q, x + MobSpawn.cos(a) * d, y + h, z + MobSpawn.sin(a) * d, x + MobSpawn.cos(b) * d, y + n[0] * 0.4f * q.nextFloat(), z + MobSpawn.sin(b) * d, 0.1f, 1 - u, 0);
				}
			}
			case "gather" -> {
				float w = n[0] * 0.3f * (n[4] > 0 ? n[3] + (n[4] - n[3]) * u : u) * (0.9f + 0.1f * MobSpawn.sin(fx.age() * 30));
				int color = RAMPS[(int) n[2]][1];
				ball(at, out, x, y, z, w, color, 90);
				ball(at, out, x, y, z, w * 0.55f, 0xFFFFFF, 130);
			}
			case "pillar" -> {
				float k = MobSpawn.sin(Math.min(1, u * 1.15f) * Math.PI);
				int color = (int) n[1];
				MobSpawn.column(at, out, x, y, z, x, z, y + n[0] * 2.4f, 5.5f * k, color, (int) (60 * k), 0);
				MobSpawn.column(at, out, x, y, z, x, z, y + n[0] * 2.4f, 3 * k, color, (int) (90 * k), 0);
				MobSpawn.column(at, out, x, y, z, x, z, y + n[0] * 2.4f, 1.1f * k, 0xFFFFFF, (int) (150 * k), 0);
			}
			case "ray" -> {
				// raggio di luce che esce dal boss mentre cade
				float k = MobSpawn.sin(u * Math.PI);
				float l = 26 * Math.min(1, u * 5);
				line(at, out, x, y, z, x + n[0] * l, y + n[1] * l, z + n[2] * l, 0.25f, 1.7f, (int) n[3], (int) (150 * k), 0);
				line(at, out, x, y, z, x + n[0] * l, y + n[1] * l, z + n[2] * l, 0.1f, 0.6f, 0xFFFFFF, (int) (200 * k), 0);
			}
			case "vortex" -> {
				float k = Math.min(1, Math.min(u * 6, (1 - u) * 6));
				for (int arm = 0; arm < 5; arm++) {
					float px = 0;
					float pz = 0;
					for (int j = 0; j <= 22; j++) {
						double a = arm * Math.PI * 2 / 5 + j * 0.13 + fx.age() * 2.6;
						float d = n[0] + (n[1] - n[0]) * j / 22;
						float qx = x + MobSpawn.cos(a) * d;
						float qz = z + MobSpawn.sin(a) * d;
						if (j > 0) {
							strip(at, out, px, pz, qx, qz, y + 0.14f, 0.55f, 0xA0E0FF, (int) (110 * k * (1 - j / 26f)));
						}
						px = qx;
						pz = qz;
					}
				}
			}
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------- forme

	private static void vertex(PoseStack.Pose at, VertexConsumer out, float x, float y, float z, int color, int alpha) {
		out.addVertex(at, x, y, z).setColor(Math.clamp(alpha, 0, 255) << 24 | color & 0xFFFFFF);
	}

	private static void quad(PoseStack.Pose at, VertexConsumer out, float[] p, int color, int a, int b) {
		// tutti e due i versi: si vede anche da sotto
		vertex(at, out, p[0], p[1], p[2], color, a);
		vertex(at, out, p[3], p[4], p[5], color, a);
		vertex(at, out, p[6], p[7], p[8], color, b);
		vertex(at, out, p[9], p[10], p[11], color, b);
		vertex(at, out, p[9], p[10], p[11], color, b);
		vertex(at, out, p[6], p[7], p[8], color, b);
		vertex(at, out, p[3], p[4], p[5], color, a);
		vertex(at, out, p[0], p[1], p[2], color, a);
	}

	/** Corona piatta da d1 (trasparenza a) a d2 (b). */
	private static void ring(PoseStack.Pose at, VertexConsumer out, float x, float y, float z, float d1, float d2, int color, int a, int b) {
		int count = Math.clamp((int) (d2 * 5), 16, 72);
		for (int i = 0; i < count; i++) {
			double s = i * Math.PI * 2 / count;
			double t = (i + 1) * Math.PI * 2 / count;
			quad(at, out, new float[] {x + MobSpawn.cos(s) * d1, y, z + MobSpawn.sin(s) * d1, x + MobSpawn.cos(t) * d1, y, z + MobSpawn.sin(t) * d1,
					x + MobSpawn.cos(t) * d2, y, z + MobSpawn.sin(t) * d2, x + MobSpawn.cos(s) * d2, y, z + MobSpawn.sin(s) * d2}, color, a, b);
		}
	}

	/** Muro circolare che sfuma verso l'alto. */
	private static void wall(PoseStack.Pose at, VertexConsumer out, float x, float y, float z, float d, float h, int color, int a) {
		int count = Math.clamp((int) (d * 5), 16, 72);
		for (int i = 0; i < count; i++) {
			double s = i * Math.PI * 2 / count;
			double t = (i + 1) * Math.PI * 2 / count;
			quad(at, out, new float[] {x + MobSpawn.cos(s) * d, y, z + MobSpawn.sin(s) * d, x + MobSpawn.cos(t) * d, y, z + MobSpawn.sin(t) * d,
					x + MobSpawn.cos(t) * d, y + h, z + MobSpawn.sin(t) * d, x + MobSpawn.cos(s) * d, y + h, z + MobSpawn.sin(s) * d}, color, a, 0);
		}
	}

	/** Palla a spicchi. */
	private static void ball(PoseStack.Pose at, VertexConsumer out, float x, float y, float z, float w, int color, int a) {
		for (int j = 0; j < 6; j++) {
			double b1 = (j / 6.0 - 0.5) * Math.PI;
			double b2 = ((j + 1) / 6.0 - 0.5) * Math.PI;
			for (int i = 0; i < 12; i++) {
				double s = i * Math.PI / 6;
				double t = (i + 1) * Math.PI / 6;
				float c1 = MobSpawn.cos(b1) * w;
				float c2 = MobSpawn.cos(b2) * w;
				float y1 = y + MobSpawn.sin(b1) * w;
				float y2 = y + MobSpawn.sin(b2) * w;
				vertex(at, out, x + MobSpawn.cos(s) * c1, y1, z + MobSpawn.sin(s) * c1, color, a);
				vertex(at, out, x + MobSpawn.cos(s) * c2, y2, z + MobSpawn.sin(s) * c2, color, a);
				vertex(at, out, x + MobSpawn.cos(t) * c2, y2, z + MobSpawn.sin(t) * c2, color, a);
				vertex(at, out, x + MobSpawn.cos(t) * c1, y1, z + MobSpawn.sin(t) * c1, color, a);
			}
		}
	}

	/** Striscia a terra. */
	private static void strip(PoseStack.Pose at, VertexConsumer out, float x1, float z1, float x2, float z2, float y, float w, int color, int a) {
		float dx = x2 - x1;
		float dz = z2 - z1;
		float l = (float) Math.sqrt(dx * dx + dz * dz);
		if (l < 0.001f) {
			return;
		}
		float sx = -dz / l * w / 2;
		float sz = dx / l * w / 2;
		quad(at, out, new float[] {x1 + sx, y, z1 + sz, x1 - sx, y, z1 - sz, x2 - sx, y, z2 - sz, x2 + sx, y, z2 + sz}, color, a, a);
	}

	/** Segmento con due piani incrociati, da w1 a w2 di larghezza. */
	private static void line(PoseStack.Pose at, VertexConsumer out, float x1, float y1, float z1, float x2, float y2, float z2, float w1, float w2, int color, int a, int b) {
		float dx = x2 - x1;
		float dy = y2 - y1;
		float dz = z2 - z1;
		float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (l < 0.001f) {
			return;
		}
		// due direzioni di lato
		float h = (float) Math.sqrt(dx * dx + dz * dz);
		float ux = h < 0.001f ? 1 : -dz / h;
		float uz = h < 0.001f ? 0 : dx / h;
		float vx = -uz * dy / l;
		float vy = (uz * dx - ux * dz) / l;
		float vz = ux * dy / l;
		quad(at, out, new float[] {x1 + ux * w1, y1, z1 + uz * w1, x1 - ux * w1, y1, z1 - uz * w1, x2 - ux * w2, y2, z2 - uz * w2, x2 + ux * w2, y2, z2 + uz * w2}, color, a, b);
		quad(at, out, new float[] {x1 + vx * w1, y1 + vy * w1, z1 + vz * w1, x1 - vx * w1, y1 - vy * w1, z1 - vz * w1, x2 - vx * w2, y2 - vy * w2, z2 - vz * w2, x2 + vx * w2, y2 + vy * w2, z2 + vz * w2}, color, a, b);
	}

	/** Saetta spezzata, con rami piccoli. */
	private static void bolt(PoseStack.Pose at, VertexConsumer out, Random r, float x1, float y1, float z1, float x2, float y2, float z2, float w, float k, int branches) {
		float l = (float) Math.sqrt((x2 - x1) * (x2 - x1) + (y2 - y1) * (y2 - y1) + (z2 - z1) * (z2 - z1));
		int count = Math.clamp((int) (l / 1.8f), 3, 16);
		float px = x1;
		float py = y1;
		float pz = z1;
		for (int i = 1; i <= count; i++) {
			float t = i / (float) count;
			float j = i == count ? 0 : Math.min(1.5f, l * 0.09f);
			float qx = x1 + (x2 - x1) * t + (r.nextFloat() - 0.5f) * 2 * j;
			float qy = y1 + (y2 - y1) * t + (r.nextFloat() - 0.5f) * j;
			float qz = z1 + (z2 - z1) * t + (r.nextFloat() - 0.5f) * 2 * j;
			// vicino agli occhi è più sottile e tenue: una saetta addosso non deve coprire lo schermo
			float near = Math.min(1, Math.max(0.12f, Math.min((float) Math.sqrt(px * px + py * py + pz * pz), (float) Math.sqrt(qx * qx + qy * qy + qz * qz)) / 7));
			line(at, out, px, py, pz, qx, qy, qz, w * 1.7f * near, w * 1.7f * near, 0x50B4FF, (int) (80 * k * near), (int) (80 * k * near));
			line(at, out, px, py, pz, qx, qy, qz, w * 0.6f * near, w * 0.6f * near, 0xEBFCFF, (int) (255 * k), (int) (255 * k));
			if (branches > 0 && r.nextInt(3) == 0) {
				float b = Math.max(2, l * 0.18f);
				bolt(at, out, r, qx, qy, qz, qx + (r.nextFloat() - 0.5f) * 2 * b, qy + (y2 - y1) / l * b, qz + (r.nextFloat() - 0.5f) * 2 * b, w * 0.5f, k * 0.8f, 0);
			}
			px = qx;
			py = qy;
			pz = qz;
		}
	}
}
