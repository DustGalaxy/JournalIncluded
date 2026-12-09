package com.melttape.gametest;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.ui.MeltTapeScreen;
import com.melttape.client.ui.book.WidgetHandleRenderer;
import com.melttape.config.UiTheme;
import com.melttape.core.media.ImageScaler;
import com.melttape.core.media.SbClipCodec;
import com.melttape.core.media.VideoFrame;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.DrawStroke;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.scrapbook.PipNoteData;
import com.melttape.core.scrapbook.StrokePoint;
import com.melttape.core.scrapbook.StrokeTool;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.DeskNotesPile;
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
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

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

			singleplayer.getServer().runOnServer(server -> {
				var player = server.getPlayerList().getPlayers().get(0);
				ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
				pick.set(DataComponents.CUSTOM_NAME, Component.literal("Skybreaker"));
				var enchRegistry = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
				pick.enchant(enchRegistry.getOrThrow(Enchantments.EFFICIENCY), 5);
				pick.enchant(enchRegistry.getOrThrow(Enchantments.UNBREAKING), 3);
				player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			});
			context.waitTicks(4);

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
				cfg.lastBookShelved = false;
				cfg.lastOpenedStoryId = "";
				cfg.lastOpenedSpreadIndex = 0;
				cfg.defaultBookCover = BookCoverStyle.LEATHER;
				cfg.defaultPaperStyle = PaperStyle.PARCHMENT;
				MeltTapeClientMod.applyAndSaveTheme(UiTheme.DARK_SLATE);
				ClientCaptureController.instance().reloadFromConfig();
			});

			if (MeltTapeJfrBenchmark.isEnabled()) {
				MeltTapeJfrBenchmark.run(context);
				return;
			}

			context.runOnClient(mc -> mc.setScreenAndShow(new MeltTapeScreen()));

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

			// Shelve the active book so the desk is empty and all books appear on the Bookshelf,
			// then take "End Trip" off the Bookshelf onto the desk
			context.runOnClient(mc -> {
				MeltTapeScreen s = (MeltTapeScreen) mc.gui.screen();
				s.setBookShelved(true);
				s.bookshelfDrawer().setPinned(true);
			});
			context.waitTicks(8);
			captureClean(context, input, guiScale, "19-melttape-bookshelf-open");
			Rect endStorySpine = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookshelfDrawer().bookSpineRect("story_end").orElseThrow());
			clickGui(input, guiScale, endStorySpine.x() + endStorySpine.width() / 2,
					endStorySpine.y() + endStorySpine.height() / 2);
			context.runOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookshelfDrawer().setPinned(false));
			input.setCursorPos((layout.bookCover().x() + layout.bookCover().width() / 2.0) * guiScale,
					(layout.bookCover().y() + layout.bookCover().height() / 2.0) * guiScale);
			context.waitTicks(8);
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

			clickSubmenuItem(context, input, guiScale, "Add Element", "Sticker");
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

			// Scene 5b: Paste REAL held item (Skybreaker pickaxe), apply Gold Relic, create custom style, and toggle Icon-Only hover
			int heldPasteX = BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.48);
			int heldPasteY = BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.76);
			input.setCursorPos(heldPasteX * guiScale, heldPasteY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);

			clickSubmenuItem(context, input, guiScale, "Add Element", "Skybreaker");
			context.waitTicks(3);
			recordVideoBeat(context, "15b_real_held_item", 2);

			boolean realItemCaptured = context.computeOnClient(mc -> {
				MeltTapeScreen screen = (MeltTapeScreen) mc.gui.screen();
				return screen.controller().activeBook().page(1).widgets.stream()
						.anyMatch(w -> "item_chip".equals(w.typeId)
								&& "minecraft:diamond_pickaxe".equals(w.properties.get("itemId"))
								&& "Skybreaker".equals(w.properties.get("itemName"))
								&& !w.properties.getOrDefault("itemStackJson", "").isBlank());
			});
			if (!realItemCaptured) {
				throw new AssertionError("Expected real held Skybreaker pickaxe to be serialized into item_chip");
			}

			int itemChipX = BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.72);
			int itemChipY = BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.81);
			input.setCursorPos(itemChipX * guiScale, itemChipY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);

			clickSubmenuItem(context, input, guiScale, "Item & Badge", "Badge Style");
			context.waitTicks(2);
			recordVideoBeat(context, "15c_badge_style_picker", 2);

			Rect goldRelicCard = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().badgeStylePicker().styleCardRect("gold_relic").orElseThrow());
			clickGui(input, guiScale, goldRelicCard.x() + goldRelicCard.width() / 2,
					goldRelicCard.y() + goldRelicCard.height() / 2);
			context.waitTicks(2);
			captureClean(context, input, guiScale, "05-melttape-badge-gold-relic");
			recordVideoBeat(context, "15d_badge_gold_relic", 2);

			// Create and save a new custom badge style
			input.setCursorPos(itemChipX * guiScale, itemChipY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);
			clickSubmenuItem(context, input, guiScale, "Item & Badge", "Badge Style");
			context.waitTicks(2);

			Rect newStyleBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().badgeStylePicker().newStyleBtnRect());
			clickGui(input, guiScale, newStyleBtn.x() + newStyleBtn.width() / 2,
					newStyleBtn.y() + newStyleBtn.height() / 2);
			context.waitTicks(2);
			recordVideoBeat(context, "15e_badge_creator", 2);

			Rect saveStyleBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().badgeStylePicker().saveBtnRect());
			clickGui(input, guiScale, saveStyleBtn.x() + saveStyleBtn.width() / 2,
					saveStyleBtn.y() + saveStyleBtn.height() / 2);
			context.waitTicks(3);
			try (var badgeFiles = Files.list(finalLib.resolve("assets").resolve("badges"))) {
				if (badgeFiles.noneMatch(p -> p.getFileName().toString().endsWith(".json"))) {
					throw new AssertionError("Expected custom badge style JSON file to be saved under assets/badges/");
				}
			}
			recordVideoBeat(context, "15f_custom_badge_applied", 2);

			// Switch to Icon Only mode, exit edit mode, and hover to show item name + enchantments tooltip
			input.setCursorPos(itemChipX * guiScale, itemChipY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);
			clickSubmenuItem(context, input, guiScale, "Item & Badge", "Icon Only");
			context.waitTicks(2);

			Rect exitEditBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).editBtnRect());
			clickGui(input, guiScale, exitEditBtn.x() + exitEditBtn.width() / 2,
					exitEditBtn.y() + exitEditBtn.height() / 2);
			context.waitTicks(2);

			int iconHoverX = BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.535);
			int iconHoverY = BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.795);
			input.setCursorPos(iconHoverX * guiScale, iconHoverY * guiScale);
			context.waitTicks(3);
			context.takeScreenshot("06-melttape-icon-only-hover");
			recordVideoBeat(context, "15g_icon_only_hover", 2);

			// Scene 5c: Bundled Starter Stickers pack + free >90-degree rotation
			Rect reEditBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).editBtnRect());
			clickGui(input, guiScale, reEditBtn.x() + reEditBtn.width() / 2,
					reEditBtn.y() + reEditBtn.height() / 2);
			context.waitTicks(2);

			int starterSpotX = BookLayoutCalculator.pageToScreenX(layout.leftPage(), 0.65);
			int starterSpotY = BookLayoutCalculator.pageToScreenY(layout.leftPage(), 0.82);
			input.setCursorPos(starterSpotX * guiScale, starterSpotY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);

			clickSubmenuItem(context, input, guiScale, "Add Element", "Sticker");
			context.waitTicks(2);

			Rect starterTab = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().stickerPackTabRect("res:journal_included:starter").orElseThrow());
			clickGui(input, guiScale, starterTab.x() + starterTab.width() / 2,
					starterTab.y() + starterTab.height() / 2);
			context.waitTicks(4);
			recordVideoBeat(context, "08b_starter_pack", 2);
			captureClean(context, input, guiScale, "07-melttape-starter-stickers");

			Rect firstStarterChoice = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().firstStickerChoiceRect().orElseThrow());
			clickGui(input, guiScale, firstStarterChoice.x() + firstStarterChoice.width() / 2,
					firstStarterChoice.y() + firstStarterChoice.height() / 2);
			context.waitTicks(3);
			recordVideoBeat(context, "08c_starter_sticker_placed", 2);

			int[] rotPts = context.computeOnClient(mc -> {
				MeltTapeScreen screen = (MeltTapeScreen) mc.gui.screen();
				CanvasWidget starterWidget = screen.controller().activeBook().page(0).widgets.stream()
						.filter(w -> "sticker".equals(w.typeId)
								&& w.properties.getOrDefault("assetId", "").startsWith("res:journal_included:"))
						.findFirst()
						.orElseThrow();
				int wx = BookLayoutCalculator.pageToScreenX(layout.leftPage(), starterWidget.x);
				int wy = BookLayoutCalculator.pageToScreenY(layout.leftPage(), starterWidget.y);
				int ww = Math.max(16, (int) Math.round(starterWidget.width * layout.leftPage().width()));
				int wh = Math.max(14, (int) Math.round(starterWidget.height * layout.leftPage().height()));
				int cx = wx + ww / 2;
				int cy = wy + wh / 2;
				int knobX = cx;
				int knobY = wy - WidgetHandleRenderer.ROTATE_STEM_LEN;
				return new int[] {cx, cy, knobX, knobY};
			});
			input.setCursorPos(rotPts[2] * guiScale, rotPts[3] * guiScale);
			input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(1);
			input.setCursorPos((rotPts[0] + 45) * guiScale, rotPts[1] * guiScale);
			context.waitTicks(1);
			input.setCursorPos((rotPts[0] - 35) * guiScale, (rotPts[1] + 55) * guiScale);
			context.waitTicks(1);
			input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(2);

			boolean rotatedPast90 = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.controller().activeBook().page(0).widgets.stream()
					.anyMatch(w -> "sticker".equals(w.typeId) && Math.abs(w.rotationDeg) > 90.0f));
			if (!rotatedPast90) {
				throw new AssertionError("Expected sticker rotation past 90 degrees");
			}
			recordVideoBeat(context, "09b_free_rotation", 2);
			captureClean(context, input, guiScale, "08-melttape-free-rotation");

			// Scene 5d: Left-edge Cover/Paper style bookmarks, full HSV color picker, single-point Pen dot,
			// Eraser tool, edge-bleed widget drag, and non-empty spread deletion confirmation
			Rect coverTab = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().styleBookmarkDrawer().coverTabRect());
			clickGui(input, guiScale, coverTab.x() + coverTab.width() / 2, coverTab.y() + coverTab.height() / 2);
			context.waitTicks(2);
			captureClean(context, input, guiScale, "09-melttape-style-bookmarks");

			Rect emeraldOption = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().styleBookmarkDrawer().optionRect("emerald").orElseThrow());
			clickGui(input, guiScale, emeraldOption.x() + emeraldOption.width() / 2,
					emeraldOption.y() + emeraldOption.height() / 2);
			context.waitTicks(2);
			if (context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.controller().activeCoverStyle() != BookCoverStyle.EMERALD)) {
				throw new AssertionError("Expected cover style to switch to EMERALD via side bookmark");
			}

			Rect paperTab = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().styleBookmarkDrawer().paperTabRect());
			clickGui(input, guiScale, paperTab.x() + paperTab.width() / 2, paperTab.y() + paperTab.height() / 2);
			context.waitTicks(2);
			Rect dottedOption = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().styleBookmarkDrawer().optionRect("dotted").orElseThrow());
			clickGui(input, guiScale, dottedOption.x() + dottedOption.width() / 2,
					dottedOption.y() + dottedOption.height() / 2);
			context.waitTicks(2);
			if (context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.controller().activePaperStyle() != PaperStyle.DOTTED)) {
				throw new AssertionError("Expected paper style to switch to DOTTED via side bookmark");
			}
			input.pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(2);

			// Full HSV color picker + thickness selection
			Rect penToolBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookPanel().toolPenRect());
			clickGui(input, guiScale, penToolBtn.x() + penToolBtn.width() / 2, penToolBtn.y() + penToolBtn.height() / 2);
			context.waitTicks(1);
			Rect colorToolBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookPanel().toolColorRect());
			clickGui(input, guiScale, colorToolBtn.x() + colorToolBtn.width() / 2, colorToolBtn.y() + colorToolBtn.height() / 2);
			context.waitTicks(2);

			int defaultColor = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().inkColorPicker().activeColor());
			Rect hueBar = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().inkColorPicker().hueBarRect());
			clickGui(input, guiScale, hueBar.x() + hueBar.width() / 2, hueBar.y() + (int) (hueBar.height() * 0.55));
			context.waitTicks(1);
			Rect svSquare = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().inkColorPicker().svSquareRect());
			clickGui(input, guiScale, svSquare.x() + (int) (svSquare.width() * 0.80),
					svSquare.y() + (int) (svSquare.height() * 0.25));
			context.waitTicks(1);
			Rect thick4Btn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().inkColorPicker().thicknessRect(2));
			clickGui(input, guiScale, thick4Btn.x() + thick4Btn.width() / 2, thick4Btn.y() + thick4Btn.height() / 2);
			context.waitTicks(2);
			if (context.computeOnClient(mc -> {
				var picker = ((MeltTapeScreen) mc.gui.screen()).bookPanel().inkColorPicker();
				return picker.activeColor() == defaultColor || Math.abs(picker.brushThickness() - 4.0f) > 0.1f;
			})) {
				throw new AssertionError("Expected HSV color picker to update ink color and thickness to 4px");
			}
			context.takeScreenshot("10-melttape-color-picker");
			recordVideoBeat(context, "10_color_picker", 2);
			input.pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(2);

			// Single-click dot with PEN tool (verify dot is created and NO arrow is created)
			int beforeRightStrokes = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.controller().activeBook().page(1).strokes.size());
			long beforeArrowCount = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.controller().activeBook().page(1).strokes.stream()
					.filter(s -> s.tool == StrokeTool.ARROW).count());
			int dotX = BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.22);
			int dotY = BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.72);
			clickGui(input, guiScale, dotX, dotY);
			context.waitTicks(2);
			boolean dotRecordedCleanly = context.computeOnClient(mc -> {
				var strokes = ((MeltTapeScreen) mc.gui.screen()).controller().activeBook().page(1).strokes;
				if (strokes.size() != beforeRightStrokes + 1) {
					return false;
				}
				long arrowsNow = strokes.stream().filter(s -> s.tool == StrokeTool.ARROW).count();
				DrawStroke last = strokes.get(strokes.size() - 1);
				return arrowsNow == beforeArrowCount
						&& last.tool == StrokeTool.PEN
						&& last.points.size() == 1
						&& Math.abs(last.thickness - 4.0f) < 0.1f;
			});
			if (!dotRecordedCleanly) {
				throw new AssertionError("Expected single-click PEN dot (1 point, no arrow)");
			}

			// Eraser tool: hover halo + click/sweep erase
			Rect eraserBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookPanel().toolEraserRect());
			clickGui(input, guiScale, eraserBtn.x() + eraserBtn.width() / 2, eraserBtn.y() + eraserBtn.height() / 2);
			context.waitTicks(2);
			input.setCursorPos(dotX * guiScale, dotY * guiScale);
			context.waitTicks(2);
			context.takeScreenshot("11-melttape-eraser-and-icons");
			recordVideoBeat(context, "11_eraser_hover", 2);

			clickGui(input, guiScale, dotX, dotY);
			context.waitTicks(1);
			int eraseSweepStartX = BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.16);
			int eraseSweepStartY = BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.80);
			input.setCursorPos(eraseSweepStartX * guiScale, eraseSweepStartY * guiScale);
			input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(1);
			input.setCursorPos(BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.45) * guiScale,
					BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.80) * guiScale);
			context.waitTicks(1);
			input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(2);
			int afterEraseStrokes = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.controller().activeBook().page(1).strokes.size());
			if (afterEraseStrokes >= beforeRightStrokes + 1) {
				throw new AssertionError("Expected eraser tool to remove drawn strokes on right page");
			}

			// Edge-bleed widget drag past the left edge of leftPage
			Rect selToolBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookPanel().toolSelRect());
			clickGui(input, guiScale, selToolBtn.x() + selToolBtn.width() / 2, selToolBtn.y() + selToolBtn.height() / 2);
			context.waitTicks(1);
			int[] stickerCenter = context.computeOnClient(mc -> {
				MeltTapeScreen screen = (MeltTapeScreen) mc.gui.screen();
				CanvasWidget w = screen.controller().activeBook().page(0).widgets.stream()
						.filter(cand -> "sticker".equals(cand.typeId)
								&& cand.properties.getOrDefault("assetId", "").startsWith("res:journal_included:"))
						.findFirst().orElseThrow();
				int cx = BookLayoutCalculator.pageToScreenX(layout.leftPage(), w.x + w.width / 2.0);
				int cy = BookLayoutCalculator.pageToScreenY(layout.leftPage(), w.y + w.height / 2.0);
				return new int[] {cx, cy};
			});
			input.setCursorPos(stickerCenter[0] * guiScale, stickerCenter[1] * guiScale);
			input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(1);
			input.setCursorPos((layout.leftPage().x() - 6) * guiScale, stickerCenter[1] * guiScale);
			context.waitTicks(1);
			input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(2);
			boolean bledPastLeftEdge = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.controller().activeBook().page(0).widgets.stream()
					.filter(cand -> "sticker".equals(cand.typeId)
							&& cand.properties.getOrDefault("assetId", "").startsWith("res:journal_included:"))
					.anyMatch(w -> w.x < 0.0));
			if (!bledPastLeftEdge) {
				throw new AssertionError("Expected edge-bleed widget drag to allow negative x on page");
			}

			// Empty vs non-empty spread deletion confirmation
			Rect nextCurl = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookPanel().nextCurlRect());
			clickGui(input, guiScale, nextCurl.x() + nextCurl.width() / 2, nextCurl.y() + nextCurl.height() / 2);
			context.waitTicks(4);
			if (context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).controller().activeBook().spreadCount() != 2)) {
				throw new AssertionError("Expected new empty spread to be added");
			}
			int emptyPageMenuX = BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.50);
			int emptyPageMenuY = BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.50);
			input.setCursorPos(emptyPageMenuX * guiScale, emptyPageMenuY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);
			int[] removeSpreadEmpty = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.contextMenu().findItemCenter("Remove Spread").orElseThrow());
			clickGui(input, guiScale, removeSpreadEmpty[0], removeSpreadEmpty[1]);
			context.waitTicks(2);
			if (context.computeOnClient(mc -> {
				MeltTapeScreen screen = (MeltTapeScreen) mc.gui.screen();
				return screen.confirmDialog().isOpen() || screen.controller().activeBook().spreadCount() != 1;
			})) {
				throw new AssertionError("Expected empty spread deletion to skip confirmation dialog");
			}

			// Now add spread, draw a dot on it, and verify Remove Spread opens confirmation dialog
			Rect nextCurl2 = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookPanel().nextCurlRect());
			clickGui(input, guiScale, nextCurl2.x() + nextCurl2.width() / 2, nextCurl2.y() + nextCurl2.height() / 2);
			context.waitTicks(4);
			Rect penToolBtn2 = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookPanel().toolPenRect());
			clickGui(input, guiScale, penToolBtn2.x() + penToolBtn2.width() / 2, penToolBtn2.y() + penToolBtn2.height() / 2);
			context.waitTicks(1);
			clickGui(input, guiScale,
					BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.30),
					BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.50));
			context.waitTicks(2);

			input.setCursorPos(BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.65) * guiScale,
					BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.50) * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);
			int[] removeSpreadNonEmpty = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.contextMenu().findItemCenter("Remove Spread").orElseThrow());
			clickGui(input, guiScale, removeSpreadNonEmpty[0], removeSpreadNonEmpty[1]);
			context.waitTicks(2);
			if (context.computeOnClient(mc -> {
				MeltTapeScreen screen = (MeltTapeScreen) mc.gui.screen();
				return !screen.confirmDialog().isOpen() || screen.controller().activeBook().spreadCount() != 2;
			})) {
				throw new AssertionError("Expected non-empty spread deletion to open confirmation dialog");
			}
			context.takeScreenshot("12-melttape-delete-confirm");
			recordVideoBeat(context, "12_delete_confirm", 2);

			Rect confirmDeleteBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.confirmDialog().confirmBtnRect());
			clickGui(input, guiScale, confirmDeleteBtn.x() + confirmDeleteBtn.width() / 2,
					confirmDeleteBtn.y() + confirmDeleteBtn.height() / 2);
			context.waitTicks(2);
			if (context.computeOnClient(mc -> {
				MeltTapeScreen screen = (MeltTapeScreen) mc.gui.screen();
				return screen.confirmDialog().isOpen() || screen.controller().activeBook().spreadCount() != 1;
			})) {
				throw new AssertionError("Expected confirming delete dialog to remove spread");
			}

			// Scene 5e: Desk Notes Pile beside the book + pasting a double-sided Cherry Sign & multi-page Book PiP
			Rect deskPileRect = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().deskNotesPileWidget().pileRect());
			clickGui(input, guiScale, deskPileRect.x() + deskPileRect.width() / 2,
					deskPileRect.y() + deskPileRect.height() / 2);
			context.waitTicks(3);
			if (context.computeOnClient(mc -> !((MeltTapeScreen) mc.gui.screen()).bookPanel().isDeskPileOpen())) {
				throw new AssertionError("Expected Desk Notes Pile popover to open");
			}
			captureClean(context, input, guiScale, "14-melttape-desk-pile");
			recordVideoBeat(context, "14_desk_pile_open", 2);

			Rect firstDeskPaste = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().deskNotesPileWidget().firstPasteRect().orElseThrow());
			clickGui(input, guiScale, firstDeskPaste.x() + firstDeskPaste.width() / 2,
					firstDeskPaste.y() + firstDeskPaste.height() / 2);
			context.waitTicks(3);
			captureClean(context, input, guiScale, "15-melttape-pip-book-and-sign");
			recordVideoBeat(context, "15_pip_sign_pasted", 2);

			// Scene 5f: Open visual Frame Picker on the Polaroid clip, generate sample pack, and pick Gilded Gold
			input.setCursorPos(mediaClickX * guiScale, mediaClickY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);
			clickSubmenuItem(context, input, guiScale, "Style & Decorate", "Frame Style");
			context.waitTicks(3);
			if (context.computeOnClient(mc -> !((MeltTapeScreen) mc.gui.screen()).bookPanel().isFrameStylePickerOpen())) {
				throw new AssertionError("Expected FrameStylePicker to open from media widget menu");
			}
			captureClean(context, input, guiScale, "16-melttape-frame-picker");
			recordVideoBeat(context, "16_frame_picker", 2);

			Rect gildedCard = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.bookPanel().frameStylePicker().frameCardRect("gilded_gold").orElseThrow());
			clickGui(input, guiScale, gildedCard.x() + gildedCard.width() / 2,
					gildedCard.y() + gildedCard.height() / 2);
			context.waitTicks(2);

			// Scene 5g: Compact Flyout Context Submenu ("Add Element" hovered)
			int flyoutEmptyX = BookLayoutCalculator.pageToScreenX(layout.rightPage(), 0.12);
			int flyoutEmptyY = BookLayoutCalculator.pageToScreenY(layout.rightPage(), 0.14);
			input.setCursorPos(flyoutEmptyX * guiScale, flyoutEmptyY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);
			int[] addElementPt = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.contextMenu().findItemCenter("Add Element").orElseThrow());
			input.setCursorPos(addElementPt[0] * guiScale, addElementPt[1] * guiScale);
			context.waitTicks(3);
			context.takeScreenshot("17-melttape-flyout-submenu");
			recordVideoBeat(context, "17_flyout_submenu", 3);

			// Scene 5h: Ink Stamp & Washi Tape Corner
			int[] stampMenuPt = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.contextMenu().findItemCenter("Stamp").orElseThrow());
			clickGui(input, guiScale, stampMenuPt[0], stampMenuPt[1]);
			context.waitTicks(2);
			int[] postmarkPt = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.contextMenu().findItemCenter("Postmark").orElseThrow());
			clickGui(input, guiScale, postmarkPt[0], postmarkPt[1]);
			context.waitTicks(2);

			input.setCursorPos(mediaClickX * guiScale, mediaClickY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);
			clickSubmenuItem(context, input, guiScale, "Style & Decorate", "Tape Corner");
			context.waitTicks(2);
			int[] bothCornersPt = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.contextMenu().findItemCenter("Both Top Corners").orElseThrow());
			clickGui(input, guiScale, bothCornersPt[0], bothCornersPt[1]);
			context.waitTicks(2);
			captureClean(context, input, guiScale, "18-melttape-stamps-and-washi");
			recordVideoBeat(context, "18_stamps_washi", 3);

			// Scene 5i: Fullscreen Lightbox + Smooth Zoom
			input.setCursorPos(mediaClickX * guiScale, mediaClickY * guiScale);
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			context.waitTicks(2);
			int[] lightboxPt = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.contextMenu().findItemCenter("Fullscreen View").orElseThrow());
			clickGui(input, guiScale, lightboxPt[0], lightboxPt[1]);
			context.waitTicks(4);
			if (context.computeOnClient(mc -> !((MeltTapeScreen) mc.gui.screen()).lightbox().isOpen())) {
				throw new AssertionError("Expected MediaLightboxOverlay to open");
			}
			captureClean(context, input, guiScale, "19-melttape-lightbox");
			Rect zoomInBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.lightbox().zoomInBtnRect());
			clickGui(input, guiScale, zoomInBtn.x() + zoomInBtn.width() / 2, zoomInBtn.y() + zoomInBtn.height() / 2);
			context.waitTicks(2);
			recordVideoBeat(context, "19_lightbox_zoom_1", 2);
			clickGui(input, guiScale, zoomInBtn.x() + zoomInBtn.width() / 2, zoomInBtn.y() + zoomInBtn.height() / 2);
			context.waitTicks(2);
			recordVideoBeat(context, "19_lightbox_zoom_2", 2);
			input.pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(2);

			// Scene 5j: Story Playback (Right-edge Watch Tab)
			boolean wasEditMode = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookPanel().isEditMode());
			if (wasEditMode) {
				Rect editToggle = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookPanel().editBtnRect());
				clickGui(input, guiScale, editToggle.x() + editToggle.width() / 2, editToggle.y() + editToggle.height() / 2);
				context.waitTicks(2);
			}
			Rect watchBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).bookPanel().watchBtnRect());
			if (watchBtn.width() <= 0) {
				throw new AssertionError("Expected right-edge Watch tab to be visible in Story Book mode");
			}
			clickGui(input, guiScale, watchBtn.x() + watchBtn.width() / 2, watchBtn.y() + watchBtn.height() / 2);
			context.waitTicks(4);
			if (context.computeOnClient(mc -> !((MeltTapeScreen) mc.gui.screen()).storyPlayback().isActive())) {
				throw new AssertionError("Expected StoryPlaybackOverlay to open from Watch tab");
			}
			captureClean(context, input, guiScale, "20-melttape-story-playback");
			recordVideoBeat(context, "20_story_playback", 3);
			input.pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(2);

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

			// Open detached draggable Moments preview modal via top-left chip, drag it right, and drag the book left
			Rect momentsBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.headerMomentsRect());
			clickGui(input, guiScale, momentsBtn.x() + momentsBtn.width() / 2, momentsBtn.y() + momentsBtn.height() / 2);
			context.waitTicks(3);

			Rect winTitle = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
					.momentPreviewWindow().titleBarRect());
			int wx0 = winTitle.x() + winTitle.width() / 2;
			int wy0 = winTitle.y() + winTitle.height() / 2;
			input.setCursorPos(wx0 * guiScale, wy0 * guiScale);
			input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(1);
			input.setCursorPos((wx0 + 115) * guiScale, (wy0 + 8) * guiScale);
			context.waitTicks(2);
			input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(2);

			// Drag the physical book slightly left by its top-left cover rim so both book and detached Moments modal sit side-by-side
			Rect cover = layout.bookCover();
			int sx0 = cover.x() + 36;
			int sy0 = cover.y() + 2;
			input.setCursorPos(sx0 * guiScale, sy0 * guiScale);
			input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(1);
			input.setCursorPos((sx0 - 52) * guiScale, (sy0 + 10) * guiScale);
			context.waitTicks(2);
			input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(3);

			captureClean(context, input, guiScale, "18-melttape-detached-moments-and-moved-book");
			recordVideoBeat(context, "17_moments_restored", 2);

			// Close modal & reset book position before Scene 7
			context.runOnClient(mc -> {
				MeltTapeScreen screen = (MeltTapeScreen) mc.gui.screen();
				screen.momentPreviewWindow().close();
				screen.resetBookPosition();
			});
			context.waitTicks(2);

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

			// Open Advancement Filter overlay from Settings and verify it renders cleanly
			Rect advCfgBtn = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).settingsPanel().advConfigBtnRect());
			clickGui(input, guiScale, advCfgBtn.x() + advCfgBtn.width() / 2, advCfgBtn.y() + advCfgBtn.height() / 2);
			context.waitTicks(3);
			if (context.computeOnClient(mc -> !((MeltTapeScreen) mc.gui.screen()).advancementFilter().isOpen())) {
				throw new AssertionError("Expected AdvancementFilterOverlay to open from Settings");
			}
			captureClean(context, input, guiScale, "13-melttape-advancement-filter");
			recordVideoBeat(context, "20_advancement_filter", 2);
			input.pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(2);
			if (context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen()).advancementFilter().isOpen())) {
				throw new AssertionError("Expected Escape to close AdvancementFilterOverlay");
			}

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
		PipNoteData endJournal = PipNoteData.forBook("End Journal", "Player0",
				List.of("Hit the final crystal with a snowball mid-flight!", "Collected Dragon Egg & Elytra!"), false);
		endStoryBook.addWidget(1, new CanvasWidget(
				"w_pip", "pip_note", 0.08, 0.36, 0.84, 0.36, 0.0f, 3, "",
				endJournal.toProperties()));
		endStoryBook.addStroke(1, new DrawStroke("s_1", StrokeTool.ARROW, 0xFFD97706, 2.0f,
				List.of(new StrokePoint(0.15f, 0.72f), new StrokePoint(0.75f, 0.68f))));
		library.saveStoryBook("story_end", endStoryBook);

		DeskNotesPile pile = new DeskNotesPile(library.deskNotesFile());
		pile.addNote(PipNoteData.forBook("Explorer's Log", "Player0",
				List.of("Found an ancient city under the snowy peaks.", "Bring wool next time!", "Coords: -420, -51, 880"), false),
				"Hardcore 26.3", 1_733_070_000_000L);
		pile.addNote(PipNoteData.forSign("", "cherry",
				List.of("Cherry Blossom", "Observatory", "Est. Day 18", ""),
				List.of("Secret Stash", "Behind Bookshelf", "", ""),
				PipNoteData.SIDE_FRONT, "124, 68, -88", false),
				"SMP Season 4", 1_733_085_000_000L);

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

	private static void clickSubmenuItem(
			ClientGameTestContext context,
			TestInput input,
			int guiScale,
			String parentLabel,
			String childLabel) {
		int[] parentPt = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
				.contextMenu().findItemCenter(parentLabel).orElseThrow(
						() -> new AssertionError("Missing parent menu item: " + parentLabel)));
		input.setCursorPos(parentPt[0] * guiScale, parentPt[1] * guiScale);
		context.waitTicks(2);
		int[] childPt = context.computeOnClient(mc -> ((MeltTapeScreen) mc.gui.screen())
				.contextMenu().findItemCenter(childLabel).orElseThrow(
						() -> new AssertionError("Missing submenu item: " + childLabel)));
		clickGui(input, guiScale, childPt[0], childPt[1]);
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
