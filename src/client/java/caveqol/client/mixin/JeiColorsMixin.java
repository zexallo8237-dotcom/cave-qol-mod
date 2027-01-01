package caveqol.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import mezz.jei.common.gui.JeiGuiColors;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import caveqol.client.JeiTheme;

/** I colori delle scritte di JEI sul fondo scelto (JeiTheme). */
@Pseudo
@Mixin(targets = "mezz.jei.common.gui.JeiGuiColors", remap = false)
abstract class JeiColorsMixin {
	@ModifyReturnValue(method = "getColor", at = @At("RETURN"), require = 0)
	private static int caveqol$color(int color, JeiGuiColors.GuiColor what) {
		return JeiTheme.color(what.name(), color);
	}
}
