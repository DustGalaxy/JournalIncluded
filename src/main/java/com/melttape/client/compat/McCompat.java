package com.melttape.client.compat;

import com.melttape.MeltTapeClientMod;
import com.melttape.config.CaptureHudMode;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
//? if >=26.1 {
import com.mojang.blaze3d.Blaze3D;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
//? } else if >=1.21.11 {
/*import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.util.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;*/
//? } else {
/*import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.resources.ResourceLocation;*/
//? }

/**
 * Isolates cross-version Minecraft and Fabric API differences across 1.21.1, 1.21.11, and 26.3.
 */
public final class McCompat {
	//? if >=1.21.9 {
	private static KeyMapping.Category sharedKeyCategory;
	//? }

	private McCompat() {
	}

	//? if >=1.21.11 {
	public record TexId(Identifier raw) {
		@Override
		public String toString() {
			return this.raw.toString();
		}
	}

	public static Identifier id(String namespace, String path) {
		return Identifier.fromNamespaceAndPath(namespace, path);
	}

	public static TexId texId(String namespace, String path) {
		return new TexId(Identifier.fromNamespaceAndPath(namespace, path));
	}

	public static TexId tryParseTexId(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		Identifier parsed = Identifier.tryParse(raw.trim());
		return parsed != null ? new TexId(parsed) : null;
	}

	public static Optional<Resource> getResource(ResourceManager rm, TexId id) {
		return rm != null && id != null ? rm.getResource(id.raw()) : Optional.empty();
	}

	public static void registerTexture(TextureManager manager, TexId id, DynamicTexture tex) {
		if (manager != null && id != null && tex != null) {
			manager.register(id.raw(), tex);
		}
	}

	public static void releaseTexture(TextureManager manager, TexId id) {
		if (manager != null && id != null) {
			manager.release(id.raw());
		}
	}
	//? } else {
	/*public record TexId(ResourceLocation raw) {
		@Override
		public String toString() {
			return this.raw.toString();
		}
	}

	public static ResourceLocation id(String namespace, String path) {
		return ResourceLocation.fromNamespaceAndPath(namespace, path);
	}

	public static TexId texId(String namespace, String path) {
		return new TexId(ResourceLocation.fromNamespaceAndPath(namespace, path));
	}

	public static TexId tryParseTexId(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		ResourceLocation parsed = ResourceLocation.tryParse(raw.trim());
		return parsed != null ? new TexId(parsed) : null;
	}

	public static Optional<Resource> getResource(ResourceManager rm, TexId id) {
		return rm != null && id != null ? rm.getResource(id.raw()) : Optional.empty();
	}

	public static void registerTexture(TextureManager manager, TexId id, DynamicTexture tex) {
		if (manager != null && id != null && tex != null) {
			manager.register(id.raw(), tex);
		}
	}

	public static void releaseTexture(TextureManager manager, TexId id) {
		if (manager != null && id != null) {
			manager.release(id.raw());
		}
	}*/
	//? }

	public static Screen currentScreen(Minecraft mc) {
		if (mc == null) {
			return null;
		}
		//? if >=26.1 {
		return mc.gui != null ? mc.gui.screen() : null;
		//? } else {
		/*return mc.screen;*/
		//? }
	}

	public static void setScreen(Minecraft mc, Screen screen) {
		if (mc == null) {
			return;
		}
		//? if >=26.1 {
		mc.setScreenAndShow(screen);
		//? } else {
		/*mc.setScreen(screen);*/
		//? }
	}

	public static void setTextInputFocus(Screen owner, boolean focused) {
		//? if >=26.1 {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && owner != null) {
			mc.onTextInputFocusChange(owner, focused);
		}
		//? }
	}

	public static void sendOverlayMessage(Player player, Component msg) {
		if (player == null || msg == null) {
			return;
		}
		//? if >=26.1 {
		player.sendOverlayMessage(msg);
		//? } else {
		/*player.displayClientMessage(msg, true);*/
		//? }
	}

	public static void showSystemToast(
			Minecraft mc,
			SystemToast.SystemToastId id,
			Component title,
			Component subtitle) {
		if (mc == null || id == null || title == null) {
			return;
		}
		//? if >=26.1 {
		if (mc.gui != null && mc.gui.toastManager() != null) {
			SystemToast.addOrUpdate(mc.gui.toastManager(), id, title, subtitle);
		}
		//? } else if >=1.21.2 {
		/*if (mc.getToastManager() != null) {
			SystemToast.addOrUpdate(mc.getToastManager(), id, title, subtitle);
		}*/
		//? } else {
		/*if (mc.getToasts() != null) {
			SystemToast.addOrUpdate(mc.getToasts(), id, title, subtitle);
		}*/
		//? }
	}

	public static int selectedHotbarSlot(Inventory inv) {
		if (inv == null) {
			return 0;
		}
		//? if >=1.21.5 {
		return inv.getSelectedSlot();
		//? } else {
		/*return inv.selected;*/
		//? }
	}

	public static String playerProfileName(Player player) {
		if (player == null || player.getGameProfile() == null) {
			return "Player";
		}
		//? if >=1.21.9 {
		return player.getGameProfile().name();
		//? } else {
		/*return player.getGameProfile().getName();*/
		//? }
	}

	public static String dimensionId(Minecraft mc) {
		if (mc == null || mc.level == null) {
			return "minecraft:overworld";
		}
		//? if >=1.21.11 {
		return mc.level.dimension().identifier().toString();
		//? } else {
		/*return mc.level.dimension().location().toString();*/
		//? }
	}

	public static String biomeId(Minecraft mc) {
		if (mc == null || mc.level == null || mc.player == null) {
			return "minecraft:plains";
		}
		return mc.level.getBiome(mc.player.blockPosition())
				.unwrapKey()
				.map(key -> {
					//? if >=1.21.11 {
					return key.identifier().toString();
					//? } else {
					/*return key.location().toString();*/
					//? }
				})
				.orElse("minecraft:plains");
	}

	public static long totalWorldDayTicks(Minecraft mc) {
		if (mc == null || mc.level == null) {
			return 0L;
		}
		//? if >=26.1 {
		return Math.max(0L, mc.level.getDefaultClockTime());
		//? } else {
		/*return Math.max(0L, mc.level.getDayTime());*/
		//? }
	}

	public static String weatherConditionId(Minecraft mc) {
		if (mc == null || mc.level == null) {
			return "clear_day";
		}
		String dim = dimensionId(mc);
		if ("minecraft:the_nether".equals(dim)) {
			return "nether";
		}
		if ("minecraft:the_end".equals(dim)) {
			return "end";
		}
		long dayTicks = Math.floorMod(totalWorldDayTicks(mc), 24000L);
		boolean night = dayTicks >= 12542L && dayTicks < 23460L;
		boolean raining = mc.level.isRaining();
		boolean thundering = mc.level.isThundering();

		Biome.Precipitation precip = Biome.Precipitation.RAIN;
		if (mc.player != null) {
			BlockPos pos = mc.player.blockPosition();
			Biome biome = mc.level.getBiome(pos).value();
			//? if >=1.21.3 {
			precip = biome.getPrecipitationAt(pos, mc.level.getSeaLevel());
			//? } else {
			/*precip = biome.getPrecipitationAt(pos);*/
			//? }
		}

		if (thundering) {
			return switch (precip) {
				case SNOW -> "thunder_snow";
				case RAIN -> "thunder_rain";
				case NONE -> "dry_thunder";
			};
		}
		if (raining) {
			return switch (precip) {
				case SNOW -> "snow";
				case RAIN -> "rain";
				case NONE -> "dry_rain";
			};
		}
		return night ? "clear_night" : "clear_day";
	}

	public static Component displayInfoTitle(DisplayInfo display) {
		//? if >=26.1 {
		return display.title();
		//? } else {
		/*return display.getTitle();*/
		//? }
	}

	public static AdvancementType displayInfoType(DisplayInfo display) {
		//? if >=26.1 {
		return display.type();
		//? } else {
		/*return display.getType();*/
		//? }
	}

	public static boolean displayInfoHidden(DisplayInfo display) {
		//? if >=26.1 {
		return display.hidden();
		//? } else {
		/*return display.isHidden();*/
		//? }
	}

	public static int guiScale(Minecraft mc) {
		if (mc == null || mc.getWindow() == null) {
			return 1;
		}
		return Math.max(1, (int) Math.round(mc.getWindow().getGuiScale()));
	}

	public static void openPath(Path path) {
		if (path == null) {
			return;
		}
		//? if >=26.1 {
		Blaze3D.openPath(path);
		//? } else {
		/*Util.getPlatform().openPath(path);*/
		//? }
	}

	public static void takeScreenshot(Minecraft mc, Consumer<NativeImage> callback) {
		takeScreenshot(mc, 1, callback);
	}

	public static void takeScreenshot(Minecraft mc, int downscaleFactor, Consumer<NativeImage> callback) {
		if (mc == null || callback == null) {
			return;
		}
		int factor = Math.max(1, downscaleFactor);
		//? if >=26.1 {
		Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), factor, callback);
		//? } else if >=1.21.5 {
		/*Screenshot.takeScreenshot(mc.getMainRenderTarget(), factor, callback);*/
		//? } else {
		/*NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget());
		if (img != null) {
			callback.accept(img);
		}*/
		//? }
	}

	public static int[] getPixelsAbgr(NativeImage img) {
		//? if >=1.21.2 {
		return img.getPixelsABGR();
		//? } else {
		/*return img.getPixelsRGBA();*/
		//? }
	}

	public static void setPixelArgb(NativeImage target, int x, int y, int argb) {
		//? if >=1.21.2 {
		target.setPixel(x, y, argb);
		//? } else {
		/*int a = (argb >>> 24) & 0xFF;
		int r = (argb >>> 16) & 0xFF;
		int g = (argb >>> 8) & 0xFF;
		int b = argb & 0xFF;
		target.setPixelRGBA(x, y, (a << 24) | (b << 16) | (g << 8) | r);*/
		//? }
	}

	public static DynamicTexture createDynamicTexture(String label, NativeImage image) {
		//? if >=1.21.5 {
		return new DynamicTexture(() -> label, image);
		//? } else {
		/*return new DynamicTexture(image);*/
		//? }
	}

	public static KeyMapping registerKeyMapping(String translationKey, int keyCode) {
		//? if >=26.1 {
		if (sharedKeyCategory == null) {
			sharedKeyCategory = KeyMapping.Category.register(id(MeltTapeClientMod.MOD_ID, "controls"));
		}
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(
				translationKey,
				InputConstants.Type.KEYBOARD,
				keyCode,
				sharedKeyCategory));
		//? } else if >=1.21.9 {
		/*if (sharedKeyCategory == null) {
			sharedKeyCategory = KeyMapping.Category.register(id(MeltTapeClientMod.MOD_ID, "controls"));
		}
		return KeyBindingHelper.registerKeyBinding(new KeyMapping(
				translationKey,
				InputConstants.Type.KEYSYM,
				keyCode,
				sharedKeyCategory));*/
		//? } else {
		/*return KeyBindingHelper.registerKeyBinding(new KeyMapping(
				translationKey,
				InputConstants.Type.KEYSYM,
				keyCode,
				"category.melt_tape.controls"));*/
		//? }
	}

	public static void registerWorldChangeListener(Runnable onWorldChanged) {
		//? if >=26.1 {
		ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> onWorldChanged.run());
		//? } else {
		/*ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> onWorldChanged.run());*/
		//? }
	}

	public static void registerHudOverlay(String path, Consumer<GuiDraw> renderer) {
		//? if >=1.21.6 {
		HudElementRegistry.addLast(id(MeltTapeClientMod.MOD_ID, path), (graphics, tickCounter) ->
				renderer.accept(new GuiDraw(graphics)));
		//? } else {
		/*HudRenderCallback.EVENT.register((graphics, tickCounter) ->
				renderer.accept(new GuiDraw(graphics)));*/
		//? }
	}

	public static void registerMeltTapeCommands(
			Consumer<Minecraft> onOpenAlbum,
			Consumer<Minecraft> onTriggerClip,
			Consumer<Minecraft> onRequestPhoto,
			java.util.function.BiConsumer<Minecraft, CaptureHudMode> onSetHudMode,
			java.util.function.Function<Minecraft, Component> statusSupplier) {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
				//? if >=26.1 {
				dispatcher.register(ClientCommands.literal("journal")
						.then(ClientCommands.literal("clip").executes(context -> {
							Minecraft client = context.getSource().getClient();
							client.execute(() -> onTriggerClip.accept(client));
							return 1;
						}))
						.then(ClientCommands.literal("photo").executes(context -> {
							Minecraft client = context.getSource().getClient();
							client.execute(() -> onRequestPhoto.accept(client));
							return 1;
						}))
						.then(ClientCommands.literal("hud")
								.then(ClientCommands.literal("pre").executes(context -> {
									Minecraft client = context.getSource().getClient();
									client.execute(() -> onSetHudMode.accept(client, CaptureHudMode.PRE_HUD));
									return 1;
								}))
								.then(ClientCommands.literal("post").executes(context -> {
									Minecraft client = context.getSource().getClient();
									client.execute(() -> onSetHudMode.accept(client, CaptureHudMode.POST_HUD));
									return 1;
								})))
						.then(ClientCommands.literal("status").executes(context -> {
							Minecraft client = context.getSource().getClient();
							context.getSource().sendFeedback(statusSupplier.apply(client));
							return 1;
						}))
						.executes(context -> {
							Minecraft client = context.getSource().getClient();
							client.execute(() -> onOpenAlbum.accept(client));
							return 1;
						}))
				//? } else {
				/*dispatcher.register(ClientCommandManager.literal("journal")
						.then(ClientCommandManager.literal("clip").executes(context -> {
							Minecraft client = context.getSource().getClient();
							client.execute(() -> onTriggerClip.accept(client));
							return 1;
						}))
						.then(ClientCommandManager.literal("photo").executes(context -> {
							Minecraft client = context.getSource().getClient();
							client.execute(() -> onRequestPhoto.accept(client));
							return 1;
						}))
						.then(ClientCommandManager.literal("hud")
								.then(ClientCommandManager.literal("pre").executes(context -> {
									Minecraft client = context.getSource().getClient();
									client.execute(() -> onSetHudMode.accept(client, CaptureHudMode.PRE_HUD));
									return 1;
								}))
								.then(ClientCommandManager.literal("post").executes(context -> {
									Minecraft client = context.getSource().getClient();
									client.execute(() -> onSetHudMode.accept(client, CaptureHudMode.POST_HUD));
									return 1;
								})))
						.then(ClientCommandManager.literal("status").executes(context -> {
							Minecraft client = context.getSource().getClient();
							context.getSource().sendFeedback(statusSupplier.apply(client));
							return 1;
						}))
						.executes(context -> {
							Minecraft client = context.getSource().getClient();
							client.execute(() -> onOpenAlbum.accept(client));
							return 1;
						}))*/
				//? }
		);
	}

	/**
	 * Lightweight cross-version GUI drawing adapter over {@code GuiGraphicsExtractor} / {@code GuiGraphics}.
	 */
	public static final class GuiDraw {
		//? if >=26.1 {
		private final GuiGraphicsExtractor raw;

		public GuiDraw(GuiGraphicsExtractor raw) {
			this.raw = raw;
		}

		public GuiGraphicsExtractor raw() {
			return this.raw;
		}
		//? } else {
		/*private final GuiGraphics raw;

		public GuiDraw(GuiGraphics raw) {
			this.raw = raw;
		}

		public GuiGraphics raw() {
			return this.raw;
		}*/
		//? }

		public int guiWidth() {
			return this.raw.guiWidth();
		}

		public int guiHeight() {
			return this.raw.guiHeight();
		}

		public void fill(int x0, int y0, int x1, int y1, int argb) {
			this.raw.fill(x0, y0, x1, y1, argb);
		}

		public void fillGradient(int x0, int y0, int x1, int y1, int colorTop, int colorBottom) {
			this.raw.fillGradient(x0, y0, x1, y1, colorTop, colorBottom);
		}

		public void outline(int x, int y, int width, int height, int argb) {
			//? if >=26.1 {
			this.raw.outline(x, y, width, height, argb);
			//? } else {
			/*this.raw.renderOutline(x, y, width, height, argb);*/
			//? }
		}

		public void text(Font font, String text, int x, int y, int argb, boolean shadow) {
			//? if >=26.1 {
			this.raw.text(font, text, x, y, argb, shadow);
			//? } else {
			/*this.raw.drawString(font, text, x, y, argb, shadow);*/
			//? }
		}

		public void text(Font font, Component text, int x, int y, int argb, boolean shadow) {
			//? if >=26.1 {
			this.raw.text(font, text, x, y, argb, shadow);
			//? } else {
			/*this.raw.drawString(font, text, x, y, argb, shadow);*/
			//? }
		}

		public void text(Font font, FormattedCharSequence text, int x, int y, int argb, boolean shadow) {
			//? if >=26.1 {
			this.raw.text(font, text, x, y, argb, shadow);
			//? } else {
			/*this.raw.drawString(font, text, x, y, argb, shadow);*/
			//? }
		}

		public void enableScissor(int x0, int y0, int x1, int y1) {
			this.raw.enableScissor(x0, y0, x1, y1);
		}

		public void disableScissor() {
			this.raw.disableScissor();
		}

		public void pushPose() {
			//? if >=1.21.6 {
			this.raw.pose().pushMatrix();
			//? } else {
			/*this.raw.pose().pushPose();*/
			//? }
		}

		public void popPose() {
			//? if >=1.21.6 {
			this.raw.pose().popMatrix();
			//? } else {
			/*this.raw.pose().popPose();*/
			//? }
		}

		public void translate(float x, float y) {
			//? if >=1.21.6 {
			this.raw.pose().translate(x, y);
			//? } else {
			/*this.raw.pose().translate(x, y, 0.0F);*/
			//? }
		}

		public void scale(float sx, float sy) {
			//? if >=1.21.6 {
			this.raw.pose().scale(sx, sy);
			//? } else {
			/*this.raw.pose().scale(sx, sy, 1.0F);*/
			//? }
		}

		public void rotate(float rad) {
			//? if >=1.21.6 {
			this.raw.pose().rotate(rad);
			//? } else {
			/*this.raw.pose().mulPose(Axis.ZP.rotation(rad));*/
			//? }
		}

		public void rotateAbout(float rad, float cx, float cy) {
			//? if >=1.21.6 {
			this.raw.pose().rotateAbout(rad, cx, cy);
			//? } else {
			/*this.raw.pose().translate(cx, cy, 0.0F);
			this.raw.pose().mulPose(Axis.ZP.rotation(rad));
			this.raw.pose().translate(-cx, -cy, 0.0F);*/
			//? }
		}

		public void blit(TexId tex, int x, int y, int w, int h) {
			if (tex == null) {
				return;
			}
			//? if >=1.21.11 {
			this.raw.blit(RenderPipelines.GUI_TEXTURED, tex.raw(), x, y, 0.0f, 0.0f, w, h, w, h);
			//? } else {
			/*RenderSystem.enableBlend();
			this.raw.blit(tex.raw(), x, y, 0.0f, 0.0f, w, h, w, h);*/
			//? }
		}

		public void blitRegion(
				TexId tex,
				int x,
				int y,
				int dstW,
				int dstH,
				float u,
				float v,
				int regionW,
				int regionH,
				int texW,
				int texH) {
			if (tex == null || dstW <= 0 || dstH <= 0 || texW <= 0 || texH <= 0) {
				return;
			}
			//? if >=1.21.11 {
			this.raw.blit(RenderPipelines.GUI_TEXTURED, tex.raw(), x, y, u, v, dstW, dstH, regionW, regionH, texW, texH);
			//? } else {
			/*RenderSystem.enableBlend();
			this.raw.blit(tex.raw(), x, y, dstW, dstH, u, v, regionW, regionH, texW, texH);*/
			//? }
		}

		public void blitTinted(TexId tex, int x, int y, int w, int h, int argb) {
			if (tex == null) {
				return;
			}
			//? if >=1.21.11 {
			this.raw.blit(RenderPipelines.GUI_TEXTURED, tex.raw(), x, y, 0.0f, 0.0f, w, h, w, h, argb);
			//? } else {
			/*float a = ((argb >>> 24) & 0xFF) / 255.0f;
			float r = ((argb >>> 16) & 0xFF) / 255.0f;
			float g = ((argb >>> 8) & 0xFF) / 255.0f;
			float b = (argb & 0xFF) / 255.0f;
			RenderSystem.enableBlend();
			RenderSystem.setShaderColor(r, g, b, a);
			this.raw.blit(tex.raw(), x, y, 0.0f, 0.0f, w, h, w, h);
			RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);*/
			//? }
		}

		public void item(ItemStack stack, int x, int y) {
			//? if >=26.1 {
			this.raw.item(stack, x, y);
			//? } else {
			/*this.raw.renderItem(stack, x, y);*/
			//? }
		}

		public void itemDecorations(Font font, ItemStack stack, int x, int y) {
			//? if >=26.1 {
			this.raw.itemDecorations(font, stack, x, y);
			//? } else {
			/*this.raw.renderItemDecorations(font, stack, x, y);*/
			//? }
		}

		public void tooltip(Font font, Component text, int mouseX, int mouseY) {
			//? if >=1.21.6 {
			this.raw.setTooltipForNextFrame(font, text, mouseX, mouseY);
			//? } else {
			/*this.raw.renderTooltip(font, text, mouseX, mouseY);*/
			//? }
		}

		public void tooltip(Font font, List<Component> lines, Optional<TooltipComponent> image, int mouseX, int mouseY) {
			//? if >=1.21.6 {
			this.raw.setTooltipForNextFrame(font, lines, image, mouseX, mouseY);
			//? } else {
			/*this.raw.renderTooltip(font, lines, image, mouseX, mouseY);*/
			//? }
		}

		public void componentTooltip(Font font, List<Component> lines, int mouseX, int mouseY) {
			//? if >=26.1 {
			this.raw.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
			//? } else if >=1.21.6 {
			/*this.raw.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);*/
			//? } else {
			/*this.raw.renderComponentTooltip(font, lines, mouseX, mouseY);*/
			//? }
		}
	}

	public static boolean drawPlayerFace(GuiDraw graphics, UUID uuid, int x, int y, int size) {
		if (graphics == null || uuid == null || size <= 0) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) {
			return false;
		}
		ClientPacketListener conn = mc.getConnection();
		if (conn == null) {
			return false;
		}
		PlayerInfo info = conn.getPlayerInfo(uuid);
		if (info == null) {
			return false;
		}
		//? if >=26.1 {
		PlayerFaceExtractor.extractRenderState(graphics.raw, info.getSkin(), x, y, size);
		//? } else {
		/*PlayerFaceRenderer.draw(graphics.raw, info.getSkin(), x, y, size);*/
		//? }
		return true;
	}
}
