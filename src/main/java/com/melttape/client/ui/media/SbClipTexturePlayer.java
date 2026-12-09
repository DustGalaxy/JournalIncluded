package com.melttape.client.ui.media;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.TexId;
import com.melttape.core.media.ImageScaler;
import com.melttape.core.media.SbClipCodec;
import com.melttape.core.media.VideoFrame;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.CustomAssetCatalog;
import com.melttape.core.storage.EmbeddedAssetPool;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Autonomous GPU texture player for Melt Tape {@code photo.png} and {@code .sbclip} recordings.
 * Maintains per-widget texture slots, decodes frames off the render thread, and safely disposes
 * {@link DynamicTexture} resources on close or entry switch.
 */
public final class SbClipTexturePlayer implements AutoCloseable {
	private static final Logger LOGGER = LoggerFactory.getLogger(MeltTapeClientMod.MOD_ID);

	private record DecodedFrame(int frameIndex, int width, int height, int[] argbPixels) {
	}

	private static final class MediaSlot {
		final String key;
		final TexId textureId;
		SbClipCodec.SbClipReader clipReader;
		DynamicTexture texture;
		int mediaWidth = 0;
		int mediaHeight = 0;
		int currentFrameIndex = -1;
		volatile int requestedFrameIndex = -1;
		long playheadMs = 0L;
		long totalDurationMs = 0L;
		long loopStartMs = 0L;
		long loopEndMs = 0L;
		boolean playing = false;
		final AtomicBoolean decodeInFlight = new AtomicBoolean(false);
		final AtomicReference<DecodedFrame> pendingFrame = new AtomicReference<>();

		MediaSlot(String key, TexId textureId) {
			this.key = key;
			this.textureId = textureId;
		}
	}

	private static final int MAX_MEDIA_SLOTS = 16;
	private static final int MAX_THUMB_CACHE = 24;
	private static final int MAX_CUSTOM_ASSET_CACHE = 96;
	private static final int MAX_PLAYBACK_WIDTH = 960;
	private static final int MAX_PLAYBACK_HEIGHT = 540;

	private final Map<String, MediaSlot> slots = new LinkedHashMap<>(24, 0.75f, true);
	private final Map<String, MediaSlot> thumbSlots = new LinkedHashMap<>();
	private final Map<String, MediaSlot> customAssetSlots = new LinkedHashMap<>();
	private final AtomicInteger slotSeq = new AtomicInteger(0);
	private ExecutorService decoderExecutor;

	private String activeEntryId = "";

	private synchronized ExecutorService ensureExecutor() {
		if (this.decoderExecutor == null || this.decoderExecutor.isShutdown() || this.decoderExecutor.isTerminated()) {
			this.decoderExecutor = Executors.newSingleThreadExecutor(r -> {
				Thread t = new Thread(r, "melt-tape-decoder");
				t.setDaemon(true);
				return t;
			});
		}
		return this.decoderExecutor;
	}

	public static String mediaKey(ScrapbookEntryMetadata entry, CanvasWidget widget) {
		String targetEntryId = widget != null && widget.properties != null
				? widget.properties.getOrDefault("entryId", "")
				: "";
		if (targetEntryId.isBlank() && widget != null && widget.properties != null) {
			String embeddedHash = widget.properties.getOrDefault("embeddedHash", "").trim();
			if (!embeddedHash.isEmpty()) {
				return "embedded:" + embeddedHash;
			}
		}
		if (targetEntryId.isBlank() && entry != null && entry.id != null) {
			targetEntryId = entry.id;
		}
		if (targetEntryId.isBlank()) {
			return "";
		}
		String widgetMedia = widget != null && widget.properties != null
				? widget.properties.getOrDefault("media", "")
				: "";
		String fileName = !widgetMedia.isBlank() ? widgetMedia
				: (entry != null && !entry.mediaFileName.isBlank()
						? entry.mediaFileName
						: (entry != null ? entry.thumbnailFileName : ""));
		return fileName.isBlank() ? "" : targetEntryId + "/" + fileName;
	}

	public void syncActiveEntry(String entryId) {
		String next = entryId == null ? "" : entryId;
		if (Objects.equals(this.activeEntryId, next)) {
			return;
		}
		this.activeEntryId = next;
	}

	public TexId textureIdFor(CrossInstanceLibrary library, ScrapbookEntryMetadata entry, CanvasWidget widget) {
		if (entry == null || entry.id == null || entry.id.isBlank()) {
			return null;
		}
		return textureIdFor(library, entry.id, entry, widget);
	}

	public TexId textureIdFor(
			CrossInstanceLibrary library,
			String contextKey,
			ScrapbookEntryMetadata fallbackEntry,
			CanvasWidget widget) {
		if (contextKey == null || contextKey.isBlank()) {
			return null;
		}
		String key = mediaKey(fallbackEntry, widget);
		if (key.isEmpty()) {
			return null;
		}
		MediaSlot slot = this.slots.get(key);
		if (slot == null) {
			evictSlotIfFull();
			slot = createAndLoadSlot(library, fallbackEntry, widget, key);
		}
		flushPendingUpload(slot);
		return slot.texture != null ? slot.textureId : null;
	}

	public void play(String key) {
		if (key == null || key.isEmpty()) {
			return;
		}
		MediaSlot slot = this.slots.get(key);
		if (slot != null && slot.clipReader != null && slot.clipReader.frameCount() > 1) {
			slot.playing = true;
		}
	}

	public void pause(String key) {
		if (key == null || key.isEmpty()) {
			return;
		}
		MediaSlot slot = this.slots.get(key);
		if (slot != null) {
			slot.playing = false;
		}
	}

	public void pauseAll() {
		for (MediaSlot slot : this.slots.values()) {
			slot.playing = false;
		}
	}

	private void evictSlotIfFull() {
		if (this.slots.size() < MAX_MEDIA_SLOTS) {
			return;
		}
		String victimKey = null;
		for (Map.Entry<String, MediaSlot> e : this.slots.entrySet()) {
			if (!e.getValue().playing) {
				victimKey = e.getKey();
				break;
			}
		}
		if (victimKey == null && !this.slots.isEmpty()) {
			victimKey = this.slots.keySet().iterator().next();
		}
		if (victimKey != null) {
			MediaSlot victim = this.slots.remove(victimKey);
			if (victim != null) {
				disposeSlot(victim);
			}
		}
	}

	private void disposeSlot(MediaSlot slot) {
		slot.playing = false;
		slot.pendingFrame.set(null);
		if (slot.clipReader != null) {
			try {
				slot.clipReader.close();
			} catch (IOException ex) {
				LOGGER.debug("Failed to close SbClipReader", ex);
			}
			slot.clipReader = null;
		}
		Minecraft mc = Minecraft.getInstance();
		releaseSlotTexture(slot, mc != null ? mc.getTextureManager() : null);
	}

	public boolean isPlaying(String key) {
		MediaSlot slot = this.slots.get(key);
		return slot != null && slot.playing;
	}

	public long playheadMs(String key) {
		MediaSlot slot = this.slots.get(key);
		return slot != null ? slot.playheadMs : 0L;
	}

	public long totalDurationMs(String key) {
		MediaSlot slot = this.slots.get(key);
		return slot != null ? slot.totalDurationMs : 0L;
	}

	public int mediaWidth(String key) {
		MediaSlot slot = this.slots.get(key);
		return slot != null ? slot.mediaWidth : 0;
	}

	public int mediaHeight(String key) {
		MediaSlot slot = this.slots.get(key);
		return slot != null ? slot.mediaHeight : 0;
	}

	public void togglePlay(String key) {
		MediaSlot slot = this.slots.get(key);
		if (slot == null || slot.clipReader == null || slot.clipReader.frameCount() <= 1) {
			return;
		}
		slot.playing = !slot.playing;
	}

	public int frameCount(String key) {
		MediaSlot slot = this.slots.get(key);
		return slot != null && slot.clipReader != null ? slot.clipReader.frameCount() : 0;
	}

	public int currentFrameIndex(String key) {
		MediaSlot slot = this.slots.get(key);
		if (slot == null || slot.clipReader == null) {
			return 0;
		}
		return slot.currentFrameIndex >= 0 ? slot.currentFrameIndex : 0;
	}

	public void stepFrame(String key, int delta) {
		MediaSlot slot = this.slots.get(key);
		if (slot == null || slot.clipReader == null || slot.clipReader.frameCount() <= 0) {
			return;
		}
		slot.playing = false;
		int count = slot.clipReader.frameCount();
		int curIdx = slot.currentFrameIndex >= 0
				? slot.currentFrameIndex
				: Math.max(0, slot.clipReader.findFrameIndexAtTime(slot.playheadMs));
		int nextIdx = Math.clamp(curIdx + delta, 0, count - 1);
		slot.playheadMs = slot.clipReader.indexEntry(nextIdx).relativeTimestampMs();
		requestFrameAtPlayhead(slot);
	}

	public void seekFraction(String key, double fraction) {
		MediaSlot slot = this.slots.get(key);
		if (slot == null || slot.clipReader == null || slot.totalDurationMs <= 0L) {
			return;
		}
		double clamped = Math.max(0.0, Math.min(1.0, fraction));
		slot.playheadMs = Math.round(clamped * slot.totalDurationMs);
		requestFrameAtPlayhead(slot);
	}

	public void setLoopRange(String key, long startMs, long endMs) {
		if (key == null || key.isEmpty()) {
			return;
		}
		MediaSlot slot = this.slots.get(key);
		if (slot == null) {
			return;
		}
		long lo = Math.max(0L, Math.min(startMs, endMs));
		long hi = Math.max(lo, Math.max(startMs, endMs));
		slot.loopStartMs = lo;
		slot.loopEndMs = hi;
		if (hi > lo && (slot.playheadMs < lo || slot.playheadMs > hi)) {
			slot.playheadMs = lo;
			requestFrameAtPlayhead(slot);
		}
	}

	public void clearLoopRange(String key) {
		if (key == null || key.isEmpty()) {
			return;
		}
		MediaSlot slot = this.slots.get(key);
		if (slot != null) {
			slot.loopStartMs = 0L;
			slot.loopEndMs = 0L;
		}
	}

	public void invalidateClip(String mediaKey, String entryId) {
		if (mediaKey != null && !mediaKey.isEmpty()) {
			MediaSlot slot = this.slots.remove(mediaKey);
			if (slot != null) {
				disposeSlot(slot);
			}
		}
		invalidateThumbnail(entryId);
	}

	public void invalidateThumbnail(String entryId) {
		if (entryId == null || entryId.isBlank()) {
			return;
		}
		MediaSlot thumb = this.thumbSlots.remove(entryId);
		if (thumb != null) {
			thumb.pendingFrame.set(null);
			Minecraft mc = Minecraft.getInstance();
			releaseSlotTexture(thumb, mc != null ? mc.getTextureManager() : null);
		}
	}

	public TexId thumbTextureIdFor(CrossInstanceLibrary library, ScrapbookEntryMetadata entry) {
		if (library == null || entry == null || entry.id == null || entry.id.isBlank()) {
			return null;
		}
		MediaSlot slot = this.thumbSlots.get(entry.id);
		if (slot == null) {
			if (this.thumbSlots.size() >= MAX_THUMB_CACHE) {
				Iterator<Map.Entry<String, MediaSlot>> it = this.thumbSlots.entrySet().iterator();
				if (it.hasNext()) {
					MediaSlot oldest = it.next().getValue();
					Minecraft mc = Minecraft.getInstance();
					releaseSlotTexture(oldest, mc != null ? mc.getTextureManager() : null);
					it.remove();
				}
			}
			TexId texId = McCompat.texId(
					MeltTapeClientMod.MOD_ID, "thumb_slot_" + this.slotSeq.incrementAndGet());
			slot = new MediaSlot("thumb:" + entry.id, texId);
			this.thumbSlots.put(entry.id, slot);

			Path entryDir = library.entryDirectory(entry.id);
			String thumbName = !entry.thumbnailFileName.isBlank() ? entry.thumbnailFileName : "thumb.png";
			Path thumbPath = entryDir.resolve(thumbName);
			if (!Files.isRegularFile(thumbPath) && !entry.mediaFileName.isBlank() && !entry.mediaFileName.endsWith(".sbclip")) {
				thumbPath = entryDir.resolve(entry.mediaFileName);
			}
			if (Files.isRegularFile(thumbPath)) {
				requestStaticImageDecode(slot, thumbPath);
			}
		}
		flushPendingUpload(slot);
		return slot.texture != null ? slot.textureId : null;
	}

	public TexId customAssetTextureId(Path pngPath) {
		if (pngPath == null) {
			return null;
		}
		String key = pngPath.toAbsolutePath().normalize().toString();
		MediaSlot slot = getOrCreateCustomSlot(key);
		if (slot.decodeInFlight.get() == false && slot.texture == null && slot.pendingFrame.get() == null && Files.isRegularFile(pngPath)) {
			requestBytesDecode(slot, () -> Files.readAllBytes(pngPath), pngPath.toString());
		}
		flushPendingUpload(slot);
		return slot.texture != null ? slot.textureId : null;
	}

	public TexId customAssetTextureId(CustomAssetCatalog.StickerAsset asset) {
		if (asset == null) {
			return null;
		}
		return switch (asset.sourceKind()) {
			case RESOURCE_LOCATION -> McCompat.tryParseTexId(asset.resourceId());
			case FILE -> customAssetTextureId(asset.fileOrZipPath());
			case ZIP_ENTRY -> {
				if (asset.fileOrZipPath() == null || asset.zipEntryName().isBlank()) {
					yield null;
				}
				String key = "zip:" + asset.fileOrZipPath().toAbsolutePath().normalize() + "#" + asset.zipEntryName();
				MediaSlot slot = getOrCreateCustomSlot(key);
				if (!slot.decodeInFlight.get() && slot.texture == null && slot.pendingFrame.get() == null
						&& Files.isRegularFile(asset.fileOrZipPath())) {
					requestBytesDecode(slot, () -> CustomAssetCatalog.readStickerBytes(asset), key);
				}
				flushPendingUpload(slot);
				yield slot.texture != null ? slot.textureId : null;
			}
		};
	}

	public void clearCustomAssetCache() {
		Minecraft mc = Minecraft.getInstance();
		TextureManager manager = mc != null ? mc.getTextureManager() : null;
		for (MediaSlot slot : this.customAssetSlots.values()) {
			releaseSlotTexture(slot, manager);
		}
		this.customAssetSlots.clear();
	}

	private MediaSlot getOrCreateCustomSlot(String key) {
		MediaSlot slot = this.customAssetSlots.get(key);
		if (slot == null) {
			if (this.customAssetSlots.size() >= MAX_CUSTOM_ASSET_CACHE) {
				Iterator<Map.Entry<String, MediaSlot>> it = this.customAssetSlots.entrySet().iterator();
				if (it.hasNext()) {
					MediaSlot oldest = it.next().getValue();
					Minecraft mc = Minecraft.getInstance();
					releaseSlotTexture(oldest, mc != null ? mc.getTextureManager() : null);
					it.remove();
				}
			}
			TexId texId = McCompat.texId(
					MeltTapeClientMod.MOD_ID, "custom_asset_" + this.slotSeq.incrementAndGet());
			slot = new MediaSlot("asset:" + key, texId);
			this.customAssetSlots.put(key, slot);
		}
		return slot;
	}

	public void tick(long deltaMs) {
		long step = Math.max(1L, deltaMs);
		for (MediaSlot slot : this.slots.values()) {
			if (slot.playing && slot.clipReader != null && slot.totalDurationMs > 0L) {
				slot.playheadMs += step;
				if (slot.loopEndMs > slot.loopStartMs) {
					if (slot.playheadMs < slot.loopStartMs || slot.playheadMs > slot.loopEndMs) {
						slot.playheadMs = slot.loopStartMs;
					}
				} else if (slot.playheadMs > slot.totalDurationMs) {
					slot.playheadMs = 0L;
				}
				requestFrameAtPlayhead(slot);
			}
			flushPendingUpload(slot);
		}
		for (MediaSlot thumb : this.thumbSlots.values()) {
			flushPendingUpload(thumb);
		}
		for (MediaSlot asset : this.customAssetSlots.values()) {
			flushPendingUpload(asset);
		}
	}

	private MediaSlot createAndLoadSlot(
			CrossInstanceLibrary library,
			ScrapbookEntryMetadata entry,
			CanvasWidget widget,
			String key) {
		TexId texId = McCompat.texId(
				MeltTapeClientMod.MOD_ID, "media_slot_" + this.slotSeq.incrementAndGet());
		MediaSlot slot = new MediaSlot(key, texId);
		this.slots.put(key, slot);

		try {
			if (key.startsWith("embedded:")) {
				String hash = key.substring("embedded:".length());
				if (EmbeddedAssetPool.isValidHash(hash)) {
					Path embPath = library.embeddedPool().pathForHash(hash);
					if (Files.isRegularFile(embPath)) {
						requestStaticImageDecode(slot, embPath);
					}
				}
				return slot;
			}
			String targetEntryId = widget != null && widget.properties != null
					? widget.properties.getOrDefault("entryId", "")
					: "";
			if (targetEntryId.isBlank()) {
				targetEntryId = entry.id;
			}
			Path entryDir = library.entryDirectory(targetEntryId);
			String widgetMedia = widget != null && widget.properties != null
					? widget.properties.getOrDefault("media", "")
					: "";
			String mediaName = !widgetMedia.isBlank() ? widgetMedia : entry.mediaFileName;

			boolean looksLikeClip = mediaName.endsWith(".sbclip")
					|| ("clip".equals(widget != null ? widget.typeId : "") && !mediaName.endsWith(".png"));
			if (looksLikeClip && !mediaName.isBlank()) {
				Path clipPath = entryDir.resolve(mediaName);
				if (Files.isRegularFile(clipPath)) {
					slot.clipReader = new SbClipCodec.SbClipReader(clipPath);
					slot.totalDurationMs = Math.max(1L, slot.clipReader.header().totalDurationMs());
					slot.playheadMs = 0L;
					slot.playing = false;
					requestFrameAtPlayhead(slot);
					return slot;
				}
			}

			String imageName = !mediaName.isBlank() ? mediaName : entry.thumbnailFileName;
			Path imagePath = !imageName.isBlank() ? entryDir.resolve(imageName) : null;
			if (imagePath == null || !Files.isRegularFile(imagePath)) {
				Path thumbFallback = entryDir.resolve("thumb.png");
				imagePath = Files.isRegularFile(thumbFallback) ? thumbFallback : null;
			}
			if (imagePath != null) {
				requestStaticImageDecode(slot, imagePath);
			}
		} catch (IOException | RuntimeException ex) {
			LOGGER.warn("Failed to open media slot {}", key, ex);
		}
		return slot;
	}

	@FunctionalInterface
	private interface ByteLoader {
		byte[] load() throws IOException;
	}

	private void requestStaticImageDecode(MediaSlot slot, Path imagePath) {
		requestBytesDecode(slot, () -> Files.readAllBytes(imagePath), imagePath.toString());
	}

	private void requestBytesDecode(MediaSlot slot, ByteLoader loader, String label) {
		if (!slot.decodeInFlight.compareAndSet(false, true)) {
			return;
		}
		ensureExecutor().execute(() -> {
			try {
				byte[] bytes = loader.load();
				DecodedFrame decoded = decodeImageBytes(0, bytes, false);
				slot.pendingFrame.set(decoded);
			} catch (IOException | RuntimeException ex) {
				LOGGER.warn("Failed to decode image {}", label, ex);
			} finally {
				slot.decodeInFlight.set(false);
			}
		});
	}

	private void requestFrameAtPlayhead(MediaSlot slot) {
		if (slot.clipReader == null || slot.clipReader.frameCount() == 0) {
			return;
		}
		int idx = slot.clipReader.findFrameIndexAtTime(slot.playheadMs);
		if (idx < 0 || idx == slot.currentFrameIndex || idx == slot.requestedFrameIndex) {
			return;
		}
		slot.requestedFrameIndex = idx;
		if (!slot.decodeInFlight.compareAndSet(false, true)) {
			return;
		}
		scheduleClipDecode(slot);
	}

	private void scheduleClipDecode(MediaSlot slot) {
		ensureExecutor().execute(() -> {
			int lastDecodedIdx = -1;
			try {
				while (true) {
					int targetIdx = slot.requestedFrameIndex;
					SbClipCodec.SbClipReader reader = slot.clipReader;
					if (reader == null || targetIdx < 0 || targetIdx == lastDecodedIdx) {
						break;
					}
					VideoFrame frame = reader.readFrame(targetIdx);
					DecodedFrame decoded = decodeImageBytes(targetIdx, frame.jpegBytes(), true);
					lastDecodedIdx = targetIdx;
					slot.pendingFrame.set(decoded);
					if (slot.requestedFrameIndex == targetIdx) {
						break;
					}
				}
			} catch (IOException | RuntimeException ex) {
				LOGGER.warn("Failed to decode .sbclip frame for {}", slot.key, ex);
				slot.playing = false;
			} finally {
				slot.decodeInFlight.set(false);
				int pendingIdx = slot.requestedFrameIndex;
				if (pendingIdx >= 0 && pendingIdx != lastDecodedIdx && slot.clipReader != null
						&& slot.decodeInFlight.compareAndSet(false, true)) {
					scheduleClipDecode(slot);
				}
			}
		});
	}

	private static DecodedFrame decodeImageBytes(
			int frameIndex,
			byte[] encodedBytes,
			boolean downscaleForPlayback) throws IOException {
		BufferedImage buffered = ImageIO.read(new ByteArrayInputStream(encodedBytes));
		if (buffered == null) {
			throw new IOException("Unsupported image bytes");
		}
		int w = buffered.getWidth();
		int h = buffered.getHeight();
		int[] argb = extractArgbPixels(buffered, w, h);
		if (downscaleForPlayback && (w > MAX_PLAYBACK_WIDTH || h > MAX_PLAYBACK_HEIGHT)) {
			ImageScaler.ScaledImage scaled = ImageScaler.scaleToFitInPlace(
					argb, w, h, MAX_PLAYBACK_WIDTH, MAX_PLAYBACK_HEIGHT, false);
			return new DecodedFrame(frameIndex, scaled.width(), scaled.height(), scaled.argbPixels());
		}
		return new DecodedFrame(frameIndex, w, h, argb);
	}

	private static int[] extractArgbPixels(BufferedImage buffered, int w, int h) {
		int pixelCount = w * h;
		int type = buffered.getType();
		if (type == BufferedImage.TYPE_3BYTE_BGR
				&& buffered.getRaster().getDataBuffer() instanceof DataBufferByte byteBuf) {
			byte[] src = byteBuf.getData();
			if (src.length >= pixelCount * 3) {
				int[] argb = new int[pixelCount];
				for (int i = 0, j = 0; i < pixelCount; i++, j += 3) {
					int b = src[j] & 0xFF;
					int g = src[j + 1] & 0xFF;
					int r = src[j + 2] & 0xFF;
					argb[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
				}
				return argb;
			}
		}
		if ((type == BufferedImage.TYPE_INT_ARGB || type == BufferedImage.TYPE_INT_RGB)
				&& buffered.getRaster().getDataBuffer() instanceof DataBufferInt intBuf) {
			int[] src = intBuf.getData();
			if (src.length >= pixelCount) {
				int[] argb = new int[pixelCount];
				if (type == BufferedImage.TYPE_INT_RGB) {
					for (int i = 0; i < pixelCount; i++) {
						argb[i] = 0xFF000000 | src[i];
					}
				} else {
					System.arraycopy(src, 0, argb, 0, pixelCount);
				}
				return argb;
			}
		}
		return buffered.getRGB(0, 0, w, h, null, 0, w);
	}

	private void flushPendingUpload(MediaSlot slot) {
		DecodedFrame frame = slot.pendingFrame.getAndSet(null);
		if (frame == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getTextureManager() == null) {
			return;
		}
		if (slot.texture != null && slot.mediaWidth == frame.width() && slot.mediaHeight == frame.height()) {
			NativeImage existing = slot.texture.getPixels();
			if (existing != null) {
				writeArgbPixels(existing, frame.width(), frame.height(), frame.argbPixels());
				slot.texture.upload();
				slot.currentFrameIndex = frame.frameIndex();
				return;
			}
		}

		NativeImage nativeImage = new NativeImage(frame.width(), frame.height(), false);
		writeArgbPixels(nativeImage, frame.width(), frame.height(), frame.argbPixels());
		releaseSlotTexture(slot, mc.getTextureManager());
		slot.texture = McCompat.createDynamicTexture("melt_tape_" + slot.key, nativeImage);
		McCompat.registerTexture(mc.getTextureManager(), slot.textureId, slot.texture);
		slot.mediaWidth = frame.width();
		slot.mediaHeight = frame.height();
		slot.currentFrameIndex = frame.frameIndex();
	}

	private static void writeArgbPixels(NativeImage target, int width, int height, int[] argb) {
		for (int y = 0; y < height; y++) {
			int row = y * width;
			for (int x = 0; x < width; x++) {
				McCompat.setPixelArgb(target, x, y, argb[row + x]);
			}
		}
	}

	public void clearMedia() {
		this.activeEntryId = "";
		Minecraft mc = Minecraft.getInstance();
		TextureManager manager = mc != null ? mc.getTextureManager() : null;
		Iterator<MediaSlot> it = this.slots.values().iterator();
		while (it.hasNext()) {
			MediaSlot slot = it.next();
			slot.playing = false;
			slot.pendingFrame.set(null);
			if (slot.clipReader != null) {
				try {
					slot.clipReader.close();
				} catch (IOException ex) {
					LOGGER.debug("Failed to close SbClipReader", ex);
				}
				slot.clipReader = null;
			}
			releaseSlotTexture(slot, manager);
			it.remove();
		}
	}

	private static void releaseSlotTexture(MediaSlot slot, TextureManager manager) {
		if (slot.texture != null) {
			if (manager != null) {
				McCompat.releaseTexture(manager, slot.textureId);
			}
			slot.texture.close();
			slot.texture = null;
		}
	}

	@Override
	public void close() {
		synchronized (this) {
			if (this.decoderExecutor != null) {
				this.decoderExecutor.shutdownNow();
				this.decoderExecutor = null;
			}
		}
		clearMedia();
		Minecraft mc = Minecraft.getInstance();
		TextureManager manager = mc != null ? mc.getTextureManager() : null;
		releaseCacheMap(this.thumbSlots, manager);
		releaseCacheMap(this.customAssetSlots, manager);
	}

	private static void releaseCacheMap(Map<String, MediaSlot> map, TextureManager manager) {
		Iterator<MediaSlot> it = map.values().iterator();
		while (it.hasNext()) {
			MediaSlot slot = it.next();
			slot.pendingFrame.set(null);
			releaseSlotTexture(slot, manager);
			it.remove();
		}
	}
}
