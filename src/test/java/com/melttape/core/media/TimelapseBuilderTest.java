package com.melttape.core.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.media.TimelapseBuilder.TimelapseResult;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TimelapseBuilderTest {
	@Test
	void stitchesPhotosIntoSbClipAndUsesLastFrameForCover(@TempDir Path tempDir) throws IOException {
		Path p1 = writePng(tempDir.resolve("p1.png"), 640, 360, Color.RED);
		Path p2 = writePng(tempDir.resolve("p2.png"), 640, 360, Color.GREEN);
		Path p3 = writePng(tempDir.resolve("p3.png"), 640, 360, Color.BLUE);
		Path outClip = tempDir.resolve("timelapse.sbclip");
		Path outThumb = tempDir.resolve("thumb.png");

		TimelapseResult res = TimelapseBuilder.buildFromPhotos(List.of(p1, p2, p3), outClip, outThumb, 2);
		assertEquals(3, res.frameCount());
		assertEquals(1000, res.totalDurationMs());
		assertEquals(640, res.width());
		assertEquals(360, res.height());
		assertEquals(2, res.fps());

		assertTrue(Files.isRegularFile(outClip));
		assertTrue(Files.isRegularFile(outThumb));
		assertEquals(3, SbClipCodec.readAllFrames(outClip).size());

		BufferedImage thumb = ImageIO.read(outThumb.toFile());
		Color center = new Color(thumb.getRGB(thumb.getWidth() / 2, thumb.getHeight() / 2));
		assertTrue(center.getBlue() > 180 && center.getRed() < 80);
	}

	private static Path writePng(Path path, int w, int h, Color color) throws IOException {
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g2 = img.createGraphics();
		try {
			g2.setColor(color);
			g2.fillRect(0, 0, w, h);
		} finally {
			g2.dispose();
		}
		ImageIO.write(img, "png", path.toFile());
		return path;
	}
}
