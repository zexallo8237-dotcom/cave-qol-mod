package caveqol.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;

import caveqol.client.ItemLock;
import caveqol.client.MobHits;

@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
	@Inject(method = "drop", at = @At("HEAD"), cancellable = true)
	private void caveqol$lock(boolean all, CallbackInfoReturnable<Boolean> cir) {
		if (ItemLock.stopsDrop((LocalPlayer) (Object) this)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "raycastHitResult", at = @At("RETURN"), cancellable = true)
	private void caveqol$pick(float partial, Entity camera, CallbackInfoReturnable<HitResult> cir) {
		HitResult hit = MobHits.pick((LocalPlayer) (Object) this, cir.getReturnValue(), partial, camera);
		if (hit != cir.getReturnValue()) {
			cir.setReturnValue(hit);
		}
	}
}
