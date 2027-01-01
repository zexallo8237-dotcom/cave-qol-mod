package caveqol.client.mixin;

import java.util.Map;
import java.util.UUID;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.world.BossEvent;

import caveqol.client.BossBars;

/** Le boss bar del weather come riquadri (BossBars); le altre restano quelle del gioco. */
@Mixin(BossHealthOverlay.class)
public abstract class BossHealthOverlayMixin {
	@Shadow
	@Final
	private Map<UUID, LerpingBossEvent> events;

	@Shadow
	private void extractBar(GuiGraphicsExtractor g, int x, int y, BossEvent event) {
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void caveqol$bars(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (!events.isEmpty() && BossBars.draw(g, events.values(), this::extractBar)) {
			ci.cancel();
		}
	}
}
