package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class StrokeHitTesterTest {
	@Test
	void detectsSinglePointDotsLinesArrowsAndFastSweeps() {
		DrawStroke dot = new DrawStroke("dot_1", StrokeTool.PEN, 0xFFDC2626, 4.0f,
				List.of(new StrokePoint(0.25f, 0.50f)));
		DrawStroke line = new DrawStroke("line_1", StrokeTool.PEN, 0xFF0284C7, 2.0f,
				List.of(new StrokePoint(0.10f, 0.20f), new StrokePoint(0.80f, 0.20f)));
		DrawStroke arrow = new DrawStroke("arrow_1", StrokeTool.ARROW, 0xFFD97706, 2.0f,
				List.of(new StrokePoint(0.20f, 0.80f), new StrokePoint(0.70f, 0.80f)));

		int pageW = 200;
		int pageH = 300;

		assertTrue(StrokeHitTester.hitsStroke(dot, 0.25, 0.50, pageW, pageH, 6.0));
		assertFalse(StrokeHitTester.hitsStroke(dot, 0.60, 0.50, pageW, pageH, 6.0));

		assertTrue(StrokeHitTester.hitsStroke(line, 0.45, 0.205, pageW, pageH, 6.0));
		assertFalse(StrokeHitTester.hitsStroke(line, 0.45, 0.35, pageW, pageH, 6.0));

		// Arrowhead barb hit test
		assertTrue(StrokeHitTester.hitsStroke(arrow, 0.68, 0.79, pageW, pageH, 6.0));

		// Fast sweep across the horizontal line
		List<String> swept = StrokeHitTester.findHitStrokeIdsAlongSegment(
				List.of(dot, line, arrow),
				0.50, 0.05,
				0.50, 0.60,
				pageW, pageH, 6.0);
		assertEquals(List.of("line_1"), swept);
	}
}
