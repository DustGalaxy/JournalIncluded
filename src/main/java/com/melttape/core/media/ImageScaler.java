package com.melttape.core.media;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Objects;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * Pure-Java pixel conversion, aspect-preserving scaling, and JPEG/PNG encoding utilities.
 */
public final class ImageScaler {
	private static final class JpegEncoderState {
		BufferedImage reusableImage;
		int imageW;
		int imageH;
		final ImageWriter writer;
		final ByteArrayOutputStream baos = new ByteArrayOutputStream(128 * 1024);

		JpegEncoderState() {
			Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
			this.writer = writers.hasNext() ? writers.next() : null;
		}

		BufferedImage acquireImage(int w, int h) {
			if (this.reusableImage == null || this.imageW != w || this.imageH != h) {
				this.reusableImage = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
				this.imageW = w;
				this.imageH = h;
			}
			return this.reusableImage;
		}
	}

	private static final ThreadLocal<JpegEncoderState> JPEG_ENCODER =
			ThreadLocal.withInitial(JpegEncoderState::new);

	private ImageScaler() {
	}

	public record ScaledImage(int width, int height, int[] argbPixels) {
	}

	/**
	 * Converts {@code 0xAABBGGRR} (ABGR) pixels into {@code 0xAARRGGBB} (ARGB).
	 */
	public static int[] abgrToArgb(int[] abgr) {
		Objects.requireNonNull(abgr, "abgr must not be null");
		int[] argb = new int[abgr.length];
		for (int i = 0; i < abgr.length; i++) {
			int p = abgr[i];
			argb[i] = (p & 0xFF00FF00) | ((p & 0xFF) << 16) | ((p >>> 16) & 0xFF);
		}
		return argb;
	}

	/**
	 * Converts {@code 0xAABBGGRR} (ABGR) pixels into {@code 0xAARRGGBB} (ARGB) in place
	 * to avoid allocating a second multi-megabyte frame buffer.
	 */
	public static int[] abgrToArgbInPlace(int[] pixels) {
		Objects.requireNonNull(pixels, "pixels must not be null");
		for (int i = 0; i < pixels.length; i++) {
			int p = pixels[i];
			pixels[i] = (p & 0xFF00FF00) | ((p & 0xFF) << 16) | ((p >>> 16) & 0xFF);
		}
		return pixels;
	}

	/**
	 * Scales {@code srcArgb} to fit within {@code maxW x maxH} without upscaling, preserving aspect ratio.
	 */
	public static ScaledImage scaleToFit(
			int[] srcArgb,
			int srcW,
			int srcH,
			int maxW,
			int maxH,
			boolean enforceEvenDimensions) {
		return scaleToFitInternal(srcArgb, srcW, srcH, maxW, maxH, enforceEvenDimensions, true);
	}

	/**
	 * Scales {@code srcArgb} to fit within {@code maxW x maxH}, returning the original array
	 * directly without copying when dimensions already match.
	 */
	public static ScaledImage scaleToFitInPlace(
			int[] srcArgb,
			int srcW,
			int srcH,
			int maxW,
			int maxH,
			boolean enforceEvenDimensions) {
		return scaleToFitInternal(srcArgb, srcW, srcH, maxW, maxH, enforceEvenDimensions, false);
	}

	private static ScaledImage scaleToFitInternal(
			int[] srcArgb,
			int srcW,
			int srcH,
			int maxW,
			int maxH,
			boolean enforceEvenDimensions,
			boolean copyWhenSameSize) {
		Objects.requireNonNull(srcArgb, "srcArgb must not be null");
		if (srcW <= 0 || srcH <= 0 || maxW <= 0 || maxH <= 0) {
			throw new IllegalArgumentException("Image dimensions must be positive");
		}
		if (srcArgb.length < srcW * srcH) {
			throw new IllegalArgumentException("srcArgb length is smaller than srcW * srcH");
		}

		int dstW = srcW;
		int dstH = srcH;
		if (srcW > maxW || srcH > maxH) {
			double scale = Math.min((double) maxW / srcW, (double) maxH / srcH);
			dstW = Math.max(1, (int) Math.round(srcW * scale));
			dstH = Math.max(1, (int) Math.round(srcH * scale));
		}

		if (enforceEvenDimensions) {
			dstW = Math.max(2, dstW & ~1);
			dstH = Math.max(2, dstH & ~1);
			if (dstW > maxW && maxW >= 2) {
				dstW = maxW & ~1;
			}
			if (dstH > maxH && maxH >= 2) {
				dstH = maxH & ~1;
			}
		}

		if (dstW == srcW && dstH == srcH) {
			if (!copyWhenSameSize) {
				return new ScaledImage(dstW, dstH, srcArgb);
			}
			int[] copy = new int[srcW * srcH];
			System.arraycopy(srcArgb, 0, copy, 0, copy.length);
			return new ScaledImage(dstW, dstH, copy);
		}

		int[] dst = new int[dstW * dstH];
		double xRatio = (double) srcW / dstW;
		double yRatio = (double) srcH / dstH;
		for (int y = 0; y < dstH; y++) {
			double sy = (y + 0.5) * yRatio - 0.5;
			int y0 = clampIndex((int) Math.floor(sy), srcH);
			int y1 = clampIndex(y0 + 1, srcH);
			double fy = Math.max(0.0, sy - y0);

			int row0 = y0 * srcW;
			int row1 = y1 * srcW;
			int dstRow = y * dstW;
			for (int x = 0; x < dstW; x++) {
				double sx = (x + 0.5) * xRatio - 0.5;
				int x0 = clampIndex((int) Math.floor(sx), srcW);
				int x1 = clampIndex(x0 + 1, srcW);
				double fx = Math.max(0.0, sx - x0);

				dst[dstRow + x] = bilerpArgb(
						srcArgb[row0 + x0],
						srcArgb[row0 + x1],
						srcArgb[row1 + x0],
						srcArgb[row1 + x1],
						fx,
						fy);
			}
		}
		return new ScaledImage(dstW, dstH, dst);
	}

	public static byte[] encodeJpeg(int[] argb, int width, int height, float quality) throws IOException {
		validateImageBuffer(argb, width, height);
		float clampedQuality = Float.isNaN(quality) || Float.isInfinite(quality)
				? 0.82f
				: Math.max(0.30f, Math.min(0.98f, quality));

		JpegEncoderState state = JPEG_ENCODER.get();
		if (state.writer == null) {
			throw new IOException("No JPEG ImageWriter available");
		}
		BufferedImage image = state.acquireImage(width, height);
		int[] dst = ((java.awt.image.DataBufferInt) image.getRaster().getDataBuffer()).getData();
		System.arraycopy(argb, 0, dst, 0, width * height);

		state.baos.reset();
		try (ImageOutputStream ios = ImageIO.createImageOutputStream(state.baos)) {
			state.writer.setOutput(ios);
			ImageWriteParam param = state.writer.getDefaultWriteParam();
			if (param.canWriteCompressed()) {
				param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
				param.setCompressionQuality(clampedQuality);
			}
			state.writer.write(null, new IIOImage(image, null, null), param);
			ios.flush();
			return state.baos.toByteArray();
		} finally {
			state.writer.setOutput(null);
		}
	}

	public static byte[] encodePng(int[] argb, int width, int height) throws IOException {
		validateImageBuffer(argb, width, height);
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		int[] dst = ((java.awt.image.DataBufferInt) image.getRaster().getDataBuffer()).getData();
		System.arraycopy(argb, 0, dst, 0, width * height);
		try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
			if (!ImageIO.write(image, "png", baos)) {
				throw new IOException("No PNG ImageWriter available");
			}
			return baos.toByteArray();
		}
	}

	public static byte[] encodeThumbnailPng(
			int[] argb,
			int width,
			int height,
			int maxThumbW,
			int maxThumbH) throws IOException {
		ScaledImage scaled = scaleToFit(argb, width, height, maxThumbW, maxThumbH, false);
		return encodePng(scaled.argbPixels(), scaled.width(), scaled.height());
	}

	private static void validateImageBuffer(int[] argb, int width, int height) {
		Objects.requireNonNull(argb, "argb must not be null");
		if (width <= 0 || height <= 0) {
			throw new IllegalArgumentException("Image dimensions must be positive");
		}
		if (argb.length < width * height) {
			throw new IllegalArgumentException("argb length is smaller than width * height");
		}
	}

	private static int clampIndex(int idx, int limit) {
		return Math.max(0, Math.min(limit - 1, idx));
	}

	private static int bilerpArgb(int c00, int c10, int c01, int c11, double fx, double fy) {
		int a = bilerpChannel((c00 >>> 24) & 0xFF, (c10 >>> 24) & 0xFF, (c01 >>> 24) & 0xFF, (c11 >>> 24) & 0xFF, fx, fy);
		int r = bilerpChannel((c00 >>> 16) & 0xFF, (c10 >>> 16) & 0xFF, (c01 >>> 16) & 0xFF, (c11 >>> 16) & 0xFF, fx, fy);
		int g = bilerpChannel((c00 >>> 8) & 0xFF, (c10 >>> 8) & 0xFF, (c01 >>> 8) & 0xFF, (c11 >>> 8) & 0xFF, fx, fy);
		int b = bilerpChannel(c00 & 0xFF, c10 & 0xFF, c01 & 0xFF, c11 & 0xFF, fx, fy);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static int bilerpChannel(int v00, int v10, int v01, int v11, double fx, double fy) {
		double top = v00 + (v10 - v00) * fx;
		double bot = v01 + (v11 - v01) * fx;
		int val = (int) Math.round(top + (bot - top) * fy);
		return Math.max(0, Math.min(255, val));
	}
}
