package com.melttape.core.scrapbook;

import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;

/**
 * Pure-Java zoom/pan viewport state and aspect-fit math for the fullscreen media lightbox.
 */
public final class LightboxViewport {
	public static final double MIN_ZOOM = 1.0;
	public static final double MAX_ZOOM = 8.0;

	private double zoom = 1.0;
	private double targetZoom = 1.0;
	private double panX = 0.0;
	private double panY = 0.0;

	public void reset() {
		this.zoom = 1.0;
		this.targetZoom = 1.0;
		this.panX = 0.0;
		this.panY = 0.0;
	}

	public double zoom() {
		return this.zoom;
	}

	public double targetZoom() {
		return this.targetZoom;
	}

	public double panX() {
		return this.panX;
	}

	public double panY() {
		return this.panY;
	}

	public boolean isZoomed() {
		return this.zoom > 1.01 || this.targetZoom > 1.01;
	}

	public void zoomBy(double factor, double cursorOffsetX, double cursorOffsetY) {
		double oldTarget = this.targetZoom;
		double nextTarget = Math.clamp(oldTarget * factor, MIN_ZOOM, MAX_ZOOM);
		if (nextTarget <= 1.001) {
			this.targetZoom = MIN_ZOOM;
			this.panX = 0.0;
			this.panY = 0.0;
			return;
		}
		double scaleRatio = nextTarget / Math.max(MIN_ZOOM, oldTarget);
		this.panX = cursorOffsetX - (cursorOffsetX - this.panX) * scaleRatio;
		this.panY = cursorOffsetY - (cursorOffsetY - this.panY) * scaleRatio;
		this.targetZoom = nextTarget;
	}

	public void setTargetZoom(double nextZoom) {
		double clamped = Math.clamp(nextZoom, MIN_ZOOM, MAX_ZOOM);
		this.targetZoom = clamped;
		if (clamped <= 1.001) {
			this.targetZoom = MIN_ZOOM;
			this.panX = 0.0;
			this.panY = 0.0;
		}
	}

	public void panBy(double dx, double dy) {
		this.panX += dx;
		this.panY += dy;
	}

	public void clampPan(double baseW, double baseH, double viewW, double viewH) {
		if (this.zoom <= 1.001) {
			this.panX = 0.0;
			this.panY = 0.0;
			return;
		}
		double maxPanX = Math.max(0.0, (baseW * this.zoom - viewW) * 0.5);
		double maxPanY = Math.max(0.0, (baseH * this.zoom - viewH) * 0.5);
		this.panX = Math.clamp(this.panX, -maxPanX, maxPanX);
		this.panY = Math.clamp(this.panY, -maxPanY, maxPanY);
	}

	public void tick(double dtSec, double baseW, double baseH, double viewW, double viewH) {
		double alpha = Math.min(1.0, Math.max(0.0, dtSec) * 14.0);
		if (Math.abs(this.targetZoom - this.zoom) < 0.002) {
			this.zoom = this.targetZoom;
		} else {
			this.zoom += (this.targetZoom - this.zoom) * alpha;
		}
		clampPan(baseW, baseH, viewW, viewH);
	}

	public static Rect computeFittedRect(int viewX, int viewY, int viewW, int viewH, int srcW, int srcH) {
		if (viewW <= 0 || viewH <= 0 || srcW <= 0 || srcH <= 0) {
			return new Rect(viewX, viewY, Math.max(1, viewW), Math.max(1, viewH));
		}
		double boxRatio = (double) viewW / viewH;
		double srcRatio = (double) srcW / srcH;
		int fw;
		int fh;
		if (srcRatio > boxRatio) {
			fw = viewW;
			fh = Math.max(1, (int) Math.round(viewW / srcRatio));
		} else {
			fh = viewH;
			fw = Math.max(1, (int) Math.round(viewH * srcRatio));
		}
		return new Rect(viewX + (viewW - fw) / 2, viewY + (viewH - fh) / 2, fw, fh);
	}

	public Rect computeDrawRect(int viewX, int viewY, int viewW, int viewH, int srcW, int srcH) {
		Rect fitted = computeFittedRect(viewX, viewY, viewW, viewH, srcW, srcH);
		int drawW = Math.max(1, (int) Math.round(fitted.width() * this.zoom));
		int drawH = Math.max(1, (int) Math.round(fitted.height() * this.zoom));
		int centerX = viewX + viewW / 2 + (int) Math.round(this.panX);
		int centerY = viewY + viewH / 2 + (int) Math.round(this.panY);
		return new Rect(centerX - drawW / 2, centerY - drawH / 2, drawW, drawH);
	}
}
