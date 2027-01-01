package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

import caveqol.client.ItemLock;
import caveqol.client.MenuSearch;

@Mixin(AbstractContainerScreen.class)
public class AbstractContainerScreenMixin implements ItemLock.Hovered {
	@Shadow
	@Final
	protected AbstractContainerMenu menu;
	@Shadow
	protected Slot hoveredSlot;
	@Shadow
	protected int leftPos;
	@Shadow
	protected int topPos;
	@Shadow
	@Final
	protected int imageWidth;
	@Shadow
	@Final
	protected int imageHeight;

	@Override
	public int[] caveqol$box() {
		return new int[] {leftPos, topPos, imageWidth, imageHeight};
	}

	@Override
	public Slot caveqol$hovered() {
		return hoveredSlot;
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void caveqol$lock(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (ItemLock.pressed(event, hoveredSlot)) {
			cir.setReturnValue(true);
		}
	}

	/** Nei menu curati si accende la casella intera, non il quadrato vanilla. */
	@Inject(method = {"extractSlotHighlightBack", "extractSlotHighlightFront"}, at = @At("HEAD"), cancellable = true)
	private void caveqol$highlight(GuiGraphicsExtractor g, CallbackInfo ci) {
		if ((Object) this instanceof caveqol.client.ChestScreen) {
			ci.cancel();
		}
	}

	@Inject(method = "extractSlots", at = @At("TAIL"))
	private void caveqol$search(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
		ItemLock.draw(g, menu);
		MenuSearch.draw(g, menu);
	}
}
