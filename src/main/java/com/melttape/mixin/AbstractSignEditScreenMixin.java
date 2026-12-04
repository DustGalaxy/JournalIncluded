package com.melttape.mixin;

import com.melttape.client.capture.VanillaNoteBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.properties.WoodType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds a compact "To Melt Tape" capture button to {@link AbstractSignEditScreen}.
 */
@Mixin(AbstractSignEditScreen.class)
public abstract class AbstractSignEditScreenMixin extends Screen {
	@Shadow
	@Final
	protected SignBlockEntity sign;

	@Shadow
	@Final
	private String[] messages;

	@Shadow
	@Final
	private SignTextSlot slot;

	@Shadow
	@Final
	protected WoodType woodType;

	protected AbstractSignEditScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("RETURN"))
	private void melttape$addCaptureButton(CallbackInfo ci) {
		int btnW = 112;
		int x = (this.width - btnW) / 2;
		int y = this.height / 4 + 168;
		this.addRenderableWidget(Button.builder(
				Component.translatable("melt_tape.button.save_to_desk_pile"),
				btn -> VanillaNoteBridge.captureFromSignEdit(
						this.sign, this.messages, this.slot, this.woodType, Minecraft.getInstance()))
				.bounds(x, y, btnW, 20)
				.build());
	}
}
