package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;

import caveqol.client.ChestScreen;
import caveqol.client.MenuSwap;
import caveqol.client.VaultScreen;

/** Al posto della cassa vuota "Vaults" si apre la schermata dei PV; gli altri menu del server hanno lo stile della mod. */
@Mixin(MenuScreens.class)
public class MenuScreensMixin {
	@Inject(method = "create", at = @At("HEAD"), cancellable = true)
	private static void caveqol$vaults(MenuType<?> type, Minecraft mc, int id, Component title, CallbackInfo ci) {
		if (VaultScreen.open(type, id, title) || ChestScreen.open(type, id, title) || MenuSwap.open(type, id, title)) {
			ci.cancel();
		}
	}
}
