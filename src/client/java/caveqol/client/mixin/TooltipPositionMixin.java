package caveqol.client.mixin;

import caveqol.client.Preview;

import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Con l'anteprima aperta le descrizioni del menu vanno a sinistra del mouse, per non coprirla. */
@Mixin(DefaultTooltipPositioner.class)
public class TooltipPositionMixin {
	@ModifyVariable(method = "positionTooltip(IIIIII)Lorg/joml/Vector2ic;", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int caveqol$edge(int width) {
		return Preview.edge(width);
	}
}
