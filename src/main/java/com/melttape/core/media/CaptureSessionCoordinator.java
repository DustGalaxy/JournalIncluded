package com.melttape.core.media;

import com.melttape.config.MeltTapeConfig;
import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.NearbyPlayer;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.WorldSource;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure-Java coordinator for background frame scaling, JPEG/PNG encoding, rolling clip buffering,
 * and persisting captured photos and {@code .sbclip} recordings to {@link CrossInstanceLibrary}.
 */
public final class CaptureSessionCoordinator implements AutoCloseable {
	public static final long DEFAULT_RING_MEMORY_BYTES = 256L * 1024L * 1024L;
	private static final int MAX_PENDING_ENCODES = 12;
	private static final int THUMB_MAX_WIDTH = 480;
	private static final int THUMB_MAX_HEIGHT = 270;
	private static final DateTimeFormatter ID_TIME_FORMAT =
			DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC);
	private static final Logger LOGGER = LoggerFactory.getLogger("melt_tape");

	public record CaptureContext(
			WorldSource world,
			String dimension,
			String biome,
			String titlePrefix,
			List<String> tags,
			String instanceId,
			String instanceName,
			String exactTitle,
			String playerName,
			Map<String, String> armorSnapshot,
			List<NearbyPlayer> nearbyPlayers,
			Map<String, String> extraFields) {

		public CaptureContext {
			world = world != null ? world : new WorldSource("unknown", "Unknown World", false, "");
			dimension = dimension == null || dimension.isBlank() ? "minecraft:overworld" : dimension.trim();
			biome = biome == null ? "" : biome.trim();
			titlePrefix = titlePrefix == null ? "" : titlePrefix.trim();
			tags = tags == null ? List.of() : List.copyOf(tags);
			instanceId = instanceId == null || instanceId.isBlank() ? "default" : instanceId.trim();
			instanceName = instanceName == null || instanceName.isBlank() ? "Default" : instanceName.trim();
			exactTitle = exactTitle == null ? "" : exactTitle.trim();
			playerName = playerName == null ? "" : playerName.trim();
			armorSnapshot = armorSnapshot == null ? Map.of() : Map.copyOf(armorSnapshot);
			nearbyPlayers = nearbyPlayers == null ? List.of() : List.copyOf(nearbyPlayers);
			extraFields = extraFields == null ? Map.of() : Map.copyOf(extraFields);
		}

		public CaptureContext(
				WorldSource world,
				String dimension,
				String biome,
				String titlePrefix,
				List<String> tags,
				String instanceId,
				String instanceName,
				String exactTitle,
				String playerName,
				Map<String, String> armorSnapshot,
				List<NearbyPlayer> nearbyPlayers) {
			this(world, dimension, biome, titlePrefix, tags, instanceId, instanceName,
					exactTitle, playerName, armorSnapshot, nearbyPlayers, Map.of());
		}

		public CaptureContext(
				WorldSource world,
				String dimension,
				String biome,
				String titlePrefix,
				List<String> tags,
				String instanceId,
				String instanceName,
				String exactTitle,
				String playerName,
				Map<String, String> armorSnapshot) {
			this(world, dimension, biome, titlePrefix, tags, instanceId, instanceName,
					exactTitle, playerName, armorSnapshot, List.of(), Map.of());
		}

		public CaptureContext(WorldSource world, String dimension, String biome, String titlePrefix) {
			this(world, dimension, biome, titlePrefix, List.of(), "default", "Default", "", "", Map.of());
		}

		public CaptureContext(WorldSource world, String dimension, String biome, String titlePrefix, List<String> tags) {
			this(world, dimension, biome, titlePrefix, tags, "default", "Default", "", "", Map.of());
		}

		public CaptureContext(
				WorldSource world,
				String dimension,
				String biome,
				String titlePrefix,
				List<String> tags,
				String instanceId,
				String instanceName) {
			this(world, dimension, biome, titlePrefix, tags, instanceId, instanceName, "", "", Map.of());
		}

		public CaptureContext(
				WorldSource world,
				String dimension,
				String biome,
				String titlePrefix,
				List<String> tags,
				String instanceId,
				String instanceName,
				String exactTitle) {
			this(world, dimension, biome, titlePrefix, tags, instanceId, instanceName, exactTitle, "", Map.of());
		}
	}

	public record SavedMediaResult(
			String entryId,
			EntryKind kind,
			Path mediaPath,
			int frameCount,
			long durationMs) {
	}

	private final CrossInstanceLibrary library;
	private final long maxMemoryBytes;
	private final ExecutorService encodeExecutor;
	private final ExecutorService executor;
	private final AtomicInteger pendingEncodes = new AtomicInteger(0);
	private final AtomicInteger idSequence = new AtomicInteger(0);
	private final AtomicBoolean closed = new AtomicBoolean(false);
	private final Object clipStateLock = new Object();

	private ClipRingBuffer ringBuffer;
	private long lastCaptureTimestampMs = Long.MIN_VALUE;
	private long lastCaptureNanos = Long.MIN_VALUE;
	private long postRollDeadlineMs = Long.MAX_VALUE;
	private boolean configuredPrerollActive;
	private int configuredPreSeconds;
	private int configuredFps;
	private PendingClipRequest pendingClipRequest;

	public CaptureSessionCoordinator(CrossInstanceLibrary library, MeltTapeConfig config) {
		this(library, config, DEFAULT_RING_MEMORY_BYTES);
	}

	public CaptureSessionCoordinator(
			CrossInstanceLibrary library,
			MeltTapeConfig config,
			long maxMemoryBytes) {
		this.library = Objects.requireNonNull(library, "library must not be null");
		Objects.requireNonNull(config, "config must not be null");
		if (maxMemoryBytes <= 0L) {
			throw new IllegalArgumentException("maxMemoryBytes must be positive");
		}
		this.maxMemoryBytes = maxMemoryBytes;
		config.sanitize();
		this.configuredPrerollActive = config.isPrerollActive();
		this.configuredPreSeconds = config.preSeconds;
		this.configuredFps = config.targetFps;
		this.ringBuffer = createRingBuffer(config, maxMemoryBytes);
		int encodeThreads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
		this.encodeExecutor = Executors.newFixedThreadPool(encodeThreads, r -> {
			Thread t = new Thread(r, "melt-tape-jpeg-worker");
			t.setDaemon(true);
			t.setPriority(Thread.MIN_PRIORITY);
			return t;
		});
		this.executor = Executors.newSingleThreadExecutor(r -> {
			Thread t = new Thread(r, "melt-tape-encoder");
			t.setDaemon(true);
			t.setPriority(Thread.MIN_PRIORITY);
			return t;
		});
	}

	private static ClipRingBuffer createRingBuffer(MeltTapeConfig cfg, long maxMemoryBytes) {
		if (!cfg.isPrerollActive()) {
			return new ClipRingBuffer(0L, 0, maxMemoryBytes);
		}
		long maxDurationMs = Math.max(1000L, cfg.preSeconds * 1000L);
		int maxFrames = Math.max(10, cfg.preSeconds * cfg.targetFps);
		return new ClipRingBuffer(maxDurationMs, maxFrames, maxMemoryBytes);
	}

	public CrossInstanceLibrary library() {
		return this.library;
	}

	public synchronized boolean shouldCaptureFrame(long nowMs, int targetFps) {
		if (this.closed.get()) {
			return false;
		}
		int safeFps = Math.max(1, targetFps);
		long intervalMs = Math.max(1L, 1000L / safeFps);
		if (this.lastCaptureTimestampMs == Long.MIN_VALUE
				|| (nowMs - this.lastCaptureTimestampMs) >= intervalMs) {
			this.lastCaptureTimestampMs = nowMs;
			return true;
		}
		return false;
	}

	/**
	 * Nanosecond-precision frame pacing with VSync jitter tolerance (1.5 ms) so 60 FPS monitors
	 * do not drop every other frame when vsync wakes slightly under 16.67 ms.
	 */
	public synchronized boolean shouldCaptureFrameNanos(long nowNanos, int targetFps) {
		if (this.closed.get()) {
			return false;
		}
		int safeFps = Math.max(1, targetFps);
		long intervalNs = Math.max(1_000_000L, 1_000_000_000L / safeFps);
		long jitterToleranceNs = Math.min(1_500_000L, intervalNs / 4L);
		if (this.lastCaptureNanos == Long.MIN_VALUE) {
			this.lastCaptureNanos = nowNanos;
			return true;
		}
		long elapsed = nowNanos - this.lastCaptureNanos;
		if (elapsed >= intervalNs - jitterToleranceNs) {
			if (elapsed <= intervalNs * 2L) {
				this.lastCaptureNanos += intervalNs;
			} else {
				this.lastCaptureNanos = nowNanos;
			}
			return true;
		}
		return false;
	}

	public synchronized void reconfigure(MeltTapeConfig config) {
		Objects.requireNonNull(config, "config must not be null");
		config.sanitize();
		boolean nextPreroll = config.isPrerollActive();
		if (nextPreroll != this.configuredPrerollActive
				|| config.preSeconds != this.configuredPreSeconds
				|| config.targetFps != this.configuredFps) {
			this.configuredPrerollActive = nextPreroll;
			this.configuredPreSeconds = config.preSeconds;
			this.configuredFps = config.targetFps;
			this.ringBuffer = createRingBuffer(config, this.maxMemoryBytes);
			this.postRollDeadlineMs = Long.MAX_VALUE;
			synchronized (this.clipStateLock) {
				this.pendingClipRequest = null;
			}
		}
	}

	public int bufferedFrameCount() {
		synchronized (this) {
			return this.ringBuffer.frameCount();
		}
	}

	public boolean isCapturingPostRoll() {
		synchronized (this) {
			return this.ringBuffer.isCapturingPostRoll();
		}
	}

	public synchronized void clearBuffer() {
		this.ringBuffer.clear();
		this.lastCaptureTimestampMs = Long.MIN_VALUE;
		this.lastCaptureNanos = Long.MIN_VALUE;
		this.postRollDeadlineMs = Long.MAX_VALUE;
		synchronized (this.clipStateLock) {
			this.pendingClipRequest = null;
		}
	}

	public synchronized long remainingPostRollMs(long nowMs) {
		if (!this.ringBuffer.isCapturingPostRoll() || this.postRollDeadlineMs == Long.MAX_VALUE) {
			return 0L;
		}
		return Math.max(0L, this.postRollDeadlineMs - nowMs);
	}

	public void tickPostRollDeadline(long nowMs) {
		boolean expired;
		synchronized (this) {
			expired = this.ringBuffer.isCapturingPostRoll()
					&& this.postRollDeadlineMs != Long.MAX_VALUE
					&& nowMs >= this.postRollDeadlineMs;
		}
		if (expired) {
			flushPendingClip(nowMs);
		}
	}

	/**
	 * Queues an ABGR frame from GPU readback to be scaled, JPEG-encoded, and pushed to the clip ring buffer.
	 * Returns {@code false} if the encoder queue is saturated or the coordinator is closed.
	 */
	public boolean submitRawFrameForBuffer(
			int[] abgrPixels,
			int srcW,
			int srcH,
			long timestampMs,
			MeltTapeConfig config,
			CaptureContext context,
			Consumer<SavedMediaResult> onClipSaved) {
		if (this.closed.get() || abgrPixels == null || srcW <= 0 || srcH <= 0) {
			return false;
		}
		if (this.pendingEncodes.get() >= MAX_PENDING_ENCODES) {
			return false;
		}

		final int maxW = config.maxWidth;
		final int maxH = config.maxHeight;
		final float jpegQuality = config.jpegQuality;
		final int fps = config.targetFps;
		this.pendingEncodes.incrementAndGet();

		CompletableFuture<VideoFrame> encodedFuture = CompletableFuture.supplyAsync(() -> {
			try {
				if (srcW <= maxW && srcH <= maxH && (srcW & 1) == 0 && (srcH & 1) == 0) {
					byte[] jpeg = ImageScaler.encodeJpegFromAbgr(abgrPixels, srcW, srcH, jpegQuality);
					return new VideoFrame(timestampMs, srcW, srcH, jpeg);
				}
				ImageScaler.ScaledImage scaled = ImageScaler.convertAndScaleAbgrToArgb(
						abgrPixels, srcW, srcH, maxW, maxH, true);
				byte[] jpeg = ImageScaler.encodeJpeg(scaled.argbPixels(), scaled.width(), scaled.height(), jpegQuality);
				return new VideoFrame(timestampMs, scaled.width(), scaled.height(), jpeg);
			} catch (IOException ex) {
				throw new IllegalStateException("Failed to encode frame", ex);
			}
		}, this.encodeExecutor);

		this.executor.execute(() -> {
			try {
				VideoFrame frame = encodedFuture.join();

				Optional<List<VideoFrame>> completed;
				PendingClipRequest request = null;
				synchronized (CaptureSessionCoordinator.this) {
					this.ringBuffer.pushFrame(frame);
					completed = this.ringBuffer.pollCompletedCapture();
					if (completed.isPresent()) {
						this.postRollDeadlineMs = Long.MAX_VALUE;
						synchronized (this.clipStateLock) {
							request = this.pendingClipRequest;
							this.pendingClipRequest = null;
						}
					}
				}

				if (completed.isPresent()) {
					CaptureContext effectiveCtx = request != null && request.context != null
							? request.context
							: (context != null ? context : new CaptureContext(null, "", "", ""));
					Consumer<SavedMediaResult> effectiveCb = request != null ? request.callback : onClipSaved;
					int effectiveFps = request != null ? request.fps : fps;
					persistCompletedClip(completed.get(), effectiveFps, timestampMs, effectiveCtx, effectiveCb);
				}
			} catch (RuntimeException ex) {
				LOGGER.warn("Failed to process ring-buffer frame", ex);
			} finally {
				this.pendingEncodes.decrementAndGet();
			}
		});
		return true;
	}

	/**
	 * Triggers a ShadowPlay-style instant clip capture combining pre-roll and post-roll frames.
	 */
	public void triggerInstantClip(
			long nowMs,
			int postSeconds,
			int targetFps,
			CaptureContext context,
			Consumer<SavedMediaResult> onClipSaved) {
		if (this.closed.get()) {
			return;
		}
		long postDurationMs = Math.max(0L, postSeconds * 1000L);
		Optional<List<VideoFrame>> immediate;
		synchronized (this) {
			this.ringBuffer.startCapture(nowMs, postDurationMs);
			immediate = this.ringBuffer.pollCompletedCapture();
			if (immediate.isEmpty()) {
				this.postRollDeadlineMs = nowMs + postDurationMs;
				synchronized (this.clipStateLock) {
					this.pendingClipRequest = new PendingClipRequest(context, onClipSaved, targetFps);
				}
			} else {
				this.postRollDeadlineMs = Long.MAX_VALUE;
			}
		}

		if (immediate.isPresent()) {
			List<VideoFrame> frames = immediate.get();
			this.executor.execute(() -> persistCompletedClip(frames, targetFps, nowMs, context, onClipSaved));
		}
	}

	/**
	 * Forces any in-progress post-roll capture to finalize and persist immediately.
	 */
	public void flushPendingClip(long nowMs) {
		if (this.closed.get()) {
			return;
		}
		Optional<List<VideoFrame>> completed;
		PendingClipRequest request = null;
		synchronized (this) {
			this.ringBuffer.finishCaptureNow();
			this.postRollDeadlineMs = Long.MAX_VALUE;
			completed = this.ringBuffer.pollCompletedCapture();
			if (completed.isPresent()) {
				synchronized (this.clipStateLock) {
					request = this.pendingClipRequest;
					this.pendingClipRequest = null;
				}
			}
		}
		if (completed.isPresent()) {
			PendingClipRequest req = request;
			List<VideoFrame> frames = completed.get();
			this.executor.execute(() -> persistCompletedClip(
					frames,
					req != null ? req.fps : this.configuredFps,
					nowMs,
					req != null ? req.context : new CaptureContext(null, null, null, null),
					req != null ? req.callback : null));
		}
	}

	/**
	 * Queues an ABGR screenshot frame to be saved as a PNG photo + thumbnail + scrapbook entry.
	 */
	public boolean submitPhotoCapture(
			int[] abgrPixels,
			int srcW,
			int srcH,
			long nowMs,
			MeltTapeConfig config,
			CaptureContext context,
			Consumer<SavedMediaResult> onPhotoSaved) {
		if (this.closed.get() || abgrPixels == null || srcW <= 0 || srcH <= 0) {
			return false;
		}
		final int maxW = Math.max(1920, config.maxWidth);
		final int maxH = Math.max(1080, config.maxHeight);

		this.executor.execute(() -> {
			try {
				int[] argb = ImageScaler.abgrToArgbInPlace(abgrPixels);
				ImageScaler.ScaledImage scaled = ImageScaler.scaleToFitInPlace(argb, srcW, srcH, maxW, maxH, false);
				byte[] pngBytes = ImageScaler.encodePng(scaled.argbPixels(), scaled.width(), scaled.height());
				byte[] thumbBytes = ImageScaler.encodeThumbnailPng(
						scaled.argbPixels(), scaled.width(), scaled.height(), THUMB_MAX_WIDTH, THUMB_MAX_HEIGHT);

				String entryId = generateEntryId(nowMs);
				Path entryDir = this.library.entryDirectory(entryId);
				this.library.ensureDirectories();
				Files.createDirectories(entryDir);

				Path photoFile = entryDir.resolve("photo.png");
				Path thumbFile = entryDir.resolve("thumb.png");
				writeBytesAtomically(photoFile, pngBytes);
				writeBytesAtomically(thumbFile, thumbBytes);

				ScrapbookEntryMetadata metadata = buildMetadata(
						entryId, EntryKind.PHOTO, nowMs, context,
						"photo.png", "thumb.png", 0L, scaled.width(), scaled.height(), 0);
				this.library.createEntry(metadata);
				this.library.saveBook(entryId, createDefaultBook("photo", "photo.png"));

				if (onPhotoSaved != null) {
					onPhotoSaved.accept(new SavedMediaResult(entryId, EntryKind.PHOTO, photoFile, 1, 0L));
				}
			} catch (IOException | RuntimeException ex) {
				LOGGER.warn("Failed to persist photo capture", ex);
			}
		});
		return true;
	}

	public String generateEntryId(long epochMs) {
		int seq = this.idSequence.incrementAndGet() & 0xFFFF;
		return "mt_" + ID_TIME_FORMAT.format(Instant.ofEpochMilli(Math.max(0L, epochMs))) + "_"
				+ String.format("%04x", seq);
	}

	private void persistCompletedClip(
			List<VideoFrame> frames,
			int fps,
			long nowMs,
			CaptureContext context,
			Consumer<SavedMediaResult> onClipSaved) {
		if (frames == null || frames.isEmpty()) {
			LOGGER.debug("Skipping empty completed clip capture");
			return;
		}
		try {
			VideoFrame first = frames.get(0);
			VideoFrame last = frames.get(frames.size() - 1);
			long durationMs = Math.max(0L, last.timestampMs() - first.timestampMs());
			int safeFps = Math.max(1, fps);
			if (frames.size() >= 2 && durationMs >= 500L) {
				int measuredFps = (int) Math.round((frames.size() - 1) * 1000.0 / durationMs);
				safeFps = Math.max(1, Math.min(safeFps, measuredFps));
			}

			String entryId = generateEntryId(nowMs);
			Path entryDir = this.library.entryDirectory(entryId);
			this.library.ensureDirectories();
			Files.createDirectories(entryDir);

			Path clipFile = entryDir.resolve("clip.sbclip");
			SbClipCodec.write(clipFile, first.width(), first.height(), safeFps, frames);

			VideoFrame thumbSource = frames.get(frames.size() / 2);
			byte[] thumbBytes = encodeThumbFromJpeg(thumbSource.jpegBytes());
			Path thumbFile = entryDir.resolve("thumb.png");
			writeBytesAtomically(thumbFile, thumbBytes);

			ScrapbookEntryMetadata metadata = buildMetadata(
					entryId, EntryKind.CLIP, nowMs, context,
					"clip.sbclip", "thumb.png", durationMs, first.width(), first.height(), safeFps);
			this.library.createEntry(metadata);
			this.library.saveBook(entryId, createDefaultBook("clip", "clip.sbclip"));

			if (onClipSaved != null) {
				onClipSaved.accept(new SavedMediaResult(entryId, EntryKind.CLIP, clipFile, frames.size(), durationMs));
			}
		} catch (IOException | RuntimeException ex) {
			LOGGER.warn("Failed to persist completed clip", ex);
		}
	}

	private static byte[] encodeThumbFromJpeg(byte[] jpegBytes) throws IOException {
		var buffered = ImageIO.read(new ByteArrayInputStream(jpegBytes));
		if (buffered == null) {
			throw new IOException("Failed to decode JPEG thumbnail frame");
		}
		int w = buffered.getWidth();
		int h = buffered.getHeight();
		int[] argb = buffered.getRGB(0, 0, w, h, null, 0, w);
		return ImageScaler.encodeThumbnailPng(argb, w, h, THUMB_MAX_WIDTH, THUMB_MAX_HEIGHT);
	}

	private static ScrapbookEntryMetadata buildMetadata(
			String entryId,
			EntryKind kind,
			long createdEpochMs,
			CaptureContext context,
			String mediaFileName,
			String thumbFileName,
			long durationMs,
			int width,
			int height,
			int fps) {
		CaptureContext ctx = context != null ? context : new CaptureContext(null, null, null, null);
		ScrapbookEntryMetadata meta = new ScrapbookEntryMetadata();
		meta.id = entryId;
		meta.kind = kind;
		meta.createdEpochMs = createdEpochMs;
		if (!ctx.exactTitle().isEmpty()) {
			meta.title = ctx.exactTitle();
		} else {
			String baseTitle = !ctx.titlePrefix().isEmpty()
					? ctx.titlePrefix()
					: ctx.world().displayName();
			meta.title = baseTitle + (kind == EntryKind.CLIP ? " Clip" : " Photo");
		}
		meta.world = ctx.world();
		meta.instanceId = ctx.instanceId();
		meta.instanceName = ctx.instanceName();
		meta.dimension = ctx.dimension();
		meta.biome = ctx.biome();
		meta.tags = new ArrayList<>(ctx.tags());
		meta.mediaFileName = mediaFileName;
		meta.thumbnailFileName = thumbFileName;
		meta.durationMs = durationMs;
		meta.width = width;
		meta.height = height;
		meta.fps = fps;
		meta.playerName = ctx.playerName();
		meta.armorSnapshot = new java.util.LinkedHashMap<>(ctx.armorSnapshot());
		meta.nearbyPlayers = new ArrayList<>(ctx.nearbyPlayers());
		if (ctx.extraFields() != null && !ctx.extraFields().isEmpty()) {
			meta.extraFields = new java.util.LinkedHashMap<>(ctx.extraFields());
		}
		meta.sanitize();
		return meta;
	}

	private static CanvasBook createDefaultBook(String widgetTypeId, String mediaFileName) {
		CanvasBook book = new CanvasBook();
		book.addWidget(0, new CanvasWidget(
				"primary_media",
				widgetTypeId,
				0.08,
				0.10,
				0.84,
				0.64,
				0.0f,
				1,
				"polaroid",
				Map.of("media", mediaFileName)));
		return book;
	}

	private static void writeBytesAtomically(Path target, byte[] bytes) throws IOException {
		Path parent = target.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		Path tmp = Files.createTempFile(parent, target.getFileName().toString() + ".", ".tmp");
		try {
			Files.write(tmp, bytes);
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(tmp);
		}
	}

	@Override
	public void close() {
		if (this.closed.compareAndSet(false, true)) {
			this.encodeExecutor.shutdown();
			this.executor.shutdown();
			try {
				if (!this.encodeExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
					this.encodeExecutor.shutdownNow();
				}
				if (!this.executor.awaitTermination(5, TimeUnit.SECONDS)) {
					this.executor.shutdownNow();
				}
			} catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				this.encodeExecutor.shutdownNow();
				this.executor.shutdownNow();
			}
		}
	}

	private record PendingClipRequest(
			CaptureContext context,
			Consumer<SavedMediaResult> callback,
			int fps) {
	}
}
