package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PipNoteDataTest {
	@Test
	void roundTripsMultiPageBookAndNavigation() {
		PipNoteData book = PipNoteData.forBook("End Log", "Steve",
				List.of("Page one text", "Page two text", "Page three text"), false);
		assertTrue(book.isBook());
		assertEquals(3, book.pageCount());
		assertEquals("Page one text", book.currentPageText());

		PipNoteData page2 = book.withCurrentPage(1);
		assertEquals("Page two text", page2.currentPageText());

		PipNoteData restored = PipNoteData.fromProperties(page2.toProperties());
		assertEquals("End Log", restored.title());
		assertEquals("Steve", restored.author());
		assertEquals(3, restored.pageCount());
		assertEquals(1, restored.currentPage());
		assertEquals("Page two text", restored.currentPageText());

		PipNoteData added = restored.withAddedPage().withCurrentPageText("Page four");
		assertEquals(4, added.pageCount());
		assertEquals("Page four", added.currentPageText());

		PipNoteData removed = added.withRemovedCurrentPage();
		assertEquals(3, removed.pageCount());
		assertEquals(2, removed.currentPage());
	}

	@Test
	void roundTripsDoubleSidedSignAndLegacyBackwardsCompatibility() {
		PipNoteData sign = PipNoteData.forSign(
				"", "cherry",
				List.of("Sakura Village", "Est. Day 42", "", ""),
				List.of("Secret Tunnel", "Downstairs", "", ""),
				PipNoteData.SIDE_FRONT, "120, 64, -40", false);
		assertTrue(sign.isSign());
		assertEquals("Sakura Village", sign.displayTitle());
		assertTrue(sign.hasBackSideText());
		assertFalse(sign.isBackSideActive());

		PipNoteData flipped = sign.withToggledSignSide();
		assertTrue(flipped.isBackSideActive());
		assertEquals("Secret Tunnel", flipped.activeSignLines().get(0));

		PipNoteData restored = PipNoteData.fromProperties(flipped.toProperties());
		assertEquals("cherry", restored.woodType());
		assertTrue(restored.isBackSideActive());
		assertEquals("120, 64, -40", restored.coords());

		// Legacy single-text pip_note still loads cleanly
		PipNoteData legacy = PipNoteData.fromProperties(Map.of(
				"kind", "book", "title", "Old Note", "text", "Legacy body", "collapsed", "true"));
		assertTrue(legacy.collapsed());
		assertEquals("Old Note", legacy.title());
		assertEquals("Legacy body", legacy.currentPageText());
	}
}
