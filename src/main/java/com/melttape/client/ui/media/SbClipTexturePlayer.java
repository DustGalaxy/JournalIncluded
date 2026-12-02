package com.melttape.client.ui.media;

import com.melttape.MeltTapeClientMod;
import com.melttape.core.media.SbClipCodec;
import com.melttape.core.media.VideoFrame;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Autonomous GPU texture player for Melt Tape {@code photo.png} and {@code .sbclip} recordings.
 * Safely allocates and releases {@link DynamicTexture} instances on the Minecraft {@link TextureManager}.
 */
public final class SbClipTexturePlayer implements AutoCloseable {
	private static final Logger LOGGER = LoggerFactory.getLogger(MeltTapeClientMod.MOD_ID);
	private static final Identifier TEXTURE_ID =
			Identifier.fromNamespaceAndPath(MeltTapeClientMod.MOD_ID, "active_media_preview");

	private String loadedEntryId = "";
	private SbClipCodec.SbClipReader clipReader;
	private DynamicTexture activeTexture;
	private int mediaWidth = 0;
	private int mediaHeight = 0;
	private int currentFrameIndex = -1;
	private long playheadMs = 0L;
	private long totalDurationMs = 0L;
	private boolean playing = false;

	public Identifier textureId() {
		return this.activeTexture != null ? TEXTURE_ID : null;
	}

	public int mediaWidth() {
		return this.mediaWidth;
	}

	public int mediaHeight() {
		return this.mediaHeight;
	}

	public boolean isPlaying() {
		return this.playing;
	}

	public boolean isClip() {
		return this.clipReader != null;
	}

	public long playheadMs() {
		return this.playheadMs;
	}

	public long totalDurationMs() {
		return this.totalDurationMs;
	}

	public int currentFrameIndex() {
		return this.currentFrameIndex;
	}

	public int totalFrames() {
		return this.clipReader != null ? this.clipReader.frameCount() : (this.activeTexture != null ? 1 : 0);
	}

	public void togglePlay() {
		if (this.clipReader == null || this.clipReader.frameCount() <= 1) {
			return;
		}
		this.playing = !this.playing;
	}

	public void seekFraction(double fraction) {
		if (this.clipReader == null || this.totalDurationMs <= 0L) {
			return;
		}
		double clamped = Math.max(0.0, Math.min(1.0, fraction));
		this.playheadMs = Math.round(clamped * this.totalDurationMs);
		uploadFrameAtPlayhead();
	}

	public void loadEntry(CrossInstanceLibrary library, ScrapbookEntryMetadata entry) {
		if (entry == null || entry.id == null || entry.id.isBlank()) {
			clearMedia();
			return;
		}
		if (Objects.equals(this.loadedEntryId, entry.id)) {
			return;
		}
		clearMedia();
		this.loadedEntryId = entry.id;

		try {
			Path entryDir = library.entryDirectory(entry.id);
			if (entry.kind == EntryKind.CLIP && !entry.mediaFileName.isBlank()) {
				Path clipPath = entryDir.resolve(entry.mediaFileName);
				if (Files.isRegularFile(clipPath)) {
					this.clipReader = new SbClipCodec.SbClipReader(clipPath);
					this.totalDurationMs = Math.max(1L, this.clipReader.header().totalDurationMs());
					this.playheadMs = 0L;
					this.playing = false;
					uploadFrameAtPlayhead();
					return;
				}
			}

			String imageName = !entry.mediaFileName.isBlank() ? entry.mediaFileName : entry.thumbnailFileName;
			if (!imageName.isBlank()) {
				Path imagePath = entryDir.resolve(imageName);
				if (Files.isRegularFile(imagePath)) {
					uploadImageBytes(Files.readAllBytes(imagePath));
					return;
				}
			}
			Path thumbFallback = entryDir.resolve("thumb.png");
			if (Files.isRegularFile(thumbFallback)) {
				uploadImageBytes(Files.readAllBytes(thumbFallback));
			}
		} catch (IOException | RuntimeException ex) {
			LOGGER.warn("Failed to load media preview for {}", entry.id, ex);
			clearMedia();
		}
	}

	public void tick(long deltaMs) {
		if (!this.playing || this.clipReader == null || this.totalDurationMs <= 0L) {
			return;
		}
		this.playheadMs += Math.max(1L, deltaMs);
		if (this.playheadMs > this.totalDurationMs) {
			this.playheadMs = 0L;
		}
		uploadFrameAtPlayhead();
	}

	private void uploadFrameAtPlayhead() {
		if (this.clipReader == null || this.clipReader.frameCount() == 0) {
			return;
		}
		int idx = this.clipReader.findFrameIndexAtTime(this.playheadMs);
		if (idx < 0 || idx == this.currentFrameIndex) {
			return;
		}
		try {
			VideoFrame frame = this.clipReader.readFrame(idx);
			uploadImageBytes(frame.jpegBytes());
			this.currentFrameIndex = idx;
		} catch (IOException ex) {
			LOGGER.warn("Failed to decode .sbclip frame {}", idx, ex);
			this.playing = false;
		}
	}

	private void uploadImageBytes(byte[] encodedBytes) throws IOException {
		BufferedImage buffered = ImageIO.read(new ByteArrayInputStream(encodedBytes));
		if (buffered == null) {
			throw new IOException("Unsupported image bytes");
		}
		int w = buffered.getWidth();
		int h = buffered.getHeight();
		NativeImage nativeImage = new NativeImage(w, h, false);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				nativeImage.setPixel(x, y, buffered.getRGB(x, y));
			}
		}

		TextureManager manager = Minecraft.getInstance().getTextureManager();
		releaseTextureOnly();
		this.activeTexture = new DynamicTexture(() -> "melt_tape_media", nativeImage);
		manager.register(TEXTURE_ID, this.activeTexture);
		this.mediaWidth = w;
		this.mediaHeight = h;
	}

	public void clearMedia() {
		this.loadedEntryId = "";
		this.currentFrameIndex = -1;
		this.playheadMs = 0L;
		this.totalDurationMs = 0L;
		this.playing = false;
		this.mediaWidth = 0;
		this.mediaHeight = 0;
		if (this.clipReader != null) {
			try {
				this.clipReader.close();
			} catch (IOException ex) {
				LOGGER.debug("Failed to close SbClipReader", ex);
			}
			this.clipReader = null;
		}
		releaseTextureOnly();
	}

	private void releaseTextureOnly() {
		if (this.activeTexture != null) {
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.getTextureManager() != null) {
				mc.getTextureManager().release(TEXTURE_ID);
			}
			this.activeTexture.close();
			this.activeTexture = null;
		}
	}

	@Override
	public void close() {
		clearMedia();
	}
}
