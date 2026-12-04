package com.melttape.client.capture;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.core.media.ImageScaler;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1-click PNG exporter capturing either the full 2-page decorated book spread or an individual
 * framed photo/clip card directly from the live framebuffer into {@code ~/MeltTape/exports/}.
 */
public final class SpreadPngExporter {
	private static final Logger LOGGER = LoggerFactory.getLogger(MeltTapeClientMod.MOD_ID);
	private static final DateTimeFormatter TS_FMT =
			DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC);

	private SpreadPngExporter() {
	}

	public static void exportRegion(
			Minecraft client,
			Rect guiRect,
			CrossInstanceLibrary library,
			String rawBaseName) {
		if (client == null || guiRect == null || guiRect.width() <= 0 || guiRect.height() <= 0 || library == null) {
			return;
		}
		int guiScale = Math.max(1, client.getWindow().getGuiScale());
		int cropX = Math.max(0, guiRect.x() * guiScale);
		int cropY = Math.max(0, guiRect.y() * guiScale);
		int cropW = Math.max(1, guiRect.width() * guiScale);
		int cropH = Math.max(1, guiRect.height() * guiScale);
		String safeBase = sanitizeBaseName(rawBaseName);

		try {
			Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), nativeImage -> {
				try (NativeImage img = nativeImage) {
					int srcW = img.getWidth();
					int srcH = img.getHeight();
					int x0 = Math.max(0, Math.min(srcW - 1, cropX));
					int y0 = Math.max(0, Math.min(srcH - 1, cropY));
					int w = Math.max(1, Math.min(cropW, srcW - x0));
					int h = Math.max(1, Math.min(cropH, srcH - y0));

					int[] fullAbgr = img.getPixelsABGR();
					int[] croppedArgb = new int[w * h];
					for (int row = 0; row < h; row++) {
						int srcRow = (y0 + row) * srcW + x0;
						int dstRow = row * w;
						for (int col = 0; col < w; col++) {
							int abgr = fullAbgr[srcRow + col];
							int a = (abgr >>> 24) & 0xFF;
							int b = (abgr >>> 16) & 0xFF;
							int g = (abgr >>> 8) & 0xFF;
							int r = abgr & 0xFF;
							croppedArgb[dstRow + col] = (a << 24) | (r << 16) | (g << 8) | b;
						}
					}

					byte[] pngBytes = ImageScaler.encodePng(croppedArgb, w, h);
					Path exportsDir = library.exportsDir();
					Files.createDirectories(exportsDir);
					String fileName = TS_FMT.format(Instant.now()) + "_" + safeBase + ".png";
					Path outFile = exportsDir.resolve(fileName);
					Files.write(outFile, pngBytes);

					client.execute(() -> {
						JournalSounds.playShutter();
						if (client.player != null) {
							client.player.sendOverlayMessage(
									Component.translatable("melt_tape.toast.png_exported", fileName));
						}
					});
				} catch (IOException | RuntimeException ex) {
					LOGGER.warn("Failed to export PNG region", ex);
				}
			});
		} catch (RuntimeException ex) {
			LOGGER.warn("Failed to capture framebuffer for PNG export", ex);
		}
	}

	private static String sanitizeBaseName(String raw) {
		if (raw == null || raw.isBlank()) {
			return "spread";
		}
		String cleaned = raw.trim().replaceAll("[^a-zA-Z0-9_-]", "_");
		return cleaned.isEmpty() ? "spread" : cleaned;
	}
}
