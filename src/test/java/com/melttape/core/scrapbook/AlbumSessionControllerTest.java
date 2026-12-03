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
		var story = controller.createStory("Season 1");
		assertEquals(1, controller.stories().size());

		// Inline rename entry, story, widget text & PiP title
		controller.renameSelectedEntry("Dragon Takedown");
		assertEquals("Dragon Takedown", controller.selectedEntry().orElseThrow().title);

		controller.renameStory(story.id, "The End Arc");
		assertEquals("The End Arc", controller.stories().get(0).title);

		controller.addWidget(0, new CanvasWidget(
				"pip_1", "pip_note", 0.2, 0.2, 0.4, 0.3, 0.0f, 2, "",
				Map.of("kind", "book", "title", "Old", "text", "Old body")));
		controller.updatePipNoteTitle(0, "pip_1", "New Title");
		controller.updateWidgetText(0, "pip_1", "New body");
		CanvasWidget updatedPip = controller.activeBook().page(0).widgets.stream()
				.filter(w -> "pip_1".equals(w.id))
				.findFirst()
				.orElseThrow();
		assertEquals("New Title", updatedPip.properties.get("title"));
		assertEquals("New body", updatedPip.properties.get("text"));

		// Corner resize math anchors opposite edges and clamps minimum size
		var tl = AlbumSessionController.calculateCornerResize(0.20, 0.20, 0.40, 0.30, 0.10, 0.05, true, true);
		assertEquals(0.30, tl.x(), 0.0001);
		assertEquals(0.25, tl.y(), 0.0001);
		assertEquals(0.30, tl.width(), 0.0001);
		assertEquals(0.25, tl.height(), 0.0001);

		var tr = AlbumSessionController.calculateCornerResize(0.20, 0.20, 0.40, 0.30, 0.10, -0.05, false, true);
		assertEquals(0.20, tr.x(), 0.0001);
		assertEquals(0.15, tr.y(), 0.0001);
		assertEquals(0.50, tr.width(), 0.0001);
		assertEquals(0.35, tr.height(), 0.0001);

		var bl = AlbumSessionController.calculateCornerResize(0.20, 0.20, 0.40, 0.30, -0.05, 0.10, true, false);
		assertEquals(0.15, bl.x(), 0.0001);
		assertEquals(0.20, bl.y(), 0.0001);
		assertEquals(0.45, bl.width(), 0.0001);
		assertEquals(0.40, bl.height(), 0.0001);

		var br = AlbumSessionController.calculateCornerResize(0.20, 0.20, 0.40, 0.30, -0.50, -0.50, false, false);
		assertEquals(0.20, br.x(), 0.0001);
		assertEquals(0.20, br.y(), 0.0001);
		assertEquals(AlbumSessionController.MIN_WIDGET_WIDTH, br.width(), 0.0001);
		assertEquals(AlbumSessionController.MIN_WIDGET_HEIGHT, br.height(), 0.0001);

		controller.resizeWidgetBounds(0, "pip_1", tl.x(), tl.y(), tl.width(), tl.height());
		controller.commitCurrentGesture();
		CanvasWidget resized = controller.activeBook().page(0).widgets.stream()
				.filter(w -> "pip_1".equals(w.id))
				.findFirst()
				.orElseThrow();
		assertEquals(0.30, resized.x, 0.0001);
		assertEquals(0.25, resized.y, 0.0001);
		assertEquals(0.30, resized.width, 0.0001);
		assertEquals(0.25, resized.height, 0.0001);

		// Oldest entry first on timeline, caption update, z-order, cross-page transfer, story grouping, delete
		assertEquals("entry_1", controller.filteredEntries().get(0).id);

		controller.updateWidgetCaption(0, "pip_1", "New Dragon Caption");
		CanvasWidget captioned = controller.activeBook().page(0).widgets.stream()
				.filter(w -> "pip_1".equals(w.id))
				.findFirst()
				.orElseThrow();
		assertEquals("New Dragon Caption", captioned.properties.get("caption"));

		CanvasWidget second = new CanvasWidget();
		second.id = "note_2";
		second.typeId = "melt_tape:text_note";
		second.zIndex = 5;
		controller.activeBook().addWidget(0, second);
		controller.sendWidgetToBack(0, "note_2");
		int backZ = controller.activeBook().page(0).widgets.stream()
				.filter(w -> "note_2".equals(w.id)).findFirst().orElseThrow().zIndex;
		controller.bringWidgetToFront(0, "note_2");
		int frontZ = controller.activeBook().page(0).widgets.stream()
				.filter(w -> "note_2".equals(w.id)).findFirst().orElseThrow().zIndex;
		assertEquals(true, frontZ > backZ);

		assertEquals(true, controller.transferWidgetToPage(0, 1, "note_2", 0.4, 0.5));
		assertEquals(false, controller.activeBook().page(0).widgets.stream().anyMatch(w -> "note_2".equals(w.id)));
		CanvasWidget moved = controller.activeBook().page(1).widgets.stream()
				.filter(w -> "note_2".equals(w.id)).findFirst().orElseThrow();
		assertEquals(0.4, moved.x, 0.0001);

		// Instance, World, and Kind filters on bottom timeline
		assertEquals(1, controller.distinctInstances().size());
		controller.setActiveWorldFilterId("sp_creative");
		assertEquals(0, controller.filteredEntries().size()); // sp_creative was excluded above
		controller.setActiveWorldFilterId("");
		assertEquals(1, controller.filteredEntries().size());
		controller.cycleKindFilter(); // CLIP
		assertEquals(0, controller.filteredEntries().size()); // entry_1 is PHOTO
		controller.cycleKindFilter(); // PHOTO
		assertEquals(1, controller.filteredEntries().size());
		controller.clearKindFilter();

		// 3-entity separation: Story Book has its own book while timeline browses Moments
		String storyId = controller.createStory("Dragons").id;
		assertEquals(AlbumSessionController.ViewMode.STORY_BOOK, controller.viewMode());
		assertEquals(0, controller.storyEntryCount(storyId));
		assertEquals(true, controller.pasteMomentIntoActiveStory("entry_1", 0, 0.45, 0.45));
		assertEquals(1, controller.storyEntryCount(storyId));
		controller.toggleEntryInStory("entry_1", storyId);
		assertEquals(0, controller.storyEntryCount(storyId));
		controller.addSpread();
		assertEquals(4, controller.activeBook().pageCount());
		assertEquals(true, controller.removeCurrentSpread());
		assertEquals(2, controller.activeBook().pageCount());
		assertEquals(false, controller.removeCurrentSpread());
		controller.openMomentsView();
		assertEquals(AlbumSessionController.ViewMode.MOMENTS, controller.viewMode());
		controller.deleteStory(storyId);
		assertEquals(true, controller.stories().stream().noneMatch(s -> storyId.equals(s.id)));

		assertEquals(true, controller.deleteSelectedEntry());
		assertEquals(0, controller.filteredEntries().size());
	}
}
