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

		// Item chip style, icon-only mode (shrink & restore), description, and replace
		controller.setItemChipStyle(0, "chip_1", "gold_relic");
		CanvasWidget styledChip = controller.activeBook().page(0).widgets.get(0);
		assertEquals("gold_relic", styledChip.frameId);

		controller.toggleItemChipDisplayMode(0, "chip_1");
		CanvasWidget iconOnlyChip = controller.activeBook().page(0).widgets.get(0);
		assertEquals(AlbumSessionController.ITEM_MODE_ICON_ONLY, iconOnlyChip.properties.get("displayMode"));
		assertTrue(iconOnlyChip.width < 0.2);

		controller.toggleItemChipDisplayMode(0, "chip_1");
		CanvasWidget restoredBadgeChip = controller.activeBook().page(0).widgets.get(0);
		assertEquals(AlbumSessionController.ITEM_MODE_BADGE, restoredBadgeChip.properties.get("displayMode"));
		assertEquals(0.4, restoredBadgeChip.width, 0.001);

		controller.updateItemChipDescription(0, "chip_1", "Boss killer");
		assertEquals("Boss killer", controller.activeBook().page(0).widgets.get(0).properties.get("description"));

		controller.replaceItemChipData(0, "chip_1", Map.of(
				"itemId", "minecraft:diamond_pickaxe",
				"itemName", "Skybreaker",
				"itemCount", "1"));
		CanvasWidget replacedChip = controller.activeBook().page(0).widgets.get(0);
		assertEquals("minecraft:diamond_pickaxe", replacedChip.properties.get("itemId"));
		assertEquals("Skybreaker", replacedChip.properties.get("itemName"));
		assertEquals("gold_relic", replacedChip.frameId);
		assertEquals("Boss killer", replacedChip.properties.get("description"));

		assertTrue(controller.undo());
		assertEquals("minecraft:netherite_sword", controller.activeBook().page(0).widgets.get(0).properties.get("itemId"));
		assertTrue(controller.redo());
		assertEquals("minecraft:diamond_pickaxe", controller.activeBook().page(0).widgets.get(0).properties.get("itemId"));

		// Free 360-degree rotation normalization & magnetic 45-degree snapping
		assertEquals(170.0f, AlbumSessionController.snapRotation(170.0f), 0.001f);
		assertEquals(90.0f, AlbumSessionController.snapRotation(92.0f), 0.001f);
		assertEquals(180.0f, Math.abs(AlbumSessionController.snapRotation(-178.0f)), 0.001f);
		assertEquals(0.0f, AlbumSessionController.snapRotation(361.0f), 0.001f);
		assertEquals(6.0f, AlbumSessionController.snapRotation(366.0f), 0.001f);
		assertEquals(-135.0f, AlbumSessionController.snapRotation(225.0f), 0.001f);
		assertEquals(0.0f, AlbumSessionController.snapRotation(Float.NaN), 0.001f);

		// Restore chip_1 x/undo test flow
		controller.selectEntry("entry_1");
		controller.addWidget(0, new CanvasWidget(
				"chip_undo", "item_chip", 0.1, 0.2, 0.4, 0.14, 0.0f, 1, "",
				Map.of("itemId", "minecraft:diamond")));
		controller.moveWidget(0, "chip_undo", 0.3, 0.4);
		controller.commitCurrentGesture();
		assertTrue(controller.undo());
		assertEquals(0.1, controller.activeBook().page(0).widgets.stream()
				.filter(w -> "chip_undo".equals(w.id)).findFirst().orElseThrow().x, 0.001);
		assertTrue(controller.redo());
		assertEquals(0.3, controller.activeBook().page(0).widgets.stream()
				.filter(w -> "chip_undo".equals(w.id)).findFirst().orElseThrow().x, 0.001);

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

		// Free edge-bleed dragging & stroke erasing with undo/redo
		controller.addWidget(0, new CanvasWidget(
				"edge_w", "sticker", 0.2, 0.2, 0.24, 0.20, 0.0f, 1, "", Map.of()));
		controller.moveWidget(0, "edge_w", -0.10, 0.92);
		CanvasWidget edgeMoved = controller.activeBook().page(0).widgets.stream()
				.filter(w -> "edge_w".equals(w.id)).findFirst().orElseThrow();
		assertEquals(-0.10, edgeMoved.x, 0.001);
		assertEquals(0.91, edgeMoved.y, 0.02); // keeps minimum grabbable strip on page

		controller.setActiveTool(AlbumSessionController.Tool.ERASER);
		assertEquals(AlbumSessionController.Tool.ERASER, controller.activeTool());
		controller.addStroke(0, new DrawStroke("s_erase", StrokeTool.PEN, 0xFFDC2626, 3.0f,
				List.of(new StrokePoint(0.4f, 0.4f))));
		assertEquals(1, controller.currentSpreadStrokeCount());
		assertFalse(controller.isCurrentSpreadEmpty());
		assertTrue(controller.eraseStrokesByIds(0, List.of("s_erase"), true));
		assertEquals(0, controller.currentSpreadStrokeCount());
		assertTrue(controller.undo());
		assertEquals(1, controller.currentSpreadStrokeCount());
		assertTrue(controller.redo());
		assertEquals(0, controller.currentSpreadStrokeCount());

		controller.updateSelectedEntryCaption("Sunset over the End islands");
		assertEquals("Sunset over the End islands", controller.selectedEntry().orElseThrow().caption);
		controller.updateSelectedEntryTags("#boss, dragon; #epic");
		assertEquals(List.of("boss", "dragon", "epic"), controller.selectedEntry().orElseThrow().tags);
		assertEquals(0, controller.storiesContainingEntry("entry_1").size());

		assertTrue(controller.deleteSelectedEntry());
		assertEquals(0, controller.filteredEntries().size());
	}

	@Test
	void preventsDuplicateWidgetIdsAcrossSessionsAndHealsLegacyDuplicates() throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(this.tempDir.resolve("dup_test"));
		ConfigManager cfg = new ConfigManager(this.tempDir.resolve("dup_cfg.json"));
		cfg.load();

		// Pre-seed a book containing two colliding "sticker_1" widgets
		CanvasBook legacy = new CanvasBook();
		legacy.pages.get(1).widgets.add(new CanvasWidget("sticker_1", "sticker", 0.2, 0.1, 0.2, 0.1, 0f, 1, "", Map.of("text", "Clutch")));
		legacy.pages.get(1).widgets.add(new CanvasWidget("sticker_1", "sticker", 0.3, 0.7, 0.2, 0.2, 0f, 2, "", Map.of("text", "Heart")));
		legacy.sanitize();
		assertEquals(2, legacy.pages.get(1).widgets.stream().map(w -> w.id).distinct().count());

		library.saveStoryBook("story_dup", legacy);
		library.saveStories(List.of(new com.melttape.core.storage.StoryCollection(
				"story_dup", "Dup Test", "", 0xFF38BDF8, 1L, List.of())));

		// Opening a fresh controller (widgetSeq starts at 0) must never collide with existing "sticker_1"
		AlbumSessionController fresh = new AlbumSessionController(library, cfg, List.of());
		fresh.refreshFromLibrary();
		assertTrue(fresh.openStoryBook("story_dup"));
		String nextId = fresh.nextWidgetId("sticker");
		assertFalse("sticker_1".equals(nextId));
		fresh.addWidget(1, new CanvasWidget(nextId, "sticker", 0.5, 0.5, 0.2, 0.2, 0f, 3, "", Map.of("text", "New")));
		assertEquals(3, fresh.activeBook().page(1).widgets.stream().map(w -> w.id).distinct().count());
	}

	@Test
	void restoresLastOpenedStoryAndClampsSpreadWithFallbackToFirst() throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(this.tempDir.resolve("restore_test"));
		ConfigManager cfg = new ConfigManager(this.tempDir.resolve("restore_cfg.json"));
		cfg.load();

		CanvasBook secondBook = new CanvasBook();
		secondBook.addSpread();
		secondBook.addSpread();
		library.saveStoryBook("story_1", new CanvasBook());
		library.saveStoryBook("story_2", secondBook);
		library.saveStories(List.of(
				new com.melttape.core.storage.StoryCollection("story_1", "First", "", 0xFF38BDF8, 1L, List.of()),
				new com.melttape.core.storage.StoryCollection("story_2", "Second", "", 0xFFF59E0B, 2L, List.of())));

		AlbumSessionController ctrl = new AlbumSessionController(library, cfg, List.of());
		ctrl.refreshFromLibrary();

		assertTrue(ctrl.restoreLastOpenedStory("story_2", 1));
		assertEquals("story_2", ctrl.activeStoryBookId());
		assertEquals(1, ctrl.spreadIndex());

		assertTrue(ctrl.restoreLastOpenedStory("story_2", 99));
		assertEquals(2, ctrl.spreadIndex());

		assertTrue(ctrl.restoreLastOpenedStory("missing_story", 3));
		assertEquals("story_1", ctrl.activeStoryBookId());
		assertEquals(0, ctrl.spreadIndex());
	}
}
