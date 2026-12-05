package com.melttape.mixin;

import com.melttape.client.capture.VanillaNoteBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds a compact "To Melt Tape" capture button to {@link BookViewScreen}.
 */
@Mixin(BookViewScreen.class)
public abstract class BookViewScreenMixin extends Screen {
	@Shadow
	private BookViewScreen.BookAccess bookAccess;

	//? if >=1.21.11 {
	@Shadow
	protected abstract int menuControlsTop();
	//? }

	protected BookViewScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "createMenuControls", at = @At("RETURN"))
	private void melttape$addCaptureButton(CallbackInfo ci) {
		int btnW = 112;
		int x = (this.width - btnW) / 2;
		//? if >=1.21.11 {
		int y = this.menuControlsTop() + 24;
		//? } else {
		/*int y = 220;*/
		//? }
		this.addRenderableWidget(Button.builder(
				Component.translatable("melt_tape.button.save_to_desk_pile"),
				btn -> VanillaNoteBridge.captureFromBookView(this.bookAccess, Minecraft.getInstance()))
				.bounds(x, y, btnW, 20)
				.build());
	}
}
