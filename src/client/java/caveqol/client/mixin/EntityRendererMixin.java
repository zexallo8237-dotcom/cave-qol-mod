package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

import caveqol.client.MobBars;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
	/** Con la barra della vita la scritta "Nome 10/10❤" non serve. */
	@Inject(method = "extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V", at = @At("TAIL"))
	private void caveqol$hideName(Entity entity, EntityRenderState state, float partial, double a, double b, CallbackInfo ci) {
		if (state.nameTag != null && MobBars.hidesName(entity)) {
			state.nameTag = null;
		}
	}
}
