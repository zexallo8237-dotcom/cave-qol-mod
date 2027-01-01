package caveqol.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import caveqol.client.MenuTheme;

/** Le casse vanilla nello stile e nel tono scelti. La texture è disegnata in due pezzi: il primo diventa la finestra intera. */
@Mixin(ContainerScreen.class)
public class ContainerScreenMixin {
	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
	private void caveqol$theme(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v, int w, int h, int tw, int th, Operation<Void> original) {
		if (!MenuTheme.on()) {
			original.call(g, pipeline, texture, x, y, u, v, w, h, tw, th);
		} else if (v == 0) {
			MenuTheme.chest(g, x, y, ((ContainerScreen) (Object) this).getMenu().getRowCount(), true);
		}
	}
}
