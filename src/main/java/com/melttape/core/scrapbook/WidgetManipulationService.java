package com.melttape.core.scrapbook;

import com.melttape.core.scrapbook.AlbumSessionController.NormalizedBounds;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Pure-Java service handling widget bounds clamping, creation, duplication,
 * property updates, item-chip display modes, and page transfers on a {@link CanvasBook}.
 */
public final class WidgetManipulationService {
	public static final double MIN_WIDGET_WIDTH = 0.08;
	public static final double MIN_WIDGET_HEIGHT = 0.06;
	public static final double MIN_STICKER_WIDTH = 0.025;
	public static final double MIN_STICKER_HEIGHT = 0.025;

	public static final String ITEM_MODE_BADGE = "badge";
	public static final String ITEM_MODE_ICON_ONLY = "icon_only";
	private static final double DEFAULT_BADGE_W = 0.48;
	private static final double DEFAULT_BADGE_H = 0.12;
	private static final double DEFAULT_ICON_ONLY_W = 0.11;
	private static final double DEFAULT_ICON_ONLY_H = 0.09;

	private final AtomicInteger widgetSeq = new AtomicInteger(0);

	public int currentSequence() {
		return this.widgetSeq.get();
	}

	public static double minWidgetWidth(String typeId) {
		return "sticker".equals(typeId) ? MIN_STICKER_WIDTH : MIN_WIDGET_WIDTH;
	}

	public static double minWidgetHeight(String typeId) {
		return "sticker".equals(typeId) ? MIN_STICKER_HEIGHT : MIN_WIDGET_HEIGHT;
	}

	public static double clampWidgetX(double nx, double width) {
		double w = Math.max(CanvasWidget.MIN_SIZE, Math.min(CanvasWidget.MAX_SIZE, width));
		double keep = Math.min(0.10, w * 0.45);
		return Math.max(Math.max(-0.95, -(w - keep)), Math.min(1.0 - keep, nx));
	}

	public static double clampWidgetY(double ny, double height) {
		double h = Math.max(CanvasWidget.MIN_SIZE, Math.min(CanvasWidget.MAX_SIZE, height));
		double keep = Math.min(0.10, h * 0.45);
		return Math.max(Math.max(-0.95, -(h - keep)), Math.min(1.0 - keep, ny));
	}

	public static NormalizedBounds calculateCornerResize(
			double origX, double origY, double origW, double origH,
			double dxNorm, double dyNorm,
			boolean dragLeft, boolean dragTop,
			double minW, double minH) {
		double newX;
		double newW;
		if (dragLeft) {
			double right = origX + origW;
			newX = Math.max(-0.95, Math.min(right - minW, origX + dxNorm));
			newW = Math.max(minW, Math.min(CanvasWidget.MAX_SIZE, right - newX));
			if (right - newX > CanvasWidget.MAX_SIZE) {
				newX = right - CanvasWidget.MAX_SIZE;
			}
		} else {
			newX = origX;
			newW = Math.max(minW, Math.min(CanvasWidget.MAX_SIZE, origW + dxNorm));
		}
		newX = clampWidgetX(newX, newW);

		double newY;
		double newH;
		if (dragTop) {
			double bottom = origY + origH;
			newY = Math.max(-0.95, Math.min(bottom - minH, origY + dyNorm));
			newH = Math.max(minH, Math.min(CanvasWidget.MAX_SIZE, bottom - newY));
			if (bottom - newY > CanvasWidget.MAX_SIZE) {
				newY = bottom - CanvasWidget.MAX_SIZE;
			}
		} else {
			newY = origY;
			newH = Math.max(minH, Math.min(CanvasWidget.MAX_SIZE, origH + dyNorm));
		}
		newY = clampWidgetY(newY, newH);
		return new NormalizedBounds(newX, newY, newW, newH);
	}

	public static float snapRotation(float rawDeg) {
		if (Float.isNaN(rawDeg) || Float.isInfinite(rawDeg)) {
			return 0.0f;
		}
		float normalized = ((rawDeg % 360.0f) + 540.0f) % 360.0f - 180.0f;
		float[] targets = {-180.0f, -135.0f, -90.0f, -45.0f, 0.0f, 45.0f, 90.0f, 135.0f, 180.0f};
		for (float target : targets) {
			if (Math.abs(normalized - target) <= 4.0f) {
				return target == -180.0f ? 180.0f : target;
			}
		}
		return normalized;
	}

	public String nextWidgetId(CanvasBook book, String prefix) {
		String safePrefix = (prefix == null || prefix.isBlank()) ? "w" : prefix.trim();
		String candidate;
		do {
			candidate = safePrefix + "_" + this.widgetSeq.incrementAndGet();
		} while (book != null && book.containsWidgetOrStrokeId(candidate));
		return candidate;
	}

	public Optional<CanvasWidget> findWidget(CanvasBook book, int pageIndex, String widgetId) {
		if (book == null || pageIndex < 0 || pageIndex >= book.pageCount()) {
			return Optional.empty();
		}
		for (CanvasWidget widget : book.page(pageIndex).widgets) {
			if (Objects.equals(widget.id, widgetId)) {
				return Optional.of(widget);
			}
		}
		return Optional.empty();
	}

	public CanvasWidget addWidget(CanvasBook book, int pageIndex, CanvasWidget widget) {
		CanvasWidget toAdd = widget.copy();
		if (toAdd.id == null || toAdd.id.isBlank()
				|| (book != null && book.containsWidgetOrStrokeId(toAdd.id))) {
			toAdd.id = nextWidgetId(book, toAdd.typeId == null || toAdd.typeId.isBlank() ? "w" : toAdd.typeId);
		}
		book.addWidget(pageIndex, toAdd);
		return toAdd;
	}

	public Optional<CanvasWidget> duplicateWidget(CanvasBook book, int pageIndex, String widgetId) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return Optional.empty();
		}
		CanvasWidget copy = found.get().copy();
		String prefix = copy.typeId == null || copy.typeId.isBlank() ? "w" : copy.typeId;
		copy.id = nextWidgetId(book, prefix);
		copy.x = clampWidgetX(copy.x + 0.03, copy.width);
		copy.y = clampWidgetY(copy.y + 0.03, copy.height);
		book.addWidget(pageIndex, copy);
		return Optional.of(copy);
	}

	public boolean moveWidget(CanvasBook book, int pageIndex, String widgetId, double nx, double ny) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		copy.x = clampWidgetX(nx, copy.width);
		copy.y = clampWidgetY(ny, copy.height);
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean resizeWidget(CanvasBook book, int pageIndex, String widgetId, double nw, double nh) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		copy.width = Math.max(minWidgetWidth(copy.typeId), Math.min(CanvasWidget.MAX_SIZE, nw));
		copy.height = Math.max(minWidgetHeight(copy.typeId), Math.min(CanvasWidget.MAX_SIZE, nh));
		copy.x = clampWidgetX(copy.x, copy.width);
		copy.y = clampWidgetY(copy.y, copy.height);
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean resizeWidgetBounds(
			CanvasBook book, int pageIndex, String widgetId,
			double nx, double ny, double nw, double nh) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		double clampedW = Math.max(minWidgetWidth(copy.typeId), Math.min(CanvasWidget.MAX_SIZE, nw));
		double clampedH = Math.max(minWidgetHeight(copy.typeId), Math.min(CanvasWidget.MAX_SIZE, nh));
		copy.width = clampedW;
		copy.height = clampedH;
		copy.x = clampWidgetX(nx, clampedW);
		copy.y = clampWidgetY(ny, clampedH);
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean updateWidgetProperty(CanvasBook book, int pageIndex, String widgetId, String key, String value) {
		if (key == null || key.isBlank()) {
			return false;
		}
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		copy.properties.put(key.trim(), value == null ? "" : value);
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean updateWidgetProperties(
			CanvasBook book, int pageIndex, String widgetId, Map<String, String> updates) {
		if (updates == null || updates.isEmpty()) {
			return false;
		}
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		for (Map.Entry<String, String> entry : updates.entrySet()) {
			if (entry.getKey() != null && !entry.getKey().isBlank()) {
				copy.properties.put(entry.getKey().trim(), entry.getValue() == null ? "" : entry.getValue());
			}
		}
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean updateWidgetCaption(CanvasBook book, int pageIndex, String widgetId, String caption) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		if (caption == null) {
			copy.properties.remove("caption");
		} else {
			copy.properties.put("caption", caption.trim());
		}
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean updateWidgetBackNote(CanvasBook book, int pageIndex, String widgetId, String note) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		if (note == null || note.isBlank()) {
			copy.properties.remove("backNote");
		} else {
			copy.properties.put("backNote", note.trim());
		}
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean updateWidgetZoom(CanvasBook book, int pageIndex, String widgetId, MediaZoomCrop crop) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty() || crop == null) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		crop.writeToProperties(copy.properties);
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public Optional<CanvasWidget> transferWidgetToPage(
			CanvasBook book, int fromPage, int toPage, String widgetId, double nx, double ny) {
		if (fromPage == toPage || toPage < 0 || toPage >= book.pageCount()) {
			return Optional.empty();
		}
		Optional<CanvasWidget> found = findWidget(book, fromPage, widgetId);
		if (found.isEmpty()) {
			return Optional.empty();
		}
		CanvasWidget moved = found.get().copy();
		moved.x = clampWidgetX(nx, moved.width);
		moved.y = clampWidgetY(ny, moved.height);
		book.removeWidget(fromPage, widgetId);
		book.addWidget(toPage, moved);
		return Optional.of(moved);
	}

	public boolean rotateWidget(CanvasBook book, int pageIndex, String widgetId, float deltaDeg) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		copy.rotationDeg += deltaDeg;
		copy.sanitize();
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean setWidgetRotation(CanvasBook book, int pageIndex, String widgetId, float rotationDeg) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		copy.rotationDeg = rotationDeg;
		copy.sanitize();
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean setWidgetFrame(CanvasBook book, int pageIndex, String widgetId, String frameId) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		copy.frameId = frameId == null ? "" : frameId.trim();
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean setWidgetFrameWithHash(
			CanvasBook book, int pageIndex, String widgetId, String frameId, String embeddedHash) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		copy.frameId = (frameId == null || frameId.isBlank()) ? "polaroid" : frameId.trim();
		if (embeddedHash != null && !embeddedHash.isBlank()) {
			copy.properties.put("frameEmbeddedHash", embeddedHash.trim());
		} else {
			copy.properties.remove("frameEmbeddedHash");
		}
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean togglePipKind(CanvasBook book, int pageIndex, String widgetId) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		String current = copy.properties.getOrDefault("kind", "book");
		copy.properties.put("kind", "sign".equals(current) ? "book" : "sign");
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean setItemChipStyle(CanvasBook book, int pageIndex, String widgetId, String styleId) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		copy.frameId = styleId == null || styleId.isBlank() ? "classic" : styleId.trim();
		if (ITEM_MODE_ICON_ONLY.equalsIgnoreCase(copy.properties.get("displayMode"))) {
			applyItemChipDisplayMode(copy, ITEM_MODE_BADGE);
		}
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean setItemChipDisplayMode(CanvasBook book, int pageIndex, String widgetId, String displayMode) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		applyItemChipDisplayMode(copy, displayMode);
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean updateItemChipDescription(CanvasBook book, int pageIndex, String widgetId, String description) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		String trimmed = description == null ? "" : description.trim();
		if (trimmed.isEmpty()) {
			copy.properties.remove("description");
		} else {
			copy.properties.put("description", trimmed);
		}
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean replaceItemChipData(
			CanvasBook book, int pageIndex, String widgetId, Map<String, String> itemProps) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty() || itemProps == null) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		copy.properties.remove("itemStackJson");
		copy.properties.remove("tooltipLines");
		copy.properties.remove("itemCount");
		for (Map.Entry<String, String> entry : itemProps.entrySet()) {
			if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
				copy.properties.put(entry.getKey().trim(), entry.getValue());
			}
		}
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean togglePipNoteCollapsed(CanvasBook book, int pageIndex, String widgetId) {
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		PipNoteData updated = PipNoteData.fromProperties(copy.properties)
				.withCollapsed(!"true".equalsIgnoreCase(copy.properties.get("collapsed")));
		copy.properties.clear();
		copy.properties.putAll(updated.toProperties());
		book.updateWidget(pageIndex, copy);
		return true;
	}

	public boolean updatePipNoteData(CanvasBook book, int pageIndex, String widgetId, PipNoteData data) {
		if (data == null) {
			return false;
		}
		Optional<CanvasWidget> found = findWidget(book, pageIndex, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget copy = found.get().copy();
		copy.properties.clear();
		copy.properties.putAll(data.toProperties());
		book.updateWidget(pageIndex, copy);
		return true;
	}

	private static void applyItemChipDisplayMode(CanvasWidget copy, String displayMode) {
		String target = ITEM_MODE_ICON_ONLY.equalsIgnoreCase(displayMode) ? ITEM_MODE_ICON_ONLY : ITEM_MODE_BADGE;
		String current = ITEM_MODE_ICON_ONLY.equalsIgnoreCase(copy.properties.get("displayMode"))
				? ITEM_MODE_ICON_ONLY : ITEM_MODE_BADGE;
		copy.properties.put("displayMode", target);
		if (target.equals(current)) {
			return;
		}
		if (ITEM_MODE_ICON_ONLY.equals(target)) {
			copy.properties.put("savedBadgeW", Double.toString(copy.width));
			copy.properties.put("savedBadgeH", Double.toString(copy.height));
			copy.width = DEFAULT_ICON_ONLY_W;
			copy.height = DEFAULT_ICON_ONLY_H;
		} else {
			double w = parseDoubleOr(copy.properties.get("savedBadgeW"), DEFAULT_BADGE_W);
			double h = parseDoubleOr(copy.properties.get("savedBadgeH"), DEFAULT_BADGE_H);
			copy.width = Math.max(MIN_WIDGET_WIDTH, Math.min(1.0, w));
			copy.height = Math.max(MIN_WIDGET_HEIGHT, Math.min(1.0, h));
		}
		copy.x = clampWidgetX(copy.x, copy.width);
		copy.y = clampWidgetY(copy.y, copy.height);
	}

	private static double parseDoubleOr(String raw, double fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		try {
			double val = Double.parseDouble(raw.trim());
			return Double.isFinite(val) ? val : fallback;
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}
}
