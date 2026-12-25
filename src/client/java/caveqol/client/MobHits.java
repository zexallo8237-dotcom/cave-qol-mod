package caveqol.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Colpi sui mob dei minerali: si colpisce tutto il modello che si vede (braccia,
 * armi e code comprese), non solo la hitbox del mob del gioco. Quella resta
 * valida; il server controlla solo la distanza.
 */
public final class MobHits {
	/** Quanto un modello può uscire dalla hitbox, in blocchi (con la dimensione del mob 1). */
	private static final double MARGIN = 2;

	private MobHits() {
	}

	/** Dal mixin: hit è quello che il giocatore ha nel mirino secondo il gioco. */
	public static HitResult pick(LocalPlayer player, HitResult hit, float partial, Entity camera) {
		if (camera != player || !Config.get().mobModels || !CaveQol.onCaveServer()) {
			return hit;
		}
		Vec3 eye = camera.getEyePosition(partial);
		Vec3 view = camera.getViewVector(partial);
		double reach = player.entityInteractionRange();
		if (hit != null && hit.getType() != HitResult.Type.MISS) {
			reach = Math.min(reach, hit.getLocation().distanceTo(eye));
		}
		Entity best = null;
		for (Entity e : player.level().getEntities(player, player.getBoundingBox().inflate(reach + MARGIN * 3), Entity::isPickable)) {
			if (!(e instanceof LivingEntity mob) || !mob.isAlive() || MobSpawn.of(mob.getUUID()) != null
					|| !mob.getBoundingBox().inflate(MARGIN * mob.getScale()).intersects(eye, eye.add(view.scale(reach))) && !mob.getBoundingBox().inflate(MARGIN * mob.getScale()).contains(eye)) {
				continue;
			}
			MobModels.Look look = MobModels.of(mob);
			double t = look == null ? -1 : trace(mob, look, eye, view, partial);
			if (t >= 0 && t < reach) {
				reach = t;
				best = e;
			}
		}
		return best == null ? hit : new EntityHitResult(best, eye.add(view.scale(reach)));
	}

	/** Distanza a cui lo sguardo tocca il modello, o -1. */
	private static double trace(LivingEntity mob, MobModels.Look look, Vec3 eye, Vec3 view, float partial) {
		MobModels.Pose p = new MobModels.Pose();
		p.move = MobMoves.of(mob.getUUID());
		float body = p.move == null ? Mth.rotLerp(partial, mob.yBodyRotO, mob.yBodyRot) : mob.getYRot(partial);
		p.look = look;
		p.walk = mob.walkAnimation.position(partial);
		p.speed = Math.min(1, mob.walkAnimation.speed(partial));
		p.age = mob.tickCount + partial;
		p.yaw = Mth.wrapDegrees(Mth.rotLerp(partial, mob.yHeadRotO, mob.yHeadRot) - body);
		p.pitch = mob.getXRot(partial);
		if (p.move != null) {
			p.yaw = 0;
			p.pitch = 0;
		}
		p.attack = mob.getAttackAnim(partial);
		Vec3 from = eye.subtract(mob.getPosition(partial));
		float scale = look.scale() / 16 * mob.getScale();
		double best = -1;
		int index = 0;
		for (MobModels.Part part : look.parts()) {
			if (p.move != null && p.move.hides(index++, look.parts().length)) {
				continue;
			}
			Matrix4f m = new Matrix4f().rotateY(-body * Mth.DEG_TO_RAD).scale(scale);
			MobModels.place(m, p, part);
			m.invert();
			Vector3f o = m.transformPosition(new Vector3f((float) from.x, (float) from.y, (float) from.z));
			Vector3f d = m.transformDirection(new Vector3f((float) view.x, (float) view.y, (float) view.z));
			float near = 0;
			float far = Float.MAX_VALUE;
			for (int i = 0; i < 3 && near <= far; i++) {
				float min = part.box()[i] - o.get(i);
				float max = min + part.box()[i + 3];
				if (Math.abs(d.get(i)) < 1e-6f) {
					if (min > 0 || max < 0) {
						far = -1;
					}
					continue;
				}
				float a = min / d.get(i);
				float b = max / d.get(i);
				near = Math.max(near, Math.min(a, b));
				far = Math.min(far, Math.max(a, b));
			}
			if (near <= far && (best < 0 || near < best)) {
				best = near;
			}
		}
		return best;
	}
}
