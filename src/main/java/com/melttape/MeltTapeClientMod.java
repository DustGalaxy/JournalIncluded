package com.melttape;

import com.melttape.api.MeltTapeAddon;
import com.melttape.api.MeltTapeAddonRegistry;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.capture.GhostOverlayHud;
import com.melttape.client.capture.SpyglassViewfinderHud;
import com.melttape.client.capture.VanillaNoteBridge;
import com.melttape.client.compat.McCompat;
import com.melttape.client.ui.MeltTapeScreen;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.config.CaptureHudMode;
import com.melttape.config.ConfigManager;
import com.melttape.config.UiTheme;
import com.melttape.core.media.FfmpegMediaExporter;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entrypoint for Melt Tape.
 */
public final class MeltTapeClientMod implements ClientModInitializer {
	public static final String MOD_ID = "journal_included";
	public static final String ADDON_ENTRYPOINT = "journal_included_addon";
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
		addonRegistry.setDisabledAddons(configManager.config().disabledAddons);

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
		openAlbumKey = McCompat.registerKeyMapping("key.melt_tape.open_album", InputConstants.KEY_J);
		saveClipKey = McCompat.registerKeyMapping("key.melt_tape.save_clip", InputConstants.KEY_F9);
		takePhotoKey = McCompat.registerKeyMapping("key.melt_tape.take_photo", InputConstants.KEY_F8);
		toggleSpyglassKey = McCompat.registerKeyMapping(
				"key.melt_tape.toggle_spyglass", InputConstants.UNKNOWN.getValue());
		captureSignKey = McCompat.registerKeyMapping("key.melt_tape.capture_sign", InputConstants.KEY_K);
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

		McCompat.registerWorldChangeListener(() -> {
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

		ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> {
			ClientCaptureController capture = ClientCaptureController.instance();
			if (capture != null && message != null) {
				capture.chatQuoteBuffer().recordMessage(System.currentTimeMillis(), message.getString(), "");
			}
		});
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			ClientCaptureController capture = ClientCaptureController.instance();
			if (!overlay && capture != null && message != null) {
				capture.chatQuoteBuffer().recordMessage(System.currentTimeMillis(), message.getString(), "");
			}
		});
	}

	private static void registerHudOverlay() {
		McCompat.registerHudOverlay("capture_feedback", graphics -> {
			ClientCaptureController capture = ClientCaptureController.instance();
			if (capture != null) {
				capture.renderShutterFlash(graphics);
			}
			SpyglassViewfinderHud.render(graphics, takePhotoKey, saveClipKey);
			GhostOverlayHud.render(graphics);
			VanillaNoteBridge.renderSignDwellHud(graphics, captureSignKey);
		});
	}

	private static void registerClientCommands() {
		McCompat.registerMeltTapeCommands(
				MeltTapeClientMod::openAlbumScreen,
				client -> ClientCaptureController.instance().triggerClip(client),
				client -> ClientCaptureController.instance().requestPhoto(client),
				(client, mode) -> ClientCaptureController.instance().setCaptureHudMode(client, mode),
				client -> {
					ClientCaptureController capture = ClientCaptureController.instance();
					int buffered = capture.coordinator().bufferedFrameCount();
					int saved = capture.countSavedEntries();
					boolean ffmpegReady = capture.resolveFfmpeg().isPresent();
					return Component.translatable(
							"melt_tape.command.status",
							buffered,
							saved,
							Component.translatable(ffmpegReady
									? "melt_tape.status.available"
									: "melt_tape.status.missing"));
				});
	}

	private static void openAlbumScreen(Minecraft client) {
		McCompat.setScreen(client, new MeltTapeScreen());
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
