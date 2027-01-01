package caveqol.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Desc;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import caveqol.client.JeiTheme;

/** Finestra, schede, pulsanti e caselle di JEI che si allargano: nello stile della mod (JeiTheme). */
@Pseudo
@Mixin(targets = "mezz.jei.common.gui.elements.ScalableDrawable", remap = false)
abstract class JeiAreaMixin {
	@Shadow
	@Final
	private Identifier spriteId;

	@Inject(target = @Desc(value = "draw", args = {GuiGraphicsExtractor.class, int.class, int.class, int.class, int.class}), at = @At("HEAD"), cancellable = true, require = 0)
	private void caveqol$area(GuiGraphicsExtractor g, int x, int y, int w, int h, CallbackInfo info) {
		if (spriteId.getNamespace().equals("jei") && JeiTheme.area(g, spriteId.getPath(), x, y, w, h)) {
			info.cancel();
		}
	}
}
