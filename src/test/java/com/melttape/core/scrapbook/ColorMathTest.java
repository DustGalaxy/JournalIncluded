package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ColorMathTest {
	@Test
	void convertsHsvRgbAndHexRoundTrip() {
		assertEquals(0xFFFF0000, ColorMath.hsvToRgb(0.0f, 1.0f, 1.0f));
		assertEquals(0xFF00FF00, ColorMath.hsvToRgb(120.0f, 1.0f, 1.0f));
		assertEquals(0xFF0000FF, ColorMath.hsvToRgb(240.0f, 1.0f, 1.0f));
		assertEquals(0xFFFFFFFF, ColorMath.hsvToRgb(0.0f, 0.0f, 1.0f));
		assertEquals(0xFF000000, ColorMath.hsvToRgb(180.0f, 1.0f, 0.0f));
		assertEquals(0xFF00FF00, ColorMath.hsvToRgb(480.0f, 1.0f, 1.0f));

		float[] hsv = ColorMath.rgbToHsv(0xFF38BDF8);
		int roundTrip = ColorMath.hsvToRgb(hsv[0], hsv[1], hsv[2]);
		assertEquals(0xFF38BDF8, roundTrip);

		assertEquals("#38BDF8", ColorMath.formatHex(0xFF38BDF8));
		assertEquals(0xFF38BDF8, ColorMath.parseHex("#38bdf8").orElseThrow());
		assertEquals(0xFF38BDF8, ColorMath.parseHex("38BDF8").orElseThrow());
		assertEquals(0xFFFFAA00, ColorMath.parseHex("#FA0").orElseThrow());
		assertTrue(ColorMath.parseHex("not_hex").isEmpty());
		assertTrue(ColorMath.parseHex("").isEmpty());

		assertTrue(ColorMath.isLightColor(0xFFF8FAFC));
		assertFalse(ColorMath.isLightColor(0xFF1E293B));
	}
}
