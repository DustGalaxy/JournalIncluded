package com.melttape.core.scrapbook;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Multi-page living scrapbook model organized in 2-page spreads.
 * Every book starts with 2 pages (spread 0) and expands by 2 pages per {@link #addSpread()}.
 */
public final class CanvasBook {
	public String coverStyleId = "";
	public String paperStyleId = "";
	public List<ScrapbookPage> pages = new ArrayList<>();

	public CanvasBook() {
		this.pages.add(new ScrapbookPage(0));
		this.pages.add(new ScrapbookPage(1));
	}

	public int pageCount() {
		return this.pages.size();
	}

	public int spreadCount() {
		return (this.pages.size() + 1) / 2;
	}

	public ScrapbookPage page(int pageIndex) {
		if (pageIndex < 0 || pageIndex >= this.pages.size()) {
			throw new IndexOutOfBoundsException("Invalid pageIndex: " + pageIndex);
		}
		return this.pages.get(pageIndex);
	}

	public ScrapbookPage leftPage(int spreadIndex) {
		return page(spreadIndex * 2);
	}

	public ScrapbookPage rightPage(int spreadIndex) {
		return page(spreadIndex * 2 + 1);
	}

	/**
	 * Appends a new 2-page spread (+ Page action) and returns the new spread index.
	 */
	public int addSpread() {
		int nextIndex = this.pages.size();
		this.pages.add(new ScrapbookPage(nextIndex));
		this.pages.add(new ScrapbookPage(nextIndex + 1));
		return spreadCount() - 1;
	}

	public boolean removeSpread(int spreadIndex) {
		if (spreadCount() <= 1 || spreadIndex < 0 || spreadIndex >= spreadCount()) {
			return false;
		}
		int rightIdx = spreadIndex * 2 + 1;
		int leftIdx = spreadIndex * 2;
		if (rightIdx < this.pages.size()) {
			this.pages.remove(rightIdx);
		}
		if (leftIdx < this.pages.size()) {
			this.pages.remove(leftIdx);
		}
		sanitize();
		return true;
	}

	public void addWidget(int pageIndex, CanvasWidget widget) {
		Objects.requireNonNull(widget, "widget must not be null");
		ScrapbookPage target = page(pageIndex);
		CanvasWidget copy = widget.copy();
		if (copy.id.isEmpty()) {
			throw new IllegalArgumentException("widget.id must not be blank");
		}
		int maxZ = maxZIndex(target);
		if (copy.zIndex <= 0 && !target.widgets.isEmpty()) {
			copy.zIndex = maxZ + 1;
		}
		target.widgets.add(copy);
	}

	public boolean updateWidget(int pageIndex, CanvasWidget updated) {
		Objects.requireNonNull(updated, "updated widget must not be null");
		ScrapbookPage target = page(pageIndex);
		for (int i = 0; i < target.widgets.size(); i++) {
			if (Objects.equals(target.widgets.get(i).id, updated.id)) {
				target.widgets.set(i, updated.copy());
				return true;
			}
		}
		return false;
	}

	public boolean removeWidget(int pageIndex, String widgetId) {
		if (widgetId == null || widgetId.isBlank()) {
			return false;
		}
		ScrapbookPage target = page(pageIndex);
		return target.widgets.removeIf(w -> Objects.equals(w.id, widgetId));
	}

	public boolean bringToFront(int pageIndex, String widgetId) {
		if (widgetId == null || widgetId.isBlank()) {
			return false;
		}
		ScrapbookPage target = page(pageIndex);
		int foundIndex = -1;
		for (int i = 0; i < target.widgets.size(); i++) {
			if (Objects.equals(target.widgets.get(i).id, widgetId)) {
				foundIndex = i;
				break;
			}
		}
		if (foundIndex < 0) {
			return false;
		}
		int nextZ = maxZIndex(target) + 1;
		CanvasWidget widget = target.widgets.remove(foundIndex);
		widget.zIndex = nextZ;
		target.widgets.add(widget);
		return true;
	}

	public boolean sendToBack(int pageIndex, String widgetId) {
		if (widgetId == null || widgetId.isBlank()) {
			return false;
		}
		ScrapbookPage target = page(pageIndex);
		int foundIndex = -1;
		int minZ = 0;
		for (int i = 0; i < target.widgets.size(); i++) {
			CanvasWidget w = target.widgets.get(i);
			if (i == 0 || w.zIndex < minZ) {
				minZ = w.zIndex;
			}
			if (Objects.equals(w.id, widgetId)) {
				foundIndex = i;
			}
		}
		if (foundIndex < 0) {
			return false;
		}
		CanvasWidget widget = target.widgets.remove(foundIndex);
		widget.zIndex = minZ - 1;
		target.widgets.add(0, widget);
		return true;
	}

	public void addStroke(int pageIndex, DrawStroke stroke) {
		Objects.requireNonNull(stroke, "stroke must not be null");
		ScrapbookPage target = page(pageIndex);
		target.strokes.add(stroke.copy());
	}

	public boolean undoLastStroke(int pageIndex) {
		ScrapbookPage target = page(pageIndex);
		if (target.strokes.isEmpty()) {
			return false;
		}
		target.strokes.remove(target.strokes.size() - 1);
		return true;
	}

	public CanvasBook copy() {
		CanvasBook copy = new CanvasBook();
		copy.coverStyleId = this.coverStyleId;
		copy.paperStyleId = this.paperStyleId;
		copy.pages.clear();
		for (ScrapbookPage page : this.pages) {
			if (page != null) {
				copy.pages.add(page.copy());
			}
		}
		copy.sanitize();
		return copy;
	}

	/**
	 * Ensures at least one 2-page spread, even page count, contiguous page indices, and valid children.
	 */
	public void sanitize() {
		this.coverStyleId = this.coverStyleId == null ? "" : this.coverStyleId.trim();
		this.paperStyleId = this.paperStyleId == null ? "" : this.paperStyleId.trim();
		List<ScrapbookPage> cleaned = new ArrayList<>();
		if (this.pages != null) {
			for (ScrapbookPage page : this.pages) {
				if (page != null) {
					page.sanitize();
					cleaned.add(page);
				}
			}
		}
		while (cleaned.size() < 2 || cleaned.size() % 2 != 0) {
			cleaned.add(new ScrapbookPage(cleaned.size()));
		}
		for (int i = 0; i < cleaned.size(); i++) {
			cleaned.get(i).pageIndex = i;
		}
		this.pages = cleaned;
	}

	private static int maxZIndex(ScrapbookPage page) {
		int max = 0;
		for (CanvasWidget w : page.widgets) {
			if (w.zIndex > max) {
				max = w.zIndex;
			}
		}
		return max;
	}
}
