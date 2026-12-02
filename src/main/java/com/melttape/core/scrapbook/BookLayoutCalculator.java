package com.melttape.core.scrapbook;

/**
 * Pure-Java responsive layout calculator for the Draft C Melt Tape interface:
 * top header, persistent left vertical dot-and-line timeline rail, physical 2-page open book,
 * and bottom studio toolbar.
 */
public final class BookLayoutCalculator {
	public static final int OUTER_PADDING = 8;
	public static final int HEADER_HEIGHT = 26;
	public static final int TOOLBAR_HEIGHT = 12;
	public static final int GAP = 6;
	public static final int COVER_INSET = 6;
	public static final int PAGE_STACK_INSET = 4;
	public static final int SPINE_WIDTH = 10;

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
		int safeW = Math.max(360, screenWidth);
		int safeH = Math.max(220, screenHeight);

		int outerX = OUTER_PADDING;
		int outerY = OUTER_PADDING;
		int outerW = safeW - OUTER_PADDING * 2;
		int outerH = safeH - OUTER_PADDING * 2;
		Rect outer = new Rect(outerX, outerY, outerW, outerH);

		Rect header = new Rect(outerX, outerY, outerW, HEADER_HEIGHT);
		int bodyY = header.bottom() + 1;
		int bodyH = Math.max(120, outer.bottom() - bodyY);

		int railW = clamp((int) Math.round(outerW * 0.25), 118, 220);
		Rect timelineRail = new Rect(outerX, bodyY, railW, bodyH);

		int mainX = timelineRail.right() + 1;
		int mainW = Math.max(200, outer.right() - mainX);
		Rect mainArea = new Rect(mainX, bodyY, mainW, bodyH);

		int pad = 8;
		Rect bookHeaderBar = new Rect(mainX + pad, bodyY + 6, mainW - pad * 2, 20);
		Rect toolbar = new Rect(mainX + pad, mainArea.bottom() - TOOLBAR_HEIGHT - 6, mainW - pad * 2, TOOLBAR_HEIGHT);

		int coverTop = bookHeaderBar.bottom() + 10;
		int coverBottom = toolbar.y() - 6;
		int maxCoverH = Math.max(100, coverBottom - coverTop);
		int maxCoverW = Math.max(180, mainW - pad * 2);

		// Keep a handsome open-book proportion (~1.68 : 1) inside the available area.
		int coverW = maxCoverW;
		int coverH = (int) Math.round(coverW / 1.72);
		if (coverH > maxCoverH) {
			coverH = maxCoverH;
			coverW = Math.min(maxCoverW, (int) Math.round(coverH * 1.78));
		}
		int coverX = mainX + (mainW - coverW) / 2;
		int coverY = coverTop + Math.max(0, (maxCoverH - coverH) / 2);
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

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}
}
