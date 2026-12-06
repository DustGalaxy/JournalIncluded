package com.melttape.core.media;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Objects;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStreamImpl;

/**
 * Pure-Java pixel conversion, aspect-preserving scaling, and JPEG/PNG encoding utilities.
 */
public final class ImageScaler {
	private static final class DirectByteArrayImageOutputStream extends ImageOutputStreamImpl {
		private byte[] buf = new byte[128 * 1024];
		private int count = 0;

		void resetStream() {
			this.count = 0;
			this.streamPos = 0L;
			this.bitOffset = 0;
			this.flushedPos = 0L;
		}

		byte[] toByteArray() {
			return Arrays.copyOf(this.buf, this.count);
		}

		private void ensureCapacity(int minCapacity) {
			if (minCapacity > this.buf.length) {
				this.buf = Arrays.copyOf(this.buf, Math.max(this.buf.length << 1, minCapacity));
			}
		}

		@Override
		public void write(int b) throws IOException {
			checkClosed();
			flushBits();
			int pos = (int) this.streamPos;
			ensureCapacity(pos + 1);
			this.buf[pos] = (byte) b;
			this.streamPos = pos + 1L;
			if (pos + 1 > this.count) {
				this.count = pos + 1;
			}
		}

		@Override
		public void write(byte[] b, int off, int len) throws IOException {
			checkClosed();
			flushBits();
			if (len <= 0) {
				return;
			}
			int pos = (int) this.streamPos;
			ensureCapacity(pos + len);
			System.arraycopy(b, off, this.buf, pos, len);
			this.streamPos = pos + len;
			if (pos + len > this.count) {
				this.count = pos + len;
			}
		}

		@Override
		public int read() {
			return -1;
		}

		@Override
		public int read(byte[] b, int off, int len) {
			return -1;
		}

		@Override
		public long length() {
			return this.count;
		}

		@Override
		public void close() {
			// Reusable per-thread stream; do not close underlying buffer.
		}
	}

	private static final class JpegEncoderState {
		BufferedImage reusableImage;
		int imageW;
		int imageH;
		final ImageWriter writer;
		final ImageWriteParam writeParam;
		final DirectByteArrayImageOutputStream ios = new DirectByteArrayImageOutputStream();

		JpegEncoderState() {
			Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
			this.writer = writers.hasNext() ? writers.next() : null;
			if (this.writer != null) {
				ImageWriteParam param = this.writer.getDefaultWriteParam();
				if (param.canWriteCompressed()) {
					param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
				}
				this.writeParam = param;
			} else {
				this.writeParam = null;
			}
		}

		BufferedImage acquireImage(int w, int h) {
			if (this.reusableImage == null || this.imageW != w || this.imageH != h) {
				this.reusableImage = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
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

	/**
	 * Converts ABGR ({@code 0xAABBGGRR}) pixels to ARGB ({@code 0xAARRGGBB}) and scales to fit
	 * within {@code maxW x maxH} in a single fixed-point bilinear pass. When dimensions already
	 * match, converts in place without allocating a second buffer.
	 */
	public static ScaledImage convertAndScaleAbgrToArgb(
			int[] abgr,
			int srcW,
			int srcH,
			int maxW,
			int maxH,
			boolean enforceEvenDimensions) {
		Objects.requireNonNull(abgr, "abgr must not be null");
		validateDimensions(abgr, srcW, srcH, maxW, maxH);

		int[] dims = computeTargetDimensions(srcW, srcH, maxW, maxH, enforceEvenDimensions);
		int dstW = dims[0];
		int dstH = dims[1];
		if (dstW == srcW && dstH == srcH) {
			abgrToArgbInPlace(abgr);
			return new ScaledImage(dstW, dstH, abgr);
		}
		int[] dst = bilerpDownscaleFixedPoint(abgr, srcW, srcH, dstW, dstH, true);
		return new ScaledImage(dstW, dstH, dst);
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
		validateDimensions(srcArgb, srcW, srcH, maxW, maxH);

		int[] dims = computeTargetDimensions(srcW, srcH, maxW, maxH, enforceEvenDimensions);
		int dstW = dims[0];
		int dstH = dims[1];

		if (dstW == srcW && dstH == srcH) {
			if (!copyWhenSameSize) {
				return new ScaledImage(dstW, dstH, srcArgb);
			}
			int[] copy = new int[srcW * srcH];
			System.arraycopy(srcArgb, 0, copy, 0, copy.length);
			return new ScaledImage(dstW, dstH, copy);
		}

		int[] dst = bilerpDownscaleFixedPoint(srcArgb, srcW, srcH, dstW, dstH, false);
		return new ScaledImage(dstW, dstH, dst);
	}

	private static void validateDimensions(int[] pixels, int srcW, int srcH, int maxW, int maxH) {
		if (srcW <= 0 || srcH <= 0 || maxW <= 0 || maxH <= 0) {
			throw new IllegalArgumentException("Image dimensions must be positive");
		}
		if (pixels.length < srcW * srcH) {
			throw new IllegalArgumentException("pixel buffer length is smaller than srcW * srcH");
		}
	}

	private static int[] computeTargetDimensions(
			int srcW,
			int srcH,
			int maxW,
			int maxH,
			boolean enforceEvenDimensions) {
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
		return new int[] {dstW, dstH};
	}

	private static int[] bilerpDownscaleFixedPoint(
			int[] src,
			int srcW,
			int srcH,
			int dstW,
			int dstH,
			boolean swapAbgrToArgb) {
		int[] x0Arr = new int[dstW];
		int[] x1Arr = new int[dstW];
		int[] fxArr = new int[dstW];
		double xRatio = (double) srcW / dstW;
		for (int x = 0; x < dstW; x++) {
			double sx = (x + 0.5) * xRatio - 0.5;
			int ix0 = clampIndex((int) Math.floor(sx), srcW);
			x0Arr[x] = ix0;
			x1Arr[x] = clampIndex(ix0 + 1, srcW);
			fxArr[x] = Math.max(0, Math.min(256, (int) Math.round((sx - ix0) * 256.0)));
		}

		int[] dst = new int[dstW * dstH];
		double yRatio = (double) srcH / dstH;
		for (int y = 0; y < dstH; y++) {
			double sy = (y + 0.5) * yRatio - 0.5;
			int y0 = clampIndex((int) Math.floor(sy), srcH);
			int y1 = clampIndex(y0 + 1, srcH);
			int fy = Math.max(0, Math.min(256, (int) Math.round((sy - y0) * 256.0)));
			int invFy = 256 - fy;

			int row0 = y0 * srcW;
			int row1 = y1 * srcW;
			int dstRow = y * dstW;
			for (int x = 0; x < dstW; x++) {
				int ix0 = x0Arr[x];
				int ix1 = x1Arr[x];
				int fx = fxArr[x];
				int invFx = 256 - fx;

				int c00 = src[row0 + ix0];
				int c10 = src[row0 + ix1];
				int c01 = src[row1 + ix0];
				int c11 = src[row1 + ix1];

				int w00 = invFx * invFy;
				int w10 = fx * invFy;
				int w01 = invFx * fy;
				int w11 = fx * fy;

				int a = (((c00 >>> 24) & 0xFF) * w00 + ((c10 >>> 24) & 0xFF) * w10
						+ ((c01 >>> 24) & 0xFF) * w01 + ((c11 >>> 24) & 0xFF) * w11 + 32768) >>> 16;
				int c16 = (((c00 >>> 16) & 0xFF) * w00 + ((c10 >>> 16) & 0xFF) * w10
						+ ((c01 >>> 16) & 0xFF) * w01 + ((c11 >>> 16) & 0xFF) * w11 + 32768) >>> 16;
				int g = (((c00 >>> 8) & 0xFF) * w00 + ((c10 >>> 8) & 0xFF) * w10
						+ ((c01 >>> 8) & 0xFF) * w01 + ((c11 >>> 8) & 0xFF) * w11 + 32768) >>> 16;
				int c0 = ((c00 & 0xFF) * w00 + (c10 & 0xFF) * w10
						+ (c01 & 0xFF) * w01 + (c11 & 0xFF) * w11 + 32768) >>> 16;

				int r = swapAbgrToArgb ? c0 : c16;
				int b = swapAbgrToArgb ? c16 : c0;
				dst[dstRow + x] = (a << 24) | (r << 16) | (g << 8) | b;
			}
		}
		return dst;
	}

	public static byte[] encodeJpeg(int[] argb, int width, int height, float quality) throws IOException {
		return encodeJpegInternal(argb, width, height, quality, false);
	}

	/**
	 * Encodes {@code 0xAABBGGRR} (ABGR) pixels directly into JPEG without an intermediate
	 * {@code abgrToArgb} pass, using {@link BufferedImage#TYPE_3BYTE_BGR} to match
	 * {@code JPEGImageWriter}'s native raster layout.
	 */
	public static byte[] encodeJpegFromAbgr(int[] abgr, int width, int height, float quality) throws IOException {
		return encodeJpegInternal(abgr, width, height, quality, true);
	}

	private static byte[] encodeJpegInternal(
			int[] pixels,
			int width,
			int height,
			float quality,
			boolean inputIsAbgr) throws IOException {
		validateImageBuffer(pixels, width, height);
		float clampedQuality = Float.isNaN(quality) || Float.isInfinite(quality)
				? 0.82f
				: Math.max(0.30f, Math.min(0.98f, quality));

		JpegEncoderState state = JPEG_ENCODER.get();
		if (state.writer == null) {
			throw new IOException("No JPEG ImageWriter available");
		}
		BufferedImage image = state.acquireImage(width, height);
		byte[] dst = ((java.awt.image.DataBufferByte) image.getRaster().getDataBuffer()).getData();
		int pixelCount = width * height;
		if (inputIsAbgr) {
			for (int i = 0, j = 0; i < pixelCount; i++, j += 3) {
				int p = pixels[i];
				dst[j] = (byte) ((p >>> 16) & 0xFF);
				dst[j + 1] = (byte) ((p >>> 8) & 0xFF);
				dst[j + 2] = (byte) (p & 0xFF);
			}
		} else {
			for (int i = 0, j = 0; i < pixelCount; i++, j += 3) {
				int p = pixels[i];
				dst[j] = (byte) (p & 0xFF);
				dst[j + 1] = (byte) ((p >>> 8) & 0xFF);
				dst[j + 2] = (byte) ((p >>> 16) & 0xFF);
			}
		}

		state.ios.resetStream();
		try {
			state.writer.setOutput(state.ios);
			if (state.writeParam.canWriteCompressed()) {
				state.writeParam.setCompressionQuality(clampedQuality);
			}
			state.writer.write(null, new IIOImage(image, null, null), state.writeParam);
			return state.ios.toByteArray();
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
}
