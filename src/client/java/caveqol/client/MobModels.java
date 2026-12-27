package caveqol.client;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Modelli nuovi dei mob dei minerali al posto di quelli del gioco
 * (LivingEntityRendererMixin). I modelli sono in assets/caveqol/mobs, scritti da
 * tools/mob_models_c.py export (cartella del server). Il mob si riconosce dal
 * nome, come per la barra della vita. L'animazione di spawn (MobSpawn) parte con
 * la riga "spawn" del server.
 */
public final class MobModels {
	public static final RenderStateDataKey<Pose> KEY = RenderStateDataKey.create(() -> "caveqol mob");
	static final int FULL_LIGHT = 0xF000F0;
	private static final float RAD = (float) (Math.PI / 180);
	/** Angoli di ogni faccia (dal davanti a sinistra in alto, in senso orario): 0 = min, 1 = max. */
	static final int[][][] CORNERS = {
			{{0, 1, 1}, {1, 1, 1}, {1, 0, 1}, {0, 0, 1}}, {{1, 1, 0}, {0, 1, 0}, {0, 0, 0}, {1, 0, 0}},
			{{1, 1, 1}, {1, 1, 0}, {1, 0, 0}, {1, 0, 1}}, {{0, 1, 0}, {0, 1, 1}, {0, 0, 1}, {0, 0, 0}},
			{{0, 1, 0}, {1, 1, 0}, {1, 1, 1}, {0, 1, 1}}, {{0, 0, 1}, {1, 0, 1}, {1, 0, 0}, {0, 0, 0}}};
	static final int[][] NORMALS = {{0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
	/** Mostri dei laghi (lake_monsters.sk). */
	static final Set<String> LAKE = Set.of("rust_crab", "barnacler", "kelp_stalker", "old_anchor", "coral_brute", "shell_knight", "tide_witch", "pearl_snake", "ink_crawler", "lost_fisher", "lantern_maw", "leviathan");
	private static final Map<String, Look> LOOKS = new HashMap<>();

	/** Un cubetto: posizione, misure, rotazione attorno a pivot, gruppo che si muove attorno a hinge. */
	record Part(float[] box, Matrix4f turn, String group, float[] hinge, boolean glow, float[][] uv) {
	}

	/** Un mob: scale = dimensione, top = altezza in blocchi. */
	record Look(String key, Part[] parts, Identifier texture, float scale, float top, boolean floats, Mesh mesh) {
	}

	/** Un mob in questo istante. */
	public static final class Pose {
		Look look;
		float walk;
		float speed;
		float age;
		float yaw;
		float pitch;
		float attack;
		MobSpawn spawn;
		MobMoves move;
		MobKill kill;
		float progress;

		public boolean lake() {
			return LAKE.contains(look.key);
		}
	}

	private MobModels() {
	}

	static Look look(String key) {
		return LOOKS.computeIfAbsent(key, MobModels::load);
	}

	private static Look load(String key) {
		Identifier id = Identifier.fromNamespaceAndPath("caveqol", "mobs/" + key + ".json");
		var resource = Minecraft.getInstance().getResourceManager().getResource(id);
		if (resource.isEmpty()) {
			return new Look(key, null, null, 1, 0, false, null);
		}
		try (Reader in = new InputStreamReader(resource.get().open(), StandardCharsets.UTF_8)) {
			JsonObject o = JsonParser.parseReader(in).getAsJsonObject();
			JsonArray list = o.getAsJsonArray("parts");
			Part[] parts = new Part[list.size()];
			for (int i = 0; i < parts.length; i++) {
				JsonObject p = list.get(i).getAsJsonObject();
				Matrix4f turn = null;
				if (p.has("rot")) {
					float[] r = floats(p.getAsJsonArray("rot"));
					float[] c = floats(p.getAsJsonArray("piv"));
					turn = new Matrix4f().translate(c[0], c[1], c[2]).rotateY(r[1] * RAD).rotateX(r[0] * RAD).rotateZ(r[2] * RAD).translate(-c[0], -c[1], -c[2]);
				}
				float[][] uv = new float[6][];
				for (int f = 0; f < 6; f++) {
					uv[f] = floats(p.getAsJsonArray("uv").get(f).getAsJsonArray());
				}
				parts[i] = new Part(floats(p.getAsJsonArray("box")), turn, p.has("grp") ? p.get("grp").getAsString() : "",
						p.has("grp") ? floats(p.getAsJsonArray("gp")) : null, p.has("glow"), uv);
			}
			return new Look(key, parts, Identifier.fromNamespaceAndPath("caveqol", "textures/mobs/" + key + ".png"), o.get("scale").getAsFloat(),
					o.get("top").getAsFloat() / 16 * o.get("scale").getAsFloat(), o.has("floats"), new Mesh());
		} catch (Exception e) {
			CaveQol.LOGGER.warn("Modello del mob {} non leggibile", key, e);
			return new Look(key, null, null, 1, 0, false, null);
		}
	}

	private static float[] floats(JsonArray a) {
		float[] out = new float[a.size()];
		for (int i = 0; i < out.length; i++) {
			out[i] = a.get(i).getAsFloat();
		}
		return out;
	}

	/** Il modello nuovo di questo mob, o null se si vede quello del gioco. */
	static Look of(net.minecraft.world.entity.Entity e) {
		String key = Config.get().mobModels ? MobBars.ore(e) : null;
		if (key == null || !CaveQol.onCaveServer()) {
			return null;
		}
		Look look = look(key);
		return look.parts == null ? null : look;
	}

	/** Dal mixin: prepara il mob da disegnare. */
	public static Pose read(LivingEntity e, LivingEntityRenderState state, float partial) {
		Look look = of(e);
		if (look == null) {
			return null;
		}
		Pose p = new Pose();
		p.look = look;
		p.walk = state.walkAnimationPos;
		p.speed = Math.min(1, state.walkAnimationSpeed);
		p.age = state.ageInTicks;
		p.yaw = state.yRot;
		p.pitch = state.xRot;
		p.move = MobMoves.of(e.getUUID());
		if (p.move != null) {
			// il gioco gira il corpo in ritardo: nelle mosse segue subito il server
			state.bodyRot = e.getYRot(partial);
			p.yaw = 0;
			p.pitch = 0;
		}
		p.attack = state instanceof ArmedEntityRenderState armed ? armed.attackTime : 0;
		p.spawn = MobSpawn.of(e.getUUID());
		p.progress = p.spawn == null ? 1 : p.spawn.progress();
		return p;
	}

	/** Dal mixin: pose è già girata come il corpo, con l'alto in su. */
	public static void submit(Pose p, LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector out) {
		pose.pushPose();
		pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
		float s = p.look.scale / 16;
		pose.scale(s, s, s);
		out.submitModel(p.look.mesh, p, pose, RenderTypes.entityCutout(p.look.texture), state.lightCoords,
				LivingEntityRenderer.getOverlayCoords(state, 0), -1, null, p.spawn != null && p.spawn.buried() ? 0 : state.outlineColor, null);
		if (p.spawn != null) {
			p.spawn.effects(p, state.lightCoords, pose, out);
		}
		pose.popPose();
	}

	/** Grandezza: mentre nasce è già quella finale. */
	public static float scale(Pose p, float now) {
		return p.spawn == null ? now : p.spawn.size();
	}

	/** Posto di un cubetto nel modello in questo istante: lo stesso per il disegno e per i colpi (MobHits). */
	static void place(Matrix4f m, Pose p, Part part) {
		if (p.look.floats) {
			m.translate(0, (float) Math.sin(p.age * 0.09f) * 1.2f, 0);
		}
		group(m, p, part);
		if (part.turn != null) {
			m.mul(part.turn);
		}
	}

	/** Movimento di un gruppo di cubetti. */
	private static void group(Matrix4f m, Pose p, Part part) {
		float w = p.walk * 0.6662f;
		float swing = (float) Math.cos(w) * p.speed;
		float x = 0;
		float y = 0;
		switch (part.group) {
			case "l1" -> x = 42 * swing;
			case "l2" -> x = -42 * swing;
			case "w1" -> x = -34 * swing;
			case "w2" -> x = 34 * swing;
			case "hd" -> {
				x = p.pitch;
				y = -p.yaw;
			}
			case "tl" -> y = 14 * (float) Math.sin(p.age * 0.22f + w);
			default -> {
				return;
			}
		}
		if (part.group.startsWith("w")) {
			// respiro da fermo e colpo con le due braccia
			x += 2.5f * (float) Math.sin(p.age * 0.07f) - 85 * (float) Math.sin(Math.min(1, p.attack) * Math.PI);
		}
		if (p.move != null) {
			x = p.move.angle(part.group, x);
		}
		m.translate(part.hinge[0], part.hinge[1], part.hinge[2]).rotateY(y * RAD).rotateX(x * RAD).translate(-part.hinge[0], -part.hinge[1], -part.hinge[2]);
	}

	/** Un solo "cubo" del gioco che disegna tutto il mob: così valgono contorno, colpi e luce. */
	static final class Mesh extends Model<Pose> {
		private final Body body;

		Mesh() {
			this(new Body());
		}

		private Mesh(Body body) {
			super(new ModelPart(List.of(body), Map.of()), RenderTypes::entityCutout);
			this.body = body;
		}

		@Override
		public void setupAnim(Pose p) {
			super.setupAnim(p);
			body.pose = p;
		}
	}

	private static final class Body extends ModelPart.Cube {
		private Pose pose;
		private final Vector3f v = new Vector3f();
		private final Vector3f n = new Vector3f();

		Body() {
			super(0, 0, 0, 0, 0, 1, 1, 1, 0, 0, 0, false, 64, 64, Set.of());
		}

		@Override
		public void compile(PoseStack.Pose at, VertexConsumer out, int light, int overlay, int color) {
			Pose p = pose;
			// il gioco divide per 16 i cubi dei suoi modelli prima di arrivare qui, noi no
			for (int i = 0; i < p.look.parts.length; i++) {
				Part part = p.look.parts[i];
				if (p.move != null && p.move.hides(i, p.look.parts.length)) {
					continue;
				}
				Matrix4f m = new Matrix4f();
				if (p.spawn != null && !p.spawn.move(m, p, i, part)) {
					continue;
				}
				if (p.kill != null) {
					p.kill.move(m);
				}
				place(m, p, part);
				float cut = p.kill != null ? p.kill.cut() : p.spawn == null ? Float.MAX_VALUE : p.spawn.cut(p);
				for (int f = 0; f < 6; f++) {
					face(at, out, m, part, f, part.glow ? FULL_LIGHT : light, overlay, color, cut, p);
				}
			}
		}

		private void face(PoseStack.Pose at, VertexConsumer out, Matrix4f m, Part part, int f, int light, int overlay, int color, float cut, Pose p) {
			float[] b = part.box;
			float[] uv = part.uv[f];
			m.transformDirection(n.set(NORMALS[f][0], NORMALS[f][1], NORMALS[f][2])).normalize();
			float[][] q = new float[4][];
			for (int c = 0; c < 4; c++) {
				int[] k = CORNERS[f][c];
				m.transformPosition(v.set(b[0] + b[3] * k[0], b[1] + b[4] * k[1], b[2] + b[5] * k[2]));
				q[3 - c] = new float[] {v.x, v.y, v.z, c == 0 || c == 3 ? uv[0] : uv[2], c < 2 ? uv[1] : uv[3]};
			}
			float gold = p.kill == null ? Float.NaN : p.kill.gold();
			if (!Float.isNaN(gold)) {
				quad(at, out, clip(q, gold - 1.5f, true), light, OverlayTexture.pack(5, 10), 0xFFFFC83C);
				quad(at, out, clip(clip(q, gold - 1.5f, false), gold, true), FULL_LIGHT, OverlayTexture.pack(12, 10), 0xFFFFFAC8);
				quad(at, out, clip(q, gold, false), light, overlay, color);
				return;
			}
			if (p.kill != null && p.kill.buried()) {
				quad(at, out, clip(q, 0, false), light, overlay, color);
				return;
			}
			if (cut == Float.MAX_VALUE) {
				quad(at, out, q, light, overlay, color);
				return;
			}
			// brace: sotto il taglio il mob, poi una fascia accesa, sopra niente
			float[][] low = clip(q, cut - 5, true);
			quad(at, out, low, light, overlay, color);
			quad(at, out, clip(clip(q, cut - 5, false), cut - 2, true), FULL_LIGHT, OverlayTexture.pack(p.kill == null ? 8 : 2, 10), hot(p, 1));
			quad(at, out, clip(clip(q, cut - 2, false), cut, true), FULL_LIGHT, OverlayTexture.pack(p.kill == null ? 13 : 7, 10), hot(p, 0));
		}

		private static int hot(Pose p, int k) {
			return p.kill != null ? p.kill.hot(k) : p.spawn.hot(k);
		}

		/** Poligono anche con 3 o 5 lati, come quadrati. */
		private void quad(PoseStack.Pose at, VertexConsumer out, float[][] q, int light, int overlay, int color) {
			for (int i = 1; i + 1 < q.length; i += 2) {
				float[][] four = {q[0], q[i], q[i + 1], q[Math.min(i + 2, q.length - 1)]};
				for (float[] c : four) {
					out.addVertex(at, c[0], c[1], c[2]).setColor(color).setUv(c[3], c[4]).setOverlay(overlay).setLight(light).setNormal(at, n.x, n.y, n.z);
				}
			}
		}

		private static float[][] clip(float[][] q, float y, boolean below) {
			java.util.ArrayList<float[]> out = new java.util.ArrayList<>(6);
			for (int i = 0; i < q.length; i++) {
				float[] a = q[i];
				float[] b = q[(i + 1) % q.length];
				boolean ina = below == a[1] <= y;
				boolean inb = below == b[1] <= y;
				if (ina) {
					out.add(a);
				}
				if (ina != inb) {
					float t = (y - a[1]) / (b[1] - a[1]);
					float[] c = new float[5];
					for (int k = 0; k < 5; k++) {
						c[k] = a[k] + (b[k] - a[k]) * t;
					}
					out.add(c);
				}
			}
			return out.size() < 3 ? new float[0][] : out.toArray(new float[0][]);
		}
	}
}
