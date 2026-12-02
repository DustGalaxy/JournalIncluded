package com.melttape.core.scrapbook;

/**
 * Normalized 2D point {@code [0..1]} inside a scrapbook page.
 */
public record StrokePoint(float x, float y) {
	public StrokePoint {
		x = clampUnit(x);
		y = clampUnit(y);
	}

	private static float clampUnit(float v) {
		if (Float.isNaN(v) || Float.isInfinite(v)) {
			return 0.0f;
		}
		return Math.max(0.0f, Math.min(1.0f, v));
	}
}
