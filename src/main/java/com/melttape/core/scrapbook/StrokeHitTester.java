package com.melttape.core.scrapbook;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java stroke hit-testing for the eraser tool across single-point dots,
 * multi-segment freehand strokes, and arrows (including arrowheads).
 */
public final class StrokeHitTester {
	private StrokeHitTester() {
	}

	public static boolean hitsStroke(
			DrawStroke stroke,
			double nx,
			double ny,
			int pageW,
			int pageH,
			double radiusPx) {
		if (stroke == null || stroke.points == null || stroke.points.isEmpty() || pageW <= 0 || pageH <= 0) {
			return false;
		}
		double px = nx * pageW;
		double py = ny * pageH;
		double threshold = Math.max(1.0, radiusPx) + Math.max(1.0, stroke.thickness) * 0.5;
		double thresholdSq = threshold * threshold;

		List<StrokePoint> pts = stroke.points;
		if (pts.size() == 1) {
			double sx = pts.get(0).x() * pageW;
			double sy = pts.get(0).y() * pageH;
			return distSq(px, py, sx, sy) <= thresholdSq;
		}

		for (int i = 1; i < pts.size(); i++) {
			StrokePoint a = pts.get(i - 1);
			StrokePoint b = pts.get(i);
			double ax = a.x() * pageW;
			double ay = a.y() * pageH;
			double bx = b.x() * pageW;
			double by = b.y() * pageH;
			if (pointToSegmentDistSq(px, py, ax, ay, bx, by) <= thresholdSq) {
				return true;
			}
			if (stroke.tool == StrokeTool.ARROW && i == pts.size() - 1) {
				int intThick = Math.max(1, Math.round(stroke.thickness));
				double barbLen = Math.max(6, 4 + intThick * 2);
				double angle = Math.atan2(by - ay, bx - ax);
				double hx1 = bx - barbLen * Math.cos(angle - Math.PI / 6.0);
				double hy1 = by - barbLen * Math.sin(angle - Math.PI / 6.0);
				double hx2 = bx - barbLen * Math.cos(angle + Math.PI / 6.0);
				double hy2 = by - barbLen * Math.sin(angle + Math.PI / 6.0);
				if (pointToSegmentDistSq(px, py, bx, by, hx1, hy1) <= thresholdSq
						|| pointToSegmentDistSq(px, py, bx, by, hx2, hy2) <= thresholdSq) {
					return true;
				}
			}
		}
		return false;
	}

	public static List<String> findHitStrokeIds(
			List<DrawStroke> strokes,
			double nx,
			double ny,
			int pageW,
			int pageH,
			double radiusPx) {
		if (strokes == null || strokes.isEmpty()) {
			return List.of();
		}
		List<String> hits = new ArrayList<>();
		for (DrawStroke stroke : strokes) {
			if (stroke != null && stroke.id != null && !stroke.id.isBlank()
					&& hitsStroke(stroke, nx, ny, pageW, pageH, radiusPx)) {
				hits.add(stroke.id);
			}
		}
		return hits;
	}

	public static List<String> findHitStrokeIdsAlongSegment(
			List<DrawStroke> strokes,
			double nx0,
			double ny0,
			double nx1,
			double ny1,
			int pageW,
			int pageH,
			double radiusPx) {
		if (strokes == null || strokes.isEmpty() || pageW <= 0 || pageH <= 0) {
			return List.of();
		}
		double distPx = Math.hypot((nx1 - nx0) * pageW, (ny1 - ny0) * pageH);
		int steps = Math.max(1, (int) Math.ceil(distPx / 4.0));
		Set<String> hitIds = new LinkedHashSet<>();
		for (int s = 0; s <= steps; s++) {
			double t = s / (double) steps;
			double sx = nx0 + (nx1 - nx0) * t;
			double sy = ny0 + (ny1 - ny0) * t;
			hitIds.addAll(findHitStrokeIds(strokes, sx, sy, pageW, pageH, radiusPx));
		}
		return List.copyOf(hitIds);
	}

	private static double distSq(double x0, double y0, double x1, double y1) {
		double dx = x0 - x1;
		double dy = y0 - y1;
		return dx * dx + dy * dy;
	}

	private static double pointToSegmentDistSq(
			double px,
			double py,
			double ax,
			double ay,
			double bx,
			double by) {
		double vx = bx - ax;
		double vy = by - ay;
		double lenSq = vx * vx + vy * vy;
		if (lenSq <= 1e-9) {
			return distSq(px, py, ax, ay);
		}
		double t = ((px - ax) * vx + (py - ay) * vy) / lenSq;
		t = Math.max(0.0, Math.min(1.0, t));
		double projX = ax + t * vx;
		double projY = ay + t * vy;
		return distSq(px, py, projX, projY);
	}
}
