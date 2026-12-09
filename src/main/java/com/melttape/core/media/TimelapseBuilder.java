package com.melttape.core.media;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * Pure-Java builder that stitches a chronological series of photos into a {@code .sbclip} timelapse.
 */
public final class TimelapseBuilder {
	public static final int DEFAULT_FPS = 2;
	public static final int MAX_WIDTH = 1280;
	public static final int MAX_HEIGHT = 720;

	public record TimelapseResult(int frameCount, int totalDurationMs, int width, int height, int fps) {}

	private TimelapseBuilder() {}

	public static TimelapseResult buildFromPhotos(
			List<Path> photoPaths,
			Path targetSbClip,
			Path targetThumbPng,
			int fps) throws IOException {
		Objects.requireNonNull(photoPaths, "photoPaths must not be null");
		Objects.requireNonNull(targetSbClip, "targetSbClip must not be null");
		Objects.requireNonNull(targetThumbPng, "targetThumbPng must not be null");

		int safeFps = Math.clamp(fps, 1, 30);
		List<BufferedImage> decoded = new ArrayList<>();
		for (Path path : photoPaths) {
			if (path == null || !Files.isRegularFile(path)) {
				continue;
			}
			BufferedImage img = ImageIO.read(path.toFile());
			if (img != null && img.getWidth() > 0 && img.getHeight() > 0) {
				decoded.add(img);
			}
		}
		if (decoded.size() < 2) {
			throw new IOException("At least 2 valid photos are required to build a timelapse");
		}

		BufferedImage first = decoded.get(0);
		double scale = Math.min(1.0, Math.min(
				MAX_WIDTH / (double) first.getWidth(),
				MAX_HEIGHT / (double) first.getHeight()));
		int targetW = makeEven(Math.max(16, (int) Math.round(first.getWidth() * scale)));
		int targetH = makeEven(Math.max(16, (int) Math.round(first.getHeight() * scale)));

		long frameIntervalMs = Math.max(100L, Math.round(1000.0 / safeFps));
		List<VideoFrame> frames = new ArrayList<>(decoded.size());
		for (int i = 0; i < decoded.size(); i++) {
			byte[] jpeg = encodeScaledJpeg(decoded.get(i), targetW, targetH, 0.85f);
			frames.add(new VideoFrame(i * frameIntervalMs, targetW, targetH, jpeg));
		}

		SbClipCodec.write(targetSbClip, targetW, targetH, safeFps, frames);
		long lastTs = frames.get(frames.size() - 1).timestampMs();
		SbClipTrimmer.extractCoverThumbnail(targetSbClip, lastTs, targetThumbPng);

		int totalDurationMs = lastTs > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) lastTs;
		return new TimelapseResult(frames.size(), totalDurationMs, targetW, targetH, safeFps);
	}

	private static int makeEven(int value) {
		return (value & ~1) == 0 ? 2 : (value & ~1);
	}

	private static byte[] encodeScaledJpeg(BufferedImage src, int targetW, int targetH, float quality)
			throws IOException {
		BufferedImage rgb = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
		Graphics2D g2 = rgb.createGraphics();
		try {
			g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g2.drawImage(src, 0, 0, targetW, targetH, null);
		} finally {
			g2.dispose();
		}
		ByteArrayOutputStream baos = new ByteArrayOutputStream(64 * 1024);
		Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
		if (!writers.hasNext()) {
			ImageIO.write(rgb, "jpg", baos);
			return baos.toByteArray();
		}
		ImageWriter writer = writers.next();
		try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
			writer.setOutput(ios);
			ImageWriteParam param = writer.getDefaultWriteParam();
			if (param.canWriteCompressed()) {
				param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
				param.setCompressionQuality(quality);
			}
			writer.write(null, new IIOImage(rgb, null, null), param);
		} finally {
			writer.dispose();
		}
		return baos.toByteArray();
	}
}
