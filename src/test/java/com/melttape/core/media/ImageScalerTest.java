package com.melttape.core.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ImageScalerTest {
	@Test
	void convertsAbgrToArgbAndScalesWithEvenDimensions() {
		// ABGR: A=0xFF, B=0x11, G=0x22, R=0x33 -> ARGB: 0xFF332211
		int[] abgr = new int[19 * 11];
		Arrays.fill(abgr, 0xFF112233);

		int[] argb = ImageScaler.abgrToArgb(abgr);
		assertEquals(0xFF332211, argb[0]);

		ImageScaler.ScaledImage evenNoUpscale = ImageScaler.scaleToFit(argb, 19, 11, 100, 100, true);
		assertEquals(18, evenNoUpscale.width());
		assertEquals(10, evenNoUpscale.height());

		ImageScaler.ScaledImage downscaled = ImageScaler.scaleToFit(argb, 19, 11, 10, 10, true);
		assertEquals(0, downscaled.width() % 2);
		assertEquals(0, downscaled.height() % 2);
		assertTrue(downscaled.width() <= 10 && downscaled.height() <= 10);
	}

	@Test
	void encodesJpegPngAndThumbnails() throws Exception {
		int[] argb = new int[32 * 24];
		Arrays.fill(argb, 0xFF4488CC);

		byte[] jpeg = ImageScaler.encodeJpeg(argb, 32, 24, 0.85f);
		assertTrue(jpeg.length > 10);
		assertEquals((byte) 0xFF, jpeg[0]);
		assertEquals((byte) 0xD8, jpeg[1]);

		byte[] png = ImageScaler.encodePng(argb, 32, 24);
		assertTrue(png.length > 10);
		assertEquals((byte) 0x89, png[0]);
		assertEquals((byte) 0x50, png[1]);

		byte[] thumb = ImageScaler.encodeThumbnailPng(argb, 32, 24, 16, 16);
		assertEquals((byte) 0x89, thumb[0]);
	}

	@Test
	void convertsAbgrInPlaceAndReusesThreadLocalJpegEncoderAcrossSizes() throws Exception {
		int[] abgr = new int[] {0xFF332211, 0xCC665544, 0xFF102030, 0xFFABCDEF};
		int[] expected = ImageScaler.abgrToArgb(abgr);
		int[] inPlace = ImageScaler.abgrToArgbInPlace(abgr);
		assertEquals(abgr, inPlace);
		org.junit.jupiter.api.Assertions.assertArrayEquals(expected, inPlace);

		int[] frameA = new int[32 * 24];
		int[] frameB = new int[48 * 32];
		byte[] jpegA = ImageScaler.encodeJpeg(frameA, 32, 24, 0.80f);
		byte[] jpegB = ImageScaler.encodeJpeg(frameB, 48, 32, 0.85f);
		assertEquals((byte) 0xFF, jpegA[0]);
		assertEquals((byte) 0xD8, jpegA[1]);
		assertEquals((byte) 0xFF, jpegB[0]);
		assertEquals((byte) 0xD8, jpegB[1]);
	}

	@Test
	void convertAndScaleAbgrToArgbHandlesInPlaceAndEvenDownscale() {
		int[] sameSize = new int[] {0xFF112233, 0xFF445566, 0xFF778899, 0xFFAABBCC};
		ImageScaler.ScaledImage same = ImageScaler.convertAndScaleAbgrToArgb(sameSize, 2, 2, 10, 10, true);
		assertEquals(2, same.width());
		assertEquals(2, same.height());
		assertEquals(sameSize, same.argbPixels());
		assertEquals(0xFF332211, same.argbPixels()[0]);

		int[] large = new int[40 * 30];
		Arrays.fill(large, 0xFF112233);
		ImageScaler.ScaledImage scaled = ImageScaler.convertAndScaleAbgrToArgb(large, 40, 30, 19, 15, true);
		assertEquals(0, scaled.width() % 2);
		assertEquals(0, scaled.height() % 2);
		assertTrue(scaled.width() <= 19 && scaled.height() <= 15);
		assertEquals(0xFF332211, scaled.argbPixels()[0]);
	}

	@Test
	void encodeJpegAndEncodeJpegFromAbgrPreserveRgbChannelOrder() throws Exception {
		int[] argb = new int[16 * 16];
		Arrays.fill(argb, 0xFFE04020); // ARGB red-orange
		byte[] fromArgb = ImageScaler.encodeJpeg(argb, 16, 16, 0.92f);
		var decodedArgb = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(fromArgb));
		int rgb1 = decodedArgb.getRGB(8, 8);
		assertTrue(((rgb1 >>> 16) & 0xFF) > 180, "Expected high R from ARGB");
		assertTrue(((rgb1 >>> 8) & 0xFF) < 100, "Expected low G from ARGB");
		assertTrue((rgb1 & 0xFF) < 80, "Expected low B from ARGB");

		int[] abgr = new int[16 * 16];
		Arrays.fill(abgr, 0xFF2040E0); // ABGR red-orange
		byte[] fromAbgr = ImageScaler.encodeJpegFromAbgr(abgr, 16, 16, 0.92f);
		var decodedAbgr = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(fromAbgr));
		int rgb2 = decodedAbgr.getRGB(8, 8);
		assertTrue(((rgb2 >>> 16) & 0xFF) > 180, "Expected high R from ABGR");
		assertTrue(((rgb2 >>> 8) & 0xFF) < 100, "Expected low G from ABGR");
		assertTrue((rgb2 & 0xFF) < 80, "Expected low B from ABGR");
	}
}
