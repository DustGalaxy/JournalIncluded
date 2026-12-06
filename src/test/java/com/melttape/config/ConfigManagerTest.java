package com.melttape.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.PaperStyle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigManagerTest {
	@TempDir
	Path tempDir;

	@Test
	void createsDefaultFileWhenMissingAndRoundTripsSanitizedValues() {
		Path cfgPath = this.tempDir.resolve("melt_tape.json");
		ConfigManager manager = new ConfigManager(cfgPath);
		manager.load();

		assertTrue(Files.isRegularFile(cfgPath));
		assertEquals(UiTheme.DARK_SLATE, manager.config().uiTheme);
		assertEquals(BookCoverStyle.LEATHER, manager.config().defaultBookCover);
		assertEquals(PaperStyle.PARCHMENT, manager.config().defaultPaperStyle);
		assertTrue(manager.config().autoMomentsEnabled);
		assertEquals(CaptureHudMode.POST_HUD, manager.config().captureHudMode);
		assertEquals(0, manager.config().preSeconds);
		assertEquals(15, manager.config().postSeconds);
		assertEquals(30, manager.config().targetFps);
		assertEquals(1280, manager.config().maxWidth);
		assertEquals(720, manager.config().maxHeight);
		assertFalse(manager.config().clipBufferEnabled);
		assertFalse(manager.config().isPrerollActive());

		manager.config().uiTheme = UiTheme.LIGHT_PAPER;
		manager.config().defaultBookCover = BookCoverStyle.EMERALD;
		manager.config().defaultPaperStyle = PaperStyle.NIGHT;
		manager.config().captureHudMode = CaptureHudMode.PRE_HUD;
		manager.config().preSeconds = 999;
		manager.config().postSeconds = -5;
		manager.config().targetFps = 120;
		manager.config().jpegQuality = Float.NaN;
		manager.config().excludedWorlds = Set.of("  survival_1  ", "", "   ");
		manager.config().lastOpenedStoryId = "  story_2  ";
		manager.config().lastOpenedSpreadIndex = -3;
		manager.config().lastBookShelved = true;
		manager.save();

		ConfigManager reloaded = new ConfigManager(cfgPath);
		reloaded.load();
		assertEquals(UiTheme.LIGHT_PAPER, reloaded.config().uiTheme);
		assertEquals(BookCoverStyle.EMERALD, reloaded.config().defaultBookCover);
		assertEquals(PaperStyle.NIGHT, reloaded.config().defaultPaperStyle);
		assertEquals(CaptureHudMode.PRE_HUD, reloaded.config().captureHudMode);
		assertEquals(MeltTapeConfig.MAX_PRE_SECONDS, reloaded.config().preSeconds);
		assertEquals(MeltTapeConfig.MIN_POST_SECONDS, reloaded.config().postSeconds);
		assertEquals(MeltTapeConfig.MAX_FPS, reloaded.config().targetFps);
		assertEquals(MeltTapeConfig.DEFAULT_JPEG_QUALITY, reloaded.config().jpegQuality);
		assertEquals(Set.of("survival_1"), reloaded.config().excludedWorlds);
		assertEquals("story_2", reloaded.config().lastOpenedStoryId);
		assertEquals(0, reloaded.config().lastOpenedSpreadIndex);
		assertTrue(reloaded.config().lastBookShelved);
	}

	@Test
	void fallsBackToDefaultsOnCorruptJson() throws Exception {
		Path cfgPath = this.tempDir.resolve("melt_tape.json");
		Files.writeString(cfgPath, "{not-valid-json", StandardCharsets.UTF_8);

		ConfigManager manager = new ConfigManager(cfgPath);
		manager.load();

		assertEquals(UiTheme.DARK_SLATE, manager.config().uiTheme);
		assertFalse(manager.config().clipBufferEnabled);
		assertFalse(manager.config().spyglassCameraEnabled);
	}

	@Test
	void persistsDisabledAddonsAndSanitizesBlanks() {
		Path cfgPath = this.tempDir.resolve("journal_included.json");
		ConfigManager manager = new ConfigManager(cfgPath);
		manager.config().disabledAddons.add("  atlas_addon  ");
		manager.config().disabledAddons.add("   ");
		manager.save();

		ConfigManager reloaded = new ConfigManager(cfgPath);
		reloaded.load();
		assertEquals(1, reloaded.config().disabledAddons.size());
		assertTrue(reloaded.config().disabledAddons.contains("atlas_addon"));
	}
}
