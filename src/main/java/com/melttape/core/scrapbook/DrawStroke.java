package com.melttape.core.scrapbook;

import java.util.ArrayList;
import java.util.List;

/**
 * Freehand pen, highlighter, or arrow stroke drawn on a scrapbook page.
 */
public final class DrawStroke {
	public static final float MIN_THICKNESS = 0.5f;
	public static final float MAX_THICKNESS = 24.0f;
	public static final float DEFAULT_THICKNESS = 2.0f;

	public String id = "";
	public StrokeTool tool = StrokeTool.PEN;
	public int argbColor = 0xFF2B2B2B;
	public float thickness = DEFAULT_THICKNESS;
	public List<StrokePoint> points = new ArrayList<>();

	public DrawStroke() {
	}

	public DrawStroke(
			String id,
			StrokeTool tool,
			int argbColor,
			float thickness,
			List<StrokePoint> points) {
		this.id = id;
		this.tool = tool;
		this.argbColor = argbColor;
		this.thickness = thickness;
		this.points = points != null ? new ArrayList<>(points) : new ArrayList<>();
		sanitize();
	}

	public DrawStroke copy() {
		return new DrawStroke(this.id, this.tool, this.argbColor, this.thickness, this.points);
	}

	public void sanitize() {
		this.id = this.id == null ? "" : this.id.trim();
		if (this.tool == null) {
			this.tool = StrokeTool.PEN;
		}
		if (Float.isNaN(this.thickness) || Float.isInfinite(this.thickness)) {
			this.thickness = DEFAULT_THICKNESS;
		} else {
			this.thickness = Math.max(MIN_THICKNESS, Math.min(MAX_THICKNESS, this.thickness));
		}
		List<StrokePoint> cleaned = new ArrayList<>();
		if (this.points != null) {
			for (StrokePoint point : this.points) {
				if (point != null) {
					cleaned.add(new StrokePoint(point.x(), point.y()));
				}
			}
		}
		this.points = cleaned;
	}
}
