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
	private static final List<String> NAMES = List.of("pop", "ascend", "fireworks", "smite", "swallowed", "burn", "fall_apart", "whirlpool", "shatter", "gilded", "dragged");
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
	private static final int LINKS = 34;
	private static final String[] REVERSED = {"cobblestone", "coal", "copper_ingot", "lapis_lazuli"};
	private static final int[] REVERSED_COLOR = {0x707074, 0xFF7A1E, 0xFFE8A0, 0x46A0DC};
	private static final int ICE = 0x5CE2E8;
	/** Durata in secondi: i suoni di cosmetics.sk seguono questi tempi. */
	private static final float[] SECONDS = {1.2f, 1.8f, 1.7f, 1.7f, 1.5f, 1.6f, 1.3f, 1.5f, 1.5f, 1.8f, 1.7f};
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
		} else if (kind == DRAGGED) {
			// stretto dal tentacolo, poi giù con lui
			float squeeze = 0.12f * Math.clamp((p - 0.3f) / 0.12f, 0f, 1f);
			m.translate(p < 0.5f ? 0.5f * MobSpawn.sin(p * 90) * squeeze * 8 : 0, -sunk(p), 0).rotateY(0.9f * sunk(p) / tall).scale(1 - squeeze, 1 + squeeze * 0.5f, 1 - squeeze);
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
