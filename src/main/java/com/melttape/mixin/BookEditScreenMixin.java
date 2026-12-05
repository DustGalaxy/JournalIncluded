package com.melttape.mixin;

import com.melttape.client.capture.VanillaNoteBridge;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds a compact "To Melt Tape" capture button to {@link BookEditScreen}.
 */
@Mixin(BookEditScreen.class)
public abstract class BookEditScreenMixin extends Screen {
	@Shadow
	@Final
	private List<String> pages;

	@Shadow
	@Final
	private ItemStack book;

	//? if >=1.21.11 {
	@Shadow
	private int menuControlsTop() {
		return 196;
	}
	//? }

	protected BookEditScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("RETURN"))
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
				btn -> VanillaNoteBridge.captureFromBookEdit(this.pages, this.book, Minecraft.getInstance()))
				.bounds(x, y, btnW, 20)
				.build());
	}
}
