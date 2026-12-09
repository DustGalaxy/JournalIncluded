package com.melttape.core.media;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.imageio.ImageIO;

/**
 * Pure-Java utility for trimming {@code .sbclip} recordings in-place and extracting cover frames.
 */
public final class SbClipTrimmer {
	public static final double MIN_TRIM_SPAN = 0.02;
	private static final int MAX_COVER_WIDTH = 480;

	public record TrimResult(int keptFrames, int totalDurationMs, int width, int height, int fps) {}

	private SbClipTrimmer() {}

	public static double clampTrimStart(double startFrac, double endFrac) {
		double clampedEnd = Math.clamp(endFrac, MIN_TRIM_SPAN, 1.0);
		return Math.clamp(startFrac, 0.0, clampedEnd - MIN_TRIM_SPAN);
	}

	public static double clampTrimEnd(double startFrac, double endFrac) {
		double clampedStart = Math.clamp(startFrac, 0.0, 1.0 - MIN_TRIM_SPAN);
		return Math.clamp(endFrac, clampedStart + MIN_TRIM_SPAN, 1.0);
	}

	/**
	 * Trims {@code clipPath} to frames between {@code startMs} and {@code endMs} inclusive and rewrites
	 * the file atomically. Closes the {@link SbClipCodec.SbClipReader} before rewriting so Windows file
	 * locks are released prior to {@link Files#move}.
	 */
	public static TrimResult trimInPlace(Path clipPath, long startMs, long endMs) throws IOException {
		Objects.requireNonNull(clipPath, "clipPath must not be null");
		long loMs = Math.max(0L, Math.min(startMs, endMs));
		long hiMs = Math.max(loMs, Math.max(startMs, endMs));

		int width;
		int height;
		int fps;
		List<VideoFrame> kept = new ArrayList<>();

		try (SbClipCodec.SbClipReader reader = new SbClipCodec.SbClipReader(clipPath)) {
			SbClipCodec.SbClipHeader header = reader.header();
			width = header.width();
			height = header.height();
			fps = header.fps();
			int count = reader.frameCount();
			if (count <= 0) {
				throw new IOException("Cannot trim empty .sbclip: " + clipPath);
			}
			int startIdx = Math.clamp(reader.findFrameIndexAtTime(loMs), 0, count - 1);
			int endIdx = Math.clamp(reader.findFrameIndexAtTime(hiMs), startIdx, count - 1);
			for (int i = startIdx; i <= endIdx; i++) {
				kept.add(reader.readFrame(i));
			}
		}

		SbClipCodec.write(clipPath, width, height, fps, kept);
		long duration = kept.size() <= 1
				? 0L
				: Math.max(0L, kept.get(kept.size() - 1).timestampMs() - kept.get(0).timestampMs());
		int clampedDuration = duration > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) duration;
		return new TrimResult(kept.size(), clampedDuration, width, height, fps);
	}

	/**
	 * Extracts the frame closest to {@code atMs} and writes it atomically as a PNG cover thumbnail.
	 */
	public static void extractCoverThumbnail(Path clipPath, long atMs, Path targetThumbPng) throws IOException {
		Objects.requireNonNull(clipPath, "clipPath must not be null");
		Objects.requireNonNull(targetThumbPng, "targetThumbPng must not be null");

		VideoFrame frame;
		try (SbClipCodec.SbClipReader reader = new SbClipCodec.SbClipReader(clipPath)) {
			int count = reader.frameCount();
			if (count <= 0) {
				throw new IOException("Cannot extract cover frame from empty .sbclip: " + clipPath);
			}
			int idx = Math.clamp(reader.findFrameIndexAtTime(Math.max(0L, atMs)), 0, count - 1);
			frame = reader.readFrame(idx);
		}

		BufferedImage src = ImageIO.read(new ByteArrayInputStream(frame.jpegBytes()));
		if (src == null) {
			throw new IOException("Failed to decode JPEG frame at " + atMs + "ms from " + clipPath);
		}

		BufferedImage outImage = src;
		if (src.getWidth() > MAX_COVER_WIDTH) {
			int targetW = MAX_COVER_WIDTH;
			int targetH = Math.max(1, (int) Math.round(src.getHeight() * (MAX_COVER_WIDTH / (double) src.getWidth())));
			BufferedImage scaled = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g2 = scaled.createGraphics();
			try {
				g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g2.drawImage(src, 0, 0, targetW, targetH, null);
			} finally {
				g2.dispose();
			}
			outImage = scaled;
		}

		Path parent = targetThumbPng.toAbsolutePath().normalize().getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		Path tmp = Files.createTempFile(parent, targetThumbPng.getFileName().toString() + ".", ".tmp");
		try {
			ImageIO.write(outImage, "png", tmp.toFile());
			Files.move(tmp, targetThumbPng, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(tmp);
		}
	}
}
