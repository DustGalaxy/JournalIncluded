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
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Automated interactive in-game Fabric Client GameTest capturing both static milestone screenshots
 * and sequential video frames covering pen drawing, ZIP sticker packs, cross-page dragging,
 * context menus, native in-place text input, Story tabs, decoupled styling, and Settings.
 */
@SuppressWarnings("UnstableApiUsage")
public final class MeltTapeClientGameTest implements FabricClientGameTest {
	private int videoFrameIndex = 0;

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

			// Scene 1: Initial Moments viewer with centered book + Instance/World/Kind filters on timeline
			captureClean(context, input, guiScale, "01-melttape-dark-ui-leather-book");
			recordVideoBeat(context, "01_moments_viewer", 3);

			// Filter timeline by Instance chip -> "SMP Modpack" -> then right-click to clear
			Rect instChip = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.timelinePanel().instanceBtnRect());
			clickGui(input, guiScale, instChip.x() + instChip.width() / 2, instChip.y() + instChip.height() / 2);
			context.waitTicks(2);
			recordVideoBeat(context, "02_instance_menu", 2);

			int[] smpInstItem = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.contextMenu().findItemCenter("SMP Modpack").orElseThrow());
			clickGui(input, guiScale, smpInstItem[0], smpInstItem[1]);
			context.waitTicks(3);
			recordVideoBeat(context, "03_instance_filtered", 2);

			input.setCursorPos((instChip.x() + instChip.width() / 2.0) * guiScale,
					(instChip.y() + instChip.height() / 2.0) * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);

			// Filter timeline by World chip -> "Hardcore 26.3" -> then right-click to clear
			Rect worldChip = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.timelinePanel().worldBtnRect());
			clickGui(input, guiScale, worldChip.x() + worldChip.width() / 2, worldChip.y() + worldChip.height() / 2);
			context.waitTicks(2);
			recordVideoBeat(context, "04_world_menu", 2);

			int[] hardcoreWorldItem = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.contextMenu().findItemCenter("Hardcore 26.3").orElseThrow());
			clickGui(input, guiScale, hardcoreWorldItem[0], hardcoreWorldItem[1]);
			context.waitTicks(3);
			recordVideoBeat(context, "05_world_filtered", 2);

			input.setCursorPos((worldChip.x() + worldChip.width() / 2.0) * guiScale,
					(worldChip.y() + worldChip.height() / 2.0) * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);

			// Open "End Trip" Story Book (separate 3rd entity with its own multi-page CanvasBook)
			Rect endStoryTab = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().storyTabRect("story_end").orElseThrow());
			clickGui(input, guiScale, endStoryTab.x() + endStoryTab.width() / 2,
					endStoryTab.y() + endStoryTab.height() / 2);
			context.waitTicks(4);
			recordVideoBeat(context, "06_story_book", 2);

			// Scene 2: Enter Edit mode + Freehand Pen drawing on right page
			Rect editBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).editBtnRect());
			clickGui(input, guiScale, editBtn.x() + editBtn.width() / 2, editBtn.y() + editBtn.height() / 2);
			context.waitTicks(2);
			recordVideoBeat(context, "07_edit_mode", 2);

			Rect penBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookPanel().toolPenRect());
			clickGui(input, guiScale, penBtn.x() + penBtn.width() / 2, penBtn.y() + penBtn.height() / 2);
			context.waitTicks(1);
			recordVideoBeat(context, "03_pen_selected", 1);

			double[][] penPoints = {
					{0.16, 0.80}, {0.28, 0.74}, {0.42, 0.84}, {0.58, 0.76}, {0.72, 0.86}, {0.84, 0.79}
			};
			int startPenX = BookLayoutCalculator.pageToScreenX(layout.rightPage(), penPoints[0][0]);
			int startPenY = BookLayoutCalculator.pageToScreenY(layout.rightPage(), penPoints[0][1]);
			input.setCursorPos(startPenX * guiScale, startPenY * guiScale);
			input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(1);
			recordVideoBeat(context, "04_pen_draw", 1);
			for (int i = 1; i < penPoints.length; i++) {
				int px = BookLayoutCalculator.pageToScreenX(layout.rightPage(), penPoints[i][0]);
				int py = BookLayoutCalculator.pageToScreenY(layout.rightPage(), penPoints[i][1]);
				input.setCursorPos(px * guiScale, py * guiScale);
				context.waitTicks(1);
				recordVideoBeat(context, "04_pen_draw", 1);
			}
			input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(2);
			recordVideoBeat(context, "05_pen_done", 2);

			// Scene 3: Right-click right page -> + Sticker -> switch to Demo Pack (.zip) -> place sticker
			int rightEmptyX = BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.70);
			int rightEmptyY = BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.20);
			input.setCursorPos(rightEmptyX * guiScale, rightEmptyY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);
			recordVideoBeat(context, "06_page_menu", 1);

			int[] addStickerPt = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.contextMenu().findItemCenter("Sticker").orElseThrow());
			clickGui(input, guiScale, addStickerPt[0], addStickerPt[1]);
			context.waitTicks(2);
			recordVideoBeat(context, "07_sticker_stamps", 2);

			Rect packTab = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().firstCustomStickerPackTabRect().orElseThrow());
			clickGui(input, guiScale, packTab.x() + packTab.width() / 2, packTab.y() + packTab.height() / 2);
			context.waitTicks(6); // Allow async ZIP PNG decoding + texture upload
			recordVideoBeat(context, "08_sticker_zip_pack", 3);

			Rect firstZipSticker = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().firstStickerChoiceRect().orElseThrow());
			clickGui(input, guiScale, firstZipSticker.x() + firstZipSticker.width() / 2,
					firstZipSticker.y() + firstZipSticker.height() / 2);
			context.waitTicks(3);
			recordVideoBeat(context, "09_sticker_placed_right", 2);

			// Scene 4: Switch to Select tool and drag newly placed ZIP sticker across the spine to left page
			Rect selBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookPanel().toolSelRect());
			clickGui(input, guiScale, selBtn.x() + selBtn.width() / 2, selBtn.y() + selBtn.height() / 2);
			context.waitTicks(1);

			int stickerGrabX = BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.80);
			int stickerGrabY = BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.28);
			input.setCursorPos(stickerGrabX * guiScale, stickerGrabY * guiScale);
			input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(1);
			recordVideoBeat(context, "10_cross_drag_start", 1);

			int[][] dragWaypoints = {
					{BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.40),
							BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.24)},
					{BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.05),
							BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.22)},
					{BookLayoutCalculator.pageToScreenX(layout.leftPage(), 0.88),
							BookLayoutCalculator.pageToScreenY(layout.leftPage(), 0.20)},
					{BookLayoutCalculator.pageToScreenX(layout.leftPage(), 0.68),
							BookLayoutCalculator.pageToScreenY(layout.leftPage(), 0.18)}
			};
			for (int[] wp : dragWaypoints) {
				input.setCursorPos(wp[0] * guiScale, wp[1] * guiScale);
				context.waitTicks(1);
				recordVideoBeat(context, "11_cross_drag_move", 1);
			}
			input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(2);
			recordVideoBeat(context, "12_cross_drag_landed", 2);

			// Scene 5: Select Polaroid clip widget, open context menu, and edit caption natively in place
			int mediaClickX = BookLayoutCalculator.pageToScreenX(layout.leftPage(), 0.30);
			int mediaClickY = BookLayoutCalculator.pageToScreenY(layout.leftPage(), 0.50);
			clickGui(input, guiScale, mediaClickX, mediaClickY);
			context.waitTicks(2);

			input.setCursorPos(mediaClickX * guiScale, mediaClickY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);
			captureClean(context, input, guiScale, "02-melttape-edit-handles-menu");
			recordVideoBeat(context, "13_media_menu", 2);

			int[] editCaptionPt = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.contextMenu().findItemCenter("Edit Caption").orElseThrow());
			clickGui(input, guiScale, editCaptionPt[0], editCaptionPt[1]);
			context.waitTicks(2);
			input.typeChars("_gg");
			context.waitTicks(2);
			recordVideoBeat(context, "14_caption_typing", 2);

			input.pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(2);
			recordVideoBeat(context, "15_caption_saved", 2);

			// Scene 6: Hover timeline dot to pop up Focus Fan, paste Moment into Story Book via "+", then return to "Moments"
			Rect nodeDot = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.timelinePanel().firstNodeRect());
			if (nodeDot.width() > 0) {
				input.setCursorPos((nodeDot.x() + nodeDot.width() / 2.0) * guiScale,
						(nodeDot.y() + nodeDot.height() / 2.0) * guiScale);
				context.waitTicks(3);
				recordVideoBeat(context, "15b_timeline_fan_hover", 2);
			}
			Rect pasteBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.timelinePanel().activeFanPasteRect());
			if (pasteBtn.width() > 0) {
				clickGui(input, guiScale, pasteBtn.x() + pasteBtn.width() / 2, pasteBtn.y() + pasteBtn.height() / 2);
				context.waitTicks(3);
				recordVideoBeat(context, "16_pasted_from_timeline", 2);
			}

			Rect momentsTab = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().allStoriesTabRect());
			clickGui(input, guiScale, momentsTab.x() + momentsTab.width() / 2, momentsTab.y() + momentsTab.height() / 2);
			context.waitTicks(3);
			recordVideoBeat(context, "17_moments_restored", 2);

			// Scene 7: Light UI + Night Folio book & Settings spread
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
			recordVideoBeat(context, "18_night_folio", 2);

			Rect settingsBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).settingsBtnRect());
			clickGui(input, guiScale, settingsBtn.x() + settingsBtn.width() / 2, settingsBtn.y() + settingsBtn.height() / 2);
			context.waitTicks(6);
			captureClean(context, input, guiScale, "04-melttape-settings");
			recordVideoBeat(context, "19_settings", 2);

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

	private void recordVideoBeat(ClientGameTestContext context, String label, int repeatFrames) {
		for (int i = 0; i < repeatFrames; i++) {
			this.videoFrameIndex++;
			context.takeScreenshot(String.format("vid_%03d_%s", this.videoFrameIndex, label));
			if (i + 1 < repeatFrames) {
				context.waitTicks(2);
			}
		}
	}

	private static void seedSampleLibrary(Path root) throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(root);
		library.ensureDirectories();
		seedDemoZipStickerPack(library.stickersDir().resolve("demo_pack.zip"));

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
		clipEntry.instanceId = "hardcore_profile";
		clipEntry.instanceName = "Hardcore Profile";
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

		CanvasBook endStoryBook = new CanvasBook();
		endStoryBook.addWidget(0, new CanvasWidget(
				"w_clip", "clip", 0.08, 0.14, 0.84, 0.64, -2.0f, 1, "polaroid",
				Map.of("entryId", "gt_clip_01", "media", "clip.sbclip")));
		endStoryBook.addWidget(1, new CanvasWidget(
				"w_chip", "item_chip", 0.08, 0.16, 0.54, 0.14, 0.0f, 2, "",
				Map.of("itemId", "minecraft:netherite_sword", "itemName", "Netherite Sword",
						"tooltipLines", "Netherite Sword\nSharpness V\nLooting III")));
		endStoryBook.addWidget(1, new CanvasWidget(
				"w_pip", "pip_note", 0.08, 0.36, 0.84, 0.34, 0.0f, 3, "",
				Map.of("kind", "book", "collapsed", "false", "title", "End Journal",
						"text", "Hit the final crystal with a snowball mid-flight!")));
		endStoryBook.addStroke(1, new DrawStroke("s_1", StrokeTool.ARROW, 0xFFD97706, 2.0f,
				List.of(new StrokePoint(0.15f, 0.72f), new StrokePoint(0.75f, 0.68f))));
		library.saveStoryBook("story_end", endStoryBook);

		ScrapbookEntryMetadata photoEntry = new ScrapbookEntryMetadata();
		photoEntry.id = "gt_photo_02";
		photoEntry.kind = EntryKind.PHOTO;
		photoEntry.createdEpochMs = 1_733_060_000_000L;
		photoEntry.title = "Cherry Observatory";
		photoEntry.world = new WorldSource("mp_smp", "SMP Season 4", true, "smp.example");
		photoEntry.instanceId = "smp_modpack";
		photoEntry.instanceName = "SMP Modpack";
		photoEntry.biome = "minecraft:cherry_grove";
		photoEntry.storyIds = List.of("story_smp");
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

	private static void seedDemoZipStickerPack(Path zipPath) throws Exception {
		Files.createDirectories(zipPath.getParent());
		try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
			zos.putNextEntry(new ZipEntry("pack.json"));
			zos.write("{\"name\":\"Demo Pack\",\"author\":\"MeltTape\"}".getBytes(StandardCharsets.UTF_8));
			zos.closeEntry();

			writePixelSticker(zos, "crown.png", 0xFFFACC15, 0xFFB45309);
			writePixelSticker(zos, "emerald.png", 0xFF34D399, 0xFF065F46);
			writePixelSticker(zos, "heart.png", 0xFFFB7185, 0xFF9F1239);
			writePixelSticker(zos, "star.png", 0xFF38BDF8, 0xFF075985);
		}
	}

	private static void writePixelSticker(ZipOutputStream zos, String name, int fillArgb, int borderArgb) throws Exception {
		BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 32; y++) {
			for (int x = 0; x < 32; x++) {
				int dx = Math.abs(x - 15);
				int dy = Math.abs(y - 15);
				if (dx + dy <= 12) {
					img.setRGB(x, y, dx + dy >= 10 ? borderArgb : fillArgb);
				}
			}
		}
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		ImageIO.write(img, "png", baos);
		zos.putNextEntry(new ZipEntry(name));
		zos.write(baos.toByteArray());
		zos.closeEntry();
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
