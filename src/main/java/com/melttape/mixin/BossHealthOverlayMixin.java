package com.melttape.mixin;

import com.melttape.client.capture.ClientCaptureController;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.network.protocol.game.ClientboundBossEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minimal hook on {@link BossHealthOverlay} forwarding bossbar lifecycle packets to
 * {@link ClientCaptureController} for automatic boss-kill and raid-victory moment detection.
 */
@Mixin(BossHealthOverlay.class)
public final class BossHealthOverlayMixin {
	@Inject(method = "update", at = @At("HEAD"))
	private void melttape$onBossUpdate(ClientboundBossEventPacket packet, CallbackInfo ci) {
		ClientCaptureController.onBossEventPacket(packet);
	}

	@Inject(method = "reset", at = @At("HEAD"))
	private void melttape$onBossReset(CallbackInfo ci) {
		ClientCaptureController.onBossOverlayReset();
	}
}
