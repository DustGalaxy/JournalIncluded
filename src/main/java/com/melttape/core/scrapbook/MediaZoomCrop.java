package com.melttape.core.scrapbook;

import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java normalized zoom and pan state ({@code zoom} in {@code [1.0, 4.0]}, {@code panX/panY} in {@code [0.0, 1.0]})
 * for cropping and panning photos, clips, and embedded images inside a journal card.
 */
public record MediaZoomCrop(double zoom, double panX, double panY) {
	public static final double MIN_ZOOM = 1.0;
	public static final double MAX_ZOOM = 4.0;
	public static final int VIRTUAL_TEX_SIZE = 10_000;
	public static final MediaZoomCrop IDENTITY = new MediaZoomCrop(1.0, 0.5, 0.5);

	public record UvRegion(float u, float v, int regionW, int regionH, int texW, int texH) {
	}

	public boolean isZoomed() {
		return this.zoom > 1.005;
	}

	public static MediaZoomCrop of(double zoom, double panX, double panY) {
		double clampedZoom = Double.isNaN(zoom) || Double.isInfinite(zoom)
				? MIN_ZOOM
				: Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
		if (clampedZoom <= 1.005) {
			return IDENTITY;
		}
		return new MediaZoomCrop(clampedZoom, clamp01(panX, 0.5), clamp01(panY, 0.5));
	}

	public static MediaZoomCrop fromProperties(Map<String, String> properties) {
		if (properties == null || properties.isEmpty()) {
			return IDENTITY;
		}
		String zRaw = properties.get("zoom");
		if (zRaw == null || zRaw.isBlank()) {
			return IDENTITY;
		}
		double z = parseDoubleOr(zRaw, 1.0);
		if (z <= 1.005) {
			return IDENTITY;
		}
		double px = parseDoubleOr(properties.get("panX"), 0.5);
		double py = parseDoubleOr(properties.get("panY"), 0.5);
		return of(z, px, py);
	}

	public void writeToProperties(Map<String, String> properties) {
		if (properties == null) {
			return;
		}
		if (!isZoomed()) {
			properties.remove("zoom");
			properties.remove("panX");
			properties.remove("panY");
			return;
		}
		properties.put("zoom", String.format(Locale.ROOT, "%.3f", this.zoom));
		properties.put("panX", String.format(Locale.ROOT, "%.3f", this.panX));
		properties.put("panY", String.format(Locale.ROOT, "%.3f", this.panY));
	}

	/**
	 * Zooms by {@code factor} while keeping the normalized image point under {@code (anchorX, anchorY)} stationary.
	 */
	public MediaZoomCrop zoomBy(double factor, double anchorX, double anchorY) {
		if (Double.isNaN(factor) || Double.isInfinite(factor) || factor <= 0.0) {
			return this;
		}
		double ax = clamp01(anchorX, 0.5);
		double ay = clamp01(anchorY, 0.5);

		double curSpan = 1.0 / this.zoom;
		double curU0 = this.panX * (1.0 - curSpan);
		double curV0 = this.panY * (1.0 - curSpan);
		double imgX = curU0 + ax * curSpan;
		double imgY = curV0 + ay * curSpan;

		double nextZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, this.zoom * factor));
		if (nextZoom < 1.04) {
			return IDENTITY;
		}
		double nextSpan = 1.0 / nextZoom;
		double maxOffset = 1.0 - nextSpan;
		double nextU0 = imgX - ax * nextSpan;
		double nextV0 = imgY - ay * nextSpan;
		double nextPanX = maxOffset > 1e-6 ? nextU0 / maxOffset : 0.5;
		double nextPanY = maxOffset > 1e-6 ? nextV0 / maxOffset : 0.5;
		return of(nextZoom, nextPanX, nextPanY);
	}

	/**
	 * Pans the crop window by a normalized drag delta ({@code deltaNormX > 0} drags image right).
	 */
	public MediaZoomCrop panBy(double deltaNormX, double deltaNormY) {
		if (!isZoomed()) {
			return IDENTITY;
		}
		double denom = Math.max(1e-6, this.zoom - 1.0);
		return of(this.zoom, this.panX - deltaNormX / denom, this.panY - deltaNormY / denom);
	}

	public UvRegion computeUvRegion() {
		if (!isZoomed()) {
			return new UvRegion(0.0f, 0.0f, VIRTUAL_TEX_SIZE, VIRTUAL_TEX_SIZE, VIRTUAL_TEX_SIZE, VIRTUAL_TEX_SIZE);
		}
		int region = Math.max(1, (int) Math.round(VIRTUAL_TEX_SIZE / this.zoom));
		float u = (float) (this.panX * (VIRTUAL_TEX_SIZE - region));
		float v = (float) (this.panY * (VIRTUAL_TEX_SIZE - region));
		return new UvRegion(u, v, region, region, VIRTUAL_TEX_SIZE, VIRTUAL_TEX_SIZE);
	}

	private static double clamp01(double value, double fallback) {
		if (Double.isNaN(value) || Double.isInfinite(value)) {
			return fallback;
		}
		return Math.max(0.0, Math.min(1.0, value));
	}

	private static double parseDoubleOr(String raw, double fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		try {
			return Double.parseDouble(raw.trim());
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}
}
