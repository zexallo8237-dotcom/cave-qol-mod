package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;

@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
	@Invoker("bobHurt")
	void caveqol$bobHurt(CameraRenderState camera, PoseStack pose);

	@Invoker("bobView")
	void caveqol$bobView(CameraRenderState camera, PoseStack pose);
}
