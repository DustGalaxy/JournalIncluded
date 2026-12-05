package com.melttape.mixin;

import com.melttape.client.capture.ClientCaptureController;
import com.melttape.config.CaptureHudMode;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minimal render-phase hook forwarding PRE_HUD and POST_HUD frame capture points to {@link ClientCaptureController}.
 */
@Mixin(GameRenderer.class)
public final class GameRendererCaptureMixin {
	//? if >=26.1 {
	@Inject(
			method = "render()V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V",
					shift = At.Shift.AFTER))
	private void melttape$afterRenderLevel(CallbackInfo ci) {
		ClientCaptureController.onRenderPhase(CaptureHudMode.PRE_HUD);
	}

	@Inject(
			method = "render()V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V",
					shift = At.Shift.AFTER))
	private void melttape$afterGuiRender(CallbackInfo ci) {
		ClientCaptureController.onRenderPhase(CaptureHudMode.POST_HUD);
	}
	//? } else if >=1.21.6 {
	/*@Inject(
			method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
					shift = At.Shift.AFTER))
	private void melttape$afterRenderLevel(CallbackInfo ci) {
		ClientCaptureController.onRenderPhase(CaptureHudMode.PRE_HUD);
	}

	@Inject(
			method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V",
					shift = At.Shift.AFTER))
	private void melttape$afterGuiRender(CallbackInfo ci) {
		ClientCaptureController.onRenderPhase(CaptureHudMode.POST_HUD);
	}*/
	//? } else {
	/*@Inject(
			method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
					shift = At.Shift.AFTER))
	private void melttape$afterRenderLevel(CallbackInfo ci) {
		ClientCaptureController.onRenderPhase(CaptureHudMode.PRE_HUD);
	}

	@Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At("RETURN"))
	private void melttape$afterGuiRender(CallbackInfo ci) {
		ClientCaptureController.onRenderPhase(CaptureHudMode.POST_HUD);
	}*/
	//? }
}
