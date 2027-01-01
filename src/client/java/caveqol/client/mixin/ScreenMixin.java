package caveqol.client.mixin;

import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import caveqol.client.Dock;

/** Con il mouse sul riquadro le caselle e gli oggetti sotto non si evidenziano. */
@Mixin(Screen.class)
public class ScreenMixin {
	@ModifyVariable(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int caveqol$mouseX(int mouseX) {
		return caveqol$away() ? -10000 : mouseX;
	}

	@ModifyVariable(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private int caveqol$mouseY(int mouseY) {
		return caveqol$away() ? -10000 : mouseY;
	}

	private static boolean caveqol$away() {
		Minecraft mc = Minecraft.getInstance();
		// l'oggetto sul cursore deve continuare a seguirlo
		return (mc.player == null || mc.player.containerMenu.getCarried().isEmpty()) && (Dock.hovered() || caveqol.client.InventoryTabs.hovered());
	}

	/** I riquadri vanno sopra al menu ma sotto alle descrizioni degli oggetti, che il gioco disegna qui in fondo. */
	@Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements(IIF)V"))
	private void caveqol$panels(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		// qui si sta disegnando: lo schermo si cambia subito dopo
		Minecraft.getInstance().schedule(caveqol.client.MenuSwap::tick);
		caveqol.client.ThemeButtons.draw((Screen) (Object) this, g);
		caveqol.client.Preview.draw((Screen) (Object) this, g);
		caveqol.client.PinPanel.drawInMenu((Screen) (Object) this, g);
		caveqol.client.InventoryTabs.front((Screen) (Object) this, g);
	}
}
