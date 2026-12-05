package com.melttape.mixin;

import com.melttape.client.capture.ClientCaptureController;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket;
//? if >=1.21.11 {
import net.minecraft.resources.Identifier;
//? } else {
/*import net.minecraft.resources.ResourceLocation;*/
//? }
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minimal hook on {@link ClientAdvancements#update} detecting newly completed advancements
 * (ignoring initial join syncs where {@code shouldReset()} is true) and forwarding them to
 * {@link ClientCaptureController}.
 */
@Mixin(ClientAdvancements.class)
public final class ClientAdvancementsMixin {
	@Shadow
	@Final
	private AdvancementTree tree;

	@Shadow
	@Final
	private Map<AdvancementHolder, AdvancementProgress> progress;

	//? if >=1.21.11 {
	@Unique
	private Set<Identifier> melttape$previouslyDone;

	@Inject(method = "update", at = @At("HEAD"))
	private void melttape$beforeUpdate(ClientboundUpdateAdvancementsPacket packet, CallbackInfo ci) {
		//? if >=26.1 {
		var progressMap = packet.progress();
		//? } else {
		/*var progressMap = packet.getProgress();*/
		//? }
		if (packet.shouldReset() || progressMap.isEmpty()) {
			this.melttape$previouslyDone = null;
			return;
		}
		Set<Identifier> done = new HashSet<>();
		for (Identifier id : progressMap.keySet()) {
			AdvancementNode node = this.tree.get(id);
			if (node != null) {
				AdvancementProgress existing = this.progress.get(node.holder());
				if (existing != null && existing.isDone()) {
					done.add(id);
				}
			}
		}
		this.melttape$previouslyDone = done;
	}

	@Inject(method = "update", at = @At("RETURN"))
	private void melttape$afterUpdate(ClientboundUpdateAdvancementsPacket packet, CallbackInfo ci) {
		Set<Identifier> before = this.melttape$previouslyDone;
		this.melttape$previouslyDone = null;
		//? if >=26.1 {
		var progressMap = packet.progress();
		//? } else {
		/*var progressMap = packet.getProgress();*/
		//? }
		if (packet.shouldReset() || before == null || progressMap.isEmpty()) {
			return;
		}
		for (Identifier id : progressMap.keySet()) {
			if (before.contains(id)) {
				continue;
			}
			AdvancementNode node = this.tree.get(id);
			if (node == null) {
				continue;
			}
			AdvancementProgress updated = this.progress.get(node.holder());
			if (updated != null && updated.isDone()) {
				ClientCaptureController.onAdvancementCompleted(node);
			}
		}
	}
	//? } else {
	/*@Unique
	private Set<ResourceLocation> melttape$previouslyDone;

	@Inject(method = "update", at = @At("HEAD"))
	private void melttape$beforeUpdate(ClientboundUpdateAdvancementsPacket packet, CallbackInfo ci) {
		var progressMap = packet.getProgress();
		if (packet.shouldReset() || progressMap.isEmpty()) {
			this.melttape$previouslyDone = null;
			return;
		}
		Set<ResourceLocation> done = new HashSet<>();
		for (ResourceLocation id : progressMap.keySet()) {
			AdvancementNode node = this.tree.get(id);
			if (node != null) {
				AdvancementProgress existing = this.progress.get(node.holder());
				if (existing != null && existing.isDone()) {
					done.add(id);
				}
			}
		}
		this.melttape$previouslyDone = done;
	}

	@Inject(method = "update", at = @At("RETURN"))
	private void melttape$afterUpdate(ClientboundUpdateAdvancementsPacket packet, CallbackInfo ci) {
		Set<ResourceLocation> before = this.melttape$previouslyDone;
		this.melttape$previouslyDone = null;
		var progressMap = packet.getProgress();
		if (packet.shouldReset() || before == null || progressMap.isEmpty()) {
			return;
		}
		for (ResourceLocation id : progressMap.keySet()) {
			if (before.contains(id)) {
				continue;
			}
			AdvancementNode node = this.tree.get(id);
			if (node == null) {
				continue;
			}
			AdvancementProgress updated = this.progress.get(node.holder());
			if (updated != null && updated.isDone()) {
				ClientCaptureController.onAdvancementCompleted(node);
			}
		}
	}*/
	//? }
}
