package caveqol.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;

/**
 * Scie dei giocatori (cosmetics.sk), disegnate nel mondo con gli stessi pezzi
 * dell'anteprima (Preview). Il server manda "trails <uuid>:<scia> ..." con tutte
 * quelle da mostrare, solo quando cambia qualcosa; a chi non ha la mod manda le
 * particelle del gioco. Una scia nuova va aggiunta in rate, life e piece.
 */
final class Trails {
	private static final Item[] GEMS = {Items.DIAMOND, Items.EMERALD, Items.LAPIS_LAZULI, Items.REDSTONE, Items.RAW_GOLD, Items.AMETHYST_SHARD, Items.RAW_COPPER, Items.COAL, Items.PRISMARINE_CRYSTALS};
	private static final float[] HOPS = {0.15f, 0.35f, 0.55f, 0.62f, 0.55f, 0.35f, 0.05f, 0.22f, 0.28f, 0.2f, 0.03f, 0.09f, 0.03f, 0, 0, 0, 0};
	private static final int MAX = 1500;
	private static final double FAR = 48 * 48;

	private static final Map<UUID, String> WORN = new HashMap<>();
	private static final Map<UUID, Vec3> LAST = new HashMap<>();
	private static final Map<UUID, Float> DUE = new HashMap<>();
	private static final List<Piece> PIECES = new ArrayList<>();
	private static final Random RANDOM = new Random();
	private static int count;

	private record Piece(String key, Vec3 at, long born, int seed) {
	}

	private Trails() {
	}

	static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(Trails::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(Trails::draw);
	}

	static void reset() {
		WORN.clear();
		LAST.clear();
		DUE.clear();
		PIECES.clear();
	}

	static void handle(String line) {
		WORN.clear();
		for (String part : line.trim().split(" ")) {
			String[] p = part.split(":");
			if (p.length == 2) {
				try {
					WORN.put(UUID.fromString(p[0]), p[1]);
				} catch (IllegalArgumentException e) {
					CaveQol.LOGGER.warn("Riga trails non valida: {}", line);
				}
			}
		}
		LAST.keySet().retainAll(WORN.keySet());
		DUE.keySet().retainAll(WORN.keySet());
	}

	private static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			reset();
			return;
		}
		if (WORN.isEmpty() || mc.isPaused() || !Config.get().trails) {
			return;
		}
		WORN.forEach((id, key) -> {
			Player p = mc.level.getPlayerByUUID(id);
			if (p == null || p.isSpectator() || p.isInvisible() || p.distanceToSqr(mc.player) > FAR) {
				LAST.remove(id);
				return;
			}
			Vec3 now = p.position();
			Vec3 last = LAST.put(id, now);
			double far = last == null ? 0 : last.distanceTo(now);
			// fermo, o appena teletrasportato
			if (far < 0.03 || far > 4 || key.equals("crystal") && !p.onGround()) {
				return;
			}
			// in prima persona i pezzi nascono un po' dietro, non davanti agli occhi
			Vec3 back = p == mc.player && mc.options.getCameraType().isFirstPerson() ? now.subtract(last).scale(-0.45 / far) : Vec3.ZERO;
			// tanti pezzi a blocco quanti nell'anteprima, a qualsiasi velocità (fino a tre volte tanti al secondo)
			float due = DUE.getOrDefault(id, 0f) + rate(key) * (float) Math.min(far / Preview.PACE, 3 / 20.0);
			for (; due >= 1; due--) {
				if (PIECES.size() >= MAX) {
					PIECES.removeFirst();
				}
				PIECES.add(new Piece(key, last.lerp(now, RANDOM.nextFloat()).add(back), System.nanoTime(), count++));
			}
			DUE.put(id, due);
		});
	}

	private static void draw(LevelRenderContext context) {
		if (PIECES.isEmpty()) {
			return;
		}
		long now = System.nanoTime();
		PIECES.removeIf(p -> (now - p.born) / 1e9f >= life(p.key));
		var camera = context.levelState().cameraRenderState;
		Vec3 eye = camera.pos;
		PoseStack stack = context.poseStack();
		List<MobSpawn.Bit> bits = new ArrayList<>();
		for (Piece p : PIECES) {
			piece(bits, stack, context.submitNodeCollector(), p.key, p.seed, (now - p.born) / 1e9f,
					(float) (p.at.x - eye.x), (float) (p.at.y - eye.y), (float) (p.at.z - eye.z), camera.orientation);
		}
		if (!bits.isEmpty()) {
			stack.pushPose();
			stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
			Preview.bits(bits, stack, context.submitNodeCollector());
			stack.popPose();
		}
	}

	/** Pezzi al secondo al passo dell'anteprima (Preview.PACE). */
	static int rate(String key) {
		return switch (key) {
			case "bubbles", "runes" -> 34;
			case "gems", "crystal" -> 7;
			case "gold" -> 16;
			default -> 26;
		};
	}

	/** Durata di un pezzo, in secondi. */
	static float life(String key) {
		return key.equals("gems") ? 1.6f : key.equals("crystal") ? 1.5f : key.equals("runes") ? 0.7f : 0.9f;
	}

	/**
	 * Un pezzo di scia, nato age secondi fa ai piedi del giocatore (x, y, z in blocchi).
	 * I cubetti vanno in bits, in pixel; le gemme e le lettere si disegnano subito.
	 * face = verso delle lettere (la telecamera), null nell'anteprima.
	 */
	static void piece(List<MobSpawn.Bit> bits, PoseStack stack, SubmitNodeCollector out, String key, int i, float age, float x, float y, float z, Quaternionf face) {
		float u = age / life(key);
		if (u < 0 || u >= 1) {
			return;
		}
		Random r = new Random(i * 7919L);
		r.nextFloat();
		float px = x + (r.nextFloat() - 0.5f) * 0.55f;
		float pz = z + (r.nextFloat() - 0.5f) * 0.55f;
		float fade = 1 - u * u;
		switch (key) {
			case "dust" -> bit(bits, px, y + 0.08f + 0.3f * u + r.nextFloat() * 0.15f, pz, 2.6f * fade, r.nextInt(3) == 0 ? 0x8C806C : 0xC4B69E);
			case "bubbles" -> bit(bits, px, y + 0.2f + r.nextFloat() * 1.1f + 0.3f * u, pz, (r.nextInt(3) == 0 ? 1.3f : 2.1f) * fade, r.nextInt(3) == 0 ? 0xF0FCFF : 0x78CDFF);
			case "embers" -> bit(bits, px, y + 0.08f + 0.9f * u * (0.5f + r.nextFloat()), pz, 1.7f * fade, u < 0.25f ? 0xFFDC64 : u < 0.6f ? 0xFF781E : 0x962D1E);
			case "gold" -> bit(bits, px, y + Math.max(0.02f, 0.7f + r.nextFloat() * 0.9f - 1.5f * u * u), pz, 1.5f * Math.min(1, (1 - u) * 3), r.nextInt(3) == 0 ? 0xFFF5B4 : 0xFFD750);
			case "runes" -> {
				float py = y + 0.2f + r.nextFloat() * 1.3f + 0.25f * u;
				if (i % 5 == 0) {
					bit(bits, px, py, pz, 1.5f * fade, 0xBE78FF);
				} else {
					glyph(stack, out, px, py, pz, (char) ('a' + r.nextInt(26)), 0.017f * fade, face);
				}
			}
			case "crystal" -> {
				float grow = Math.min(1, u * 5) * Math.min(1, (1 - u) * 4);
				for (int c = 0; c < 4; c++) {
					float tall = (3 + r.nextInt(6)) * grow;
					bits.add(new MobSpawn.Bit(px * 16 + (c % 2) * 2.4f - 1.2f, y * 16, pz * 16 + (c / 2) * 2.4f - 1.2f, 2, Math.max(0.1f, tall), c == 0 ? 0xE6C8FF : c == 1 ? 0xB48CF0 : 0x8C5AD2, true, 0, r.nextInt(90), 0));
				}
			}
			case "gems" -> {
				float at = u * (HOPS.length - 1);
				int n = (int) at;
				float hop = HOPS[n] + (HOPS[Math.min(HOPS.length - 1, n + 1)] - HOPS[n]) * (at - n);
				float size = 0.34f * Math.min(1, (1 - u) * 5);
				stack.pushPose();
				stack.translate(px, y + hop + 0.17f, pz);
				stack.mulPose(Axis.YP.rotationDegrees(r.nextInt(360) + age * 260));
				stack.scale(size, size, size);
				Preview.item(new ItemStack(GEMS[r.nextInt(GEMS.length)]), stack, out);
				stack.popPose();
			}
			default -> {
			}
		}
	}

	private static void bit(List<MobSpawn.Bit> out, float x, float y, float z, float size, int color) {
		MobSpawn.bit(out, x * 16, y * 16, z * 16, size, color, true);
	}

	private static void glyph(PoseStack stack, SubmitNodeCollector out, float x, float y, float z, char c, float size, Quaternionf face) {
		stack.pushPose();
		stack.translate(x, y, z);
		if (face == null) {
			stack.scale(-size, -size, size);
		} else {
			stack.mulPose(face);
			stack.scale(size, -size, size);
		}
		var text = Component.literal(String.valueOf(c)).withStyle(Style.EMPTY.withFont(new FontDescription.Resource(Identifier.withDefaultNamespace("alt")))).getVisualOrderText();
		out.submitText(stack, -3, -4, text, false, Font.DisplayMode.NORMAL, MobModels.FULL_LIGHT, 0xFFDCBEFF, 0, 0);
		stack.popPose();
	}
}
