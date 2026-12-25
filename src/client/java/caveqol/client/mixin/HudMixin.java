package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;

import caveqol.client.Dock;

/** Mentre si spostano i riquadri (MoveScreen) lo schermo è vuoto. */
@Mixin(Hud.class)
public class HudMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void caveqol$empty(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
		if (Dock.moving()) {
			ci.cancel();
		}
	}
}
