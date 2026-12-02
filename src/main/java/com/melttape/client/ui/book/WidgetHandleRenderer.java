package com.melttape.client.ui.book;

import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Direct-manipulation bounding box, 4 corner resize handles, and top stem rotation handle
 * for selected scrapbook widgets.
 */
public final class WidgetHandleRenderer {
	public static final int CORNER_RADIUS = 4;
	public static final int ROTATE_STEM_LEN = 10;
	public static final int ROTATE_KNOB_RADIUS = 5;

	public enum HandleHit {
		NONE,
		BODY,
		RESIZE_TL,
		RESIZE_TR,
		RESIZE_BL,
		RESIZE_BR,
		ROTATE
	}

	private WidgetHandleRenderer() {
	}

	public static HandleHit hitTest(Rect box, double mouseX, double mouseY, boolean editMode) {
		if (box == null) {
			return HandleHit.NONE;
		}
		if (editMode) {
			int rotCenterX = box.x() + box.width() / 2;
			int rotCenterY = box.y() - ROTATE_STEM_LEN;
			if (Math.abs(mouseX - rotCenterX) <= ROTATE_KNOB_RADIUS + 2
					&& Math.abs(mouseY - rotCenterY) <= ROTATE_KNOB_RADIUS + 2) {
				return HandleHit.ROTATE;
			}
			if (nearPoint(mouseX, mouseY, box.x(), box.y(), CORNER_RADIUS)) {
				return HandleHit.RESIZE_TL;
			}
			if (nearPoint(mouseX, mouseY, box.right(), box.y(), CORNER_RADIUS)) {
				return HandleHit.RESIZE_TR;
			}
			if (nearPoint(mouseX, mouseY, box.x(), box.bottom(), CORNER_RADIUS)) {
				return HandleHit.RESIZE_BL;
			}
			if (nearPoint(mouseX, mouseY, box.right(), box.bottom(), CORNER_RADIUS)) {
				return HandleHit.RESIZE_BR;
			}
		}
		return box.contains(mouseX, mouseY) ? HandleHit.BODY : HandleHit.NONE;
	}

	public static void renderSelectionHandles(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect box,
			float rotationDeg,
			boolean showAngleBadge) {
		// Selection outline
		graphics.outline(box.x() - 1, box.y() - 1, box.width() + 2, box.height() + 2, SlateTheme.ACCENT_CYAN);

		// Top rotation stem + knob
		int rotX = box.x() + box.width() / 2;
		int rotY = box.y() - ROTATE_STEM_LEN;
		graphics.fill(rotX, rotY + 3, rotX + 1, box.y(), SlateTheme.ACCENT_CYAN);
		graphics.fill(rotX - 3, rotY - 3, rotX + 4, rotY + 4, SlateTheme.ACCENT_CYAN);
		graphics.outline(rotX - 3, rotY - 3, 7, 7, 0xFF0B111C);

		if (showAngleBadge) {
			String degText = Math.round(rotationDeg) + "°";
			int badgeW = font.width(degText) + 6;
			int bx = rotX - badgeW / 2;
			int by = rotY - 14;
			SlateTheme.drawCard(graphics, bx, by, badgeW, 11, 0xE60B111C, SlateTheme.ACCENT_CYAN);
			graphics.text(font, degText, bx + 3, by + 2, 0xFFFFFFFF, false);
		}

		// 4 corner resize handles
		drawCornerHandle(graphics, box.x(), box.y());
		drawCornerHandle(graphics, box.right(), box.y());
		drawCornerHandle(graphics, box.x(), box.bottom());
		drawCornerHandle(graphics, box.right(), box.bottom());
	}

	private static void drawCornerHandle(GuiGraphicsExtractor graphics, int cx, int cy) {
		graphics.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFFFFFFFF);
		graphics.outline(cx - 2, cy - 2, 5, 5, SlateTheme.ACCENT_CYAN);
	}

	private static boolean nearPoint(double px, double py, int tx, int ty, int radius) {
		return Math.abs(px - tx) <= radius && Math.abs(py - ty) <= radius;
	}
}
