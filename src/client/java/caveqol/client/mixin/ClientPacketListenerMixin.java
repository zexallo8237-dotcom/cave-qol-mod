package caveqol.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import caveqol.client.MenuSwap;

/** Il passaggio da un menu all'altro senza fotogrammi vuoti (MenuSwap). */
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
	@Inject(method = "handleContainerContent", at = @At("TAIL"))
	private void caveqol$filled(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
		MenuSwap.filled(packet.containerId());
	}

	@Inject(method = "handleContainerClose", at = @At("HEAD"), cancellable = true)
	private void caveqol$hold(ClientboundContainerClosePacket packet, CallbackInfo ci) {
		// la prima volta arriva sul thread della rete, che la passa a quello del gioco
		if (Minecraft.getInstance().isSameThread() && MenuSwap.hold(packet.getContainerId())) {
			ci.cancel();
		}
	}
}
