package com.melttape.client.capture;

import com.melttape.MeltTapeClientMod;
import com.melttape.config.CaptureHudMode;
import com.melttape.config.ConfigManager;
import com.melttape.config.MeltTapeConfig;
import com.melttape.core.media.AutoMomentDetector;
import com.melttape.core.media.CaptureSessionCoordinator;
import com.melttape.core.media.FfmpegLocator;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.WorldSource;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side controller bridging Minecraft render phases, keybinds, spyglass state,
 * and GPU readbacks into the pure-Java {@link CaptureSessionCoordinator}.
 */
public final class ClientCaptureController {
	private static final Logger LOGGER = LoggerFactory.getLogger(MeltTapeClientMod.MOD_ID);

	private static ClientCaptureController instance;

	private final ConfigManager configManager;
	private final AtomicBoolean readbackInFlight = new AtomicBoolean(false);
	private final AtomicBoolean photoRequested = new AtomicBoolean(false);
	private final AutoMomentDetector autoMomentDetector = new AutoMomentDetector();

	private CrossInstanceLibrary library;
	private CaptureSessionCoordinator coordinator;
	private boolean wasScoping = false;
	private long lastCountdownSecond = -1L;

	public ClientCaptureController(ConfigManager configManager) {
		this.configManager = configManager;
		MeltTapeConfig cfg = configManager.config();
		this.library = createLibrary(cfg);
		this.coordinator = new CaptureSessionCoordinator(this.library, cfg);
	}

	public static synchronized void initialize(ConfigManager configManager) {
		if (instance != null) {
			instance.shutdown();
		}
		instance = new ClientCaptureController(configManager);
	}

	public static ClientCaptureController instance() {
		return instance;
	}

	/**
	 * Invoked from {@link com.melttape.mixin.GameRendererCaptureMixin} after level or GUI rendering.
	 */
	public static void onRenderPhase(CaptureHudMode phase) {
		ClientCaptureController controller = instance;
		if (controller != null) {
			controller.handleRenderPhase(phase);
		}
	}

	public CrossInstanceLibrary library() {
		return this.library;
	}

	public CaptureSessionCoordinator coordinator() {
		return this.coordinator;
	}

	public Optional<Path> resolveFfmpeg() {
		return FfmpegLocator.resolve(this.configManager.config().ffmpegPath, this.library.rootDir());
	}

	public void requestPhoto(Minecraft client) {
		if (client == null || client.level == null || client.player == null) {
			return;
		}
		this.photoRequested.set(true);
	}

	public void triggerClip(Minecraft client) {
		triggerClip(client, List.of());
	}

	public void triggerClip(Minecraft client, List<String> extraTags) {
		if (client == null || client.level == null || client.player == null) {
			return;
		}
		MeltTapeConfig cfg = this.configManager.config();
		CaptureSessionCoordinator.CaptureContext ctx = buildContext(client, extraTags);
		long nowMs = System.currentTimeMillis();

		if (cfg.postSeconds > 0) {
			client.player.sendOverlayMessage(
					Component.translatable("melt_tape.toast.clip_recording", cfg.postSeconds));
		}

		this.coordinator.triggerInstantClip(nowMs, cfg.postSeconds, cfg.targetFps, ctx, saved ->
				client.execute(() -> {
					if (client.player != null) {
						client.player.sendOverlayMessage(
								Component.translatable("melt_tape.toast.clip_saved", saved.frameCount()));
					}
				}));
	}

	public void toggleSpyglassCamera(Minecraft client) {
		MeltTapeConfig cfg = this.configManager.config();
		cfg.spyglassCameraEnabled = !cfg.spyglassCameraEnabled;
		this.configManager.save();
		if (client != null && client.player != null) {
			String key = cfg.spyglassCameraEnabled
					? "melt_tape.toast.spyglass_on"
					: "melt_tape.toast.spyglass_off";
			client.player.sendOverlayMessage(Component.translatable(key));
		}
	}

	public void setCaptureHudMode(Minecraft client, CaptureHudMode mode) {
		MeltTapeConfig cfg = this.configManager.config();
		cfg.captureHudMode = mode != null ? mode : CaptureHudMode.POST_HUD;
		this.configManager.save();
		if (client != null && client.player != null) {
			client.player.sendOverlayMessage(Component.translatable(
					"melt_tape.toast.hud_mode_changed",
					Component.translatable(cfg.captureHudMode.translationKey())));
		}
	}

	public void onClientTick(Minecraft client) {
		if (client == null || client.player == null || client.level == null) {
			this.wasScoping = false;
			this.lastCountdownSecond = -1L;
			this.autoMomentDetector.reset();
			return;
		}
		long nowMs = System.currentTimeMillis();
		this.coordinator.tickPostRollDeadline(nowMs);
		long remainingMs = this.coordinator.remainingPostRollMs(nowMs);
		if (remainingMs > 0L) {
			long sec = (remainingMs + 999L) / 1000L;
			if (sec != this.lastCountdownSecond) {
				this.lastCountdownSecond = sec;
				client.player.sendOverlayMessage(Component.translatable("melt_tape.toast.clip_recording", sec));
			}
		} else {
			this.lastCountdownSecond = -1L;
		}

		MeltTapeConfig cfg = this.configManager.config();
		boolean scoping = cfg.spyglassCameraEnabled && client.player.isScoping();
		if (scoping && !this.wasScoping) {
			client.player.sendOverlayMessage(Component.translatable("melt_tape.toast.spyglass_ready"));
		}
		this.wasScoping = scoping;

		String dim = client.level.dimension().identifier().toString();
		Optional<AutoMomentDetector.MomentReason> detected = this.autoMomentDetector.evaluateTick(
				nowMs,
				client.player.getHealth(),
				client.player.isAlive(),
				dim,
				cfg.autoMomentsEnabled,
				cfg.autoMomentCooldownSeconds);
		if (detected.isPresent() && cfg.clipBufferEnabled && this.coordinator.bufferedFrameCount() > 0) {
			AutoMomentDetector.MomentReason reason = detected.get();
			client.player.sendOverlayMessage(Component.translatable(
					"melt_tape.toast.auto_moment",
					Component.translatable(reason.translationKey())));
			triggerClip(client, List.of("auto", reason.name().toLowerCase(Locale.ROOT)));
		}
	}

	public void onWorldChanged() {
		this.coordinator.clearBuffer();
		this.autoMomentDetector.reset();
	}

	public int countSavedEntries() {
		try {
			return this.library.listAllEntries().size();
		} catch (IOException ex) {
			LOGGER.warn("Failed to count saved Melt Tape entries", ex);
			return 0;
		}
	}

	public synchronized void reloadFromConfig() {
		MeltTapeConfig cfg = this.configManager.config();
		Path configuredRoot = resolveLibraryRoot(cfg);
		if (!configuredRoot.equals(this.library.rootDir())) {
			this.coordinator.flushPendingClip(System.currentTimeMillis());
			this.coordinator.close();
			this.library = new CrossInstanceLibrary(configuredRoot);
			this.coordinator = new CaptureSessionCoordinator(this.library, cfg);
		} else {
			this.coordinator.reconfigure(cfg);
		}
	}

	public void shutdown() {
		this.coordinator.flushPendingClip(System.currentTimeMillis());
		this.coordinator.close();
	}

	private void handleRenderPhase(CaptureHudMode phase) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.player == null) {
			return;
		}
		MeltTapeConfig cfg = this.configManager.config();

		// When Spyglass Camera is active and scoping, prefer PRE_HUD for photos to omit the vignette overlay.
		boolean scopingCamera = cfg.spyglassCameraEnabled && client.player.isScoping();
		CaptureHudMode effectivePhotoPhase = scopingCamera ? CaptureHudMode.PRE_HUD : cfg.captureHudMode;

		boolean takePhoto = phase == effectivePhotoPhase && this.photoRequested.compareAndSet(true, false);
		long nowMs = System.currentTimeMillis();
		boolean takeBufferFrame = !takePhoto
				&& phase == cfg.captureHudMode
				&& cfg.clipBufferEnabled
				&& client.gui.screen() == null
				&& this.coordinator.shouldCaptureFrame(nowMs, cfg.targetFps);

		if (!takePhoto && !takeBufferFrame) {
			return;
		}
		if (!this.readbackInFlight.compareAndSet(false, true)) {
			if (takePhoto) {
				this.photoRequested.set(true);
			}
			return;
		}

		CaptureSessionCoordinator.CaptureContext context = buildContext(client);
		try {
			Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), nativeImage -> {
				try (NativeImage img = nativeImage) {
					int width = img.getWidth();
					int height = img.getHeight();
					int[] abgr = img.getPixelsABGR();
					if (takePhoto) {
						this.coordinator.submitPhotoCapture(
								abgr, width, height, nowMs, cfg, context, saved ->
										client.execute(() -> {
											if (client.player != null) {
												client.player.sendOverlayMessage(
														Component.translatable("melt_tape.toast.photo_saved"));
											}
										}));
					} else {
						this.coordinator.submitRawFrameForBuffer(
								abgr, width, height, nowMs, cfg, context, saved ->
										client.execute(() -> {
											if (client.player != null) {
												client.player.sendOverlayMessage(
														Component.translatable(
																"melt_tape.toast.clip_saved",
																saved.frameCount()));
											}
										}));
					}
				} finally {
					this.readbackInFlight.set(false);
				}
			});
		} catch (RuntimeException ex) {
			this.readbackInFlight.set(false);
			LOGGER.warn("Failed to schedule GPU frame readback", ex);
		}
	}

	private static CaptureSessionCoordinator.CaptureContext buildContext(Minecraft client) {
		return buildContext(client, List.of());
	}

	private static CaptureSessionCoordinator.CaptureContext buildContext(Minecraft client, List<String> extraTags) {
		WorldSource world = resolveWorldSource(client);
		String[] instanceInfo = resolveInstanceInfo(client);
		String dimension = client.level != null
				? client.level.dimension().identifier().toString()
				: "minecraft:overworld";
		String biome = "minecraft:plains";
		if (client.level != null && client.player != null) {
			biome = client.level.getBiome(client.player.blockPosition())
					.unwrapKey()
					.map(key -> key.identifier().toString())
					.orElse("minecraft:plains");
		}
		return new CaptureSessionCoordinator.CaptureContext(
				world, dimension, biome, world.displayName(), extraTags, instanceInfo[0], instanceInfo[1]);
	}

	private static String[] resolveInstanceInfo(Minecraft client) {
		if (client == null || client.gameDirectory == null) {
			return new String[] {"default", "Default"};
		}
		Path dir = client.gameDirectory.toPath().toAbsolutePath().normalize();
		Path leafPath = dir.getFileName();
		String leaf = leafPath != null ? leafPath.toString() : "";
		String name = leaf;
		if (leaf.equalsIgnoreCase(".minecraft") || leaf.equalsIgnoreCase("minecraft") || leaf.equalsIgnoreCase("run")) {
			Path parent = dir.getParent();
			String parentName = parent != null && parent.getFileName() != null ? parent.getFileName().toString() : "";
			if (parentName.isBlank()
					|| parentName.equalsIgnoreCase("Roaming")
					|| parentName.equalsIgnoreCase(System.getProperty("user.name", ""))) {
				name = "Default";
			} else {
				name = parentName;
			}
		}
		if (name == null || name.isBlank()) {
			return new String[] {"default", "Default"};
		}
		String slug = sanitizeWorldSlug(name).toLowerCase(Locale.ROOT);
		return new String[] {slug, name.trim()};
	}

	private static WorldSource resolveWorldSource(Minecraft client) {
		IntegratedServer integrated = client.getSingleplayerServer();
		if (integrated != null) {
			String levelName = integrated.getWorldData().getLevelName();
			return new WorldSource("sp_" + sanitizeWorldSlug(levelName), levelName, false, "");
		}
		ServerData server = client.getCurrentServer();
		if (server != null) {
			String ip = server.ip != null ? server.ip : "server";
			String name = server.name != null && !server.name.isBlank() ? server.name : ip;
			return new WorldSource("mp_" + sanitizeWorldSlug(ip), name, true, ip);
		}
		return new WorldSource("unknown", "Unknown World", false, "");
	}

	private static String sanitizeWorldSlug(String raw) {
		if (raw == null || raw.isBlank()) {
			return "world";
		}
		String slug = raw.trim().replaceAll("[^a-zA-Z0-9_-]", "_");
		return slug.isEmpty() ? "world" : slug;
	}

	private static CrossInstanceLibrary createLibrary(MeltTapeConfig cfg) {
		return new CrossInstanceLibrary(resolveLibraryRoot(cfg));
	}

	private static Path resolveLibraryRoot(MeltTapeConfig cfg) {
		if (cfg.libraryPath != null && !cfg.libraryPath.isBlank()) {
			return Path.of(cfg.libraryPath.trim()).toAbsolutePath().normalize();
		}
		return CrossInstanceLibrary.defaultRootDir();
	}
}
