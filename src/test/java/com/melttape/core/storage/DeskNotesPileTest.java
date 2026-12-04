package com.melttape.core.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.scrapbook.PipNoteData;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DeskNotesPileTest {
	@TempDir
	Path tempDir;

	@Test
	void persistsDeduplicatesAndRemovesLooseNotes() {
		Path storeFile = this.tempDir.resolve("desk_notes.json");
		DeskNotesPile pile = new DeskNotesPile(storeFile);

		PipNoteData book = PipNoteData.forBook("Diary", "Alex", List.of("Day 1", "Day 2"), false);
		DeskNotesPile.DeskNote first = pile.addNote(book, "Survival", 10_000L);
		// Rapid duplicate within 3s window should not add a second copy
		DeskNotesPile.DeskNote dup = pile.addNote(book, "Survival", 11_500L);
		assertEquals(first.id, dup.id);
		assertEquals(1, pile.size());

		PipNoteData sign = PipNoteData.forSign("", "bamboo",
				List.of("Bamboo Farm", "Switch ON", "", ""), List.of("", "", "", ""),
				PipNoteData.SIDE_FRONT, "10, 70, 20", false);
		pile.addNote(sign, "Survival", 15_000L);
		assertEquals(2, pile.size());

		// Reload from disk
		DeskNotesPile reloaded = new DeskNotesPile(storeFile);
		reloaded.load();
		assertEquals(2, reloaded.size());
		assertTrue(reloaded.notes().get(0).toPipNoteData().isSign());
		assertEquals(2, reloaded.notes().get(1).toPipNoteData().pageCount());

		assertTrue(reloaded.removeNote(first.id));
		assertEquals(1, reloaded.size());
	}
}
