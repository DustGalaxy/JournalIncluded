package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.melttape.config.ConfigManager;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.StoryCollection;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class CanvasBookScaleTest {
	@TempDir
	Path tempDir;

	@Test
	void legacyZeroBookScaleSanitizesToOne() {
		CanvasBook legacy = new CanvasBook();
		legacy.bookScaleW = 0.0f;
		legacy.bookScaleH = Float.NaN;
		legacy.sanitize();
		assertEquals(1.0f, legacy.bookScaleW);
		assertEquals(1.0f, legacy.bookScaleH);
	}

	@Test
	void resizingOneStoryBookDoesNotCarryOverToOtherBooks() {
		CrossInstanceLibrary lib = new CrossInstanceLibrary(this.tempDir.resolve("lib"));
		ConfigManager cfg = new ConfigManager(this.tempDir.resolve("config.json"));
		AlbumSessionController ctrl = new AlbumSessionController(lib, cfg, List.of());

		StoryCollection storyA = ctrl.createStory("Book A");
		StoryCollection storyB = ctrl.createStory("Book B");

		ctrl.openStoryBook(storyA.id);
		assertEquals(1.0f, ctrl.activeBookScaleW());
		assertEquals(1.0f, ctrl.activeBookScaleH());

		ctrl.setActiveBookScale(1.20f, 0.85f);
		assertEquals(1.20f, ctrl.activeBookScaleW(), 0.001f);
		assertEquals(0.85f, ctrl.activeBookScaleH(), 0.001f);

		ctrl.openStoryBook(storyB.id);
		assertEquals(1.0f, ctrl.activeBookScaleW(), 0.001f);
		assertEquals(1.0f, ctrl.activeBookScaleH(), 0.001f);

		ctrl.openStoryBook(storyA.id);
		assertEquals(1.20f, ctrl.activeBookScaleW(), 0.001f);
		assertEquals(0.85f, ctrl.activeBookScaleH(), 0.001f);
	}
}
