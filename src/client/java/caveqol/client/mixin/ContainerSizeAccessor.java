package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** La grandezza dei menu curati dipende da quello che c'è dentro (ChestScreen). */
@Mixin(AbstractContainerScreen.class)
public interface ContainerSizeAccessor {
	@Mutable
	@Accessor("imageWidth")
	void caveqol$width(int width);

	@Mutable
	@Accessor("imageHeight")
	void caveqol$height(int height);
}
