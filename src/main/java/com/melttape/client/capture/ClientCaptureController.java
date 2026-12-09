package com.melttape.client.capture;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.ui.book.ClientArmorBadgeRenderer;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.config.CaptureHudMode;
import com.melttape.config.ConfigManager;
import com.melttape.config.MeltTapeConfig;
import com.melttape.core.media.AdvancementTriggerFilter;
import com.melttape.core.media.AdvancementTriggerFilter.AdvancementInfo;
import com.melttape.core.media.AdvancementTriggerFilter.AdvancementKind;
import com.melttape.core.media.AutoMomentDetector;
import com.melttape.core.media.AutoMomentDetector.MomentReason;
import com.melttape.core.media.BossKillTracker;
import com.melttape.core.media.CaptureSessionCoordinator;
import com.melttape.core.media.FfmpegLocator;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.capture.ChatQuoteBuffer;
import com.melttape.core.capture.ChatQuoteBuffer.ChatLine;
import com.melttape.core.storage.DeskNotesPile;
import com.melttape.core.storage.NearbyPlayer;
import com.melttape.core.storage.WorldSource;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBossEventPacket;
import net.minecraft.world.BossEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side controller bridging Minecraft render phases, keybinds, spyglass state,
 * advancements, bossbars, and GPU readbacks into the pure-Java {@link CaptureSessionCoordinator}.
 */
public final class ClientCaptureController {
	private static final Logger LOGGER = LoggerFactory.getLogger(MeltTapeClientMod.MOD_ID);
	private static final SystemToast.SystemToastId CAPTURE_TOAST_ID = new SystemToast.SystemToastId(4000L);

	private static ClientCaptureController instance;

	private final ConfigManager configManager;
	private final AtomicBoolean readbackInFlight = new AtomicBoolean(false);
	private final AtomicBoolean photoRequested = new AtomicBoolean(false);
	private final AutoMomentDetector autoMomentDetector = new AutoMomentDetector();
	private final BossKillTracker bossKillTracker = new BossKillTracker();

	private CrossInstanceLibrary library;
	private CaptureSessionCoordinator coordinator;
	private DeskNotesPile deskNotesPile;
	private final ChatQuoteBuffer chatQuoteBuffer = new ChatQuoteBuffer();
	private boolean wasScoping = false;
	private long lastCountdownSecond = -1L;

	public ClientCaptureController(ConfigManager configManager) {
		this.configManager = configManager;
		MeltTapeConfig cfg = configManager.config();
		this.library = createLibrary(cfg);
		this.coordinator = new CaptureSessionCoordinator(this.library, cfg);
		this.deskNotesPile = new DeskNotesPile(this.library.deskNotesFile());
		this.deskNotesPile.load();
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

	/**
	 * Invoked from {@link com.melttape.mixin.ClientAdvancementsMixin} when a new advancement completes.
	 */
	public static void onAdvancementCompleted(AdvancementNode node) {
		ClientCaptureController controller = instance;
		if (controller != null && node != null) {
			controller.handleAdvancementCompleted(node);
		}
	}

	/**
	 * Invoked from {@link com.melttape.mixin.BossHealthOverlayMixin} on bossbar packets.
	 */
	public static void onBossEventPacket(ClientboundBossEventPacket packet) {
		ClientCaptureController controller = instance;
		if (controller != null && packet != null) {
			controller.handleBossEventPacket(packet);
		}
	}

	/**
	 * Invoked from {@link com.melttape.mixin.BossHealthOverlayMixin} when bossbars reset.
	 */
	public static void onBossOverlayReset() {
		ClientCaptureController controller = instance;
		if (controller != null) {
			controller.bossKillTracker.reset();
		}
	}

	public static AdvancementInfo toAdvancementInfo(AdvancementNode node) {
		String id = node.holder().id().toString();
		AdvancementNode root = node.root();
		String groupId = root != null ? root.holder().id().toString() : id;
		String groupTitle = root != null
				? root.advancement().display().map(d -> McCompat.displayInfoTitle(d).getString()).orElse("")
				: "";
		Optional<DisplayInfo> displayOpt = node.advancement().display();
		if (displayOpt.isEmpty()) {
			return new AdvancementInfo(id, groupId, groupTitle, id, AdvancementKind.TASK, false, true);
		}
		DisplayInfo display = displayOpt.get();
		AdvancementKind kind = switch (McCompat.displayInfoType(display)) {
			case GOAL -> AdvancementKind.GOAL;
			case CHALLENGE -> AdvancementKind.CHALLENGE;
			default -> AdvancementKind.TASK;
		};
		return new AdvancementInfo(
				id,
				groupId,
				groupTitle,
				McCompat.displayInfoTitle(display).getString(),
				kind,
				true,
				McCompat.displayInfoHidden(display));
	}

	public CrossInstanceLibrary library() {
		return this.library;
	}

	public CaptureSessionCoordinator coordinator() {
		return this.coordinator;
	}

	public DeskNotesPile deskNotesPile() {
		return this.deskNotesPile;
	}

	public ChatQuoteBuffer chatQuoteBuffer() {
		return this.chatQuoteBuffer;
	}

	public Optional<Path> resolveFfmpeg() {
		return FfmpegLocator.resolve(this.configManager.config().ffmpegPath, this.library.rootDir());
	}

	public void requestPhoto(Minecraft client) {
		if (client == null || client.level == null || client.player == null) {
			return;
		}
		this.photoRequested.set(true);
		triggerShutterFeedback(false);
	}

	public void triggerClip(Minecraft client) {
		triggerClip(client, List.of(), "", null);
	}

	public void triggerClip(Minecraft client, List<String> extraTags) {
		triggerClip(client, extraTags, "", null);
	}

	public void triggerClip(Minecraft client, List<String> extraTags, String exactTitle, Component eventLabel) {
		if (client == null || client.level == null || client.player == null) {
			return;
		}
		MeltTapeConfig cfg = this.configManager.config();
		if (!cfg.isPrerollActive() && cfg.postSeconds <= 0 && this.coordinator.bufferedFrameCount() <= 0) {
			McCompat.sendOverlayMessage(
					client.player,
					Component.translatable("melt_tape.toast.clip_zero_duration"));
			return;
		}
		CaptureSessionCoordinator.CaptureContext ctx = buildContext(client, extraTags, exactTitle);
		long nowMs = System.currentTimeMillis();
		boolean isAuto = extraTags != null && extraTags.contains("auto");
		triggerShutterFeedback(isAuto);

		if (cfg.postSeconds > 0) {
			McCompat.sendOverlayMessage(
					client.player,
					Component.translatable("melt_tape.toast.clip_recording", cfg.postSeconds));
		}

		this.coordinator.triggerInstantClip(nowMs, cfg.postSeconds, cfg.targetFps, ctx, saved ->
				client.execute(() -> notifyClipSaved(client, saved, eventLabel)));
	}

	public void toggleSpyglassCamera(Minecraft client) {
		MeltTapeConfig cfg = this.configManager.config();
		cfg.spyglassCameraEnabled = !cfg.spyglassCameraEnabled;
		this.configManager.save();
		if (client != null && client.player != null) {
			String key = cfg.spyglassCameraEnabled
					? "melt_tape.toast.spyglass_on"
					: "melt_tape.toast.spyglass_off";
			McCompat.sendOverlayMessage(client.player, Component.translatable(key));
		}
	}

	public void setCaptureHudMode(Minecraft client, CaptureHudMode mode) {
		MeltTapeConfig cfg = this.configManager.config();
		cfg.captureHudMode = mode != null ? mode : CaptureHudMode.POST_HUD;
		this.configManager.save();
		if (client != null && client.player != null) {
			McCompat.sendOverlayMessage(client.player, Component.translatable(
					"melt_tape.toast.hud_mode_changed",
					Component.translatable(cfg.captureHudMode.translationKey())));
		}
	}

	public void renderShutterFlash(GuiDraw graphics) {
		// Shutter flash intentionally disabled so it never washes out photos or video frames.
	}

	public void onClientTick(Minecraft client) {
		if (client == null || client.player == null || client.level == null) {
			this.wasScoping = false;
			this.lastCountdownSecond = -1L;
			this.autoMomentDetector.reset();
			this.bossKillTracker.reset();
			VanillaNoteBridge.resetSignDwell();
			return;
		}
		long nowMs = System.currentTimeMillis();
		this.coordinator.tickPostRollDeadline(nowMs);
		long remainingMs = this.coordinator.remainingPostRollMs(nowMs);
		if (remainingMs > 0L) {
			long sec = (remainingMs + 999L) / 1000L;
			if (sec != this.lastCountdownSecond) {
				this.lastCountdownSecond = sec;
				McCompat.sendOverlayMessage(client.player, Component.translatable("melt_tape.toast.clip_recording", sec));
			}
		} else {
			this.lastCountdownSecond = -1L;
		}

		MeltTapeConfig cfg = this.configManager.config();
		VanillaNoteBridge.tickSignDwell(client, cfg.signDwellPromptEnabled);
		this.wasScoping = cfg.spyglassCameraEnabled && client.player.isScoping();

		String dim = McCompat.dimensionId(client);
		Optional<MomentReason> detected = this.autoMomentDetector.evaluateTick(
				nowMs,
				client.player.getHealth(),
				client.player.isAlive(),
				dim,
				cfg.autoMomentsEnabled,
				cfg.autoMomentCooldownSeconds,
				cfg.autoTriggerDeath,
				cfg.autoTriggerClutch,
				cfg.autoTriggerDimension);
		if (detected.isPresent() && ((cfg.isPrerollActive() && this.coordinator.bufferedFrameCount() > 0) || cfg.postSeconds > 0)) {
			MomentReason reason = detected.get();
			Component reasonLabel = Component.translatable(reason.translationKey());
			String exactTitle = buildReasonTitle(reason, dim);
			McCompat.sendOverlayMessage(client.player, Component.translatable("melt_tape.toast.auto_moment", reasonLabel));
			triggerClip(client, List.of("auto", reason.name().toLowerCase(Locale.ROOT)), exactTitle, reasonLabel);
		}
	}

	public void onWorldChanged() {
		this.coordinator.clearBuffer();
		this.autoMomentDetector.reset();
		this.bossKillTracker.reset();
		this.chatQuoteBuffer.clear();
		VanillaNoteBridge.resetSignDwell();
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
			this.deskNotesPile = new DeskNotesPile(this.library.deskNotesFile());
			this.deskNotesPile.load();
		} else {
			this.coordinator.reconfigure(cfg);
		}
	}

	public void shutdown() {
		this.coordinator.flushPendingClip(System.currentTimeMillis());
		this.coordinator.close();
	}

	private void handleAdvancementCompleted(AdvancementNode node) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.player == null || client.level == null) {
			return;
		}
		MeltTapeConfig cfg = this.configManager.config();
		if (!cfg.autoMomentsEnabled || !cfg.autoTriggerAdvancements) {
			return;
		}
		if ((!cfg.isPrerollActive() || this.coordinator.bufferedFrameCount() <= 0) && cfg.postSeconds <= 0) {
			return;
		}
		AdvancementInfo info = toAdvancementInfo(node);
		boolean matches = AdvancementTriggerFilter.shouldTrigger(
				info,
				cfg.advancementPreset,
				cfg.disabledAdvancementGroups,
				cfg.includedAdvancements,
				cfg.excludedAdvancements);
		if (!matches) {
			return;
		}
		long nowMs = System.currentTimeMillis();
		Optional<MomentReason> accepted = this.autoMomentDetector.recordSpecialMoment(
				nowMs, MomentReason.ADVANCEMENT, true, cfg.autoMomentCooldownSeconds);
		if (accepted.isEmpty()) {
			return;
		}
		String title = Component.translatable("melt_tape.moment.title.advancement", info.title()).getString();
		Component eventLabel = Component.literal(title);
		McCompat.sendOverlayMessage(client.player, Component.translatable("melt_tape.toast.auto_moment", eventLabel));
		triggerClip(client, List.of("auto", "advancement"), title, eventLabel);
	}

	private void handleBossEventPacket(ClientboundBossEventPacket packet) {
		packet.dispatch(new ClientboundBossEventPacket.Handler() {
			@Override
			public void add(
					UUID id,
					Component name,
					float progress,
					BossEvent.BossBarColor color,
					BossEvent.BossBarOverlay overlay,
					boolean darkenScreen,
					boolean playMusic,
					boolean createWorldFog) {
				bossKillTracker.onAdd(id, name != null ? name.getString() : "Boss", progress);
			}

			@Override
			public void remove(UUID id) {
				bossKillTracker.onRemove(id).ifPresent(ClientCaptureController.this::handleBossDefeated);
			}

			@Override
			public void updateProgress(UUID id, float progress) {
				bossKillTracker.onUpdateProgress(id, progress).ifPresent(ClientCaptureController.this::handleBossDefeated);
			}

			@Override
			public void updateName(UUID id, Component name) {
				bossKillTracker.onUpdateName(id, name != null ? name.getString() : "");
			}
		});
	}

	private void handleBossDefeated(String bossName) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.player == null || client.level == null) {
			return;
		}
		MeltTapeConfig cfg = this.configManager.config();
		if (!cfg.autoMomentsEnabled || !cfg.autoTriggerBoss) {
			return;
		}
		if ((!cfg.isPrerollActive() || this.coordinator.bufferedFrameCount() <= 0) && cfg.postSeconds <= 0) {
			return;
		}
		long nowMs = System.currentTimeMillis();
		Optional<MomentReason> accepted = this.autoMomentDetector.recordSpecialMoment(
				nowMs, MomentReason.BOSS_KILL, true, cfg.autoMomentCooldownSeconds);
		if (accepted.isEmpty()) {
			return;
		}
		String title = Component.translatable("melt_tape.moment.title.boss", bossName).getString();
		Component eventLabel = Component.literal(title);
		McCompat.sendOverlayMessage(client.player, Component.translatable("melt_tape.toast.auto_moment", eventLabel));
		triggerClip(client, List.of("auto", "boss"), title, eventLabel);
	}

	private void triggerShutterFeedback(boolean autoMoment) {
		MeltTapeConfig cfg = this.configManager.config();
		if (cfg.captureSoundEnabled) {
			if (autoMoment) {
				JournalSounds.playAutoMoment();
			} else {
				JournalSounds.playShutter();
			}
		}
	}

	private static void notifyPhotoSaved(Minecraft client) {
		if (client == null) {
			return;
		}
		Component msg = Component.translatable("melt_tape.toast.photo_saved");
		if (client.player != null) {
			McCompat.sendOverlayMessage(client.player, msg);
		}
		McCompat.showSystemToast(client, CAPTURE_TOAST_ID, Component.translatable("mod.melt_tape.name"), msg);
	}

	private static void notifyClipSaved(
			Minecraft client,
			CaptureSessionCoordinator.SavedMediaResult saved,
			Component eventLabel) {
		if (client == null) {
			return;
		}
		Component subtitle = eventLabel != null
				? eventLabel
				: Component.translatable("melt_tape.toast.clip_saved", saved.frameCount());
		if (client.player != null) {
			McCompat.sendOverlayMessage(client.player, subtitle);
		}
		Component header = eventLabel != null
				? Component.translatable("melt_tape.toast.moment_saved_title")
				: Component.translatable("mod.melt_tape.name");
		McCompat.showSystemToast(client, CAPTURE_TOAST_ID, header, subtitle);
	}

	private static String buildReasonTitle(MomentReason reason, String dimensionId) {
		return switch (reason) {
			case DEATH -> Component.translatable("melt_tape.moment.title.death").getString();
			case CLUTCH_SURVIVAL -> Component.translatable("melt_tape.moment.clutch").getString();
			case DIMENSION_TRAVEL -> Component.translatable(
					"melt_tape.moment.title.dimension", formatDimensionName(dimensionId)).getString();
			default -> Component.translatable(reason.translationKey()).getString();
		};
	}

	private static String formatDimensionName(String dim) {
		if (dim == null || dim.isBlank()) {
			return "Overworld";
		}
		int colon = dim.indexOf(':');
		String path = colon >= 0 ? dim.substring(colon + 1) : dim;
		String spaced = path.replace('_', ' ').trim();
		if (spaced.isEmpty()) {
			return dim;
		}
		StringBuilder sb = new StringBuilder();
		for (String part : spaced.split("\\s+")) {
			if (!sb.isEmpty()) {
				sb.append(' ');
			}
			sb.append(Character.toUpperCase(part.charAt(0)));
			if (part.length() > 1) {
				sb.append(part.substring(1));
			}
		}
		return sb.toString();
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
		boolean canReadback = !this.readbackInFlight.get();
		long nowMs = System.currentTimeMillis();
		boolean wantPreroll = cfg.isPrerollActive();
		boolean activePostRoll = this.coordinator.isCapturingPostRoll();
		boolean takeBufferFrame = !takePhoto
				&& canReadback
				&& phase == cfg.captureHudMode
				&& (wantPreroll || activePostRoll)
				&& McCompat.currentScreen(client) == null
				&& this.coordinator.shouldCaptureFrameNanos(System.nanoTime(), cfg.targetFps);

		if (!takePhoto && !takeBufferFrame) {
			return;
		}
		if (!this.readbackInFlight.compareAndSet(false, true)) {
			if (takePhoto) {
				this.photoRequested.set(true);
			}
			return;
		}

		CaptureSessionCoordinator.CaptureContext context = takePhoto ? buildContext(client) : null;
		int downscale = takePhoto ? 1 : computeScreenshotDownscale(client, cfg);
		try {
			McCompat.takeScreenshot(client, downscale, nativeImage -> {
				try (NativeImage img = nativeImage) {
					int width = img.getWidth();
					int height = img.getHeight();
					int[] abgr = McCompat.getPixelsAbgr(img);
					if (takePhoto) {
						this.coordinator.submitPhotoCapture(
								abgr, width, height, nowMs, cfg, context, saved ->
										client.execute(() -> notifyPhotoSaved(client)));
					} else {
						this.coordinator.submitRawFrameForBuffer(
								abgr, width, height, nowMs, cfg, null, saved ->
										client.execute(() -> notifyClipSaved(client, saved, null)));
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

	private static int computeScreenshotDownscale(Minecraft client, MeltTapeConfig cfg) {
		if (client == null || client.getWindow() == null || cfg == null) {
			return 1;
		}
		int fbW = client.getWindow().getWidth();
		int fbH = client.getWindow().getHeight();
		if (fbW <= 0 || fbH <= 0 || cfg.maxWidth <= 0 || cfg.maxHeight <= 0) {
			return 1;
		}
		int factor = Math.min(fbW / cfg.maxWidth, fbH / cfg.maxHeight);
		return Math.max(1, Math.min(4, factor));
	}

	private static CaptureSessionCoordinator.CaptureContext buildContext(Minecraft client) {
		return buildContext(client, List.of(), "");
	}

	private static CaptureSessionCoordinator.CaptureContext buildContext(
			Minecraft client, List<String> extraTags, String exactTitle) {
		WorldSource world = resolveWorldSource(client);
		String[] instanceInfo = resolveInstanceInfo(client);
		String dimension = McCompat.dimensionId(client);
		String biome = McCompat.biomeId(client);
		String playerName = client.player != null ? client.player.getName().getString() : "";
		java.util.Map<String, String> armorSnap = ClientArmorBadgeRenderer.capturePlayerArmorSnapshot(client);
		List<NearbyPlayer> nearbyPlayers = captureNearbyPlayers(client);
		java.util.Map<String, String> extraFields = new java.util.LinkedHashMap<>();
		long totalTicks = McCompat.totalWorldDayTicks(client);
		long dayNumber = (totalTicks / 24000L) + 1L;
		long timeTicks = Math.floorMod(totalTicks, 24000L);
		int moonPhase = (int) Math.floorMod(totalTicks / 24000L, 8L);
		extraFields.put("journal:day", Long.toString(dayNumber));
		extraFields.put("journal:time_ticks", Long.toString(timeTicks));
		extraFields.put("journal:weather", McCompat.weatherConditionId(client));
		extraFields.put("journal:moon", Integer.toString(moonPhase));
		ClientCaptureController inst = instance;
		if (inst != null) {
			List<ChatLine> recentChat = inst.chatQuoteBuffer.recentSnapshot(
					System.currentTimeMillis(), ChatQuoteBuffer.MAX_SNAPSHOT_LINES);
			String encodedChat = ChatQuoteBuffer.encodeLines(recentChat);
			if (!encodedChat.isEmpty()) {
				extraFields.put("journal:chat", encodedChat);
			}
		}
		for (var contributor : MeltTapeClientMod.addonRegistry().captureMetadataContributors()) {
			try {
				contributor.populateExtraFields(extraFields);
			} catch (RuntimeException ex) {
				LOGGER.warn("CaptureMetadataContributor {} failed", contributor.contributorId(), ex);
			}
		}
		return new CaptureSessionCoordinator.CaptureContext(
				world, dimension, biome, world.displayName(), extraTags,
				instanceInfo[0], instanceInfo[1], exactTitle, playerName, armorSnap, nearbyPlayers, extraFields);
	}

	private static List<NearbyPlayer> captureNearbyPlayers(Minecraft client) {
		if (client == null || client.level == null || client.player == null) {
			return List.of();
		}
		var self = client.player;
		double maxDistSq = 48.0 * 48.0;
		return client.level.players().stream()
				.filter(p -> p != null && p != self && !p.isSpectator() && p.distanceToSqr(self) <= maxDistSq)
				.sorted(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(self)))
				.limit(12)
				.map(p -> new NearbyPlayer(p.getUUID().toString(), p.getName().getString()))
				.toList();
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
