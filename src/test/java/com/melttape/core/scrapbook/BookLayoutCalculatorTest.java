package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BookLayoutCalculatorTest {
	@Test
	void computesValidNonOverlappingDraftCLayoutAtMultipleScales() {
		for (int[] dims : new int[][] {{427, 240}, {640, 360}, {1280, 720}}) {
			BookLayoutCalculator.DraftCLayout layout = BookLayoutCalculator.calculate(dims[0], dims[1]);
			assertTrue(layout.timelineRail().width() >= 118);
			assertTrue(layout.leftPage().width() >= 40);
			assertTrue(layout.rightPage().width() >= 40);
			assertTrue(layout.leftPage().right() <= layout.spine().x());
			assertTrue(layout.spine().right() <= layout.rightPage().x());
			assertTrue(layout.bookCover().bottom() <= layout.toolbar().y());
			assertTrue(layout.bookCover().bottom() <= layout.timelineRail().y());
			assertTrue(layout.mainArea().bottom() <= layout.timelineRail().y());
			assertEquals(layout.leftPage().width(), layout.rightPage().width());
			assertTrue(Math.abs((layout.spine().x() + layout.spine().width() / 2.0) - dims[0] / 2.0) <= 1.0);
		}

		BookLayoutCalculator.Rect page = new BookLayoutCalculator.Rect(100, 50, 200, 100);
		int sx = BookLayoutCalculator.pageToScreenX(page, 0.5);
		int sy = BookLayoutCalculator.pageToScreenY(page, 0.25);
		assertEquals(200, sx);
		assertEquals(75, sy);
		assertEquals(0.5, BookLayoutCalculator.screenToPageX(page, sx), 0.01);
		assertEquals(0.25, BookLayoutCalculator.screenToPageY(page, sy), 0.01);
	}
}
