package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;

import caveqol.client.Dock;

/** I clic sui riquadri non arrivano al menu (né a JEI) che c'è sotto. */
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
	@Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
	private void caveqol$button(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
		if (caveqol.client.InventoryTabs.button(info.button(), action != 0) || caveqol.client.ThemeButtons.button(info.button(), action != 0) || Dock.button(info.button(), action != 0) || caveqol.client.Preview.button(info.button(), action != 0)) {
			ci.cancel();
		} else if (info.button() == 1 && action != 0) {
			caveqol.client.FishBar.press();
		}
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void caveqol$scroll(long window, double horizontal, double vertical, CallbackInfo ci) {
		if (caveqol.client.InventoryTabs.scroll(vertical) || Dock.scroll(vertical) || caveqol.client.DialogueBox.scroll(vertical)) {
			ci.cancel();
		}
	}
}
