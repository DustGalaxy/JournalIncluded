package com.melttape.core.scrapbook;

/**
 * Pure-Java responsive layout calculator for the Draft C Melt Tape interface:
 * top header, persistent left vertical dot-and-line timeline rail, physical 2-page open book,
 * and bottom studio toolbar.
 */
public final class BookLayoutCalculator {
	public static final int OUTER_PADDING = 8;
	public static final int HEADER_HEIGHT = 12;
	public static final int BOTTOM_TIMELINE_HEIGHT = 24;
	public static final int FAN_CLEARANCE = 34;
	public static final int TOOLBAR_HEIGHT = 10;
	public static final int GAP = 6;
	public static final int COVER_INSET = 6;
	public static final int PAGE_STACK_INSET = 4;
	public static final int SPINE_WIDTH = 10;
	public static final int RIGHT_TAB_RESERVE = 22;
	public static final float MIN_BOOK_SCALE = 0.55f;
	public static final float MAX_BOOK_SCALE = 1.25f;
	public static final int RESIZE_CORNER_SIZE = 12;

	public enum BookResizeCorner {
		NONE,
		BOTTOM_LEFT,
		BOTTOM_RIGHT
	}

	private BookLayoutCalculator() {
	}

	public record Rect(int x, int y, int width, int height) {
		public int right() {
			return this.x + this.width;
		}

		public int bottom() {
			return this.y + this.height;
		}

		public boolean contains(double px, double py) {
			return px >= this.x && px < right() && py >= this.y && py < bottom();
		}
	}

	public record DraftCLayout(
			Rect outerPanel,
			Rect header,
			Rect timelineRail,
			Rect mainArea,
			Rect bookHeaderBar,
			Rect bookCover,
			Rect leftPage,
			Rect spine,
			Rect rightPage,
			Rect toolbar) {
	}

	public static DraftCLayout calculate(int screenWidth, int screenHeight) {
		return calculate(screenWidth, screenHeight, 0, 0, 1.0f, 1.0f);
	}

	public static DraftCLayout calculate(int screenWidth, int screenHeight, int bookOffsetX, int bookOffsetY) {
		return calculate(screenWidth, screenHeight, bookOffsetX, bookOffsetY, 1.0f, 1.0f);
	}

	public static DraftCLayout calculate(
			int screenWidth,
			int screenHeight,
			int bookOffsetX,
			int bookOffsetY,
			float bookScaleW,
			float bookScaleH) {
		int safeW = Math.max(360, screenWidth);
		int safeH = Math.max(220, screenHeight);
		float sW = Float.isFinite(bookScaleW)
				? Math.max(MIN_BOOK_SCALE, Math.min(MAX_BOOK_SCALE, bookScaleW))
				: 1.0f;
		float sH = Float.isFinite(bookScaleH)
				? Math.max(MIN_BOOK_SCALE, Math.min(MAX_BOOK_SCALE, bookScaleH))
				: 1.0f;

		int outerX = OUTER_PADDING;
		int outerY = OUTER_PADDING;
		int outerW = safeW - OUTER_PADDING * 2;
		int outerH = safeH - OUTER_PADDING * 2;
		Rect outer = new Rect(outerX, outerY, outerW, outerH);

		Rect header = new Rect(outerX, outerY, outerW, HEADER_HEIGHT);
		int bodyY = header.bottom() + 1;

		int timelineY = outer.bottom() - BOTTOM_TIMELINE_HEIGHT;
		Rect timelineRail = new Rect(outerX + 10, timelineY, Math.max(120, outerW - 20), BOTTOM_TIMELINE_HEIGHT);

		int mainH = Math.max(120, timelineRail.y() - bodyY);
		Rect mainArea = new Rect(outerX, bodyY, outerW, mainH);

		int pad = 8;
		Rect bookHeaderBar = new Rect(outerX + pad, bodyY + 2, outerW - pad * 2, 10);
		Rect toolbar = new Rect(outerX + 10, timelineRail.y() - TOOLBAR_HEIGHT - 2, Math.max(120, outerW - 20), TOOLBAR_HEIGHT);

		int coverTop = OUTER_PADDING + 14;
		int coverBottom = timelineRail.y() - FAN_CLEARANCE;
		int maxCoverH = Math.max(100, coverBottom - coverTop);
		int maxCoverW = Math.max(180, safeW - (OUTER_PADDING + RIGHT_TAB_RESERVE) * 2);

		// Base generous open-book proportions centered on the exact horizontal screen center.
		int defaultCoverW = maxCoverW;
		int defaultCoverH = (int) Math.round(defaultCoverW / 1.82);
		if (defaultCoverH > maxCoverH) {
			defaultCoverH = maxCoverH;
			defaultCoverW = Math.min(maxCoverW, (int) Math.round(defaultCoverH * 1.88));
		}

		int absMaxCoverW = Math.max(200, safeW - 24);
		int absMaxCoverH = Math.max(110, timelineRail.y() - header.bottom() - 8);
		int coverW = Math.max(180, Math.min(absMaxCoverW, (int) Math.round(defaultCoverW * sW)));
		int coverH = Math.max(110, Math.min(absMaxCoverH, (int) Math.round(defaultCoverH * sH)));
		if ((coverW & 1) != 0) {
			coverW--;
		}
		int baseCoverX = (safeW - coverW) / 2;
		int baseCoverY = coverTop + Math.max(0, (maxCoverH - coverH) / 2);
		int minCoverX = -coverW + 84;
		int maxCoverX = safeW - 84;
		int minCoverY = header.bottom() + 2;
		int maxCoverY = Math.max(minCoverY, timelineRail.y() - 56);
		int coverX = Math.max(minCoverX, Math.min(maxCoverX, baseCoverX + bookOffsetX));
		int coverY = Math.max(minCoverY, Math.min(maxCoverY, baseCoverY + bookOffsetY));
		Rect bookCover = new Rect(coverX, coverY, coverW, coverH);

		int pagesX = coverX + COVER_INSET + PAGE_STACK_INSET;
		int pagesY = coverY + COVER_INSET;
		int pagesW = Math.max(120, coverW - (COVER_INSET + PAGE_STACK_INSET) * 2);
		int pagesH = Math.max(80, coverH - COVER_INSET * 2);

		int singlePageW = Math.max(40, (pagesW - SPINE_WIDTH) / 2);
		Rect leftPage = new Rect(pagesX, pagesY, singlePageW, pagesH);
		Rect spine = new Rect(leftPage.right(), pagesY, SPINE_WIDTH, pagesH);
		Rect rightPage = new Rect(spine.right(), pagesY, pagesW - singlePageW - SPINE_WIDTH, pagesH);

		return new DraftCLayout(
				outer,
				header,
				timelineRail,
				mainArea,
				bookHeaderBar,
				bookCover,
				leftPage,
				spine,
				rightPage,
				toolbar);
	}

	public static Rect bottomLeftResizeRect(DraftCLayout layout) {
		if (layout == null) {
			return new Rect(0, 0, 0, 0);
		}
		Rect c = layout.bookCover();
		return new Rect(c.x() - 2, c.bottom() - RESIZE_CORNER_SIZE + 2, RESIZE_CORNER_SIZE, RESIZE_CORNER_SIZE);
	}

	public static Rect bottomRightResizeRect(DraftCLayout layout) {
		if (layout == null) {
			return new Rect(0, 0, 0, 0);
		}
		Rect c = layout.bookCover();
		return new Rect(c.right() - RESIZE_CORNER_SIZE + 2, c.bottom() - RESIZE_CORNER_SIZE + 2,
				RESIZE_CORNER_SIZE, RESIZE_CORNER_SIZE);
	}

	public static BookResizeCorner hitResizeCorner(DraftCLayout layout, double px, double py) {
		if (layout == null) {
			return BookResizeCorner.NONE;
		}
		if (bottomRightResizeRect(layout).contains(px, py)) {
			return BookResizeCorner.BOTTOM_RIGHT;
		}
		if (bottomLeftResizeRect(layout).contains(px, py)) {
			return BookResizeCorner.BOTTOM_LEFT;
		}
		return BookResizeCorner.NONE;
	}

	public static boolean isBookDragHandle(DraftCLayout layout, double px, double py) {
		if (layout == null || !layout.bookCover().contains(px, py)) {
			return false;
		}
		if (hitResizeCorner(layout, px, py) != BookResizeCorner.NONE) {
			return false;
		}
		return !layout.leftPage().contains(px, py) && !layout.rightPage().contains(px, py);
	}

	public static int pageToScreenX(Rect page, double normX) {
		return page.x() + (int) Math.round(normX * page.width());
	}

	public static int pageToScreenY(Rect page, double normY) {
		return page.y() + (int) Math.round(normY * page.height());
	}

	public static double screenToPageX(Rect page, double px) {
		if (page.width() <= 0) {
			return 0.0;
		}
		return Math.max(0.0, Math.min(1.0, (px - page.x()) / page.width()));
	}

	public static double screenToPageY(Rect page, double py) {
		if (page.height() <= 0) {
			return 0.0;
		}
		return Math.max(0.0, Math.min(1.0, (py - page.y()) / page.height()));
	}
}
