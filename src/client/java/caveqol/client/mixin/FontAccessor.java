package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.Font;

/** Da dove il gioco prende le lettere: Look ci mette davanti il suo carattere. */
@Mixin(Font.class)
public interface FontAccessor {
	@Accessor("provider")
	Font.Provider caveqol$provider();
}
