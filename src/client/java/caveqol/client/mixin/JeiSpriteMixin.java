package caveqol.client.mixin;

import java.util.function.Supplier;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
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

/** Caselle, linguette e frecce di JEI nello stile della mod (JeiTheme). */
@Pseudo
@Mixin(targets = "mezz.jei.common.gui.elements.DrawableSprite", remap = false)
abstract class JeiSpriteMixin {
	@Shadow
	@Final
	private Supplier<TextureAtlasSprite> spriteSupplier;

	@Inject(target = @Desc(value = "draw", args = {GuiGraphicsExtractor.class, int.class, int.class, int.class, int.class, int.class, int.class}), at = @At("HEAD"), cancellable = true, require = 0)
	private void caveqol$sprite(GuiGraphicsExtractor g, int x, int y, int top, int bottom, int left, int right, CallbackInfo info) {
		Identifier id = spriteSupplier.get().contents().name();
		if (id.getNamespace().equals("jei") && JeiTheme.sprite(g, id.getPath(), x, y, top, bottom, left, right)) {
			info.cancel();
		}
	}
}
