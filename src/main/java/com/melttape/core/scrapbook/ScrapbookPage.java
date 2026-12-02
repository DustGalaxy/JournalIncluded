package com.melttape.core.scrapbook;

import java.util.ArrayList;
import java.util.List;

/**
 * Single page inside a {@link CanvasBook}, containing placed widgets and drawn strokes.
 */
public final class ScrapbookPage {
	public int pageIndex = 0;
	public String backgroundStyle = "paper_cream";
	public List<CanvasWidget> widgets = new ArrayList<>();
	public List<DrawStroke> strokes = new ArrayList<>();

	public ScrapbookPage() {
	}

	public ScrapbookPage(int pageIndex) {
		this.pageIndex = Math.max(0, pageIndex);
	}

	public ScrapbookPage copy() {
		ScrapbookPage copy = new ScrapbookPage(this.pageIndex);
		copy.backgroundStyle = this.backgroundStyle;
		for (CanvasWidget widget : this.widgets) {
			if (widget != null) {
				copy.widgets.add(widget.copy());
			}
		}
		for (DrawStroke stroke : this.strokes) {
			if (stroke != null) {
				copy.strokes.add(stroke.copy());
			}
		}
		copy.sanitize();
		return copy;
	}

	public void sanitize() {
		if (this.pageIndex < 0) {
			this.pageIndex = 0;
		}
		if (this.backgroundStyle == null || this.backgroundStyle.isBlank()) {
			this.backgroundStyle = "paper_cream";
		} else {
			this.backgroundStyle = this.backgroundStyle.trim();
		}

		List<CanvasWidget> cleanWidgets = new ArrayList<>();
		if (this.widgets != null) {
			for (CanvasWidget widget : this.widgets) {
				if (widget != null) {
					widget.sanitize();
					cleanWidgets.add(widget);
				}
			}
		}
		this.widgets = cleanWidgets;

		List<DrawStroke> cleanStrokes = new ArrayList<>();
		if (this.strokes != null) {
			for (DrawStroke stroke : this.strokes) {
				if (stroke != null) {
					stroke.sanitize();
					cleanStrokes.add(stroke);
				}
			}
		}
		this.strokes = cleanStrokes;
	}
}
