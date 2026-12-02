package com.melttape.gametest;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.ui.MeltTapeScreen;
import com.melttape.config.UiTheme;
import com.melttape.core.media.ImageScaler;
import com.melttape.core.media.SbClipCodec;
import com.melttape.core.media.VideoFrame;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.DrawStroke;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.scrapbook.StrokePoint;
import com.melttape.core.scrapbook.StrokeTool;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.StoryCollection;
import com.melttape.core.storage.WorldSource;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Automated in-game Fabric Client GameTest verifying Draft C UI, decoupled UI/Book styling,
 * vertical dot-line timeline, autonomous .sbclip preview, Item Chips, PiP notes, and settings.
 */
@SuppressWarnings("UnstableApiUsage")
public final class MeltTapeClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Path tempLib = null;
		String originalLibPath = "";
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			singleplayer.getConnection().waitForChunksRender();

			tempLib = Files.createTempDirectory("melt_tape_gametest_lib");
			originalLibPath = MeltTapeClientMod.configManager().config().libraryPath;
			seedSampleLibrary(tempLib);

			Path finalLib = tempLib;
			context.runOnClient(mc -> {
				mc.getWindow().setWindowed(1280, 720);
				mc.options.guiScale().set(2); // 640x360 logical HD UI
				mc.resizeGui();

				var cfg = MeltTapeClientMod.configManager().config();
				cfg.libraryPath = finalLib.toString();
				cfg.defaultBookCover = BookCoverStyle.LEATHER;
				cfg.defaultPaperStyle = PaperStyle.PARCHMENT;
				MeltTapeClientMod.applyAndSaveTheme(UiTheme.DARK_SLATE);
				ClientCaptureController.instance().reloadFromConfig();

				mc.setScreenAndShow(new MeltTapeScreen());
			});

			context.waitForScreen(MeltTapeScreen.class);
			context.waitTicks(4);

			DraftCLayout layout = context.computeOnClient(mc -> {
				MeltTapeScreen screen = (MeltTapeScreen) mc.gui.screen();
				return BookLayoutCalculator.calculate(screen.width, screen.height);
			});
			int guiScale = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
			TestInput input = context.getInput();

			// 1. Dark Slate UI + Leather/Parchment physical book + dot-line timeline
			captureClean(context, input, guiScale, "01-melttape-dark-ui-leather-book");

			// 2. Toggle Edit Mode, select media widget to show handles, and open right-click context menu
			Rect editBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).editBtnRect());
			clickGui(input, guiScale, editBtn.x() + editBtn.width() / 2, editBtn.y() + editBtn.height() / 2);
			context.waitTicks(2);

			int mediaCenterX = BookLayoutCalculator.pageToScreenX(layout.leftPage(), 0.45);
			int mediaCenterY = BookLayoutCalculator.pageToScreenY(layout.leftPage(), 0.45);
			clickGui(input, guiScale, mediaCenterX, mediaCenterY);
			context.waitTicks(2);

			input.setCursorPos(mediaCenterX * guiScale, mediaCenterY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);
			captureClean(context, input, guiScale, "02-melttape-edit-handles-menu");

			// Close context menu and switch to Light UI + Night Folio book to prove decoupled styling
			input.pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(1);
			context.runOnClient(mc -> {
				var cfg = MeltTapeClientMod.configManager().config();
				cfg.defaultBookCover = BookCoverStyle.GRIMOIRE;
				cfg.defaultPaperStyle = PaperStyle.NIGHT;
				MeltTapeClientMod.applyAndSaveTheme(UiTheme.LIGHT_PAPER);
				mc.setScreenAndShow(new MeltTapeScreen());
			});
			context.waitForScreen(MeltTapeScreen.class);
			context.waitTicks(3);
			captureClean(context, input, guiScale, "03-melttape-light-ui-night-folio");

			// 4. Open Settings spread inside the physical journal
			Rect settingsBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).settingsBtnRect());
			clickGui(input, guiScale, settingsBtn.x() + settingsBtn.width() / 2, settingsBtn.y() + settingsBtn.height() / 2);
			context.waitTicks(6);
			captureClean(context, input, guiScale, "04-melttape-settings");

		} catch (Exception ex) {
			throw new RuntimeException("MeltTapeClientGameTest failed", ex);
		} finally {
			MeltTapeClientMod.configManager().config().libraryPath = originalLibPath;
			MeltTapeClientMod.configManager().save();
			if (ClientCaptureController.instance() != null) {
				ClientCaptureController.instance().reloadFromConfig();
			}
		}
	}

	private static void seedSampleLibrary(Path root) throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(root);
		library.ensureDirectories();

		// Generate a small pixel-art JPEG scene for the .sbclip recording
		int w = 160;
		int h = 90;
		int[] argb = new int[w * h];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int r = y < 55 ? 42 + y : 190;
				int g = y < 55 ? 20 + (y / 2) : 182;
				int b = y < 55 ? 78 + y : 132;
				argb[y * w + x] = (0xFF << 24) | (r << 16) | (g << 8) | b;
			}
		}
		byte[] jpeg1 = ImageScaler.encodeJpeg(argb, w, h, 0.85f);
		byte[] thumb = ImageScaler.encodeThumbnailPng(argb, w, h, 80, 45);

		ScrapbookEntryMetadata clipEntry = new ScrapbookEntryMetadata();
		clipEntry.id = "gt_clip_01";
		clipEntry.kind = EntryKind.CLIP;
		clipEntry.createdEpochMs = 1_733_080_000_000L;
		clipEntry.title = "Ender Dragon Finale";
		clipEntry.world = new WorldSource("sp_hardcore", "Hardcore 26.3", false, "");
		clipEntry.biome = "minecraft:the_end";
		clipEntry.musicTrackId = "C418 — Aria Math";
		clipEntry.tags = List.of("auto", "boss");
		clipEntry.storyIds = List.of("story_end");
		clipEntry.favorite = true;
		clipEntry.mediaFileName = "clip.sbclip";
		clipEntry.thumbnailFileName = "thumb.png";
		clipEntry.durationMs = 45_000L;
		clipEntry.width = w;
		clipEntry.height = h;
		clipEntry.fps = 30;
		library.createEntry(clipEntry);

		Path clipDir = library.entryDirectory("gt_clip_01");
		SbClipCodec.write(clipDir.resolve("clip.sbclip"), w, h, 30, List.of(
				new VideoFrame(1_000L, w, h, jpeg1),
				new VideoFrame(46_000L, w, h, jpeg1)));
		Files.write(clipDir.resolve("thumb.png"), thumb);

		CanvasBook book = new CanvasBook();
		book.addWidget(0, new CanvasWidget(
				"w_clip", "clip", 0.08, 0.14, 0.84, 0.64, -2.0f, 1, "polaroid",
				Map.of("media", "clip.sbclip")));
		book.addWidget(1, new CanvasWidget(
				"w_chip", "item_chip", 0.08, 0.16, 0.54, 0.14, 0.0f, 2, "",
				Map.of("itemId", "minecraft:netherite_sword", "itemName", "Netherite Sword",
						"tooltipLines", "Netherite Sword\nSharpness V\nLooting III")));
		book.addWidget(1, new CanvasWidget(
				"w_pip", "pip_note", 0.08, 0.36, 0.84, 0.34, 0.0f, 3, "",
				Map.of("kind", "book", "collapsed", "false", "title", "End Journal",
						"text", "Hit the final crystal with a snowball mid-flight!")));
		book.addStroke(1, new DrawStroke("s_1", StrokeTool.ARROW, 0xFFD97706, 2.0f,
				List.of(new StrokePoint(0.15f, 0.78f), new StrokePoint(0.75f, 0.72f))));
		library.saveBook("gt_clip_01", book);

		ScrapbookEntryMetadata photoEntry = new ScrapbookEntryMetadata();
		photoEntry.id = "gt_photo_02";
		photoEntry.kind = EntryKind.PHOTO;
		photoEntry.createdEpochMs = 1_733_060_000_000L;
		photoEntry.title = "Cherry Observatory";
		photoEntry.world = new WorldSource("mp_smp", "SMP Season 4", true, "smp.example");
		photoEntry.biome = "minecraft:cherry_grove";
		photoEntry.mediaFileName = "photo.png";
		photoEntry.thumbnailFileName = "thumb.png";
		library.createEntry(photoEntry);
		Files.write(library.entryDirectory("gt_photo_02").resolve("photo.png"), thumb);

		library.saveStories(List.of(
				new StoryCollection("story_end", "End Trip", "gt_clip_01", 0xFF9333EA,
						1_733_080_000_000L, List.of("gt_clip_01")),
				new StoryCollection("story_smp", "SMP S4", "gt_photo_02", 0xFFEC4899,
						1_733_060_000_000L, List.of("gt_photo_02"))));
	}

	private static void clickGui(TestInput input, int guiScale, int guiX, int guiY) {
		input.setCursorPos(guiX * guiScale, guiY * guiScale);
		input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
	}

	private static void captureClean(ClientGameTestContext context, TestInput input, int guiScale, String name) {
		input.setCursorPos(4.0 * guiScale, 4.0 * guiScale);
		context.waitTicks(2);
		context.takeScreenshot(name);
	}
}
