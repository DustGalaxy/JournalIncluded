package com.melttape.client.ui.book;

import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasWidget;

/**
 * Shared hit-region records and aspect-fitting helpers used between {@link BookWidgetRenderer}
 * and {@link com.melttape.client.ui.panels.BookCanvasPanel}.
 */
public final class BookHitRegions {
	private BookHitRegions() {}

	public record BookmarkHit(Rect rect, String storyId) {}

	public record ClipControlHit(Rect playRect, Rect scrubRect, Rect widgetBox, float rotationDeg, String mediaKey) {}

	public record CaptionHit(Rect rect, int pageIndex, CanvasWidget widget) {}

	public record CardFlipHit(Rect localRect, Rect widgetBox, float rotationDeg, String widgetId) {}

	public record CardBackNoteHit(
			Rect localRect, Rect widgetBox, float rotationDeg, int pageIndex, CanvasWidget widget, String currentNote) {}

	public record MediaZoomHit(
			Rect imgRect, Rect widgetBox, Rect resetBadgeRect, float rotationDeg, int pageIndex, String widgetId) {}

	public record CompareSliderHit(Rect fitRect, Rect widgetBox, float rotationDeg, int pageIndex, String widgetId) {}

	public static Rect fitAspect(int x, int y, int w, int h, int srcW, int srcH) {
		if (w <= 0 || h <= 0) {
			return new Rect(x, y, 1, 1);
		}
		double target = (double) Math.max(1, srcW) / Math.max(1, srcH);
		double boxAspect = (double) w / h;
		int outW;
		int outH;
		if (boxAspect > target) {
			outH = h;
			outW = Math.max(1, (int) Math.round(h * target));
		} else {
			outW = w;
			outH = Math.max(1, (int) Math.round(w / target));
		}
		return new Rect(x + (w - outW) / 2, y + (h - outH) / 2, outW, outH);
	}
}
