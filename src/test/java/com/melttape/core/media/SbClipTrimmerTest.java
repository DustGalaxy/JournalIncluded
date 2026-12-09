package com.melttape.core.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.media.SbClipTrimmer.TrimResult;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SbClipTrimmerTest {
	@Test
	void clampsTrimFractionsWithMinimumSpan() {
		assertEquals(0.0, SbClipTrimmer.clampTrimStart(-0.2, 0.5), 1e-6);
		assertEquals(0.48, SbClipTrimmer.clampTrimStart(0.9, 0.5), 1e-6);
		assertEquals(1.0, SbClipTrimmer.clampTrimEnd(0.3, 1.5), 1e-6);
		assertEquals(0.62, SbClipTrimmer.clampTrimEnd(0.6, 0.2), 1e-6);
	}

	@Test
	void trimsClipInPlaceAndPreservesSelectedRange(@TempDir Path tempDir) throws IOException {
		Path clipPath = tempDir.resolve("sample.sbclip");
		List<VideoFrame> frames = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			frames.add(new VideoFrame(i * 500L, 64, 36, encodeTestJpeg(64, 36, new Color(i * 40, 80, 160))));
		}
		SbClipCodec.write(clipPath, 64, 36, 2, frames);

		TrimResult result = SbClipTrimmer.trimInPlace(clipPath, 1000L, 2000L);
		assertEquals(3, result.keptFrames());
		assertEquals(1000, result.totalDurationMs());

		List<VideoFrame> reread = SbClipCodec.readAllFrames(clipPath);
		assertEquals(3, reread.size());
		assertEquals(0L, reread.get(0).timestampMs());
		assertEquals(500L, reread.get(1).timestampMs());
		assertEquals(1000L, reread.get(2).timestampMs());
	}

	@Test
	void extractsCoverThumbnailAtTimestamp(@TempDir Path tempDir) throws IOException {
		Path clipPath = tempDir.resolve("cover.sbclip");
		List<VideoFrame> frames = List.of(
				new VideoFrame(0L, 640, 360, encodeTestJpeg(640, 360, Color.RED)),
				new VideoFrame(1000L, 640, 360, encodeTestJpeg(640, 360, Color.BLUE)));
		SbClipCodec.write(clipPath, 640, 360, 1, frames);

		Path thumbPath = tempDir.resolve("thumb.png");
		SbClipTrimmer.extractCoverThumbnail(clipPath, 1000L, thumbPath);

		assertTrue(Files.isRegularFile(thumbPath));
		BufferedImage thumb = ImageIO.read(thumbPath.toFile());
		assertEquals(480, thumb.getWidth());
		assertEquals(270, thumb.getHeight());
		Color center = new Color(thumb.getRGB(240, 135));
		assertTrue(center.getBlue() > 180 && center.getRed() < 80);
	}

	private static byte[] encodeTestJpeg(int w, int h, Color color) throws IOException {
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g2 = img.createGraphics();
		try {
			g2.setColor(color);
			g2.fillRect(0, 0, w, h);
		} finally {
			g2.dispose();
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, "jpg", out);
		return out.toByteArray();
	}
}
