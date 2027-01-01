package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.world.inventory.RecipeBookType;

import caveqol.client.InventoryTabs;

/** Al posto del ricettario vanilla c'è il + dei pulsanti: se era aperto si chiude, perché non avrebbe più il suo pulsante. */
@Mixin(AbstractRecipeBookScreen.class)
public class RecipeBookScreenMixin {
	@Inject(method = "init", at = @At("HEAD"))
	private void caveqol$close(CallbackInfo ci) {
		if (InventoryTabs.on((Screen) (Object) this)) {
			Minecraft.getInstance().player.getRecipeBook().setOpen(RecipeBookType.CRAFTING, false);
		}
	}

	@Inject(method = "initButton", at = @At("HEAD"), cancellable = true)
	private void caveqol$button(CallbackInfo ci) {
		if (InventoryTabs.on((Screen) (Object) this)) {
			ci.cancel();
		}
	}
}
