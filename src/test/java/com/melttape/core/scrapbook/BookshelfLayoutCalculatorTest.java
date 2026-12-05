package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.scrapbook.BookLayoutCalculator.BookResizeCorner;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookshelfLayoutCalculator.BookItem;
import com.melttape.core.scrapbook.BookshelfLayoutCalculator.BookSpineSlot;
import com.melttape.core.scrapbook.BookshelfLayoutCalculator.ShelfLayout;
import com.melttape.core.scrapbook.BookshelfLayoutCalculator.SpineTier;
import com.melttape.core.storage.StoryCollection;
import java.util.List;
import org.junit.jupiter.api.Test;

final class BookshelfLayoutCalculatorTest {

	@Test
	void spineTierScalesWithPageCount() {
		assertEquals(SpineTier.THIN, SpineTier.forPageCount(1));
		assertEquals(SpineTier.THIN, SpineTier.forPageCount(2));
		assertEquals(SpineTier.STANDARD, SpineTier.forPageCount(4));
		assertEquals(SpineTier.THICK, SpineTier.forPageCount(10));
		assertEquals(SpineTier.TOME, SpineTier.forPageCount(16));
		assertTrue(SpineTier.TOME.width() > SpineTier.THICK.width());
		assertTrue(SpineTier.THICK.width() > SpineTier.STANDARD.width());
		assertTrue(SpineTier.STANDARD.width() > SpineTier.THIN.width());
	}

	@Test
	void packsBooksAcrossMultipleShelfRowsAndAlignsBaselines() {
		List<BookItem> items = List.of(
				new BookItem("s1", "Thin", 2),
				new BookItem("s2", "Standard", 4),
				new BookItem("s3", "Thick", 8),
				new BookItem("s4", "Tome", 18),
				new BookItem("s5", "Overflow", 6));

		ShelfLayout layout = BookshelfLayoutCalculator.layoutBooks(items, 10, 40, 96);
		assertEquals(5, layout.slots().size());
		assertTrue(layout.totalRows() >= 2, "Should wrap overflowing books to a second shelf tier");

		BookSpineSlot first = layout.slots().get(0);
		BookSpineSlot second = layout.slots().get(1);
		assertEquals(0, first.tierRow());
		assertEquals(0, second.tierRow());
		assertEquals(first.rect().bottom(), second.rect().bottom(),
				"Books on the same shelf row must rest flush on the same wooden plank");
		assertNotEquals(first.rect().y(), second.rect().y(),
				"Different tiers have distinct heights for a natural bookshelf silhouette");
	}

	@Test
	void autoFitsManyBooksInsideViewportWithoutOverflowOrScrollbar() {
		java.util.List<BookItem> many = new java.util.ArrayList<>();
		for (int i = 0; i < 24; i++) {
			many.add(new BookItem("story_" + i, "Book " + i, 2 + (i % 15)));
		}
		int topY = 40;
		int vpH = 210;
		ShelfLayout layout = BookshelfLayoutCalculator.layoutBooksToFit(many, 10, topY, 150, vpH);
		assertEquals(24, layout.slots().size());
		assertTrue(layout.contentHeight() <= vpH, "Shelf rows must fit inside viewport without scrolling");
		for (BookSpineSlot slot : layout.slots()) {
			assertTrue(slot.rect().y() >= topY, "Book top must stay inside viewport");
			assertTrue(slot.rect().bottom() <= topY + vpH, "Book bottom must stay inside viewport");
		}
	}

	@Test
	void filtersStoriesByTitleCaseInsensitively() {
		StoryCollection end = new StoryCollection("story_end", "End Trip", "", 0xFF8B5CF6, 100L, List.of());
		StoryCollection home = new StoryCollection("story_home", "Home Base", "", 0xFF38BDF8, 200L, List.of());

		List<StoryCollection> matches = BookshelfLayoutCalculator.filterStories(List.of(end, home), "end");
		assertEquals(1, matches.size());
		assertEquals("story_end", matches.get(0).id);
	}

	@Test
	void bookLayoutScaleAndResizeCornerHitTesting() {
		DraftCLayout base = BookLayoutCalculator.calculate(640, 360, 0, 0, 1.0f, 1.0f);
		DraftCLayout smaller = BookLayoutCalculator.calculate(640, 360, 0, 0, 0.70f, 0.75f);
		DraftCLayout larger = BookLayoutCalculator.calculate(640, 360, 0, 0, 1.20f, 1.15f);

		assertTrue(smaller.bookCover().width() < base.bookCover().width());
		assertTrue(smaller.bookCover().height() < base.bookCover().height());
		assertTrue(larger.bookCover().width() > base.bookCover().width());
		assertTrue(larger.bookCover().height() > base.bookCover().height());

		var br = BookLayoutCalculator.bottomRightResizeRect(base);
		var bl = BookLayoutCalculator.bottomLeftResizeRect(base);
		assertEquals(BookResizeCorner.BOTTOM_RIGHT,
				BookLayoutCalculator.hitResizeCorner(base, br.x() + br.width() / 2.0, br.y() + br.height() / 2.0));
		assertEquals(BookResizeCorner.BOTTOM_LEFT,
				BookLayoutCalculator.hitResizeCorner(base, bl.x() + bl.width() / 2.0, bl.y() + bl.height() / 2.0));
		assertFalse(BookLayoutCalculator.isBookDragHandle(base, br.x() + br.width() / 2.0, br.y() + br.height() / 2.0),
				"Resize corner should not be stolen by book move handle");
	}
}
