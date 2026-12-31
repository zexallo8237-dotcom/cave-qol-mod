package caveqol.client.mixin;

import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FreeType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;

/** Il gioco accetta solo i caratteri TrueType, ma sa disegnare anche gli OpenType: quello di Look (Inter) è così. */
@Mixin(TrueTypeGlyphProviderDefinition.class)
public class TrueTypeFontMixin {
	@Redirect(method = "load", at = @At(value = "INVOKE", target = "Lorg/lwjgl/util/freetype/FreeType;FT_Get_Font_Format(Lorg/lwjgl/util/freetype/FT_Face;)Ljava/lang/String;"))
	private String caveqol$openType(FT_Face face) {
		String format = FreeType.FT_Get_Font_Format(face);
		return "CFF".equals(format) ? "TrueType" : format;
	}
}
