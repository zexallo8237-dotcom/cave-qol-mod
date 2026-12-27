package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.LivingEntity;

import caveqol.client.MobModels;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState> extends EntityRenderer<T, S> {
	protected LivingEntityRendererMixin(EntityRendererProvider.Context context) {
		super(context);
	}

	@Shadow
	protected abstract void setupRotations(S state, PoseStack pose, float bodyRot, float scale);

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void caveqol$read(T entity, S state, float partial, CallbackInfo ci) {
		state.setData(MobModels.KEY, MobModels.read(entity, state, partial));
	}

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("HEAD"), cancellable = true)
	private void caveqol$submit(S state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera, CallbackInfo ci) {
		caveqol.client.Preview preview = state.getData(caveqol.client.Preview.KEY);
		if (preview != null) {
			preview.submit(pose, out);
			ci.cancel();
			return;
		}
		MobModels.Pose mob = state.getData(MobModels.KEY);
		// i mostri dei laghi sono invisibili apposta: senza la mod si vede il modello del pack
		if (mob == null || state.isInvisible && !mob.lake()) {
			return;
		}
		pose.pushPose();
		float scale = MobModels.scale(mob, state.scale);
		pose.scale(scale, scale, scale);
		setupRotations(state, pose, state.bodyRot, scale);
		MobModels.submit(mob, state, pose, out);
		pose.popPose();
		// scritta sopra la testa e guinzaglio, come nel gioco
		super.submit(state, pose, out, camera);
		ci.cancel();
	}
}
