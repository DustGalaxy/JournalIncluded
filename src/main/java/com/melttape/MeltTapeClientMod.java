package com.melttape;

import com.melttape.api.MeltTapeAddon;
import com.melttape.api.MeltTapeAddonRegistry;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.capture.SpyglassViewfinderHud;
import com.melttape.client.capture.VanillaNoteBridge;
import com.melttape.client.ui.MeltTapeScreen;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.config.CaptureHudMode;
import com.melttape.config.ConfigManager;
import com.melttape.config.UiTheme;
import com.melttape.core.media.FfmpegMediaExporter;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entrypoint for Melt Tape.
 */
public final class MeltTapeClientMod implements ClientModInitializer {
	public static final String MOD_ID = "melt_tape";
	public static final String ADDON_ENTRYPOINT = "melt_tape_addon";
	public static final KeyMapping.Category KEY_CATEGORY =
			KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "controls"));
	private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static ConfigManager configManager;
	private static MeltTapeAddonRegistry addonRegistry;

	private static KeyMapping openAlbumKey;
	private static KeyMapping saveClipKey;
	private static KeyMapping takePhotoKey;
	private static KeyMapping toggleSpyglassKey;
	private static KeyMapping captureSignKey;

	@Override
	public void onInitializeClient() {
		configManager = ConfigManager.createDefault();
		SlateTheme.apply(configManager.config().uiTheme);
		ClientCaptureController.initialize(configManager);

		addonRegistry = new MeltTapeAddonRegistry();
		addonRegistry.registerBuiltInExporter(new FfmpegMediaExporter(
				FfmpegMediaExporter.Format.MP4,
				() -> ClientCaptureController.instance().resolveFfmpeg()));
		addonRegistry.registerBuiltInExporter(new FfmpegMediaExporter(
				FfmpegMediaExporter.Format.GIF,
				() -> ClientCaptureController.instance().resolveFfmpeg()));
		discoverAddons(addonRegistry);

		registerKeyMappings();
		registerTickAndLifecycleHandlers();
		registerHudOverlay();
		registerClientCommands();

		LOGGER.info(
				"Melt Tape initialized ({} addon(s), {} widget type(s), {} exporter(s))",
				addonRegistry.registeredAddons().size(),
				addonRegistry.widgetTypes().size(),
				addonRegistry.exporters().size());
	}

	private static void registerKeyMappings() {
		openAlbumKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.melt_tape.open_album",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_J,
				KEY_CATEGORY));
		saveClipKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.melt_tape.save_clip",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_F9,
				KEY_CATEGORY));
		takePhotoKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.melt_tape.take_photo",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_F8,
				KEY_CATEGORY));
		toggleSpyglassKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.melt_tape.toggle_spyglass",
				InputConstants.Type.KEYBOARD,
				InputConstants.UNKNOWN.getValue(),
				KEY_CATEGORY));
		captureSignKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.melt_tape.capture_sign",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_K,
				KEY_CATEGORY));
	}

	private static void registerTickAndLifecycleHandlers() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			ClientCaptureController capture = ClientCaptureController.instance();
			if (capture == null) {
				return;
			}
			capture.onClientTick(client);

			while (openAlbumKey.consumeClick()) {
				openAlbumScreen(client);
			}
			while (saveClipKey.consumeClick()) {
				capture.triggerClip(client);
			}
			while (takePhotoKey.consumeClick()) {
				capture.requestPhoto(client);
			}
			while (toggleSpyglassKey.consumeClick()) {
				capture.toggleSpyglassCamera(client);
			}
			while (captureSignKey.consumeClick()) {
				VanillaNoteBridge.captureDwellOrTargetedSign(client);
			}
		});

		ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> {
			ClientCaptureController capture = ClientCaptureController.instance();
			if (capture != null) {
				capture.onWorldChanged();
			}
		});

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			ClientCaptureController capture = ClientCaptureController.instance();
			if (capture != null) {
				capture.shutdown();
			}
		});
	}

	private static void registerHudOverlay() {
		HudElementRegistry.addLast(
				Identifier.fromNamespaceAndPath(MOD_ID, "capture_feedback"),
				(graphics, tickCounter) -> {
					ClientCaptureController capture = ClientCaptureController.instance();
					if (capture != null) {
						capture.renderShutterFlash(graphics);
					}
					SpyglassViewfinderHud.render(graphics, takePhotoKey, saveClipKey);
					VanillaNoteBridge.renderSignDwellHud(graphics, captureSignKey);
				});
	}

	private static void registerClientCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
				dispatcher.register(ClientCommands.literal("melttape")
						.then(ClientCommands.literal("clip").executes(context -> {
							Minecraft client = context.getSource().getClient();
							client.execute(() -> ClientCaptureController.instance().triggerClip(client));
							return 1;
						}))
						.then(ClientCommands.literal("photo").executes(context -> {
							Minecraft client = context.getSource().getClient();
							client.execute(() -> ClientCaptureController.instance().requestPhoto(client));
							return 1;
						}))
						.then(ClientCommands.literal("hud")
								.then(ClientCommands.literal("pre").executes(context -> {
									Minecraft client = context.getSource().getClient();
									client.execute(() -> ClientCaptureController.instance()
											.setCaptureHudMode(client, CaptureHudMode.PRE_HUD));
									return 1;
								}))
								.then(ClientCommands.literal("post").executes(context -> {
									Minecraft client = context.getSource().getClient();
									client.execute(() -> ClientCaptureController.instance()
											.setCaptureHudMode(client, CaptureHudMode.POST_HUD));
									return 1;
								})))
						.then(ClientCommands.literal("status").executes(context -> {
							Minecraft client = context.getSource().getClient();
							ClientCaptureController capture = ClientCaptureController.instance();
							int buffered = capture.coordinator().bufferedFrameCount();
							int saved = capture.countSavedEntries();
							boolean ffmpegReady = capture.resolveFfmpeg().isPresent();
							context.getSource().sendFeedback(Component.translatable(
									"melt_tape.command.status",
									buffered,
									saved,
									Component.translatable(ffmpegReady
											? "melt_tape.status.available"
											: "melt_tape.status.missing")));
							return 1;
						}))
						.executes(context -> {
							Minecraft client = context.getSource().getClient();
							client.execute(() -> openAlbumScreen(client));
							return 1;
						})));
	}

	private static void openAlbumScreen(Minecraft client) {
		client.setScreenAndShow(new MeltTapeScreen());
	}

	private static void discoverAddons(MeltTapeAddonRegistry registry) {
		List<MeltTapeAddon> entrypoints = FabricLoader.getInstance()
				.getEntrypoints(ADDON_ENTRYPOINT, MeltTapeAddon.class);
		for (MeltTapeAddon addon : entrypoints) {
			try {
				registry.registerAddon(addon);
				LOGGER.info("Registered Melt Tape addon: {} ({})", addon.displayName(), addon.addonId());
			} catch (RuntimeException ex) {
				LOGGER.error("Failed to register Melt Tape addon {}", addon, ex);
			}
		}
	}

	public static ConfigManager configManager() {
		if (configManager == null) {
			configManager = ConfigManager.createDefault();
		}
		return configManager;
	}

	public static MeltTapeAddonRegistry addonRegistry() {
		if (addonRegistry == null) {
			addonRegistry = new MeltTapeAddonRegistry();
		}
		return addonRegistry;
	}

	public static void applyAndSaveTheme(UiTheme theme) {
		UiTheme next = theme != null ? theme : UiTheme.DARK_SLATE;
		SlateTheme.apply(next);
		configManager().config().uiTheme = next;
		configManager().save();
	}
}
