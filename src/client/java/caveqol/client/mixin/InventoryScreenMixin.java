package caveqol.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import caveqol.client.MenuTheme;

/** L'inventario nello stile e nel tono scelti. */
@Mixin(InventoryScreen.class)
public class InventoryScreenMixin {
	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
	private void caveqol$theme(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v, int w, int h, int tw, int th, Operation<Void> original) {
		if (MenuTheme.on()) {
			MenuTheme.inventory(g, x, y);
		} else {
			original.call(g, pipeline, texture, x, y, u, v, w, h, tw, th);
		}
		caveqol.client.InventoryTabs.back((InventoryScreen) (Object) this, g);
	}

	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "extractLabels", at = @At(value = "CONSTANT", args = "intValue=-12566464"))
	private int caveqol$label(int color) {
		return MenuTheme.label((InventoryScreen) (Object) this, color);
	}
}
