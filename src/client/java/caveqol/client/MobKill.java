package caveqol.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;

/**
 * Effetti di uccisione (cosmetics.sk). Il server manda "kill <uuid> <drop>
 * <effetto>" e poi toglie il mob: qui se ne tiene una copia ferma e la si disegna
 * nel mondo fino alla fine. Misure in pixel del modello, come in MobSpawn e in
 * tools/dust_cosmetics_preview.py.
 */
final class MobKill {
	private static final List<String> NAMES = List.of("pop", "ascend", "fireworks", "smite", "swallowed", "burn", "fall_apart", "whirlpool", "shatter", "gilded", "dragged",
			"hooked", "bubble", "fishes", "bite");
	private static final int POP = 0;
	private static final int ASCEND = 1;
	private static final int FIREWORKS = 2;
	private static final int SMITE = 3;
	/** Da 4 a 7: le animazioni di nascita (MobSpawn) al contrario. */
	private static final int SWALLOWED = 4;
	private static final int SHATTER = 8;
	private static final int GILDED = 9;
	/** Il tentacolo del Kraken sale intorno al mob e lo tira sotto terra. */
	private static final int DRAGGED = 10;
	/** Dai mostri dei laghi (fishing_cosmetics.sk). */
	private static final int HOOKED = 11;
	private static final int BUBBLE = 12;
	private static final int FISHES = 13;
	private static final int BITE = 14;
	private static final int[] FISH = {0xD66E3C, 0xFFC83C, 0x5AC8BE, 0x96AADC};
	private static final int LINKS = 34;
	private static final String[] REVERSED = {"cobblestone", "coal", "copper_ingot", "lapis_lazuli"};
	private static final int[] REVERSED_COLOR = {0x707074, 0xFF7A1E, 0xFFE8A0, 0x46A0DC};
	private static final int ICE = 0x5CE2E8;
	/** Durata in secondi: i suoni di cosmetics.sk seguono questi tempi. */
	private static final float[] SECONDS = {1.2f, 1.8f, 1.7f, 1.7f, 1.5f, 1.6f, 1.3f, 1.5f, 1.5f, 1.8f, 1.7f, 1.5f, 1.7f, 1.8f, 1.6f};
	private static final int[] PARTY = {0xFF505A, 0xFFC83C, 0x50D278, 0x50A0FF, 0xDC6EFF};
	private static final int MAX = 24;
	private static final List<MobKill> ACTIVE = new ArrayList<>();

	private final int kind;
	private final MobModels.Pose pose;
	private final Vec3 at;
	private final float yaw;
	private final float size;
	private final int light;
	private final int seed;
	private long start = System.nanoTime();
	/** Altezza del modello in pixel. */
	private final float tall;

	/** Animazione di nascita riusata, o null. */
	private final MobSpawn spawn;

	private MobKill(int kind, MobModels.Pose pose, LivingEntity e) {
		this(kind, pose, e.position(), e.yBodyRot, e.getScale(), LightCoordsUtil.getLightCoords(e.level(), BlockPos.containing(e.position().add(0, 0.5, 0))), e.getUUID().hashCode());
	}

	private MobKill(int kind, MobModels.Pose pose, Vec3 at, float yaw, float size, int light, int seed) {
		this.kind = kind;
		this.pose = pose;
		this.at = at;
		this.yaw = yaw;
		this.size = size;
		this.light = light;
		this.seed = seed;
		this.tall = pose.look.top() * 16 / pose.look.scale();
		this.spawn = kind == SHATTER ? MobSpawn.still("diamond", ICE, seed) : kind == GILDED ? MobSpawn.still("diamond", 0xFAC438, seed)
				: kind >= SWALLOWED && kind < SHATTER ? MobSpawn.still(REVERSED[kind - SWALLOWED], REVERSED_COLOR[kind - SWALLOWED], seed) : null;
	}

	/** Per il riquadro di anteprima (Preview): sta fermo un attimo, poi parte. Null se non c'è. */
	static MobKill preview(String effect, String drop) {
		MobModels.Look look = MobModels.look(drop);
		if (look.parts() == null || !NAMES.contains(effect)) {
			return null;
		}
		MobModels.Pose pose = new MobModels.Pose();
		pose.look = look;
		pose.progress = 1;
		MobKill kill = new MobKill(NAMES.indexOf(effect), pose, Vec3.ZERO, 0, 1, MobModels.FULL_LIGHT, new Random().nextInt());
		kill.start += 700_000_000L;
		if (kill.reversed()) {
			pose.spawn = kill.spawn;
		} else {
			pose.kill = kill;
		}
		return kill;
	}

	/** Finita da mezzo secondo. */
	boolean over() {
		return (time() - 1) * SECONDS[kind] > 0.5f;
	}

	float scale() {
		return pose.look.scale();
	}

	static void register() {
		LevelRenderEvents.COLLECT_SUBMITS.register(MobKill::draw);
	}

	static void reset() {
		ACTIVE.clear();
	}

	static void handle(String line) {
		String[] p = line.trim().split(" ");
		Minecraft mc = Minecraft.getInstance();
		if (p.length < 3 || !NAMES.contains(p[2]) || mc.level == null) {
			return;
		}
		try {
			MobModels.Look look = MobModels.look(p[1]);
			if (look.parts() == null || !(mc.level.getEntity(UUID.fromString(p[0])) instanceof LivingEntity e)) {
				return;
			}
			MobModels.Pose pose = new MobModels.Pose();
			pose.look = look;
			pose.walk = e.walkAnimation.position();
			pose.speed = Math.min(1, e.walkAnimation.speed());
			pose.age = e.tickCount;
			pose.progress = 1;
			MobKill kill = new MobKill(NAMES.indexOf(p[2]), pose, e);
			if (kill.reversed()) {
				pose.spawn = kill.spawn;
			} else {
				pose.kill = kill;
			}
			if (ACTIVE.size() >= MAX) {
				ACTIVE.removeFirst();
			}
			ACTIVE.add(kill);
		} catch (IllegalArgumentException e) {
			CaveQol.LOGGER.warn("Riga kill non valida: {}", line);
		}
	}

	private static void draw(LevelRenderContext context) {
		if (ACTIVE.isEmpty()) {
			return;
		}
		ACTIVE.removeIf(k -> k.time() >= 1);
		Vec3 eye = context.levelState().cameraRenderState.pos;
		for (MobKill k : ACTIVE) {
			PoseStack stack = context.poseStack();
			stack.pushPose();
			stack.translate(k.at.x - eye.x, k.at.y - eye.y, k.at.z - eye.z);
			stack.scale(k.size, k.size, k.size);
			// 180 gradi del corpo, più i 180 dei nostri modelli (MobModels.submit)
			stack.mulPose(Axis.YP.rotationDegrees(-k.yaw));
			float s = k.pose.look.scale() / 16;
			stack.scale(s, s, s);
			k.submit(stack, context.submitNodeCollector());
			stack.popPose();
		}
	}

	private float time() {
		return (System.nanoTime() - start) / 1e9f / SECONDS[kind];
	}

	// ------------------------------------------------------------------- corpo

	void submit(PoseStack stack, SubmitNodeCollector out) {
		float p = Math.clamp(time(), 0f, 1f);
		if (p >= 1) {
			return;
		}
		pose.progress = p;
		if (reversed()) {
			pose.progress = 1 - p;
			out.submitModel(pose.look.mesh(), pose, stack, RenderTypes.entityCutout(pose.look.texture()), light, OverlayTexture.NO_OVERLAY, -1, null, 0, null);
			spawn.effects(pose, light, stack, out);
			return;
		}
		boolean body = switch (kind) {
			case POP -> p < 0.5f;
			case FIREWORKS -> p < 0.38f;
			case SHATTER -> p < 0.55f;
			case GILDED -> p < 0.62f;
			case HOOKED -> p < 0.94f;
			case BUBBLE -> p < 0.82f;
			case FISHES -> p < 0.3f;
			case BITE -> p < 0.45f;
			default -> true;
		};
		if (body) {
			int tint = -1;
			int glow = light;
			float white = 0;
			if (kind == ASCEND) {
				float g = Math.min(1, p / 0.3f);
				float fade = 1 - Math.clamp((p - 0.45f) / 0.5f, 0f, 1f);
				white = 0.55f * g;
				tint = (int) (255 * (1 - 0.35f * g) * fade) << 24 | MobSpawn.mix(0xFFFFFF, 0xA0DCFF, g);
				glow = MobModels.FULL_LIGHT;
			} else if (kind == SMITE && p > 0.1f) {
				if (p < 0.2f) {
					white = p < 0.15f ? 1 : 0.6f;
					glow = MobModels.FULL_LIGHT;
				} else {
					tint = 0xFF000000 | 0x3C3840;
				}
			}
			if (kind == SHATTER) {
				// si congela
				float f = Math.min(1, p / 0.4f);
				tint = 0xFF000000 | MobSpawn.mix(0xFFFFFF, ICE, 0.8f * f);
				white = 0.3f * f;
			}
			if (tint >>> 24 > 4) {
				out.submitModel(pose.look.mesh(), pose, stack, kind == ASCEND ? RenderTypes.entityTranslucent(pose.look.texture()) : RenderTypes.entityCutout(pose.look.texture()),
						glow, OverlayTexture.pack(OverlayTexture.u(white), 10), tint, null, 0, null);
			}
		}
		if (kind == SHATTER) {
			// i cristalli crescono fino a 0.62 di MobSpawn, poi scoppiano
			pose.progress = p < 0.55f ? p * 0.6199f / 0.55f : 0.62f + (p - 0.55f) / 0.45f * 0.38f;
			spawn.effects(pose, light, stack, out);
			pose.progress = p;
			return;
		}
		List<MobSpawn.Bit> bits = new ArrayList<>();
		effects(bits, p);
		if (!bits.isEmpty()) {
			out.submitCustomGeometry(stack, RenderTypes.entityCutout(MobSpawn.WHITE), (at, buffer) -> bits.forEach(b -> MobSpawn.cube(at, buffer, b, light)));
		}
		if (kind == SMITE && p > 0.1f && p < 0.3f) {
			out.submitCustomGeometry(stack, RenderTypes.lightning(), (at, buffer) -> bolt(at, buffer, p));
		}
	}

	/** Come si muove tutto il corpo in questo istante. */
	void move(Matrix4f m) {
		float p = pose.progress;
		if (kind == POP) {
			float u = p / 0.5f;
			float k = 1 + 0.5f * MobSpawn.ease(u) + (u > 0.6f ? 0.05f * MobSpawn.sin(p * 70) : 0);
			m.translate(0, tall / 2, 0).scale(k, 1 + (k - 1) * 0.7f, k).translate(0, -tall / 2, 0);
		} else if (kind == ASCEND) {
			m.translate(2.5f * MobSpawn.sin(p * 11), 26 * MobSpawn.ease(Math.max(0, p - 0.15f)), 0).scale(1 - 0.15f * p);
		} else if (kind == FIREWORKS) {
			float u = Math.min(1, p / 0.38f);
			m.translate(0, 38 * u * u, 0).rotateY((float) Math.toRadians(500 * u * u)).scale(1 - 0.75f * u);
		} else if (kind == HOOKED) {
			// appeso all'amo: dondola e sale
			float u = MobSpawn.ease(Math.max(0, p - 0.42f) / 0.5f);
			float sway = p > 0.4f ? 0.28f * MobSpawn.sin(p * 26) * (1 - u) : 0;
			m.translate(0, tall + lifted(p), 0).rotateZ(sway).translate(0, -tall, 0);
		} else if (kind == BUBBLE) {
			float g = MobSpawn.ease(p / 0.25f);
			m.translate(0, tall / 2 + floating(p), 0).rotateY(1.6f * p).rotateX(0.35f * MobSpawn.sin(p * 7)).scale(1 - 0.35f * g).translate(0, -tall / 2, 0);
		} else if (kind == FISHES) {
			float k = 1 + 0.14f * MobSpawn.sin(p * 80) * Math.min(1, p / 0.3f);
			m.translate(0, tall / 2, 0).scale(k).translate(0, -tall / 2, 0);
		} else if (kind == DRAGGED) {
			// stretto dal tentacolo, poi giù con lui
			float squeeze = 0.12f * Math.clamp((p - 0.3f) / 0.12f, 0f, 1f);
			m.translate(p < 0.5f ? 0.5f * MobSpawn.sin(p * 90) * squeeze * 8 : 0, -sunk(p), 0).rotateY(0.9f * sunk(p) / tall).scale(1 - squeeze, 1 + squeeze * 0.5f, 1 - squeeze);
		}
	}

	/** Hooked: di quanto è salito. */
	private float lifted(float p) {
		float u = Math.max(0, p - 0.42f) / 0.5f;
		return tall * 2.2f * u * u;
	}

	/** Bubble: di quanto è salita la bolla. */
	private float floating(float p) {
		return tall * 0.8f * MobSpawn.ease(Math.max(0, p - 0.2f) / 0.6f) + 1.5f * MobSpawn.sin(p * 24);
	}

	private void hook(List<MobSpawn.Bit> bits, float p) {
		float y = tall * (1 + 0.8f * (1 - MobSpawn.ease(p / 0.28f))) - 3 + lifted(p);
		float z = 5;
		for (int k = 0; k < 14; k++) {
			bits.add(new MobSpawn.Bit(0, y + 9 + k * 7, z, 0.8f, 7, 0xE1E1E6, true, 0, 0, 0));
		}
		int steel = 0xC8CEDC;
		bits.add(new MobSpawn.Bit(0, y, z, 2.2f, 9.5f, steel, false, 0, 0, 0));
		for (int k = 0; k < 7; k++) {
			// la curva dell'amo
			double a = Math.PI + k * 0.52;
			bits.add(new MobSpawn.Bit(3.4f + 3.4f * MobSpawn.cos(a), y + 3.4f * MobSpawn.sin(a) * 1.1f - 1, z, 2.2f, 2.2f, k % 2 == 0 ? steel : 0xA8AEBE, false, 0, 0, 0));
		}
		bits.add(new MobSpawn.Bit(6.6f, y + 0.6f, z, 1.6f, 4, 0xE8ECF4, false, 0, 0, 25));
		splash(bits, (p - 0.4f) / 0.35f, 0, 26, 0x96CDFF);
	}

	private void splash(List<MobSpawn.Bit> bits, float u, float from, int count, int color) {
		Random r = new Random(seed + 5);
		for (int k = 0; k < count && u > 0 && u < 1; k++) {
			double a = r.nextFloat() * Math.PI * 2;
			float d = 3 + 24 * (0.3f + 0.7f * r.nextFloat()) * u;
			float y = from + 34 * (0.4f + 0.6f * r.nextFloat()) * u - 40 * u * u;
			if (y > 0) {
				MobSpawn.bit(bits, MobSpawn.cos(a) * d, y, MobSpawn.sin(a) * d, 2.2f * (1 - u) + 0.2f, k % 3 == 0 ? 0xFFFFFF : color, true);
			}
		}
	}

	private void bubble(List<MobSpawn.Bit> bits, float p) {
		float mid = tall / 2 + floating(p);
		if (p >= 0.82f) {
			splash(bits, (p - 0.82f) / 0.18f, mid, 60, 0x96DCFF);
			return;
		}
		float d = tall * 0.6f * MobSpawn.ease(p / 0.25f);
		int n = 170;
		for (int k = 0; k < n; k++) {
			double f = Math.acos(1 - 2 * (k + 0.5) / n);
			double a = k * 2.4 + p * 4;
			boolean light = k > 10 && k < 30 && k % 2 == 0;
			MobSpawn.bit(bits, (float) (Math.sin(f) * Math.cos(a)) * d, mid + (float) Math.cos(f) * d, (float) (Math.sin(f) * Math.sin(a)) * d, light ? 2.4f : 1.2f, light ? 0xFFFFFF : k % 3 == 0 ? 0xC8F0FF : 0x82D2FF, true);
		}
	}

	private void fishes(List<MobSpawn.Bit> bits, float p) {
		float v = (p - 0.3f) / 0.7f;
		if (v <= 0) {
			return;
		}
		splash(bits, v / 0.4f, tall / 2, 30, 0x96CDFF);
		Random r = new Random(seed);
		float size = 3.4f * Math.min(1, (1 - v) * 6);
		for (int k = 0; k < 18; k++) {
			double a = r.nextFloat() * Math.PI * 2;
			float far = 9 + 17 * r.nextFloat();
			float up = 24 + 26 * r.nextFloat();
			float t = v * 1.5f;
			float d = far * Math.min(1, t);
			float y = tall * 0.45f + up * t * 1.5f - 64 * t * t;
			float hx = MobSpawn.cos(a);
			float hz = MobSpawn.sin(a);
			if (y <= 0) {
				// a terra saltellano
				y = 2.8f * Math.abs(MobSpawn.sin(v * 24 + k));
				double turn = a + MobSpawn.sin(v * 20 + k * 2) * 0.8;
				hx = MobSpawn.cos(turn);
				hz = MobSpawn.sin(turn);
			}
			Trails.fish(bits, MobSpawn.cos(a) * d, y, MobSpawn.sin(a) * d, hx, hz, size, FISH[k % 4], MobSpawn.sin(v * 50 + k));
		}
	}

	/** Due mandibole che escono da terra davanti e dietro al mob, si chiudono e vanno giù. */
	private void bite(List<MobSpawn.Bit> bits, float p) {
		float high = tall * 1.12f;
		float up = MobSpawn.ease(p / 0.3f);
		float down = MobSpawn.ease((p - 0.6f) / 0.38f);
		float ground = -high * (1 - up) - (high + 6) * down;
		float open = 58 * (1 - MobSpawn.ease((p - 0.33f) / 0.12f)) + (p > 0.46f && p < 0.6f ? 4 * Math.abs(MobSpawn.sin(p * 60)) : 0);
		float w = 5;
		int rows = Math.round(high / w);
		for (int s = -1; s <= 1; s += 2) {
			float turn = s * open;
			double t = Math.toRadians(turn);
			float c = MobSpawn.cos(t);
			float q = MobSpawn.sin(t);
			for (int j = 0; j < rows; j++) {
				float n = j / (rows - 1f);
				// larga sotto, più stretta verso la punta
				int half = n < 0.55f ? 3 : n < 0.8f ? 2 : 1;
				for (int i = -half; i <= half; i++) {
					for (int k = 0; k < 2; k++) {
						// i lati sono spessi, il centro è cavo: si vede la bocca rossa
						boolean side = Math.abs(i) == half || j == rows - 1;
						if (k == 0 && !side) {
							continue;
						}
						float ly = j * w;
						float lz = s * (w * 0.5f + k * w);
						int color = k == 1 && !side && i == 0 ? 0x825AD2 : (i + j + k & 1) == 0 ? 0x3A407A : 0x323868;
						jaw(bits, i * w, ly, lz, w, w, color, false, c, q, turn, ground);
						if (k == 1 && !side) {
							jaw(bits, i * w, ly, lz - s * w * 0.62f, w * 0.96f, w, 0xBE3C5A, false, c, q, turn, ground);
						}
					}
				}
				// denti sul bordo
				if (n > 0.3f) {
					for (int e = -1; e <= 1; e += 2) {
						jaw(bits, e * half * w, j * w + (s > 0 ? 0 : w / 2), -s * 1.2f, 2.2f, 2.4f, 0xECE6D0, false, c, q, turn, ground);
					}
				}
			}
			for (int e = -1; e <= 1; e += 2) {
				jaw(bits, e * w * 1.6f, high * 0.62f, s * w * 2.05f, 4, 3.6f, 0xFFD650, true, c, q, turn, ground);
				jaw(bits, e * w * 1.6f, high * 0.62f, s * w * 2.5f, 1.4f, 3.6f, 0x18161E, false, c, q, turn, ground);
			}
		}
		Random r = new Random(seed);
		for (int k = 0; k < 40; k++) {
			// terra smossa
			double a = r.nextFloat() * Math.PI * 2;
			float u = (p * 2.4f + r.nextFloat()) % 1;
			boolean moving = p < 0.32f || p > 0.6f && p < 0.92f;
			float d = 12 + 10 * r.nextFloat() + 6 * u;
			float y = 12 * u - 14 * u * u;
			if (moving) {
				MobSpawn.bit(bits, MobSpawn.cos(a) * d, y, MobSpawn.sin(a) * d, 2.6f * (1 - u * 0.5f), k % 3 == 0 ? 0x6A4C34 : k % 3 == 1 ? 0x54402E : 0x5A5A62, false);
			}
		}
	}

	private static void jaw(List<MobSpawn.Bit> bits, float x, float y, float z, float w, float h, int color, boolean glow, float c, float q, float turn, float ground) {
		float ry = y * c - z * q + ground;
		if (ry > -h) {
			bits.add(new MobSpawn.Bit(x, ry, y * q + z * c, w, h, color, glow, turn, 0, 0));
		}
	}

	/** Dragged: di quanto è già sceso, con uno strattone all'inizio. */
	private float sunk(float p) {
		float u = Math.clamp((p - 0.48f) / 0.4f, 0f, 1f);
		return (tall + 10) * u * u + (p > 0.44f && u < 0.1f ? 1.5f : 0);
	}

	/** Quello che è già sotto terra non si disegna. */
	boolean buried() {
		return kind == DRAGGED && pose.progress > 0.4f;
	}

	private void tentacle(List<MobSpawn.Bit> bits, float p) {
		float ink = Math.min(1, p / 0.12f) * Math.min(1, (1 - p) / 0.12f);
		for (int k = 0; k < 16; k++) {
			// la pozza d'inchiostro
			double a = k * 2.4;
			float d = 4.2f * (float) Math.sqrt(k) * ink;
			bits.add(new MobSpawn.Bit(MobSpawn.cos(a) * d, 0, MobSpawn.sin(a) * d, 8 * ink, 0.5f + k % 3 * 0.12f, k % 2 == 0 ? 0x17131F : 0x241C34, false, 0, k * 25, 0));
		}
		float grown = MobSpawn.ease(p / 0.34f);
		float down = sunk(p);
		float tight = Math.clamp((p - 0.28f) / 0.14f, 0f, 1f);
		for (int k = 0; k < LINKS; k++) {
			float q = k / (LINKS - 1f);
			if (q > grown) {
				break;
			}
			double a = q * 11.5 + 0.6;
			float out = 13.5f - 2 * q - 3 * tight * Math.min(1, q * 5);
			float y = tall * 0.92f * q + 1.2f * MobSpawn.sin(p * 20 + k) * (1 - tight) - down;
			float w = 5.4f - 3.4f * q;
			if (y < -w) {
				continue;
			}
			float turn = (float) Math.toDegrees(-a);
			bits.add(new MobSpawn.Bit(MobSpawn.cos(a) * out, y, MobSpawn.sin(a) * out, w, w, k % 2 == 0 ? 0x962E46 : 0x7C2239, false, 0, turn, 0));
			if (k % 2 == 0) {
				// ventose all'esterno
				float o = out + w * 0.42f;
				bits.add(new MobSpawn.Bit(MobSpawn.cos(a) * o, y + w * 0.25f, MobSpawn.sin(a) * o, w * 0.5f, w * 0.5f, 0xF2B4A0, false, 0, turn, 0));
			}
		}
		Random r = new Random(seed);
		float u = (p - 0.55f) / 0.4f;
		for (int k = 0; k < 36 && u > 0; k++) {
			double a = r.nextFloat() * Math.PI * 2;
			float d = 5 + 14 * r.nextFloat() * MobSpawn.ease(u);
			float y = 30 * r.nextFloat() * u - 32 * u * u + 1;
			if (y > 0) {
				MobSpawn.bit(bits, MobSpawn.cos(a) * d, y, MobSpawn.sin(a) * d, 2 * (1 - u) + 0.2f, k % 4 == 0 ? 0x6EF0DC : 0x2A2040, k % 4 == 0);
			}
		}
	}

	private boolean reversed() {
		return kind >= SWALLOWED && kind < SHATTER;
	}

	/** Gilded: sotto questa altezza il mob è già d'oro. */
	float gold() {
		return kind == GILDED ? (tall + 8) * pose.progress / 0.5f : Float.NaN;
	}

	/** Smite: sopra questa altezza il mob è già cenere, con il bordo acceso. */
	float cut() {
		return kind == SMITE && pose.progress > 0.45f ? (tall + 8) * (1 - (pose.progress - 0.45f) / 0.5f) : Float.MAX_VALUE;
	}

	int hot(int k) {
		return k == 0 ? 0xFFFFB43C : 0xFFE6641E;
	}

	// ------------------------------------------------------------------ effetti

	private void effects(List<MobSpawn.Bit> bits, float p) {
		if (kind == DRAGGED) {
			tentacle(bits, p);
			return;
		}
		switch (kind) {
			case HOOKED -> hook(bits, p);
			case BUBBLE -> bubble(bits, p);
			case FISHES -> fishes(bits, p);
			case BITE -> bite(bits, p);
			default -> {
			}
		}
		if (kind >= HOOKED) {
			return;
		}
		Random r = new Random(seed);
		if (kind == GILDED) {
			for (int k = 0; k < 4; k++) {
				spawn.burst(bits, (p - 0.6f) / 0.4f, 14, k + 40, 26, 40, 90, 2.2f, 4 + tall * 0.22f * k, true);
			}
		} else if (kind == POP) {
			float u = (p - 0.5f) / 0.5f;
			for (int k = 0; k < 90 && u > 0; k++) {
				double a = r.nextFloat() * Math.PI * 2;
				float side = 4 + 34 * (0.3f + 0.7f * r.nextFloat()) * MobSpawn.ease(u);
				float y = tall * r.nextFloat() + 34 * r.nextFloat() * u - 40 * u * u;
				float s = 2.6f * (0.6f + 0.6f * r.nextFloat()) * Math.min(1, (1 - u) * 3);
				if (y > 0 && s > 0.15f) {
					// coriandoli: quadratini sottili che girano
					bits.add(new MobSpawn.Bit(MobSpawn.cos(a) * side, y, MobSpawn.sin(a) * side, s, s * 0.25f, PARTY[k % 5], true, u * 700 + k * 40, k * 57, 0));
				}
			}
		} else if (kind == ASCEND) {
			float h = MobSpawn.sin(Math.min(1, p * 1.05f) * Math.PI);
			for (int k = 0; k < 20; k++) {
				double a = k * 0.314;
				float d = 10 + MobSpawn.sin(p * 9 + k);
				bits.add(new MobSpawn.Bit(MobSpawn.cos(a) * d, 0, MobSpawn.sin(a) * d, 1.2f, (4 + k * 7 % 5) * h + 0.2f, k % 3 == 0 ? 0xF0FCFF : 0xAAE6FF, true, 0, 0, 0));
			}
			for (int k = 0; k < 22; k++) {
				float t = p * 1.6f - r.nextFloat() * 0.8f;
				double a = r.nextFloat() * Math.PI * 2;
				float d = 4 + 8 * r.nextFloat();
				if (t > 0 && t < 0.8f) {
					MobSpawn.bit(bits, MobSpawn.cos(a + t) * d, 4 + t * 60, MobSpawn.sin(a + t) * d, 1.5f * (1 - t / 0.8f), 0xD2F5FF, true);
				}
			}
		} else if (kind == FIREWORKS) {
			float u = Math.min(1, p / 0.38f);
			for (int k = 0; k < 14 && p < 0.44f; k++) {
				float y = 38 * u * u - k * 2.2f;
				if (y > 0) {
					MobSpawn.bit(bits, MobSpawn.sin(k * 5 + p * 60), y, MobSpawn.cos(k * 3 + p * 50), 2.4f - k * 0.13f, k % 2 == 0 ? PARTY[0] : PARTY[1], true);
				}
			}
			float[][] shells = {{0, 0, 46, 0.38f}, {3, -15, 34, 0.5f}, {2, 15, 38, 0.56f}};
			for (float[] c : shells) {
				float v = (p - c[3]) / 0.44f;
				for (int k = 0; k < 70 && v > 0 && v < 1; k++) {
					double f = Math.acos(1 - 2 * (k + 0.5) / 70);
					double a = k * 2.4;
					float d = 20 * MobSpawn.ease(v) * (k % 3 == 0 ? 0.6f : 1);
					MobSpawn.bit(bits, c[1] + (float) (Math.sin(f) * Math.cos(a)) * d, c[2] + (float) Math.cos(f) * d - 9 * v * v, (float) (Math.sin(f) * Math.sin(a)) * d,
							2 * (1 - v) + 0.2f, k % 3 == 0 ? 0xFFFFFF : PARTY[(int) c[0]], true);
				}
			}
		} else {
			float u = (p - 0.1f) / 0.35f;
			for (int k = 0; k < 26 && u > 0 && u < 1; k++) {
				double a = r.nextFloat() * Math.PI * 2;
				float d = 4 + 34 * (0.4f + 0.6f * r.nextFloat()) * u;
				float y = 26 * r.nextFloat() * u - 34 * u * u + 3;
				if (y > 0) {
					MobSpawn.bit(bits, MobSpawn.cos(a) * d, y, MobSpawn.sin(a) * d, 1.7f * (1 - u) + 0.2f, k % 3 == 0 ? 0xFFFFFF : 0x96C8FF, true);
				}
			}
			float ash = (p - 0.45f) / 0.5f;
			for (int k = 0; k < 46; k++) {
				float v = ash * 1.5f - k / 46f * 0.9f;
				if (v > 0 && v < 0.6f) {
					double a = k * 2.4;
					float d = 5 + 4 * MobSpawn.sin(k * 5.1) + 14 * v;
					MobSpawn.bit(bits, MobSpawn.cos(a) * d + 8 * v, tall * (1 - k / 46f) + 14 * v, MobSpawn.sin(a) * d, 2 * (1 - v / 0.6f), k % 5 == 0 ? 0xFF8C32 : k % 2 == 0 ? 0x4A464E : 0x2C2A30, k % 5 == 0);
				}
			}
			for (int k = 0; k < 14 && ash > 0; k++) {
				// un mucchietto di cenere, che poi sparisce
				float s = Math.min(1, ash * 2) * Math.min(1, (1 - ash) * 5);
				double a = k * 2.4;
				float d = 1.9f * (float) Math.sqrt(k);
				bits.add(new MobSpawn.Bit(MobSpawn.cos(a) * d, 0, MobSpawn.sin(a) * d, 3 * s, (2.6f - d * 0.3f) * s, k % 2 == 0 ? 0x3A363E : 0x2A282E, false, 0, k * 30, 0));
			}
		}
	}

	private void bolt(PoseStack.Pose at, com.mojang.blaze3d.vertex.VertexConsumer out, float p) {
		if ((int) (p * 60) % 3 == 1) {
			return;
		}
		Random r = new Random((long) (p * 18) + seed);
		float x = 0;
		float z = 0;
		for (int j = 0; j < 10; j++) {
			float nx = x + (r.nextFloat() - 0.5f) * 14;
			float nz = z + (r.nextFloat() - 0.5f) * 14;
			MobSpawn.column(at, out, x, j * 14, z, nx, nz, (j + 1) * 14, 3, 0x78AAFF, 110, 110);
			MobSpawn.column(at, out, x, j * 14, z, nx, nz, (j + 1) * 14, 1.2f, 0xF5FAFF, 255, 255);
			x = nx;
			z = nz;
		}
	}
}
