package com.melttape.core.scrapbook;

import java.util.Locale;
import java.util.OptionalInt;

/**
 * Pure-Java HSV/RGB/Hex color math utilities for ink pickers and contrast checks.
 */
public final class ColorMath {
	private ColorMath() {
	}

	/**
	 * Converts HSV ({@code hueDeg} in degrees, {@code sat}/{@code val} in {@code [0..1]}) to opaque ARGB {@code 0xFFRRGGBB}.
	 */
	public static int hsvToRgb(float hueDeg, float sat, float val) {
		float h = Float.isFinite(hueDeg) ? ((hueDeg % 360.0f) + 360.0f) % 360.0f : 0.0f;
		float s = clampUnit(sat);
		float v = clampUnit(val);

		float c = v * s;
		float x = c * (1.0f - Math.abs((h / 60.0f) % 2.0f - 1.0f));
		float m = v - c;

		float rPrime;
		float gPrime;
		float bPrime;
		if (h < 60.0f) {
			rPrime = c;
			gPrime = x;
			bPrime = 0.0f;
		} else if (h < 120.0f) {
			rPrime = x;
			gPrime = c;
			bPrime = 0.0f;
		} else if (h < 180.0f) {
			rPrime = 0.0f;
			gPrime = c;
			bPrime = x;
		} else if (h < 240.0f) {
			rPrime = 0.0f;
			gPrime = x;
			bPrime = c;
		} else if (h < 300.0f) {
			rPrime = x;
			gPrime = 0.0f;
			bPrime = c;
		} else {
			rPrime = c;
			gPrime = 0.0f;
			bPrime = x;
		}

		int r = Math.max(0, Math.min(255, Math.round((rPrime + m) * 255.0f)));
		int g = Math.max(0, Math.min(255, Math.round((gPrime + m) * 255.0f)));
		int b = Math.max(0, Math.min(255, Math.round((bPrime + m) * 255.0f)));
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	/**
	 * Converts ARGB/RGB color to {@code float[]{hueDeg [0..360), sat [0..1], val [0..1]}}.
	 */
	public static float[] rgbToHsv(int argb) {
		float r = ((argb >> 16) & 0xFF) / 255.0f;
		float g = ((argb >> 8) & 0xFF) / 255.0f;
		float b = (argb & 0xFF) / 255.0f;

		float max = Math.max(r, Math.max(g, b));
		float min = Math.min(r, Math.min(g, b));
		float delta = max - min;

		float hue = 0.0f;
		if (delta > 1e-6f) {
			if (max == r) {
				hue = 60.0f * (((g - b) / delta) % 6.0f);
			} else if (max == g) {
				hue = 60.0f * (((b - r) / delta) + 2.0f);
			} else {
				hue = 60.0f * (((r - g) / delta) + 4.0f);
			}
			if (hue < 0.0f) {
				hue += 360.0f;
			}
		}
		float sat = max <= 1e-6f ? 0.0f : delta / max;
		return new float[] {hue, sat, max};
	}

	public static String formatHex(int argb) {
		return String.format(Locale.ROOT, "#%06X", argb & 0x00FFFFFF);
	}

	public static OptionalInt parseHex(String raw) {
		if (raw == null) {
			return OptionalInt.empty();
		}
		String trimmed = raw.trim();
		if (trimmed.startsWith("#")) {
			trimmed = trimmed.substring(1);
		}
		if (trimmed.length() == 3) {
			char c0 = trimmed.charAt(0);
			char c1 = trimmed.charAt(1);
			char c2 = trimmed.charAt(2);
			trimmed = new String(new char[] {c0, c0, c1, c1, c2, c2});
		}
		if (trimmed.length() != 6) {
			return OptionalInt.empty();
		}
		try {
			int rgb = Integer.parseInt(trimmed, 16);
			return OptionalInt.of(0xFF000000 | rgb);
		} catch (NumberFormatException ex) {
			return OptionalInt.empty();
		}
	}

	public static boolean isLightColor(int argb) {
		int r = (argb >> 16) & 0xFF;
		int g = (argb >> 8) & 0xFF;
		int b = argb & 0xFF;
		double luminance = 0.299 * r + 0.587 * g + 0.114 * b;
		return luminance >= 150.0;
	}

	private static float clampUnit(float v) {
		if (!Float.isFinite(v)) {
			return 0.0f;
		}
		return Math.max(0.0f, Math.min(1.0f, v));
	}
}
