package caveqol.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import mezz.jei.common.config.IIngredientGridConfig;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.common.util.ImmutableSize2i;
import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import caveqol.client.Dock;

/** La lista di JEI si ferma a un certo numero di righe: se i riquadri ne coprono, ne ha altrettante in più sotto. */
@Pseudo
@Mixin(targets = "mezz.jei.gui.overlay.ingredients.IngredientGridLayout", remap = false)
abstract class JeiRowsMixin {
	private static final int ROW = 18;

	@ModifyReturnValue(method = "calculateSize", at = @At("RETURN"), require = 0)
	private static ImmutableSize2i caveqol$rows(ImmutableSize2i size, IIngredientGridConfig config, ImmutableRect2i area, boolean smooth) {
		int more = Dock.jeiRows();
		// a sinistra ci sono i segnalibri, che restano come sono
		if (more == 0 || size.width() == 0 || area.getX() < Minecraft.getInstance().getWindow().getGuiScaledWidth() / 2) {
			return size;
		}
		return new ImmutableSize2i(size.width(), Math.max(size.height(), Math.min(size.height() / ROW + more, area.getHeight() / ROW) * ROW));
	}
}
