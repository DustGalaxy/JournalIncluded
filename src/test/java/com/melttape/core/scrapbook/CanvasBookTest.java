package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CanvasBookTest {
	@Test
	void startsWithTwoPageSpreadAndSupportsWidgetAndStrokeEditing() {
		CanvasBook book = new CanvasBook();
		assertEquals(2, book.pageCount());
		assertEquals(1, book.spreadCount());
		assertEquals(0, book.leftPage(0).pageIndex);
		assertEquals(1, book.rightPage(0).pageIndex);

		int secondSpread = book.addSpread();
		assertEquals(1, secondSpread);
		assertEquals(4, book.pageCount());

		CanvasWidget w1 = new CanvasWidget("w1", "photo", 0.1, 0.1, 0.3, 0.3, 5.0f, 1, "tape", Map.of());
		CanvasWidget w2 = new CanvasWidget("w2", "sticker", 0.4, 0.4, 0.1, 0.1, 0.0f, 5, "", Map.of());
		book.addWidget(0, w1);
		book.addWidget(0, w2);

		assertTrue(book.bringToFront(0, "w1"));
		assertEquals("w1", book.page(0).widgets.get(1).id);
		assertEquals(6, book.page(0).widgets.get(1).zIndex);

		CanvasWidget moved = book.page(0).widgets.get(1).copy();
		moved.x = 0.5;
		assertTrue(book.updateWidget(0, moved));
		assertEquals(0.5, book.page(0).widgets.get(1).x);

		assertTrue(book.removeWidget(0, "w2"));
		assertEquals(1, book.page(0).widgets.size());

		book.addStroke(1, new DrawStroke("s1", StrokeTool.ARROW, 0xFFFF0000, 3.0f,
				List.of(new StrokePoint(0.1f, 0.2f), new StrokePoint(0.8f, 0.7f))));
		assertEquals(1, book.page(1).strokes.size());
		assertTrue(book.undoLastStroke(1));
		assertFalse(book.undoLastStroke(1));

		assertTrue(book.removeSpread(1));
		assertEquals(2, book.pageCount());
		assertFalse(book.removeSpread(0));
	}

	@Test
	void sanitizesInvalidNumbersAndMaintainsBoundedHistory() {
		CanvasWidget dirty = new CanvasWidget(
				"w_bad", "", Double.NaN, 2.5, 0.001, Double.POSITIVE_INFINITY, 540.0f, 0, null, null);
		assertEquals("photo", dirty.typeId);
		assertEquals(0.1, dirty.x);
		assertEquals(1.0, dirty.y);
		assertEquals(CanvasWidget.MIN_SIZE, dirty.width);
		assertEquals(0.25, dirty.height);
		assertEquals(180.0f, dirty.rotationDeg);

		CanvasBook oddBook = new CanvasBook();
		oddBook.pages.remove(1);
		oddBook.sanitize();
		assertEquals(2, oddBook.pageCount());

		CanvasHistory<String> history = new CanvasHistory<>("s0", 2);
		history.record("s1");
		history.record("s2");
		history.record("s3"); // evicts s0
		assertTrue(history.canUndo());
		assertEquals("s2", history.undo().orElseThrow());
		assertEquals("s1", history.undo().orElseThrow());
		assertFalse(history.canUndo());
		assertEquals("s2", history.redo().orElseThrow());
		history.record("s2_branch");
		assertFalse(history.canRedo());
	}
}
