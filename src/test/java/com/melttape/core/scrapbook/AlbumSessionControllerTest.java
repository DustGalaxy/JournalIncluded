package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.config.ConfigManager;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.WorldSource;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AlbumSessionControllerTest {
	@TempDir
	Path tempDir;

	@Test
	void managesTimelineFilteringBookStylesWidgetsAndUndoRedo() throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(this.tempDir.resolve("lib"));
		ConfigManager cfgMgr = new ConfigManager(this.tempDir.resolve("melt_tape.json"));
		cfgMgr.load();

		ScrapbookEntryMetadata e1 = new ScrapbookEntryMetadata();
		e1.id = "entry_1";
		e1.kind = EntryKind.PHOTO;
		e1.createdEpochMs = 1_700_000_000_000L;
		e1.title = "End Victory";
		e1.world = new WorldSource("sp_main", "Main Survival", false, "");
		library.createEntry(e1);

		ScrapbookEntryMetadata e2 = new ScrapbookEntryMetadata();
		e2.id = "entry_2";
		e2.kind = EntryKind.CLIP;
		e2.createdEpochMs = 1_700_000_100_000L;
		e2.title = "Redstone Test";
		e2.world = new WorldSource("sp_creative", "Creative Lab", false, "");
		library.createEntry(e2);

		AlbumSessionController controller = new AlbumSessionController(library, cfgMgr, List.of());
		controller.refreshFromLibrary();

		assertEquals(2, controller.filteredEntries().size());
		assertEquals("entry_2", controller.selectedEntry().orElseThrow().id);

		// Hide Creative world
		controller.toggleWorldExcluded("sp_creative");
		assertEquals(1, controller.filteredEntries().size());
		assertEquals("entry_1", controller.filteredEntries().get(0).id);

		// Decoupled cover & paper styles persist independently of UI theme
		controller.setActiveCoverStyle(BookCoverStyle.EMERALD);
		controller.setActivePaperStyle(PaperStyle.NIGHT);
		assertEquals(BookCoverStyle.EMERALD, controller.activeCoverStyle());
		assertEquals(PaperStyle.NIGHT, controller.activePaperStyle());

		// Widget add, move, rotate, undo, redo
		controller.selectEntry("entry_1");
		controller.addWidget(0, new CanvasWidget(
				"chip_1", "item_chip", 0.1, 0.2, 0.4, 0.14, 0.0f, 1, "",
				Map.of("itemId", "minecraft:netherite_sword")));
		assertEquals(1, controller.activeBook().page(0).widgets.size());

		controller.moveWidget(0, "chip_1", 0.3, 0.4);
		controller.commitCurrentGesture();
		assertEquals(0.3, controller.activeBook().page(0).widgets.get(0).x, 0.001);

		assertTrue(controller.undo());
		assertEquals(0.1, controller.activeBook().page(0).widgets.get(0).x, 0.001);
		assertTrue(controller.redo());
		assertEquals(0.3, controller.activeBook().page(0).widgets.get(0).x, 0.001);

		// Expand spread (+ Page)
		controller.addSpread();
		assertEquals(4, controller.activeBook().pageCount());
		assertFalse(controller.stories().size() > 0);
		controller.createStory("Season 1");
		assertEquals(1, controller.stories().size());
	}
}
