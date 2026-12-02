package com.melttape.core.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CrossInstanceLibraryTest {
	@TempDir
	Path tempDir;

	@Test
	void createsDirectoryLayoutAndRejectsPathTraversalIds() throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(this.tempDir.resolve("MeltTape"));
		library.ensureDirectories();

		assertTrue(Files.isDirectory(library.entriesDir()));
		assertTrue(Files.isDirectory(library.framesDir()));
		assertTrue(Files.isDirectory(library.stickersDir()));

		assertThrows(IllegalArgumentException.class, () -> library.entryDirectory("../escape"));
		assertThrows(IllegalArgumentException.class, () -> library.entryDirectory("a/b"));
		assertThrows(IllegalArgumentException.class, () -> library.entryDirectory("   "));
	}

	@Test
	void roundTripsEntriesBooksStoriesAndSkipsCorruptEntries() throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(this.tempDir);

		ScrapbookEntryMetadata entry = new ScrapbookEntryMetadata();
		entry.id = "mem_001";
		entry.kind = EntryKind.CLIP;
		entry.createdEpochMs = 1_700_000_000_000L;
		entry.title = "Первый дракон Энда";
		entry.caption = "Победа на хардкоре";
		entry.world = new WorldSource("world_hardcore", "Хардкор 26.3", false, "");
		entry.biome = "minecraft:the_end";
		entry.tags = List.of("босс", "энд", "босс");
		entry.storyIds = List.of("story_end");
		entry.favorite = true;
		entry.mediaFileName = "clip.sbclip";
		entry.durationMs = 45_000L;
		entry.width = 1920;
		entry.height = 1080;
		entry.fps = 30;

		library.createEntry(entry);

		// Create a corrupt sibling directory that must be skipped without failing listAllEntries()
		Path corruptDir = library.entryDirectory("corrupt_002");
		Files.createDirectories(corruptDir);
		Files.writeString(corruptDir.resolve("entry.json"), "{broken", StandardCharsets.UTF_8);

		Optional<ScrapbookEntryMetadata> loaded = library.loadEntry("mem_001");
		assertTrue(loaded.isPresent());
		assertEquals("Первый дракон Энда", loaded.get().title);
		assertEquals(List.of("босс", "энд"), loaded.get().tags);

		List<ScrapbookEntryMetadata> all = library.listAllEntries();
		assertEquals(1, all.size());
		assertEquals("mem_001", all.get(0).id);

		CanvasBook book = new CanvasBook();
		book.addSpread();
		book.addWidget(2, new CanvasWidget(
				"w1", "text", 0.2, 0.3, 0.4, 0.2, 12.5f, 1, "polaroid", Map.of("text", "GG!")));
		library.saveBook("mem_001", book);

		CanvasBook loadedBook = library.loadBook("mem_001");
		assertEquals(4, loadedBook.pageCount());
		assertEquals(1, loadedBook.page(2).widgets.size());
		assertEquals("GG!", loadedBook.page(2).widgets.get(0).properties.get("text"));

		StoryCollection story = new StoryCollection(
				"story_end", "Поход в Энд", "mem_001", 0xFF8844FF, 1_700_000_000_000L, List.of("mem_001"));
		library.saveStories(List.of(story));
		List<StoryCollection> stories = library.loadStories();
		assertEquals(1, stories.size());
		assertEquals("Поход в Энд", stories.get(0).title);

		// Story Book persistence & legacy migration from entryIds
		CanvasBook migratedStoryBook = library.loadStoryBook(story);
		assertEquals(2, migratedStoryBook.pageCount());
		assertEquals(1, migratedStoryBook.page(0).widgets.size());
		assertEquals("mem_001", migratedStoryBook.page(0).widgets.get(0).properties.get("entryId"));
		migratedStoryBook.addSpread();
		library.saveStoryBook("story_end", migratedStoryBook);
		assertEquals(4, library.loadStoryBook(story).pageCount());
		assertTrue(library.deleteStoryDirectory("story_end"));

		assertTrue(library.deleteEntry("mem_001"));
		assertFalse(library.deleteEntry("mem_001"));
		assertTrue(library.loadEntry("mem_001").isEmpty());
	}
}
