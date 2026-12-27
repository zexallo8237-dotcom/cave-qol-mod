package caveqol.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Animazione di spawn di un mob dei minerali: dipende dal minerale, l'effetto in
 * più dalla rarità. Il server la fa partire con "spawn <uuid> <drop> <rarità>
 * <tick>" (qol_panels.sk) e per quei tick tiene fermo il mob. Le misure sono in
 * pixel del modello (16 = un blocco), come in tools/mob_spawn_preview.py.
 */
final class MobSpawn {
	private enum Kind { RISE, ASSEMBLE, CRYSTAL, DROP, VORTEX, IGNITE }

	private record Style(Kind kind, int color) {
	}

	private static final Map<String, Style> STYLES = Map.ofEntries(
			Map.entry("cobblestone", new Style(Kind.RISE, 0x707074)), Map.entry("gold_ingot", new Style(Kind.RISE, 0xFAC438)),
			Map.entry("copper_ingot", new Style(Kind.ASSEMBLE, 0xFFE8A0)), Map.entry("emerald", new Style(Kind.CRYSTAL, 0x22CE68)),
			Map.entry("diamond", new Style(Kind.CRYSTAL, 0x5CE2E8)), Map.entry("iron_ingot", new Style(Kind.DROP, 0x787068)),
			Map.entry("lapis_lazuli", new Style(Kind.VORTEX, 0x46A0DC)), Map.entry("prismarine_shard", new Style(Kind.VORTEX, 0x5CC8B8)),
			Map.entry("prismarine_crystals", new Style(Kind.VORTEX, 0x8FC4F0)), Map.entry("coal", new Style(Kind.IGNITE, 0xFF7A1E)),
			Map.entry("redstone", new Style(Kind.IGNITE, 0xF02A1C)),
			// gemme (gem_mobs.sk)
			Map.entry("sunset", new Style(Kind.CRYSTAL, 0xF6963A)), Map.entry("aurora", new Style(Kind.VORTEX, 0x8CF0D8)),
			Map.entry("eclipse", new Style(Kind.ASSEMBLE, 0xD8D0FF)),
			// mostri dei laghi (lake_monsters.sk)
			Map.entry("rust_crab", new Style(Kind.VORTEX, 0xE08A5A)), Map.entry("barnacler", new Style(Kind.VORTEX, 0xA8B49C)),
			Map.entry("kelp_stalker", new Style(Kind.VORTEX, 0x78C85A)), Map.entry("old_anchor", new Style(Kind.VORTEX, 0x7896A0)),
			Map.entry("coral_brute", new Style(Kind.VORTEX, 0xFF6E8C)), Map.entry("shell_knight", new Style(Kind.VORTEX, 0x78DCC8)),
			Map.entry("tide_witch", new Style(Kind.VORTEX, 0x64D2FF)), Map.entry("pearl_snake", new Style(Kind.VORTEX, 0xF0E6F0)),
			Map.entry("ink_crawler", new Style(Kind.VORTEX, 0x5A4678)), Map.entry("lost_fisher", new Style(Kind.VORTEX, 0x6E8C96)),
			Map.entry("lantern_maw", new Style(Kind.VORTEX, 0xFFD25A)), Map.entry("leviathan", new Style(Kind.VORTEX, 0xB45AFF)));
	private static final List<String> RARITIES = List.of("common", "uncommon", "rare", "epic", "legendary");
	private static final int[] COLORS = {0xFFFFFF, 0x55FF55, 0x5578FF, 0xBE46F0, 0xFFB41E};
	static final Identifier WHITE = Identifier.fromNamespaceAndPath("caveqol", "textures/mobs/white.png");
	private static final Map<UUID, MobSpawn> ACTIVE = new HashMap<>();

	private final Style style;
	private final int rarity;
	private final long start = System.nanoTime();
	private final float seconds;
	private final int seed;
	/** Grandezza finale del mob: l'animazione la usa da subito. */
	private final float size;
	private int[] order;

	private MobSpawn(Style style, int rarity, float seconds, int seed, float size) {
		this.style = style;
		this.rarity = rarity;
		this.seconds = seconds;
		this.seed = seed;
		this.size = size;
	}

	/** Per MobKill: la stessa animazione, che là scorre al contrario. */
	static MobSpawn still(String drop, int color, int seed) {
		return new MobSpawn(new Style(STYLES.get(drop).kind, color), 0, 1, seed, 1);
	}

	static void reset() {
		ACTIVE.clear();
	}

	static void handle(String line) {
		String[] p = line.trim().split(" ");
		if (p.length < 4 || !STYLES.containsKey(p[1])) {
			return;
		}
		try {
			UUID id = UUID.fromString(p[0]);
			ACTIVE.values().removeIf(s -> s.progress() >= 1);
			ACTIVE.put(id, new MobSpawn(STYLES.get(p[1]), Math.max(0, RARITIES.indexOf(p[2])), Integer.parseInt(p[3]) / 20f, id.hashCode(), p.length > 4 ? Float.parseFloat(p[4]) : 1));
		} catch (IllegalArgumentException e) {
			CaveQol.LOGGER.warn("Riga spawn non valida: {}", line);
		}
	}

	/** L'animazione in corso di questo mob, o null. */
	static MobSpawn of(UUID id) {
		MobSpawn s = ACTIVE.get(id);
		return s == null || s.progress() >= 1 ? null : s;
	}

	float size() {
		return size;
	}

	float progress() {
		return Math.min(1, (System.nanoTime() - start) / 1e9f / seconds);
	}

	/** Ancora in parte sotto il pavimento: il contorno si vedrebbe attraverso. */
	boolean buried() {
		return style.kind == Kind.RISE && progress() < 0.75f;
	}

	static float ease(float p) {
		float c = 1 - Math.clamp(p, 0f, 1f);
		return 1 - c * c * c;
	}

	private static float back(float p) {
		float c = Math.clamp(p, 0f, 1f) - 1;
		return 1 + 2.7f * c * c * c + 1.7f * c * c;
	}

	static float sin(double x) {
		return (float) Math.sin(x);
	}

	static float cos(double x) {
		return (float) Math.cos(x);
	}

	// ------------------------------------------------------------------- corpo

	/** Sposta il cubetto i; false = non si vede ancora. */
	boolean move(Matrix4f m, MobModels.Pose pose, int i, MobModels.Part part) {
		float p = pose.progress;
		switch (style.kind) {
			case RISE -> m.translate(0, -(pose.look.top() * 16 / pose.look.scale() + 3) * (1 - ease(p * 1.1f)), 0).rotateY(0.24f * sin(p * 26) * (1 - p));
			case ASSEMBLE -> {
				if (order == null) {
					order = order(pose.look.parts());
				}
				float delay = (float) order[i] / order.length * 0.55f;
				if (p < delay) {
					return false;
				}
				Random r = new Random(seed + i * 31L);
				double a = r.nextFloat() * Math.PI * 2;
				float k = 1 - back((p - delay) / 0.4f);
				m.translate(cos(a) * 24 * k, (6 + 16 * r.nextFloat()) * k, sin(a) * 24 * k);
			}
			case CRYSTAL -> {
				if (p < 0.62f) {
					return false;
				}
				m.scale(0.8f + 0.2f * ease((p - 0.62f) / 0.15f));
			}
			case DROP -> {
				float t = p / 0.34f;
				if (t < 1) {
					m.translate(0, 62 * (1 - t * t), 0);
				} else {
					float k = (float) Math.exp(-(p - 0.34f) * 9) * cos((p - 0.34f) * 24);
					m.scale(1 + 0.22f * k, 1 - 0.34f * k, 1 + 0.22f * k);
				}
			}
			case VORTEX -> {
				if (p < 0.27f) {
					return false;
				}
				float e = ease((p - 0.25f) / 0.6f);
				m.rotateY((float) (Math.PI * 3) * (1 - e)).scale(Math.max(0.02f, e));
			}
			default -> {
			}
		}
		return true;
	}

	/** I cubetti più bassi arrivano prima. */
	private static int[] order(MobModels.Part[] parts) {
		Integer[] by = new Integer[parts.length];
		for (int i = 0; i < by.length; i++) {
			by[i] = i;
		}
		java.util.Arrays.sort(by, java.util.Comparator.comparingDouble(i -> parts[i].box()[1]));
		int[] out = new int[by.length];
		for (int k = 0; k < by.length; k++) {
			out[by[k]] = k;
		}
		return out;
	}

	/** Ignite: altezza a cui è arrivata la brace, per gli altri nessun taglio. */
	float cut(MobModels.Pose pose) {
		return style.kind == Kind.IGNITE ? (pose.look.top() * 16 / pose.look.scale() + 8) * pose.progress - 1 : Float.MAX_VALUE;
	}

	int hot(int k) {
		return 0xFF000000 | (k == 0 ? mix(style.color, 0xFFFFC8, 0.75f) : mix(style.color, 0xFFC040, 0.35f));
	}

	static int mix(int a, int b, float t) {
		int out = 0;
		for (int s = 0; s <= 16; s += 8) {
			out |= (int) ((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
		}
		return out;
	}

	// ------------------------------------------------------------------ effetti

	/** Cubo colorato: centro in basso, misure, inclinazione attorno alla base. */
	record Bit(float x, float y, float z, float w, float h, int color, boolean glow, float rx, float ry, float rz) {
	}

	static void bit(List<Bit> out, float x, float y, float z, float size, int color, boolean glow) {
		if (size > 0.15f) {
			out.add(new Bit(x, y, z, size, size, color, glow, 0, 0, 0));
		}
	}

	/** Schegge che saltano via, p da 0 a 1. */
	void burst(List<Bit> out, float p, int count, int salt, float side, float up, float fall, float size, float from, boolean glow) {
		if (p <= 0 || p >= 1) {
			return;
		}
		Random r = new Random(seed * 7L + salt);
		for (int i = 0; i < count; i++) {
			double a = r.nextFloat() * Math.PI * 2;
			float s = side * (0.4f + 0.6f * r.nextFloat());
			float y = from + up * (0.5f + 0.5f * r.nextFloat()) * p - fall * p * p * 0.6f;
			float w = size * (0.6f + 0.7f * r.nextFloat()) * (1.1f - p * 0.6f);
			int c = mix(style.color, r.nextBoolean() ? 0xFFFFFF : 0, 0.25f * r.nextFloat());
			if (y > -1) {
				bit(out, cos(a) * (4 + s * p), y, sin(a) * (4 + s * p), w, c, glow);
			}
		}
	}

	void effects(MobModels.Pose pose, int light, PoseStack stack, SubmitNodeCollector out) {
		float p = pose.progress;
		List<Bit> bits = new ArrayList<>();
		int color = style.color;
		int dark = mix(color, 0, 0.3f);
		int lite = mix(color, 0xFFFFFF, 0.45f);
		switch (style.kind) {
			case RISE -> {
				Random r = new Random(4);
				for (int k = 0; k < 13; k++) {
					double a = k / 13f * Math.PI * 2 + r.nextFloat() * 0.3f;
					float h = sin(Math.min(1, p * 1.5f) * Math.PI) * (2 + 3 * r.nextFloat());
					if (h > 0.1f) {
						bits.add(new Bit(cos(a) * 9.5f, h - 2.4f, sin(a) * 9.5f, 3.4f, 3.4f, k % 2 == 0 ? color : dark, false, 0, k * 40, 14));
					}
				}
				for (int k = 0; k < 3; k++) {
					burst(bits, p * 1.6f - k * 0.28f, 9, k, 26, 30, 70, 1.8f, 0, false);
				}
			}
			case CRYSTAL -> {
				if (p < 0.62f) {
					float shake = p > 0.48f ? 0.4f * sin(p * 90) : 0;
					int[] heights = {13, 24, 17, 28, 14, 22, 18, 26};
					for (int k = 0; k < 8; k++) {
						double a = k / 8f * Math.PI * 2 + 0.3f;
						float l = heights[k] * back(p * 2.6f - k * 0.09f);
						spike(bits, cos(a) * 6 + shake, sin(a) * 6, 4.4f, l, k % 2 == 0 ? color : dark, lite, 17 * sin(a), 0, -17 * cos(a));
					}
					spike(bits, shake, 0, 8, 35 * back(p * 2.2f), color, lite, 0, 45, 0);
				} else {
					for (int k = 0; k < 4; k++) {
						burst(bits, (p - 0.6f) / 0.38f, 11, k + 20, 34, 26, 50, 3, 5 + 8 * k, true);
					}
				}
			}
			case DROP -> {
				float u = (p - 0.34f) / 0.4f;
				if (u > 0) {
					for (int a = 0; a < 26 && u < 1; a++) {
						float d = 8 + 14 * ease(u);
						bits.add(new Bit(cos(a * 0.242) * d, 0, sin(a * 0.242) * d, 2.6f * (1 - u) + 0.3f, 5 * (1 - u) + 0.3f, a % 2 == 0 ? color : dark, false, 0, 0, 0));
					}
					burst(bits, u, 16, 3, 24, 34, 70, 1.8f, 0, false);
					for (int k = 0; k < 18; k++) {
						double a = k / 3 * 1.05 + k % 3 * 0.12;
						float d = 7 + k % 3 * 3;
						bits.add(new Bit(cos(a) * d, 0, sin(a) * d, 1.4f, 0.3f, 0x18161C, false, 0, 0, 0));
					}
				}
			}
			case VORTEX -> {
				float f = 1 - ease((p - 0.62f) / 0.36f);
				for (int k = 0; k < 64; k++) {
					double a = k * 0.52 + p * 17;
					float h = k / 64f * 38;
					float d = (5 + h * 0.16f) * (1 + 1.5f * (1 - f));
					bit(bits, cos(a) * d, h, sin(a) * d, 2.8f * f * Math.min(1, p * 5 - k / 64f * 1.6f), k % 7 == 0 ? 0xEBFFFF : k % 2 == 0 ? color : lite, true);
				}
			}
			case IGNITE -> {
				float y = cut(pose);
				Random r = new Random(9);
				for (int k = 0; k < 34; k++) {
					float t = p * 1.5f - r.nextFloat();
					double a = r.nextFloat() * Math.PI * 2;
					float d = 3 + 7 * r.nextFloat();
					if (t > 0 && t < 0.5f) {
						bit(bits, cos(a + t * 3) * d, y * 0.8f + t * 34, sin(a + t * 3) * d, 1.6f * (1 - t * 1.8f) + 0.2f, hot(1), true);
					}
				}
				for (int k = 0; k < 20 && p < 0.9f; k++) {
					bits.add(new Bit(cos(k * 0.314) * 9, 0, sin(k * 0.314) * 9, 1.4f, 0.4f + 1.6f * Math.abs(sin(k * 2.3 + p * 20)), hot(k % 2), true, 0, 0, 0));
				}
			}
			default -> {
			}
		}
		rarity(bits, p);
		if (!bits.isEmpty()) {
			out.submitCustomGeometry(stack, RenderTypes.entityCutout(WHITE), (at, buffer) -> bits.forEach(b -> cube(at, buffer, b, light)));
		}
		if (rarity >= 3) {
			out.submitCustomGeometry(stack, RenderTypes.lightning(), (at, buffer) -> beam(at, buffer, p));
		}
	}

	private static void spike(List<Bit> out, float x, float z, float w, float l, int color, int tip, float rx, float ry, float rz) {
		if (l > 1) {
			out.add(new Bit(x, 0, z, w, l, color, false, rx, ry, rz));
			// la punta segue l'inclinazione
			Vector3f top = new Matrix4f().rotateY(ry * 0.01745f).rotateX(rx * 0.01745f).rotateZ(rz * 0.01745f).transformPosition(new Vector3f(0, l, 0));
			out.add(new Bit(x + top.x, top.y, z + top.z, w / 2, w / 2, tip, true, rx, ry, rz));
		}
	}

	private void rarity(List<Bit> bits, float p) {
		if (rarity == 0) {
			return;
		}
		int color = COLORS[rarity];
		int lite = mix(color, 0xFFFFFF, 0.5f);
		int rings = rarity < 3 ? 1 : rarity - 1;
		for (int j = 0; j < rings; j++) {
			float u = (p - 0.3f - j * 0.14f) / 0.42f;
			for (int a = 0; a < 40 && u > 0 && u < 1; a++) {
				float d = 6 + 17 * ease(u);
				bits.add(new Bit(cos(a * 0.157) * d, 0.1f + j * 0.5f, sin(a * 0.157) * d, 2 * (1 - u) + 0.3f, 0.6f, color, true, 0, 0, 0));
			}
		}
		int sparks = 6 * (rarity - 1);
		for (int k = 0; k < sparks; k++) {
			double a = k * Math.PI * 2 / sparks + p * 9;
			bit(bits, cos(a) * 12, (k * 7 % 34) * 0.5f + 24 * p, sin(a) * 12, 1.7f * sin(p * Math.PI), k % 3 == 0 ? lite : color, true);
		}
	}

	static void cube(PoseStack.Pose at, VertexConsumer out, Bit b, int light) {
		Matrix4f m = new Matrix4f().translate(b.x, b.y, b.z).rotateY(b.ry * 0.01745f).rotateX(b.rx * 0.01745f).rotateZ(b.rz * 0.01745f);
		Vector3f v = new Vector3f();
		Vector3f n = new Vector3f();
		for (int f = 0; f < 6; f++) {
			m.transformDirection(n.set(MobModels.NORMALS[f][0], MobModels.NORMALS[f][1], MobModels.NORMALS[f][2]));
			for (int c = 3; c >= 0; c--) {
				int[] k = MobModels.CORNERS[f][c];
				m.transformPosition(v.set((k[0] - 0.5f) * b.w, k[1] * b.h, (k[2] - 0.5f) * b.w));
				out.addVertex(at, v.x, v.y, v.z).setColor(0xFF000000 | b.color).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY)
						.setLight(b.glow ? MobModels.FULL_LIGHT : light).setNormal(at, n.x, n.y, n.z);
			}
		}
	}

	/** Raggio di luce (Epic e Legendary) e fulmine (Legendary). */
	private void beam(PoseStack.Pose at, VertexConsumer out, float p) {
		int color = COLORS[rarity];
		float k = sin(Math.min(1, p / 0.85f) * Math.PI);
		float[][] layers = rarity == 4 ? new float[][] {{9, 40}, {6, 60}, {2.6f, 110}} : new float[][] {{6.5f, 40}, {3.4f, 66}};
		for (float[] l : layers) {
			column(at, out, 0, 0, 0, 0, 0, 170, l[0] * k, color, (int) (l[1] * k), 0);
		}
		if (rarity == 4 && p > 0.24f && p < 0.44f) {
			Random r = new Random((long) (p * 40) + seed);
			float x = 0;
			float z = 0;
			for (int j = 0; j < 9; j++) {
				float nx = (r.nextFloat() - 0.5f) * 5 * (j + 1);
				float nz = (r.nextFloat() - 0.5f) * 5 * (j + 1);
				column(at, out, x, j * 17, z, nx, nz, (j + 1) * 17, 1.7f, color, 150, 150);
				column(at, out, x, j * 17, z, nx, nz, (j + 1) * 17, 0.7f, 0xFFFFF0, 255, 255);
				x = nx;
				z = nz;
			}
		}
	}

	/** Colonna a quattro lati da (x, y, z) a (x2, y2, z2), con la trasparenza in basso e in alto. */
	static void column(PoseStack.Pose at, VertexConsumer out, float x, float y, float z, float x2, float z2, float y2, float w, int color, int low, int high) {
		int a = Math.clamp(low, 0, 255) << 24 | color;
		int b = Math.clamp(high, 0, 255) << 24 | color;
		for (int s = 0; s < 4; s++) {
			float ux = (s == 0 || s == 3 ? -w : w);
			float uz = s < 2 ? -w : w;
			float vx = (s == 0 || s == 1 ? w : -w);
			float vz = (s == 0 || s == 3 ? -w : w);
			out.addVertex(at, x + ux, y, z + uz).setColor(a);
			out.addVertex(at, x2 + ux, y2, z2 + uz).setColor(b);
			out.addVertex(at, x2 + vx, y2, z2 + vz).setColor(b);
			out.addVertex(at, x + vx, y, z + vz).setColor(a);
		}
	}
}
