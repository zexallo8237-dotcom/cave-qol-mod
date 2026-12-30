package caveqol.client.mixin;

import java.util.List;

import mezz.jei.api.gui.IRecipeLayoutDrawable;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import caveqol.client.VaultData;
import caveqol.client.jei.SkriptRecipe;

/** Con i PV aperti il + di JEI sta in cima ai pulsanti della ricetta, sopra al pin (di suo è l'ultimo in basso). */
@Pseudo
@Mixin(targets = "mezz.jei.gui.recipes.RecipeLayoutWithButtons", remap = false)
abstract class JeiButtonsMixin {
	@Shadow
	@Final
	private IRecipeLayoutDrawable<?> recipeLayout;
	@Shadow
	@Final
	private List<Object> buttons;

	@Inject(method = "<init>", at = @At("TAIL"), require = 0)
	private void caveqol$plusOnTop(CallbackInfo info) {
		if (buttons.size() > 1 && recipeLayout.getRecipe() instanceof SkriptRecipe && VaultData.canCraft()) {
			buttons.add(buttons.remove(0));
		}
	}
}
