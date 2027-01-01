package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

import caveqol.client.InventoryTabs;

/** Con la finestrella dei pulsanti aperta si scrive lì: né l'inventario né JEI ricevono i tasti. */
@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void caveqol$key(long window, int action, KeyEvent event, CallbackInfo ci) {
		if (action != 0 && InventoryTabs.key(event)) {
			ci.cancel();
		}
	}

	@Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
	private void caveqol$typed(long window, CharacterEvent event, CallbackInfo ci) {
		if (InventoryTabs.typed(event)) {
			ci.cancel();
		}
	}
}
