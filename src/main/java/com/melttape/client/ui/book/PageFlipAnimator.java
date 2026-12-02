package com.melttape.client.ui.book;

import com.melttape.client.ui.media.JournalSounds;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.PaperStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Smooth 220ms page-flip shadow & edge-highlight sweep across the open 2-page spread.
 */
public final class PageFlipAnimator {
	private static final long DURATION_MS = 220L;

	private boolean active = false;
	private long elapsedMs = 0L;
	private int direction = 1;

	public boolean isActive() {
		return this.active;
	}

	public void trigger(int direction) {
		this.direction = direction >= 0 ? 1 : -1;
		this.elapsedMs = 0L;
		this.active = true;
		JournalSounds.playPageTurn();
	}

	public void tick(long dtMs) {
		if (!this.active) {
			return;
		}
		this.elapsedMs += Math.max(1L, dtMs);
		if (this.elapsedMs >= DURATION_MS) {
			this.active = false;
			this.elapsedMs = 0L;
		}
	}

	public void render(GuiGraphicsExtractor graphics, DraftCLayout layout, PaperStyle paper) {
		if (!this.active || layout == null) {
			return;
		}
		double raw = Math.max(0.0, Math.min(1.0, (double) this.elapsedMs / DURATION_MS));
		double eased = 1.0 - Math.pow(1.0 - raw, 3.0);
		double envelope = Math.sin(Math.PI * raw);

		Rect left = layout.leftPage();
		Rect right = layout.rightPage();
		int totalW = right.right() - left.x();
		if (totalW <= 16) {
			return;
		}
		int topY = left.y();
		int botY = left.bottom();

		// Fold line sweeps right-to-left when advancing (+1), left-to-right when going back (-1)
		int foldX = this.direction > 0
				? (int) Math.round(right.right() - eased * totalW)
				: (int) Math.round(left.x() + eased * totalW);

		int shadowAlpha = Math.max(0, Math.min(0x55, (int) Math.round(0x50 * envelope)));
		int highlightAlpha = Math.max(0, Math.min(0x45, (int) Math.round(0x40 * envelope)));
		int sheetWidth = Math.max(12, Math.min(34, totalW / 8));

		int edgeColor = paper != null ? (paper.paperBg() & 0x00FFFFFF) | (highlightAlpha << 24)
				: (0x00FFFFFF | (highlightAlpha << 24));
		int shadowColor = shadowAlpha << 24;
		int creaseColor = (Math.min(0x70, shadowAlpha + 0x18)) << 24;

		if (this.direction > 0) {
			int sheetStart = Math.max(left.x(), foldX - sheetWidth);
			int sheetEnd = Math.min(right.right(), foldX);
			if (sheetEnd > sheetStart) {
				graphics.fill(sheetStart, topY, sheetEnd, botY, edgeColor);
			}
			int shStart = Math.max(left.x(), foldX);
			int shEnd = Math.min(right.right(), foldX + 18);
			if (shEnd > shStart) {
				graphics.fill(shStart, topY, shEnd, botY, shadowColor);
			}
		} else {
			int sheetStart = Math.max(left.x(), foldX);
			int sheetEnd = Math.min(right.right(), foldX + sheetWidth);
			if (sheetEnd > sheetStart) {
				graphics.fill(sheetStart, topY, sheetEnd, botY, edgeColor);
			}
			int shStart = Math.max(left.x(), foldX - 18);
			int shEnd = Math.min(right.right(), foldX);
			if (shEnd > shStart) {
				graphics.fill(shStart, topY, shEnd, botY, shadowColor);
			}
		}

		int cx0 = Math.max(left.x(), foldX - 1);
		int cx1 = Math.min(right.right(), foldX + 1);
		if (cx1 > cx0) {
			graphics.fill(cx0, topY, cx1, botY, creaseColor);
		}
	}
}
