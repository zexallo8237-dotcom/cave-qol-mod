package caveqol.client.mixin;

import caveqol.client.ItemLock;
import caveqol.client.StillMenuIcons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
	/** Oggetti bloccati: il clic non parte nemmeno. */
	@Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
	private void caveqol$lock(int id, int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
		if (ItemLock.stops(player.containerMenu, slot, button, input) || caveqol.client.Preview.click(player.containerMenu, slot, button, input)) {
			ci.cancel();
			return;
		}
		caveqol.client.MenuSwap.clicked(player.containerMenu, slot);
	}

	/** Barra della pesca: per chi usa un altro tasto al posto del clic destro. */
	@Inject(method = "useItem", at = @At("HEAD"))
	private void caveqol$fish(Player player, net.minecraft.world.InteractionHand hand, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<net.minecraft.world.InteractionResult> ci) {
		caveqol.client.FishBar.press();
	}

	/** Salta solo lo spostamento locale: il pacchetto del clic parte comunque. */
	@WrapOperation(method = "handleContainerInput", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;clicked(IILnet/minecraft/world/inventory/ContainerInput;Lnet/minecraft/world/entity/player/Player;)V"))
	private void caveqol$stillMenuIcons(AbstractContainerMenu menu, int slot, int button, ContainerInput input, Player player, Operation<Void> original) {
		if (!StillMenuIcons.skipPrediction(menu, slot, input)) {
			original.call(menu, slot, button, input, player);
		}
	}
}
