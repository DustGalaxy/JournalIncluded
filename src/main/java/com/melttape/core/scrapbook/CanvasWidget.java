package com.melttape.core.scrapbook;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Represents a movable, optionally rotatable and scalable element placed on a scrapbook page.
 * Coordinates and dimensions are normalized to page space {@code [0..1]}.
 */
public final class CanvasWidget {
	public static final double MIN_SIZE = 0.02;
	public static final double MAX_SIZE = 1.0;

	public String id = "";
	public String typeId = "photo";
	public double x = 0.1;
	public double y = 0.1;
	public double width = 0.35;
	public double height = 0.25;
	public float rotationDeg = 0.0f;
	public int zIndex = 0;
	public String frameId = "";
	public Map<String, String> properties = new LinkedHashMap<>();

	public CanvasWidget() {
	}

	public CanvasWidget(
			String id,
			String typeId,
			double x,
			double y,
			double width,
			double height,
			float rotationDeg,
			int zIndex,
			String frameId,
			Map<String, String> properties) {
		this.id = id;
		this.typeId = typeId;
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = height;
		this.rotationDeg = rotationDeg;
		this.zIndex = zIndex;
		this.frameId = frameId;
		this.properties = properties != null ? new LinkedHashMap<>(properties) : new LinkedHashMap<>();
		sanitize();
	}

	public CanvasWidget copy() {
		return new CanvasWidget(
				this.id,
				this.typeId,
				this.x,
				this.y,
				this.width,
				this.height,
				this.rotationDeg,
				this.zIndex,
				this.frameId,
				this.properties);
	}

	public void sanitize() {
		this.id = this.id == null ? "" : this.id.trim();
		this.typeId = this.typeId == null || this.typeId.isBlank() ? "photo" : this.typeId.trim();
		this.x = clampFinite(this.x, -0.95, 1.0, 0.1);
		this.y = clampFinite(this.y, -0.95, 1.0, 0.1);
		this.width = clampFinite(this.width, MIN_SIZE, MAX_SIZE, 0.35);
		this.height = clampFinite(this.height, MIN_SIZE, MAX_SIZE, 0.25);
		this.rotationDeg = normalizeAngleDeg(this.rotationDeg);
		this.frameId = this.frameId == null ? "" : this.frameId.trim();

		Map<String, String> cleaned = new LinkedHashMap<>();
		if (this.properties != null) {
			for (Map.Entry<String, String> entry : this.properties.entrySet()) {
				if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
					cleaned.put(entry.getKey().trim(), entry.getValue());
				}
			}
		}
		this.properties = cleaned;
	}

	private static double clampFinite(double value, double min, double max, double fallback) {
		if (Double.isNaN(value) || Double.isInfinite(value)) {
			return fallback;
		}
		return Math.max(min, Math.min(max, value));
	}

	private static float normalizeAngleDeg(float deg) {
		if (Float.isNaN(deg) || Float.isInfinite(deg)) {
			return 0.0f;
		}
		float normalized = ((deg % 360.0f) + 360.0f) % 360.0f;
		if (normalized > 180.0f) {
			normalized -= 360.0f;
		}
		return normalized;
	}
}
