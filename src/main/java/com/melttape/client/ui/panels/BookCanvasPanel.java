package com.melttape.client.ui.panels;

import com.melttape.MeltTapeClientMod;
import com.melttape.api.MediaExporter;
import com.melttape.api.MeltTapeAddon;
import com.melttape.client.ui.book.PageFlipAnimator;
import com.melttape.client.ui.book.WidgetHandleRenderer;
import com.melttape.client.ui.book.WidgetHandleRenderer.HandleHit;
import com.melttape.client.ui.context.ContextMenuOverlay;
import com.melttape.client.ui.context.ContextMenuOverlay.MenuItem;
import com.melttape.client.ui.media.ClientStickerPackCatalog;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.media.PageMusicPlayer;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.InlineTextEditor;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.AlbumSessionController.NormalizedBounds;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.DrawStroke;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.scrapbook.ScrapbookPage;
import com.melttape.core.scrapbook.StrokePoint;
import com.melttape.core.scrapbook.StrokeTool;
import com.melttape.core.storage.CustomAssetCatalog;
import com.melttape.core.storage.CustomAssetCatalog.CustomAsset;
import com.melttape.core.storage.CustomAssetCatalog.StickerAsset;
import com.melttape.core.storage.CustomAssetCatalog.StickerPack;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.StoryCollection;
import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.phys.BlockHitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Physical 2-page open book panel with direct-manipulation handles, cross-page dragging,
 * freehand pen & arrow drawing, sticker picker, in-place text/caption editing, and Story grouping.
 */
public final class BookCanvasPanel {
	private static final Logger LOGGER = LoggerFactory.getLogger(MeltTapeClientMod.MOD_ID);
	private static final List<String> VANILLA_TRACKS = List.of(
			"", "C418 — Sweden", "Lena Raine — Otherside", "Lena Raine — Pigstep", "C418 — Aria Math");
	private static final List<String> FRAME_STYLES = List.of("polaroid", "tape", "corners", "clean");
	private static final int[] INK_PALETTE = {0xFF1E293B, 0xFFDC2626, 0xFFD97706, 0xFF0284C7};
	private static final DateTimeFormatter MOMENT_DATE_FMT =
			DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());
	private static final List<BuiltinSticker> BUILTIN_STICKERS = List.of(
			new BuiltinSticker("★ GG!", 0xE67C2D12, 0xFFF59E0B),
			new BuiltinSticker("❤ Love", 0xE6881337, 0xFFFB7185),
			new BuiltinSticker("☠ Clutch", 0xE61E293B, 0xFF94A3B8),
			new BuiltinSticker("⚔ Boss", 0xE6451A03, 0xFFFBBF24),
			new BuiltinSticker("✦ Epic", 0xE64C1D95, 0xFFC084FC),
			new BuiltinSticker("⛏ Mine", 0xE6064E3B, 0xFF34D399),
			new BuiltinSticker("🔥 Lit", 0xE69A3412, 0xFFFB923C),
			new BuiltinSticker("👑 Win", 0xE6713F12, 0xFFFACC15));
	private static final ExecutorService EXPORT_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "melt-tape-exporter");
		t.setDaemon(true);
		return t;
	});

	private record BookmarkHit(Rect rect, String storyId) {
	}

	private record ClipControlHit(Rect playRect, Rect scrubRect, Rect widgetBox, float rotationDeg, String mediaKey) {
	}

	private record CaptionHit(Rect rect, int pageIndex, CanvasWidget widget) {
	}

	private record InkSwatchHit(Rect rect, int color) {
	}

	private record BuiltinSticker(String text, int bgHex, int borderHex) {
	}

	private record StickerChoiceHit(Rect rect, String text, int bgHex, int borderHex, String assetId) {
	}

	private record PackTabHit(Rect rect, String packId) {
	}

	private final ClientStickerPackCatalog stickerCatalog = new ClientStickerPackCatalog();
	private boolean editMode = false;
	private int activeInkColor = INK_PALETTE[2];
	private Rect musicPillRect = new Rect(0, 0, 0, 0);
	private Rect favBtnRect = new Rect(0, 0, 0, 0);
	private Rect editBtnRect = new Rect(0, 0, 0, 0);
	private Rect toolSelRect = new Rect(0, 0, 0, 0);
	private Rect toolPenRect = new Rect(0, 0, 0, 0);
	private Rect toolArrowRect = new Rect(0, 0, 0, 0);
	private Rect toolUndoRect = new Rect(0, 0, 0, 0);
	private Rect toolEraseStrokeRect = new Rect(0, 0, 0, 0);
	private Rect entryTitleRect = new Rect(0, 0, 0, 0);
	private Rect allStoriesTabRect = new Rect(0, 0, 0, 0);
	private Rect newStoryTabRect = new Rect(0, 0, 0, 0);
	private Rect prevCurlRect = new Rect(0, 0, 0, 0);
	private Rect nextCurlRect = new Rect(0, 0, 0, 0);
	private Rect momentPasteStoryRect = new Rect(0, 0, 0, 0);
	private Rect momentExportMp4Rect = new Rect(0, 0, 0, 0);
	private Rect momentExportGifRect = new Rect(0, 0, 0, 0);
	private Rect momentDeleteRect = new Rect(0, 0, 0, 0);

	private final List<BookmarkHit> storyBookmarkHits = new ArrayList<>();
	private final List<ClipControlHit> clipControlHits = new ArrayList<>();
	private final List<CaptionHit> captionHits = new ArrayList<>();
	private final List<InkSwatchHit> inkSwatchHits = new ArrayList<>();
	private final List<StickerChoiceHit> stickerChoiceHits = new ArrayList<>();
	private final List<PackTabHit> stickerPackTabHits = new ArrayList<>();

	private boolean stickerPickerOpen = false;
	private Rect stickerPickerRect = new Rect(0, 0, 0, 0);
	private Rect stickerOpenFolderRect = new Rect(0, 0, 0, 0);
	private Rect stickerRefreshRect = new Rect(0, 0, 0, 0);
	private String activeStickerPackId = "stamps";
	private int stickerPickerScrollRow = 0;
	private int stickerPickerMaxScroll = 0;
	private int stickerTargetPage = 0;
	private double stickerTargetNx = 0.2;
	private double stickerTargetNy = 0.2;

	private String activeDragWidgetId = "";
	private int activeDragPage = -1;
	private HandleHit activeHandle = HandleHit.NONE;
	private double dragStartMouseX;
	private double dragStartMouseY;
	private double origWidgetX;
	private double origWidgetY;
	private double origWidgetW;
	private double origWidgetH;

	private int drawingPage = -1;
	private StrokeTool drawingTool = StrokeTool.ARROW;
	private StrokePoint drawStartPt;
	private StrokePoint drawCurPt;
	private final List<StrokePoint> activeFreehandPts = new ArrayList<>();

	public boolean isEditMode() {
		return this.editMode;
	}

	public boolean isStickerPickerOpen() {
		return this.stickerPickerOpen;
	}

	public void closeStickerPicker() {
		this.stickerPickerOpen = false;
	}

	public Rect editBtnRect() {
		return this.editBtnRect;
	}

	public Rect toolSelRect() {
		return this.toolSelRect;
	}

	public Rect toolPenRect() {
		return this.toolPenRect;
	}

	public Rect allStoriesTabRect() {
		return this.allStoriesTabRect;
	}

	public Rect stickerPickerRect() {
		return this.stickerPickerRect;
	}

	public Rect momentPasteStoryRect() {
		return this.momentPasteStoryRect;
	}

	public Optional<Rect> storyTabRect(String storyId) {
		for (BookmarkHit hit : this.storyBookmarkHits) {
			if (hit.storyId().equals(storyId)) {
				return Optional.of(hit.rect());
			}
		}
		return Optional.empty();
	}

	public Optional<Rect> firstCustomStickerPackTabRect() {
		for (PackTabHit hit : this.stickerPackTabHits) {
			if (!"stamps".equals(hit.packId())) {
				return Optional.of(hit.rect());
			}
		}
		return Optional.empty();
	}

	public Optional<Rect> firstStickerChoiceRect() {
		if (this.stickerChoiceHits.isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(this.stickerChoiceHits.get(0).rect());
	}

	public void render(
			GuiGraphicsExtractor graphics,
			Font font,
			DraftCLayout layout,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			PageMusicPlayer musicPlayer,
			PageFlipAnimator flipAnimator,
			int mouseX,
			int mouseY) {
		this.clipControlHits.clear();
		this.captionHits.clear();
		this.entryTitleRect = new Rect(0, 0, 0, 0);
		this.musicPillRect = new Rect(0, 0, 0, 0);
		this.favBtnRect = new Rect(0, 0, 0, 0);
		this.prevCurlRect = new Rect(0, 0, 0, 0);
		this.nextCurlRect = new Rect(0, 0, 0, 0);
		this.momentPasteStoryRect = new Rect(0, 0, 0, 0);
		this.momentExportMp4Rect = new Rect(0, 0, 0, 0);
		this.momentExportGifRect = new Rect(0, 0, 0, 0);
		this.momentDeleteRect = new Rect(0, 0, 0, 0);

		ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);
		String textureContext = controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK
				? "story:" + controller.activeStoryBookId()
				: (entry != null ? entry.id : "");
		player.syncActiveEntry(textureContext);

		renderStoryBookmarks(graphics, font, layout.bookCover(), controller, mouseX, mouseY);

		BookCoverStyle coverStyle = controller.activeCoverStyle();
		PaperStyle paperStyle = controller.activePaperStyle();
		int ribbonColor = resolveRibbonColor(controller, entry);
		if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK) {
			renderRightEdgeQuillTabs(graphics, font, layout.bookCover(), coverStyle, controller, mouseX, mouseY);
		} else {
			this.editBtnRect = new Rect(0, 0, 0, 0);
			this.toolSelRect = new Rect(0, 0, 0, 0);
			this.toolPenRect = new Rect(0, 0, 0, 0);
			this.toolArrowRect = new Rect(0, 0, 0, 0);
			this.toolUndoRect = new Rect(0, 0, 0, 0);
			this.toolEraseStrokeRect = new Rect(0, 0, 0, 0);
			this.inkSwatchHits.clear();
		}
		SlateTheme.drawPhysicalBook(graphics, layout, coverStyle, paperStyle, ribbonColor);

		if (controller.viewMode() == AlbumSessionController.ViewMode.MOMENTS) {
			renderMomentsViewerSpread(graphics, font, layout, controller, player, musicPlayer, entry, paperStyle, mouseX, mouseY);
		} else {
			CanvasBook book = controller.activeBook();
			int leftIdx = controller.leftPageIndex();
			int rightIdx = controller.rightPageIndex();

			if (leftIdx < book.pageCount()) {
				renderPageContent(graphics, font, layout.leftPage(), book.page(leftIdx), leftIdx, controller, player, musicPlayer, entry, paperStyle, true, mouseX, mouseY);
			}
			if (rightIdx < book.pageCount()) {
				renderPageContent(graphics, font, layout.rightPage(), book.page(rightIdx), rightIdx, controller, player, musicPlayer, entry, paperStyle, false, mouseX, mouseY);
			}

			// Subtle hint when a fresh Story Book spread is still empty
			if (!this.editMode && leftIdx < book.pageCount() && rightIdx < book.pageCount()
					&& book.page(leftIdx).widgets.isEmpty() && book.page(leftIdx).strokes.isEmpty()
					&& book.page(rightIdx).widgets.isEmpty() && book.page(rightIdx).strokes.isEmpty()) {
				String emptyHint = SlateTheme.ellipsize(font,
						Component.translatable("melt_tape.story.empty_hint").getString(),
						Math.max(40, layout.leftPage().width() - 24));
				SlateTheme.drawPaperText(graphics, font, emptyHint,
						layout.leftPage().x() + Math.max(8, (layout.leftPage().width() - font.width(emptyHint)) / 2),
						layout.leftPage().y() + layout.leftPage().height() / 2 - 4,
						paperStyle.textMuted(), paperStyle);
			}

			// Live stroke preview while drawing freehand or arrow
			if (this.drawingPage == leftIdx || this.drawingPage == rightIdx) {
				Rect pageRect = this.drawingPage == leftIdx ? layout.leftPage() : layout.rightPage();
				if (this.drawingTool == StrokeTool.PEN && this.activeFreehandPts.size() >= 2) {
					for (int i = 1; i < this.activeFreehandPts.size(); i++) {
						StrokePoint a = this.activeFreehandPts.get(i - 1);
						StrokePoint b = this.activeFreehandPts.get(i);
						SlateTheme.drawLine(graphics,
								BookLayoutCalculator.pageToScreenX(pageRect, a.x()),
								BookLayoutCalculator.pageToScreenY(pageRect, a.y()),
								BookLayoutCalculator.pageToScreenX(pageRect, b.x()),
								BookLayoutCalculator.pageToScreenY(pageRect, b.y()),
								2, this.activeInkColor);
					}
				} else if (this.drawStartPt != null && this.drawCurPt != null) {
					drawArrowStroke(graphics, pageRect, this.drawStartPt, this.drawCurPt, this.activeInkColor);
				}
			}
		}

		if (flipAnimator != null) {
			flipAnimator.render(graphics, layout, paperStyle);
		}

		if (this.stickerPickerOpen) {
			renderStickerPicker(graphics, font, controller, layout, player, mouseX, mouseY);
		}

		if (this.editMode && !layout.timelineRail().contains(mouseX, mouseY)) {
			String hintText = SlateTheme.ellipsize(
					font,
					Component.translatable("melt_tape.book.hint_edit").getString(),
					Math.max(40, layout.bookCover().width() - 8));
			int hx = layout.bookCover().x() + Math.max(2, (layout.bookCover().width() - font.width(hintText)) / 2);
			int hy = layout.bookCover().bottom() + 4;
			graphics.text(font, hintText, hx, hy, 0xCC94A3B8, true);
		}
	}

	private static int resolveRibbonColor(AlbumSessionController controller, ScrapbookEntryMetadata entry) {
		String activeStoryId = controller.activeStoryFilterId();
		if (activeStoryId != null && !activeStoryId.isEmpty()) {
			for (StoryCollection story : controller.stories()) {
				if (Objects.equals(story.id, activeStoryId)) {
					return story.accentHex;
				}
			}
		}
		if (entry != null && !entry.storyIds.isEmpty()) {
			String firstId = entry.storyIds.get(0);
			for (StoryCollection story : controller.stories()) {
				if (Objects.equals(story.id, firstId)) {
					return story.accentHex;
				}
			}
		}
		return 0xFFC0392B;
	}

	private enum ToolIcon {
		QUILL,
		CHECK,
		CURSOR,
		PEN,
		ARROW,
		UNDO,
		ERASER
	}

	private void renderRightEdgeQuillTabs(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect bookCover,
			BookCoverStyle coverStyle,
			AlbumSessionController controller,
			int mouseX,
			int mouseY) {
		this.inkSwatchHits.clear();
		int tx = bookCover.right() - 1;
		int ty = bookCover.y() + 14;
		int tabW = 17;
		int tabH = 19;

		this.editBtnRect = new Rect(tx, ty, tabW, tabH);
		boolean hoverEdit = this.editBtnRect.contains(mouseX, mouseY);
		int quillBg = this.editMode ? SlateTheme.ACCENT_FILL : coverStyle.coverBg();
		int quillBorder = this.editMode ? SlateTheme.ACCENT_CYAN
				: (hoverEdit ? 0xFFFFFFFF : coverStyle.trimColor());
		graphics.fill(tx + 1, ty + 2, tx + tabW + 2, ty + tabH + 2, 0x44000000);
		SlateTheme.drawCard(graphics, tx, ty, tabW, tabH, quillBg, quillBorder);
		drawPixelIcon(graphics, this.editMode ? ToolIcon.CHECK : ToolIcon.QUILL,
				tx + 4, ty + 5, this.editMode ? SlateTheme.ACCENT_CYAN : coverStyle.trimColor());

		if (this.editMode) {
			int toolW = 15;
			int toolH = 15;
			int cy = ty + tabH + 4;
			this.toolSelRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + 3;
			this.toolPenRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + 3;
			this.toolArrowRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + 3;
			this.toolUndoRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + 4;

			boolean isSel = controller.activeTool() == AlbumSessionController.Tool.SELECT;
			boolean isPen = controller.activeTool() == AlbumSessionController.Tool.PEN;
			boolean isArr = controller.activeTool() == AlbumSessionController.Tool.ARROW;

			drawEdgeToolTab(graphics, this.toolSelRect, ToolIcon.CURSOR, isSel,
					isSel ? SlateTheme.ACCENT_CYAN : 0xFFE2E8F0, coverStyle);
			drawEdgeToolTab(graphics, this.toolPenRect, ToolIcon.PEN, isPen,
					isPen ? SlateTheme.ACCENT_CYAN : 0xFFE2E8F0, coverStyle);
			drawEdgeToolTab(graphics, this.toolArrowRect, ToolIcon.ARROW, isArr,
					isArr ? SlateTheme.ACCENT_CYAN : 0xFFE2E8F0, coverStyle);
			drawEdgeToolTab(graphics, this.toolUndoRect, ToolIcon.UNDO, false,
					controller.canUndo() ? 0xFFF8FAFC : 0x6694A3B8, coverStyle);

			if (isPen || isArr) {
				for (int color : INK_PALETTE) {
					Rect sw = new Rect(tx + 2, cy, 11, 11);
					this.inkSwatchHits.add(new InkSwatchHit(sw, color));
					boolean active = this.activeInkColor == color;
					graphics.fill(sw.x(), sw.y(), sw.right(), sw.bottom(), color);
					graphics.outline(sw.x(), sw.y(), sw.width(), sw.height(), active ? 0xFFFFFFFF : 0x88000000);
					cy += 13;
				}
				this.toolEraseStrokeRect = new Rect(tx, cy + 1, toolW, 14);
				drawEdgeToolTab(graphics, this.toolEraseStrokeRect, ToolIcon.ERASER, false, 0xFFFCA5A5, coverStyle);
			} else {
				this.toolEraseStrokeRect = new Rect(0, 0, 0, 0);
			}
		} else {
			this.toolSelRect = new Rect(0, 0, 0, 0);
			this.toolPenRect = new Rect(0, 0, 0, 0);
			this.toolArrowRect = new Rect(0, 0, 0, 0);
			this.toolUndoRect = new Rect(0, 0, 0, 0);
			this.toolEraseStrokeRect = new Rect(0, 0, 0, 0);
		}
	}

	private static void drawEdgeToolTab(
			GuiGraphicsExtractor graphics,
			Rect rect,
			ToolIcon icon,
			boolean active,
			int glyphColor,
			BookCoverStyle coverStyle) {
		graphics.fill(rect.x() + 1, rect.y() + 1, rect.right() + 2, rect.bottom() + 2, 0x38000000);
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(),
				active ? SlateTheme.ACCENT_FILL : coverStyle.coverBg(),
				active ? SlateTheme.ACCENT_CYAN : coverStyle.trimColor());
		drawPixelIcon(graphics, icon, rect.x() + 3, rect.y() + 3, glyphColor);
	}

	private static void drawPixelIcon(GuiGraphicsExtractor graphics, ToolIcon icon, int x, int y, int color) {
		String[] rows = switch (icon) {
			case QUILL -> new String[] {
					".......##",
					"......###",
					".....###.",
					"....###..",
					"...###...",
					"..##.....",
					".##......",
					"##.......",
					"#........"
			};
			case CHECK -> new String[] {
					".........",
					".......#.",
					"......##.",
					".#...##..",
					".##.##...",
					"..###....",
					"...#.....",
					".........",
					"........."
			};
			case CURSOR -> new String[] {
					".#.......",
					".##......",
					".###.....",
					".####....",
					".#####...",
					".###.....",
					".#.##....",
					"....##...",
					"........."
			};
			case PEN -> new String[] {
					"......##.",
					".....###.",
					"....###..",
					"...###...",
					"..###....",
					".###.....",
					".##......",
					"##.......",
					"#........"
			};
			case ARROW -> new String[] {
					"....#####",
					"......###",
					".....####",
					"....##..#",
					"...##....",
					"..##.....",
					".##......",
					"##.......",
					"........."
			};
			case UNDO -> new String[] {
					"...#.....",
					"..##.....",
					".######..",
					"##....##.",
					".##....##",
					"..#....##",
					"......##.",
					"...####..",
					"........."
			};
			case ERASER -> new String[] {
					"....####.",
					"...######",
					"..######.",
					".######..",
					".#####...",
					".#...#...",
					".#####...",
					".........",
					"........."
			};
		};
		for (int r = 0; r < rows.length; r++) {
			String row = rows[r];
			for (int c = 0; c < row.length(); c++) {
				if (row.charAt(c) == '#') {
					graphics.fill(x + c, y + r, x + c + 1, y + r + 1, color);
				}
			}
		}
	}

	private void renderStoryBookmarks(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect bookCover,
			AlbumSessionController controller,
			int mouseX,
			int mouseY) {
		this.storyBookmarkHits.clear();
		int lx = bookCover.x() + 12;
		int maxX = bookCover.x() + bookCover.width() / 2 - 4;
		int baseY = bookCover.y() - 10;

		// Dedicated "Moments" viewer tab + Story Book tabs
		String allLabel = SlateTheme.ellipsize(font, Component.translatable("melt_tape.tab.moments"), 46);
		int allW = font.width(allLabel) + 8;
		boolean allActive = controller.viewMode() == AlbumSessionController.ViewMode.MOMENTS;
		int allY = allActive ? baseY - 2 : baseY;
		int allH = bookCover.y() - allY + 1;
		this.allStoriesTabRect = new Rect(lx, allY, allW, allH);
		graphics.fill(lx, allY, lx + allW, bookCover.y() + 1, allActive ? 0xFF334155 : 0xCC1E293B);
		graphics.outline(lx, allY, allW, allH, allActive ? 0xFFFFFFFF : 0x66CBD5E1);
		graphics.text(font, allLabel, lx + 4, allY + 2, allActive ? 0xFFFFFFFF : 0xFFCBD5E1, true);
		lx += allW + 3;

		List<StoryCollection> stories = controller.stories();
		for (int i = 0; i < Math.min(4, stories.size()); i++) {
			StoryCollection story = stories.get(i);
			int pages = controller.storyPageCount(story.id);
			String fullLabel = story.title + " · " + pages + "p";
			String label = SlateTheme.ellipsize(font, fullLabel, 64);
			int tabW = font.width(label) + 9;
			if (lx + tabW + 16 > maxX) {
				break;
			}
			boolean active = controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK
					&& Objects.equals(controller.activeStoryBookId(), story.id);
			int ry = active ? baseY - 2 : baseY;
			int tabH = bookCover.y() - ry + 1;
			Rect tabRect = new Rect(lx, ry, tabW, tabH);
			this.storyBookmarkHits.add(new BookmarkHit(tabRect, story.id));

			boolean hovered = tabRect.contains(mouseX, mouseY);
			int color = story.accentHex | 0xFF000000;
			graphics.fill(lx + 1, ry + 1, lx + tabW + 1, bookCover.y() + 1, 0x33000000);
			graphics.fill(lx, ry, lx + tabW, bookCover.y() + 1, color);
			graphics.outline(lx, ry, tabW, tabH, active ? 0xFFFFFFFF : (hovered ? 0xCCFFFFFF : 0x66FFFFFF));
			graphics.text(font, label, lx + 4, ry + 2, 0xFFFFFFFF, true);
			lx += tabW + 3;
		}

		int addW = 13;
		if (lx + addW <= maxX + 14) {
			this.newStoryTabRect = new Rect(lx, baseY + 1, addW, bookCover.y() - baseY);
			boolean hoverAdd = this.newStoryTabRect.contains(mouseX, mouseY);
			graphics.fill(lx, baseY + 1, lx + addW, bookCover.y() + 1, hoverAdd ? 0xFF334155 : 0xCC1E293B);
			graphics.outline(lx, baseY + 1, addW, bookCover.y() - baseY, hoverAdd ? 0xFFFFFFFF : 0x88CBD5E1);
			graphics.text(font, "+", lx + 4, baseY + 2, 0xFFF8FAFC, true);
		} else {
			this.newStoryTabRect = new Rect(0, 0, 0, 0);
		}
	}

	private void renderPageContent(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect pageRect,
			ScrapbookPage page,
			int pageIndex,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			PageMusicPlayer musicPlayer,
			ScrapbookEntryMetadata entry,
			PaperStyle paper,
			boolean isLeftPage,
			int mouseX,
			int mouseY) {
		graphics.enableScissor(pageRect.x(), pageRect.y(), pageRect.right(), pageRect.bottom());

		if (isLeftPage) {
			StoryCollection story = controller.activeStory().orElse(null);
			String headerTitle = story != null ? story.title : (entry != null ? entry.title : "Story");
			String header = SlateTheme.ellipsize(font, headerTitle, pageRect.width() - 30);
			this.entryTitleRect = new Rect(pageRect.x() + 6, pageRect.y() + 3, Math.max(40, font.width(header) + 6), 12);
			if (this.editMode && this.entryTitleRect.contains(mouseX, mouseY)) {
				graphics.outline(this.entryTitleRect.x(), this.entryTitleRect.y(),
						this.entryTitleRect.width(), this.entryTitleRect.height(), SlateTheme.ACCENT_CYAN);
			}
			SlateTheme.drawPaperText(graphics, font, header, pageRect.x() + 8, pageRect.y() + 5, paper.textPrimary(), paper);
			drawEditorialHeaderRule(graphics, pageRect, paper);
		} else {
			String activeTrack = controller.activeMusicTrackId();
			String track = !activeTrack.isEmpty() ? activeTrack : "Track";
			boolean playingMusic = musicPlayer != null && musicPlayer.isPlaying()
					&& Objects.equals(musicPlayer.activeTrackId(), activeTrack);
			String musicStr = SlateTheme.ellipsize(font, (playingMusic ? "♫ " : "♪ ") + track, Math.max(36, pageRect.width() / 2));
			int musicW = font.width(musicStr) + 4;
			this.musicPillRect = new Rect(pageRect.right() - musicW - 6, pageRect.y() + 3, musicW, 12);
			int musicColor = playingMusic ? 0xFF0284C7
					: (this.musicPillRect.contains(mouseX, mouseY) ? paper.textPrimary() : paper.textMuted());
			SlateTheme.drawPaperText(graphics, font, musicStr, this.musicPillRect.x() + 2, pageRect.y() + 5, musicColor, paper);

			StoryCollection story = controller.activeStory().orElse(null);
			String sub = story != null ? (controller.storyEntryCount(story.id) + " moments") : "";
			String leftMeta = SlateTheme.ellipsize(font, sub, Math.max(24, pageRect.width() - musicW - 20));
			SlateTheme.drawPaperText(graphics, font, leftMeta, pageRect.x() + 8, pageRect.y() + 5, paper.textMuted(), paper);
			drawEditorialHeaderRule(graphics, pageRect, paper);
		}

		// Render widgets
		for (CanvasWidget widget : page.widgets) {
			Rect box = widgetScreenRect(pageRect, widget);
			renderWidget(graphics, font, box, pageIndex, widget, controller, player, entry, paper, mouseX, mouseY);
		}

		// Render drawn strokes (freehand pen & arrows)
		for (DrawStroke stroke : page.strokes) {
			List<StrokePoint> pts = stroke.points;
			for (int i = 1; i < pts.size(); i++) {
				StrokePoint a = pts.get(i - 1);
				StrokePoint b = pts.get(i);
				if (stroke.tool == StrokeTool.ARROW && i == pts.size() - 1) {
					drawArrowStroke(graphics, pageRect, a, b, stroke.argbColor);
				} else {
					int x0 = BookLayoutCalculator.pageToScreenX(pageRect, a.x());
					int y0 = BookLayoutCalculator.pageToScreenY(pageRect, a.y());
					int x1 = BookLayoutCalculator.pageToScreenX(pageRect, b.x());
					int y1 = BookLayoutCalculator.pageToScreenY(pageRect, b.y());
					SlateTheme.drawLine(graphics, x0, y0, x1, y1, Math.max(1, Math.round(stroke.thickness)), stroke.argbColor);
				}
			}
		}

		// Corner Player Skin Micro-Badge on left page (shifted right of prev-spread curl when spreadIndex > 0)
		if (isLeftPage) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null) {
				int bx = controller.spreadIndex() > 0 ? pageRect.x() + 20 : pageRect.x() + 7;
				int by = pageRect.bottom() - 16;
				PlayerFaceExtractor.extractRenderState(graphics, mc.player.getSkin(), bx, by, 10);
				String name = SlateTheme.ellipsize(font, mc.player.getName().getString(), Math.max(20, pageRect.width() - (bx - pageRect.x()) - 42));
				SlateTheme.drawPaperText(graphics, font, name, bx + 13, by + 1, paper.textMuted(), paper);
			}
		}

		// Page number & interactive curled page corners
		String pageNum = "— " + (page.pageIndex + 1) + " —";
		if (isLeftPage) {
			SlateTheme.drawPaperText(
					graphics, font, pageNum,
					pageRect.right() - font.width(pageNum) - 8,
					pageRect.bottom() - 12,
					paper.textMuted(), paper);
			if (controller.spreadIndex() > 0) {
				this.prevCurlRect = new Rect(pageRect.x(), pageRect.bottom() - 16, 16, 16);
				drawPageCornerCurl(graphics, font, this.prevCurlRect, true, "◀",
						this.prevCurlRect.contains(mouseX, mouseY), paper);
			}
		} else {
			SlateTheme.drawPaperText(
					graphics, font, pageNum,
					pageRect.x() + 8,
					pageRect.bottom() - 12,
					paper.textMuted(), paper);
			boolean hasNext = controller.spreadIndex() + 1 < controller.activeBook().spreadCount();
			this.nextCurlRect = new Rect(pageRect.right() - 16, pageRect.bottom() - 16, 16, 16);
			drawPageCornerCurl(graphics, font, this.nextCurlRect, false, hasNext ? "▶" : "+",
					this.nextCurlRect.contains(mouseX, mouseY), paper);
		}

		graphics.disableScissor();

		// Draw selection handles OUTSIDE scissor so the top rotate knob never clips
		if (this.editMode && !controller.selectedWidgetId().isEmpty()) {
			for (CanvasWidget widget : page.widgets) {
				if (Objects.equals(widget.id, controller.selectedWidgetId())) {
					Rect box = widgetScreenRect(pageRect, widget);
					boolean rotating = this.activeHandle == HandleHit.ROTATE
							&& Objects.equals(this.activeDragWidgetId, widget.id);
					WidgetHandleRenderer.renderSelectionHandles(graphics, font, box, widget.rotationDeg, rotating);
					break;
				}
			}
		}
	}

	private static void drawPageCornerCurl(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect rect,
			boolean bottomLeft,
			String glyph,
			boolean hovered,
			PaperStyle paper) {
		int foldBg = hovered ? SlateTheme.ACCENT_FILL : paper.edge1();
		int foldShade = SlateTheme.withAlpha(paper.borderColor(), hovered ? 0xCC : 0x88);
		for (int step = 0; step < 14; step++) {
			int len = 14 - step;
			if (bottomLeft) {
				graphics.fill(rect.x(), rect.y() + 2 + step, rect.x() + len, rect.y() + 3 + step, foldBg);
			} else {
				graphics.fill(rect.right() - len, rect.y() + 2 + step, rect.right(), rect.y() + 3 + step, foldBg);
			}
		}
		graphics.outline(rect.x(), rect.y(), rect.width(), rect.height(), foldShade);
		int textColor = hovered ? SlateTheme.ACCENT_CYAN : paper.textMuted();
		SlateTheme.drawPaperText(graphics, font, glyph, rect.x() + 5, rect.y() + 4, textColor, paper);
	}

	private static void drawEditorialHeaderRule(GuiGraphicsExtractor graphics, Rect pageRect, PaperStyle paper) {
		int ruleY = pageRect.y() + 16;
		int ruleColor = SlateTheme.withAlpha(paper.borderColor(), 0x88);
		int leftX = pageRect.x() + 8;
		int rightX = pageRect.right() - 8;
		if (rightX - leftX > 20) {
			int midX = (leftX + rightX) / 2;
			graphics.fill(leftX, ruleY, midX - 4, ruleY + 1, ruleColor);
			graphics.fill(midX + 4, ruleY, rightX, ruleY + 1, ruleColor);
			graphics.fill(midX - 1, ruleY - 1, midX + 2, ruleY + 2, ruleColor);
		}
	}

	private void renderWidget(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect box,
			int pageIndex,
			CanvasWidget widget,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			ScrapbookEntryMetadata entry,
			PaperStyle paper,
			int mouseX,
			int mouseY) {
		boolean rotated = Math.abs(widget.rotationDeg) > 0.01f;
		if (rotated) {
			float cx = box.x() + box.width() / 2.0f;
			float cy = box.y() + box.height() / 2.0f;
			graphics.pose().pushMatrix();
			graphics.pose().rotateAbout((float) Math.toRadians(widget.rotationDeg), cx, cy);
		}
		try {
			boolean imageSticker = "sticker".equals(widget.typeId)
					&& !widget.properties.getOrDefault("assetId", "").isBlank();
			if (!imageSticker) {
				boolean collapsedPip = "pip_note".equals(widget.typeId)
						&& "true".equalsIgnoreCase(widget.properties.get("collapsed"));
				int shadowH = collapsedPip ? 16 : box.height();
				graphics.fill(box.x() + 2, box.y() + 2, box.right() + 2, box.y() + shadowH + 2, 0x2E000000);
				graphics.fill(box.x() + 3, box.y() + 3, box.right() + 3, box.y() + shadowH + 3, 0x16000000);
			}

			switch (widget.typeId) {
				case "photo", "clip" -> renderMediaWidget(graphics, font, box, pageIndex, widget, controller, player, entry, paper);
				case "item_chip" -> renderItemChipWidget(graphics, font, box, widget, paper, mouseX, mouseY);
				case "pip_note" -> renderPipNoteWidget(graphics, font, box, widget, paper);
				case "sticker" -> renderStickerWidget(graphics, font, box, widget, controller, player);
				default -> renderTextWidget(graphics, font, box, widget, paper);
			}
		} finally {
			if (rotated) {
				graphics.pose().popMatrix();
			}
		}
	}

	private void renderMediaWidget(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect box,
			int pageIndex,
			CanvasWidget widget,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			ScrapbookEntryMetadata entry,
			PaperStyle paper) {
		String frame = widget.frameId == null || widget.frameId.isBlank() ? "polaroid" : widget.frameId;
		int pad = "clean".equals(frame) ? 0 : 4;
		int bottomPad = "polaroid".equals(frame) ? 13 : pad;

		if (!"clean".equals(frame)) {
			SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), paper.cardBg(), paper.borderColor());
		}

		int imgX = box.x() + pad;
		int imgY = box.y() + pad;
		int imgW = Math.max(8, box.width() - pad * 2);
		int imgH = Math.max(8, box.height() - pad - bottomPad);

		if (!"clean".equals(frame)) {
			graphics.outline(imgX - 1, imgY - 1, imgW + 2, imgH + 2, SlateTheme.withAlpha(paper.borderColor(), 0x77));
		}

		ScrapbookEntryMetadata widgetEntry = findWidgetEntry(controller, widget, entry);
		String mediaKey = SbClipTexturePlayer.mediaKey(widgetEntry, widget);
		String contextKey = controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK
				? "story:" + controller.activeStoryBookId()
				: (widgetEntry != null ? widgetEntry.id : "");
		Identifier texId = player.textureIdFor(controller.library(), contextKey, widgetEntry, widget);
		graphics.fill(imgX, imgY, imgX + imgW, imgY + imgH, 0xFF0B111E);
		if (texId != null) {
			int srcW = player.mediaWidth(mediaKey) > 0 ? player.mediaWidth(mediaKey)
					: (widgetEntry != null && widgetEntry.width > 0 ? widgetEntry.width : 16);
			int srcH = player.mediaHeight(mediaKey) > 0 ? player.mediaHeight(mediaKey)
					: (widgetEntry != null && widgetEntry.height > 0 ? widgetEntry.height : 9);
			Rect fit = fitAspect(imgX, imgY, imgW, imgH, srcW, srcH);
			graphics.blit(RenderPipelines.GUI_TEXTURED, texId, fit.x(), fit.y(), 0.0f, 0.0f, fit.width(), fit.height(), fit.width(), fit.height());
		} else {
			SlateTheme.drawCenteredText(graphics, font, "No Media", imgX + imgW / 2, imgY + imgH / 2 - 4, SlateTheme.TEXT_MUTED);
		}

		boolean isClip = "clip".equals(widget.typeId)
				|| (widget.properties.getOrDefault("entryId", "").isEmpty() && entry != null && entry.kind == EntryKind.CLIP && !widget.properties.getOrDefault("media", "").endsWith(".png"));
		if (isClip) {
			drawClipFilmstripOverlay(graphics, font, imgX, imgY, imgW, imgH, box, widget.rotationDeg, player, mediaKey);
		}

		if ("polaroid".equals(frame)) {
			int tapeW = Math.min(30, box.width() / 3);
			drawWashiTape(graphics, box.x() + box.width() / 2 - tapeW / 2, box.y() - 3, tapeW, 6, 0xCCF59E0B);
			if (box.height() > 28) {
				String rawCap = resolveMediaCaption(widget, entry);
				String shown = rawCap.isEmpty() && this.editMode ? "..." : rawCap;
				if (!shown.isEmpty()) {
					String cap = SlateTheme.ellipsize(font, shown, box.width() - 10);
					SlateTheme.drawPaperText(graphics, font, cap, box.x() + 5, box.bottom() - 10, paper.textMuted(), paper);
				}
				this.captionHits.add(new CaptionHit(
						new Rect(box.x() + 4, box.bottom() - 12, box.width() - 8, 11), pageIndex, widget));
			}
		} else if ("tape".equals(frame)) {
			int cornerW = Math.min(20, Math.max(10, box.width() / 5));
			drawWashiTape(graphics, box.x() - 2, box.y() - 2, cornerW, 5, 0xCC38BDF8);
			drawWashiTape(graphics, box.right() - cornerW + 2, box.bottom() - 3, cornerW, 5, 0xCC38BDF8);
		} else if ("corners".equals(frame)) {
			int cornerColor = paper.isLight() ? 0xFF3E2723 : 0xFFD4AF37;
			drawPhotoCornerMount(graphics, imgX - 1, imgY - 1, true, true, cornerColor);
			drawPhotoCornerMount(graphics, imgX + imgW + 1, imgY - 1, false, true, cornerColor);
			drawPhotoCornerMount(graphics, imgX - 1, imgY + imgH + 1, true, false, cornerColor);
			drawPhotoCornerMount(graphics, imgX + imgW + 1, imgY + imgH + 1, false, false, cornerColor);
		} else if (frame.startsWith("custom:")) {
			String frameId = frame.substring("custom:".length());
			if (CustomAssetCatalog.isSafeAssetId(frameId)) {
				Path customPath = controller.library().framesDir().resolve(frameId + ".png");
				Identifier customTex = player.customAssetTextureId(customPath);
				if (customTex != null) {
					graphics.blit(RenderPipelines.GUI_TEXTURED, customTex,
							box.x(), box.y(), 0.0f, 0.0f, box.width(), box.height(), box.width(), box.height());
				}
			}
		}
	}

	private static ScrapbookEntryMetadata findWidgetEntry(
			AlbumSessionController controller,
			CanvasWidget widget,
			ScrapbookEntryMetadata fallback) {
		if (widget != null && widget.properties != null) {
			String eid = widget.properties.getOrDefault("entryId", "");
			if (!eid.isBlank()) {
				for (ScrapbookEntryMetadata e : controller.allEntries()) {
					if (Objects.equals(e.id, eid)) {
						return e;
					}
				}
			}
		}
		return fallback;
	}

	private static String resolveMediaCaption(CanvasWidget widget, ScrapbookEntryMetadata entry) {
		if (widget.properties != null && widget.properties.containsKey("caption")) {
			return widget.properties.get("caption");
		}
		if (entry != null && entry.biome != null) {
			return entry.biome.replace("minecraft:", "");
		}
		return "";
	}

	private static void drawWashiTape(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int argb) {
		graphics.fill(x + 1, y + 1, x + w + 1, y + h + 1, 0x22000000);
		graphics.fill(x, y, x + w, y + h, argb);
		graphics.fill(x + 1, y + 1, x + w - 1, y + 2, 0x38FFFFFF);
	}

	private static void drawPhotoCornerMount(
			GuiGraphicsExtractor graphics, int cx, int cy, boolean left, boolean top, int color) {
		int arm = 7;
		int thick = 2;
		int hx0 = left ? cx : cx - arm;
		int hx1 = left ? cx + arm : cx;
		int hy0 = top ? cy : cy - thick;
		int hy1 = top ? cy + thick : cy;
		graphics.fill(hx0, hy0, hx1, hy1, color);

		int vx0 = left ? cx : cx - thick;
		int vx1 = left ? cx + thick : cx;
		int vy0 = top ? cy : cy - arm;
		int vy1 = top ? cy + arm : cy;
		graphics.fill(vx0, vy0, vx1, vy1, color);
	}

	private void drawClipFilmstripOverlay(
			GuiGraphicsExtractor graphics,
			Font font,
			int imgX,
			int imgY,
			int imgW,
			int imgH,
			Rect box,
			float rotationDeg,
			SbClipTexturePlayer player,
			String mediaKey) {
		int ctrlY = imgY + imgH - 14;
		graphics.fill(imgX, ctrlY, imgX + imgW, imgY + imgH, 0xC2090D16);
		for (int sx = imgX + 3; sx < imgX + imgW - 3; sx += 7) {
			graphics.fill(sx, ctrlY + 1, sx + 3, ctrlY + 2, 0x66CBD5E1);
		}

		Rect playRect = new Rect(imgX + 2, ctrlY + 3, 14, 10);
		graphics.fill(playRect.x(), playRect.y(), playRect.right(), playRect.bottom(), SlateTheme.ACCENT_CYAN);
		graphics.text(font, player.isPlaying(mediaKey) ? "||" : ">",
				playRect.x() + 4, playRect.y() + 1, 0xFF0F172A, false);

		long totalDur = player.totalDurationMs(mediaKey);
		long head = player.playheadMs(mediaKey);
		String timeLabel = formatClipTime(totalDur > 0 && player.isPlaying(mediaKey) ? head : totalDur);
		int timeW = font.width(timeLabel) + 4;
		graphics.text(font, timeLabel, imgX + imgW - timeW + 1, ctrlY + 4, 0xFFE2E8F0, false);

		int barX = playRect.right() + 4;
		int barW = Math.max(10, imgX + imgW - barX - timeW - 4);
		Rect scrubRect = new Rect(barX, ctrlY + 5, barW, 5);
		graphics.fill(barX, ctrlY + 6, barX + barW, ctrlY + 9, 0x55FFFFFF);
		double frac = totalDur > 0 ? (double) head / totalDur : 0.0;
		int fillW = Math.max(0, Math.min(barW, (int) Math.round(barW * frac)));
		graphics.fill(barX, ctrlY + 6, barX + fillW, ctrlY + 9, SlateTheme.ACCENT_CYAN);

		if (!mediaKey.isEmpty()) {
			this.clipControlHits.add(new ClipControlHit(playRect, scrubRect, box, rotationDeg, mediaKey));
		}
	}

	private static String formatClipTime(long durationMs) {
		long totalSec = Math.max(0L, durationMs / 1000L);
		return (totalSec / 60L) + ":" + String.format("%02d", totalSec % 60L);
	}

	private void renderItemChipWidget(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			PaperStyle paper,
			int mouseX,
			int mouseY) {
		SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), paper.cardBg(), paper.borderColor());
		graphics.fill(box.x() + 1, box.y() + 1, box.x() + 3, box.bottom() - 1, SlateTheme.ACCENT_CYAN);
		graphics.outline(box.right() - 6, box.y() + 3, 3, 3, paper.borderColor());

		String itemId = widget.properties.getOrDefault("itemId", "minecraft:netherite_sword");
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.tryParse(itemId));
		if (item == Items.AIR) {
			item = Items.NETHERITE_SWORD;
		}
		ItemStack iconStack = new ItemStack(item);
		graphics.item(iconStack, box.x() + 5, box.y() + Math.max(2, (box.height() - 16) / 2));

		String label = widget.properties.getOrDefault("itemName", iconStack.getHoverName().getString());
		int textX = box.x() + 24;
		SlateTheme.drawPaperText(
				graphics, font,
				SlateTheme.ellipsize(font, label, Math.max(12, box.right() - textX - 9)),
				textX, box.y() + Math.max(2, (box.height() - font.lineHeight) / 2),
				paper.textPrimary(), paper);

		if (!this.editMode
				&& WidgetHandleRenderer.hitTest(box, widget.rotationDeg, mouseX, mouseY, false) != HandleHit.NONE) {
			String rawLines = widget.properties.getOrDefault("tooltipLines", label);
			List<Component> tip = new ArrayList<>();
			for (String line : rawLines.split("\n")) {
				if (!line.isBlank()) {
					tip.add(Component.literal(line));
				}
			}
			if (!tip.isEmpty()) {
				graphics.setComponentTooltipForNextFrame(font, tip, mouseX, mouseY);
			}
		}
	}

	private void renderPipNoteWidget(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			PaperStyle paper) {
		boolean collapsed = "true".equalsIgnoreCase(widget.properties.get("collapsed"));
		String kind = widget.properties.getOrDefault("kind", "book");
		boolean isSign = "sign".equals(kind);
		int bg = isSign ? paper.pipSignBg() : paper.pipBookBg();
		int accent = isSign ? (paper.isLight() ? 0xFF78350F : 0xFFD97706) : (paper.isLight() ? 0xFF92400E : 0xFFFBBF24);
		int drawH = collapsed ? 16 : box.height();

		SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), drawH, bg, accent);

		if (isSign) {
			for (int gy = box.y() + 4; gy < box.y() + drawH - 3; gy += 6) {
				graphics.fill(box.x() + 2, gy, box.right() - 2, gy + 1, 0x14000000);
			}
			int nail = 0xFF475569;
			graphics.fill(box.x() + 2, box.y() + 2, box.x() + 4, box.y() + 4, nail);
			graphics.fill(box.right() - 4, box.y() + 2, box.right() - 2, box.y() + 4, nail);
			if (!collapsed && drawH > 20) {
				graphics.fill(box.x() + 2, box.y() + drawH - 4, box.x() + 4, box.y() + drawH - 2, nail);
				graphics.fill(box.right() - 4, box.y() + drawH - 4, box.right() - 2, box.y() + drawH - 2, nail);
			}
		} else {
			graphics.fill(box.x() + 4, box.y() + 14, box.right() - 4, box.y() + 15, SlateTheme.withAlpha(accent, 0x55));
			if (!collapsed && drawH > 22) {
				graphics.fill(box.right() - 6, box.y() + drawH - 6, box.right() - 1, box.y() + drawH - 1,
						SlateTheme.withAlpha(accent, 0x44));
			}
		}

		String title = (isSign ? "🪧 " : "📖 ") + widget.properties.getOrDefault("title", "Note");
		String btn = collapsed ? "[+]" : "[-]";
		int btnW = font.width(btn);
		SlateTheme.drawPaperText(graphics, font,
				SlateTheme.ellipsize(font, title, Math.max(16, box.width() - btnW - 14)),
				box.x() + 6, box.y() + 4, accent, paper);
		SlateTheme.drawPaperText(graphics, font, btn, box.right() - btnW - 6, box.y() + 4, paper.textPrimary(), paper);

		if (!collapsed && drawH > 24) {
			String body = widget.properties.getOrDefault("text", "");
			List<FormattedCharSequence> lines = font.split(Component.literal(body), Math.max(20, box.width() - 12));
			int textY = box.y() + 17;
			boolean shadow = !paper.isLight();
			for (FormattedCharSequence line : lines) {
				if (textY + font.lineHeight > box.y() + drawH - 3) {
					break;
				}
				graphics.text(font, line, box.x() + 6, textY, paper.textPrimary(), shadow);
				textY += font.lineHeight + 1;
			}
		}
	}

	private void renderStickerWidget(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			AlbumSessionController controller,
			SbClipTexturePlayer player) {
		String assetId = widget.properties.getOrDefault("assetId", "");
		if (!assetId.isBlank()) {
			Identifier stickerTex = this.stickerCatalog.resolveTextureByAssetId(
					controller.library().rootDir(), assetId, player);
			if (stickerTex != null) {
				graphics.blit(RenderPipelines.GUI_TEXTURED, stickerTex,
						box.x(), box.y(), 0.0f, 0.0f, box.width(), box.height(), box.width(), box.height());
				return;
			}
		}

		int stampBg = parseHexColor(widget.properties.get("bgHex"), 0xE67C2D12);
		int stampBorder = parseHexColor(widget.properties.get("borderHex"), 0xFFF59E0B);
		SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), stampBg, stampBorder);
		if (box.width() > 8 && box.height() > 8) {
			graphics.outline(box.x() + 2, box.y() + 2, box.width() - 4, box.height() - 4,
					SlateTheme.withAlpha(stampBorder, 0x88));
		}
		String text = widget.properties.getOrDefault("text", "★ GG!");
		String ellipsized = SlateTheme.ellipsize(font, text, box.width() - 10);
		graphics.text(font,
				ellipsized,
				box.x() + (box.width() - font.width(ellipsized)) / 2,
				box.y() + (box.height() - font.lineHeight) / 2,
				0xFFFEF3C7, true);
	}

	private static int parseHexColor(String raw, int fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		try {
			return (int) Long.parseLong(raw.trim().replace("#", ""), 16);
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}

	private void renderTextWidget(GuiGraphicsExtractor graphics, Font font, Rect box, CanvasWidget widget, PaperStyle paper) {
		SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), paper.cardBg(), paper.borderColor());
		String text = widget.properties.getOrDefault("text", "Note");
		List<FormattedCharSequence> lines = font.split(Component.literal(text), Math.max(16, box.width() - 8));
		int textY = box.y() + 4;
		boolean shadow = !paper.isLight();
		for (FormattedCharSequence line : lines) {
			if (textY + font.lineHeight > box.bottom() - 2) {
				break;
			}
			graphics.text(font, line, box.x() + 4, textY, paper.textPrimary(), shadow);
			textY += font.lineHeight + 1;
		}
	}

	private void renderStickerPicker(
			GuiGraphicsExtractor graphics,
			Font font,
			AlbumSessionController controller,
			DraftCLayout layout,
			SbClipTexturePlayer player,
			int mouseX,
			int mouseY) {
		this.stickerChoiceHits.clear();
		this.stickerPackTabHits.clear();

		List<StickerPack> allPacks = this.stickerCatalog.packs(controller.library().rootDir());
		boolean activeExists = "stamps".equals(this.activeStickerPackId);
		StickerPack selectedPack = null;
		for (StickerPack pack : allPacks) {
			if (pack.id().equals(this.activeStickerPackId)) {
				selectedPack = pack;
				activeExists = true;
				break;
			}
		}
		if (!activeExists) {
			this.activeStickerPackId = "stamps";
			this.stickerPickerScrollRow = 0;
		}

		int pad = 6;
		int w = 216;
		int tabGap = 4;
		int tabH = 14;
		int tabsStartY = 19;

		// Pre-measure wrapped pack tabs to compute dynamic picker height
		record TabEntry(String id, String label, int width) {}
		List<TabEntry> tabs = new ArrayList<>();
		String stampsLbl = Component.translatable("melt_tape.sticker.pack.stamps").getString();
		tabs.add(new TabEntry("stamps", stampsLbl, Math.min(72, Math.max(36, font.width(stampsLbl) + 10))));
		for (StickerPack pack : allPacks) {
			String lbl = "custom".equals(pack.id())
					? Component.translatable("melt_tape.sticker.pack.custom").getString()
					: pack.displayName();
			String ell = SlateTheme.ellipsize(font, lbl, 64);
			tabs.add(new TabEntry(pack.id(), ell, Math.min(74, Math.max(36, font.width(ell) + 10))));
		}

		int tabRows = 1;
		int probeX = pad;
		for (TabEntry t : tabs) {
			if (probeX > pad && probeX + t.width() > w - pad) {
				tabRows++;
				probeX = pad;
			}
			probeX += t.width() + tabGap;
		}
		int tabsBlockH = tabRows * (tabH + 3);
		int contentBodyH = selectedPack == null
				? 4 * (18 + 4) + (allPacks.isEmpty() ? 14 : 0)
				: 2 * 48 + 6;
		int h = tabsStartY + tabsBlockH + 4 + contentBodyH + pad;

		int sx = Math.max(8, Math.min(layout.outerPanel().right() - w - 8, this.stickerPickerRect.x()));
		int sy = Math.max(8, Math.min(layout.outerPanel().bottom() - h - 8, this.stickerPickerRect.y()));
		this.stickerPickerRect = new Rect(sx, sy, w, h);

		graphics.fill(sx + 2, sy + 2, sx + w + 2, sy + h + 2, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, sx, sy, w, h, SlateTheme.SURFACE_BG, SlateTheme.ACCENT_CYAN);

		// Header: title + Open Stickers Folder + Reload Sticker Packs icons
		this.stickerOpenFolderRect = new Rect(sx + w - 37, sy + 3, 14, 12);
		this.stickerRefreshRect = new Rect(sx + w - 20, sy + 3, 14, 12);
		String headerTitle = Component.translatable("melt_tape.menu.insert_sticker").getString();
		if (this.stickerOpenFolderRect.contains(mouseX, mouseY)) {
			headerTitle = Component.translatable("melt_tape.sticker.open_folder").getString();
		} else if (this.stickerRefreshRect.contains(mouseX, mouseY)) {
			headerTitle = Component.translatable("melt_tape.sticker.refresh").getString();
		}
		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, headerTitle, w - 48),
				sx + pad, sy + 5, SlateTheme.TEXT_MUTED);

		SlateTheme.drawCard(graphics,
				this.stickerOpenFolderRect.x(), this.stickerOpenFolderRect.y(),
				this.stickerOpenFolderRect.width(), this.stickerOpenFolderRect.height(),
				SlateTheme.INPUT_BG,
				this.stickerOpenFolderRect.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		graphics.text(font, "📁", this.stickerOpenFolderRect.x() + 3, this.stickerOpenFolderRect.y() + 2,
				SlateTheme.TEXT_PRIMARY, SlateTheme.TEXT_SHADOW);

		SlateTheme.drawCard(graphics,
				this.stickerRefreshRect.x(), this.stickerRefreshRect.y(),
				this.stickerRefreshRect.width(), this.stickerRefreshRect.height(),
				SlateTheme.INPUT_BG,
				this.stickerRefreshRect.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		graphics.text(font, "↻", this.stickerRefreshRect.x() + 4, this.stickerRefreshRect.y() + 2,
				SlateTheme.TEXT_PRIMARY, SlateTheme.TEXT_SHADOW);

		// Render pack tabs
		int tx = sx + pad;
		int ty = sy + tabsStartY;
		for (TabEntry t : tabs) {
			if (tx > sx + pad && tx + t.width() > sx + w - pad) {
				tx = sx + pad;
				ty += tabH + 3;
			}
			Rect tabRect = new Rect(tx, ty, t.width(), tabH);
			boolean active = t.id().equals(this.activeStickerPackId);
			boolean hover = tabRect.contains(mouseX, mouseY);
			SlateTheme.drawCard(graphics, tabRect.x(), tabRect.y(), tabRect.width(), tabRect.height(),
					active ? SlateTheme.SURFACE_ACTIVE : SlateTheme.INPUT_BG,
					active || hover ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
			String ell = SlateTheme.ellipsize(font, t.label(), tabRect.width() - 6);
			graphics.text(font, ell,
					tabRect.x() + (tabRect.width() - font.width(ell)) / 2,
					tabRect.y() + 3,
					active ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY,
					SlateTheme.TEXT_SHADOW);
			this.stickerPackTabHits.add(new PackTabHit(tabRect, t.id()));
			tx += t.width() + tabGap;
		}

		int contentY = sy + tabsStartY + tabsBlockH + 4;
		if (selectedPack == null) {
			this.stickerPickerMaxScroll = 0;
			this.stickerPickerScrollRow = 0;
			int cols = 2;
			int cellW = (w - pad * 2 - 4) / cols;
			int cellH = 18;
			int idx = 0;
			for (BuiltinSticker bs : BUILTIN_STICKERS) {
				int r = idx / cols;
				int c = idx % cols;
				int cx = sx + pad + c * (cellW + 4);
				int cy = contentY + r * (cellH + 4);
				Rect cell = new Rect(cx, cy, cellW, cellH);
				boolean hover = cell.contains(mouseX, mouseY);
				SlateTheme.drawCard(graphics, cx, cy, cellW, cellH, bs.bgHex(), hover ? 0xFFFFFFFF : bs.borderHex());
				String lbl = SlateTheme.ellipsize(font, bs.text(), cellW - 8);
				graphics.text(font, lbl, cx + (cellW - font.width(lbl)) / 2, cy + 5, 0xFFFEF3C7, true);
				this.stickerChoiceHits.add(new StickerChoiceHit(cell, bs.text(), bs.bgHex(), bs.borderHex(), ""));
				idx++;
			}
			if (allPacks.isEmpty()) {
				String hint = SlateTheme.ellipsize(font,
						Component.translatable("melt_tape.sticker.empty_pack").getString(), w - pad * 2);
				graphics.text(font, hint, sx + pad, contentY + 4 * (cellH + 4) + 2, SlateTheme.TEXT_MUTED, SlateTheme.TEXT_SHADOW);
			}
		} else {
			List<StickerAsset> stickers = selectedPack.stickers();
			int cols = 3;
			int gap = 5;
			int cellW = (w - pad * 2 - gap * (cols - 1) - 6) / cols;
			int cellH = 48;
			int visibleRows = 2;
			int totalRows = (stickers.size() + cols - 1) / cols;
			this.stickerPickerMaxScroll = Math.max(0, totalRows - visibleRows);
			this.stickerPickerScrollRow = Math.max(0, Math.min(this.stickerPickerMaxScroll, this.stickerPickerScrollRow));

			int startIdx = this.stickerPickerScrollRow * cols;
			int endIdx = Math.min(stickers.size(), startIdx + visibleRows * cols);
			for (int i = startIdx; i < endIdx; i++) {
				int rel = i - startIdx;
				int r = rel / cols;
				int c = rel % cols;
				int cx = sx + pad + c * (cellW + gap);
				int cy = contentY + r * (cellH + 4);
				Rect cell = new Rect(cx, cy, cellW, cellH);
				boolean hover = cell.contains(mouseX, mouseY);
				SlateTheme.drawCard(graphics, cx, cy, cellW, cellH,
						SlateTheme.INPUT_BG, hover ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);

				StickerAsset asset = stickers.get(i);
				Identifier previewTex = player.customAssetTextureId(asset);
				if (previewTex != null) {
					graphics.blit(RenderPipelines.GUI_TEXTURED, previewTex,
							cx + (cellW - 30) / 2, cy + 3, 0.0f, 0.0f, 30, 30, 30, 30);
				} else {
					graphics.text(font, "...", cx + (cellW - font.width("...")) / 2, cy + 14,
							SlateTheme.TEXT_MUTED, SlateTheme.TEXT_SHADOW);
				}
				String lbl = SlateTheme.ellipsize(font, asset.displayName(), cellW - 6);
				graphics.text(font, lbl,
						cx + (cellW - font.width(lbl)) / 2,
						cy + 36,
						SlateTheme.TEXT_PRIMARY, SlateTheme.TEXT_SHADOW);
				this.stickerChoiceHits.add(new StickerChoiceHit(cell, asset.displayName(), 0, 0, asset.assetId()));
			}

			if (this.stickerPickerMaxScroll > 0) {
				int trackX = sx + w - 6;
				int trackY = contentY;
				int trackH = visibleRows * cellH + 4;
				graphics.fill(trackX, trackY, trackX + 2, trackY + trackH, SlateTheme.BORDER_SUBTLE);
				int thumbH = Math.max(16, trackH * visibleRows / Math.max(1, totalRows));
				int thumbY = trackY + (int) ((trackH - thumbH) * (this.stickerPickerScrollRow / (double) this.stickerPickerMaxScroll));
				graphics.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, SlateTheme.ACCENT_CYAN);
			}
		}
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
		if (!this.stickerPickerOpen || !this.stickerPickerRect.contains((int) mouseX, (int) mouseY)) {
			return false;
		}
		if (this.stickerPickerMaxScroll > 0 && verticalAmount != 0.0) {
			int delta = verticalAmount < 0 ? 1 : -1;
			this.stickerPickerScrollRow = Math.max(0, Math.min(this.stickerPickerMaxScroll, this.stickerPickerScrollRow + delta));
		}
		return true;
	}

	public boolean mouseClicked(
			double mouseX,
			double mouseY,
			int button,
			boolean doubleClick,
			Screen owner,
			DraftCLayout layout,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			PageMusicPlayer musicPlayer,
			PageFlipAnimator flipAnimator,
			InlineTextEditor inlineEditor,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		if (this.stickerPickerOpen) {
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				if (this.stickerOpenFolderRect.contains(mouseX, mouseY)) {
					try {
						Path dir = controller.library().stickersDir();
						Files.createDirectories(dir);
						Blaze3D.openPath(dir);
					} catch (IOException ex) {
						LOGGER.warn("Failed to open stickers folder", ex);
					}
					return true;
				}
				if (this.stickerRefreshRect.contains(mouseX, mouseY)) {
					player.clearCustomAssetCache();
					this.stickerCatalog.refresh(controller.library().rootDir());
					this.stickerPickerScrollRow = 0;
					return true;
				}
				for (PackTabHit tab : this.stickerPackTabHits) {
					if (tab.rect().contains(mouseX, mouseY)) {
						this.activeStickerPackId = tab.packId();
						this.stickerPickerScrollRow = 0;
						return true;
					}
				}
				for (StickerChoiceHit hit : this.stickerChoiceHits) {
					if (hit.rect().contains(mouseX, mouseY)) {
						Map<String, String> props = hit.assetId().isEmpty()
								? Map.of(
										"text", hit.text(),
										"bgHex", Integer.toHexString(hit.bgHex()),
										"borderHex", Integer.toHexString(hit.borderHex()))
								: Map.of("assetId", hit.assetId(), "text", hit.text());
						double w = hit.assetId().isEmpty() ? 0.28 : 0.24;
						double h = hit.assetId().isEmpty() ? 0.14 : 0.22;
						controller.addWidget(this.stickerTargetPage, new CanvasWidget(
								controller.nextWidgetId("sticker"), "sticker",
								this.stickerTargetNx, this.stickerTargetNy, w, h, 3.0f, 5, "", props));
						JournalSounds.playPlaceWidget();
						this.stickerPickerOpen = false;
						return true;
					}
				}
				if (this.stickerPickerRect.contains(mouseX, mouseY)) {
					return true;
				}
			}
			this.stickerPickerOpen = false;
			return true;
		}

		// Music pill: left-click cycles & plays; right-click toggles play/stop
		if (this.musicPillRect.contains(mouseX, mouseY)) {
			String cur = controller.activeMusicTrackId();
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				int nextIdx = (VANILLA_TRACKS.indexOf(cur) + 1) % VANILLA_TRACKS.size();
				String nextTrack = VANILLA_TRACKS.get(nextIdx);
				controller.setSelectedMusicTrack(nextTrack);
				if (musicPlayer != null) {
					if (nextTrack.isEmpty()) {
						musicPlayer.stop();
					} else {
						musicPlayer.playTrack(nextTrack);
					}
				}
				return true;
			}
			if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
				if (musicPlayer != null && !cur.isEmpty()) {
					musicPlayer.toggleTrack(cur);
				}
				return true;
			}
		}

		if (button == InputConstants.MOUSE_BUTTON_LEFT && this.allStoriesTabRect.contains(mouseX, mouseY)) {
			if (controller.viewMode() != AlbumSessionController.ViewMode.MOMENTS) {
				controller.openMomentsView();
				this.editMode = false;
				if (flipAnimator != null) {
					flipAnimator.trigger(-1);
				}
			} else {
				JournalSounds.playClick();
			}
			return true;
		}

		// Story index tabs at top of book: left-click opens that Story Book, right-click opens Rename/Delete menu
		for (BookmarkHit hit : this.storyBookmarkHits) {
			if (hit.rect().contains(mouseX, mouseY)) {
				if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
					String currentTitle = controller.stories().stream()
							.filter(s -> Objects.equals(s.id, hit.storyId()))
							.map(s -> s.title)
							.findFirst()
							.orElse("");
					List<MenuItem> storyMenu = new ArrayList<>();
					storyMenu.add(MenuItem.header(Component.literal(currentTitle)));
					if (inlineEditor != null) {
						storyMenu.add(MenuItem.item(Component.translatable("melt_tape.menu.rename_story"), () ->
								inlineEditor.open(
										owner,
										Component.translatable("melt_tape.editor.rename_story"),
										currentTitle,
										48,
										nextTitle -> controller.renameStory(hit.storyId(), nextTitle))));
					}
					storyMenu.add(MenuItem.colored(Component.translatable("melt_tape.menu.delete_story"), SlateTheme.DANGER,
							() -> controller.deleteStory(hit.storyId())));
					contextMenu.open((int) mouseX, (int) mouseY, storyMenu, font, screenW, screenH);
					return true;
				}
				if (button == InputConstants.MOUSE_BUTTON_LEFT) {
					boolean switching = !Objects.equals(controller.activeStoryBookId(), hit.storyId())
							|| controller.viewMode() != AlbumSessionController.ViewMode.STORY_BOOK;
					controller.openStoryBook(hit.storyId());
					if (switching && flipAnimator != null) {
						flipAnimator.trigger(1);
					} else {
						JournalSounds.playClick();
					}
					return true;
				}
			}
		}

		if (button == InputConstants.MOUSE_BUTTON_LEFT && this.newStoryTabRect.contains(mouseX, mouseY)) {
			String defaultName = "Story " + (controller.stories().size() + 1);
			if (inlineEditor != null) {
				inlineEditor.open(
						owner,
						Component.translatable("melt_tape.editor.new_story"),
						defaultName,
						48,
						name -> {
							if (!name.isBlank()) {
								controller.createStory(name);
								JournalSounds.playPlaceWidget();
							}
						});
			} else {
				controller.createStory(defaultName);
			}
			return true;
		}

		// Moments Viewer mode: inspect, play, export, paste into a Story Book, or delete
		if (controller.viewMode() == AlbumSessionController.ViewMode.MOMENTS) {
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				if (this.favBtnRect.contains(mouseX, mouseY)) {
					controller.toggleSelectedFavorite();
					JournalSounds.playClick();
					return true;
				}
				if (this.entryTitleRect.contains(mouseX, mouseY) && doubleClick && inlineEditor != null) {
					ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);
					if (entry != null) {
						inlineEditor.openInPlace(
								owner,
								this.entryTitleRect,
								controller.activePaperStyle(),
								entry.title,
								80,
								false,
								controller::renameSelectedEntry);
						return true;
					}
				}
				if (this.momentPasteStoryRect.contains(mouseX, mouseY) && contextMenu != null) {
					ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);
					if (entry != null) {
						openPasteIntoStoryMenu(entry.id, (int) mouseX, (int) mouseY, owner, controller,
								inlineEditor, contextMenu, font, screenW, screenH);
						JournalSounds.playClick();
					}
					return true;
				}
				if (this.momentExportMp4Rect.contains(mouseX, mouseY)) {
					exportSelectedClip(controller, "mp4");
					return true;
				}
				if (this.momentExportGifRect.contains(mouseX, mouseY)) {
					exportSelectedClip(controller, "gif");
					return true;
				}
				if (this.momentDeleteRect.contains(mouseX, mouseY)) {
					controller.deleteSelectedEntry();
					JournalSounds.playClick();
					return true;
				}
				for (int i = this.clipControlHits.size() - 1; i >= 0; i--) {
					ClipControlHit hit = this.clipControlHits.get(i);
					double[] local = toUnrotatedPoint(hit.widgetBox(), hit.rotationDeg(), mouseX, mouseY);
					if (hit.playRect().contains(local[0], local[1])) {
						player.togglePlay(hit.mediaKey());
						return true;
					}
					if (hit.scrubRect().contains(local[0], local[1])) {
						double frac = (local[0] - hit.scrubRect().x()) / Math.max(1, hit.scrubRect().width());
						player.seekFraction(hit.mediaKey(), frac);
						return true;
					}
				}
			}
			return false;
		}

		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			if (this.favBtnRect.contains(mouseX, mouseY)) {
				controller.toggleSelectedFavorite();
				JournalSounds.playClick();
				return true;
			}
			if (this.editBtnRect.contains(mouseX, mouseY)) {
				this.editMode = !this.editMode;
				controller.setActiveTool(AlbumSessionController.Tool.SELECT);
				JournalSounds.playClick();
				return true;
			}
			if (this.editMode) {
				if (this.toolSelRect.contains(mouseX, mouseY)) {
					controller.setActiveTool(AlbumSessionController.Tool.SELECT);
					JournalSounds.playClick();
					return true;
				}
				if (this.toolPenRect.contains(mouseX, mouseY)) {
					controller.setActiveTool(AlbumSessionController.Tool.PEN);
					JournalSounds.playClick();
					return true;
				}
				if (this.toolArrowRect.contains(mouseX, mouseY)) {
					controller.setActiveTool(AlbumSessionController.Tool.ARROW);
					JournalSounds.playClick();
					return true;
				}
				if (this.toolUndoRect.contains(mouseX, mouseY)) {
					if (controller.undo()) {
						JournalSounds.playClick();
					}
					return true;
				}
				if (this.toolEraseStrokeRect.contains(mouseX, mouseY)) {
					if (controller.activeBook().page(controller.rightPageIndex()).strokes.size() > 0) {
						controller.undoLastStroke(controller.rightPageIndex());
					} else {
						controller.undoLastStroke(controller.leftPageIndex());
					}
					JournalSounds.playClick();
					return true;
				}
				for (InkSwatchHit sw : this.inkSwatchHits) {
					if (sw.rect().contains(mouseX, mouseY)) {
						this.activeInkColor = sw.color();
						JournalSounds.playClick();
						return true;
					}
				}
			}

			// In-place rename on Story Book title
			if (this.entryTitleRect.contains(mouseX, mouseY) && (this.editMode || doubleClick) && inlineEditor != null) {
				StoryCollection story = controller.activeStory().orElse(null);
				if (story != null) {
					inlineEditor.openInPlace(
							owner,
							this.entryTitleRect,
							controller.activePaperStyle(),
							story.title,
							48,
							false,
							nextTitle -> controller.renameStory(story.id, nextTitle));
					return true;
				}
			}

			if (this.prevCurlRect.contains(mouseX, mouseY)) {
				int before = controller.spreadIndex();
				controller.prevSpread();
				if (controller.spreadIndex() != before && flipAnimator != null) {
					flipAnimator.trigger(-1);
				}
				return true;
			}
			if (this.nextCurlRect.contains(mouseX, mouseY)) {
				if (controller.spreadIndex() + 1 < controller.activeBook().spreadCount()) {
					controller.nextSpread();
				} else {
					controller.addSpread();
				}
				if (flipAnimator != null) {
					flipAnimator.trigger(1);
				}
				return true;
			}
		}

		// In-place caption edit on Polaroid bottom bar (edit mode click or double-click)
		if (button == InputConstants.MOUSE_BUTTON_LEFT && (this.editMode || doubleClick) && inlineEditor != null) {
			for (int i = this.captionHits.size() - 1; i >= 0; i--) {
				CaptionHit ch = this.captionHits.get(i);
				Rect pageRect = ch.pageIndex() == controller.leftPageIndex() ? layout.leftPage() : layout.rightPage();
				Rect box = widgetScreenRect(pageRect, ch.widget());
				double[] local = toUnrotatedPoint(box, ch.widget().rotationDeg, mouseX, mouseY);
				if (ch.rect().contains(local[0], local[1])) {
					ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);
					inlineEditor.openInPlace(
							owner,
							ch.rect(),
							controller.activePaperStyle(),
							resolveMediaCaption(ch.widget(), entry),
							60,
							false,
							nextCap -> controller.updateWidgetCaption(ch.pageIndex(), ch.widget().id, nextCap));
					return true;
				}
			}
		}

		// Playback buttons inside clip widgets when not editing
		if (!this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT) {
			for (int i = this.clipControlHits.size() - 1; i >= 0; i--) {
				ClipControlHit hit = this.clipControlHits.get(i);
				double[] local = toUnrotatedPoint(hit.widgetBox(), hit.rotationDeg(), mouseX, mouseY);
				if (hit.playRect().contains(local[0], local[1])) {
					player.togglePlay(hit.mediaKey());
					return true;
				}
				if (hit.scrubRect().contains(local[0], local[1])) {
					double frac = (local[0] - hit.scrubRect().x()) / Math.max(1, hit.scrubRect().width());
					player.seekFraction(hit.mediaKey(), frac);
					return true;
				}
			}
		}

		// Determine which page was clicked
		int pageIndex = -1;
		Rect pageRect = null;
		if (layout.leftPage().contains(mouseX, mouseY)) {
			pageIndex = controller.leftPageIndex();
			pageRect = layout.leftPage();
		} else if (layout.rightPage().contains(mouseX, mouseY)) {
			pageIndex = controller.rightPageIndex();
			pageRect = layout.rightPage();
		}
		if (pageIndex < 0 || pageIndex >= controller.activeBook().pageCount()) {
			return false;
		}

		ScrapbookPage page = controller.activeBook().page(pageIndex);

		// Freehand Pen & Arrow drawing mode
		if (this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT
				&& (controller.activeTool() == AlbumSessionController.Tool.PEN
						|| controller.activeTool() == AlbumSessionController.Tool.ARROW)) {
			this.drawingPage = pageIndex;
			this.drawingTool = controller.activeTool() == AlbumSessionController.Tool.PEN
					? StrokeTool.PEN : StrokeTool.ARROW;
			this.drawStartPt = new StrokePoint(
					(float) BookLayoutCalculator.screenToPageX(pageRect, mouseX),
					(float) BookLayoutCalculator.screenToPageY(pageRect, mouseY));
			this.drawCurPt = this.drawStartPt;
			this.activeFreehandPts.clear();
			this.activeFreehandPts.add(this.drawStartPt);
			return true;
		}

		// Hit test widgets top-to-bottom using rotation-aware hit testing
		for (int i = page.widgets.size() - 1; i >= 0; i--) {
			CanvasWidget widget = page.widgets.get(i);
			Rect box = widgetScreenRect(pageRect, widget);
			boolean selected = Objects.equals(widget.id, controller.selectedWidgetId());
			HandleHit hit = WidgetHandleRenderer.hitTest(box, widget.rotationDeg, mouseX, mouseY, this.editMode && selected);
			if (hit != HandleHit.NONE) {
				if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
					openWidgetContextMenu(pageIndex, box, widget, (int) mouseX, (int) mouseY,
							owner, controller, inlineEditor, contextMenu, font, screenW, screenH);
					return true;
				}
				// Double-click any text, text-badge sticker, or pip_note edits it natively in place
				boolean editableSticker = "sticker".equals(widget.typeId)
						&& widget.properties.getOrDefault("assetId", "").isBlank();
				if (doubleClick && button == InputConstants.MOUSE_BUTTON_LEFT && inlineEditor != null
						&& ("text".equals(widget.typeId) || editableSticker || "pip_note".equals(widget.typeId))) {
					boolean multiline = !"sticker".equals(widget.typeId);
					int targetPage = pageIndex;
					inlineEditor.openInPlace(
							owner,
							box,
							controller.activePaperStyle(),
							widget.properties.getOrDefault("text", ""),
							240,
							multiline,
							nextText -> controller.updateWidgetText(targetPage, widget.id, nextText));
					return true;
				}
				if ("pip_note".equals(widget.typeId) && !this.editMode) {
					controller.togglePipNoteCollapsed(pageIndex, widget.id);
					return true;
				}
				if (this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT) {
					controller.setSelectedWidgetId(widget.id);
					this.activeDragWidgetId = widget.id;
					this.activeDragPage = pageIndex;
					this.activeHandle = hit;
					this.dragStartMouseX = mouseX;
					this.dragStartMouseY = mouseY;
					this.origWidgetX = widget.x;
					this.origWidgetY = widget.y;
					this.origWidgetW = widget.width;
					this.origWidgetH = widget.height;
					return true;
				}
			}
		}

		// Right click on empty page opens page context menu
		if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			openPageContextMenu(pageIndex, pageRect, (int) mouseX, (int) mouseY,
					owner, controller, inlineEditor, contextMenu, font, screenW, screenH);
			return true;
		}

		if (this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT) {
			controller.setSelectedWidgetId("");
			return true;
		}
		return false;
	}

	public boolean mouseDragged(double mouseX, double mouseY, DraftCLayout layout, AlbumSessionController controller) {
		if (this.drawingPage >= 0) {
			Rect pageRect = this.drawingPage == controller.leftPageIndex() ? layout.leftPage() : layout.rightPage();
			StrokePoint pt = new StrokePoint(
					(float) BookLayoutCalculator.screenToPageX(pageRect, mouseX),
					(float) BookLayoutCalculator.screenToPageY(pageRect, mouseY));
			this.drawCurPt = pt;
			if (this.drawingTool == StrokeTool.PEN) {
				if (this.activeFreehandPts.isEmpty()) {
					this.activeFreehandPts.add(pt);
				} else {
					StrokePoint last = this.activeFreehandPts.get(this.activeFreehandPts.size() - 1);
					if (Math.hypot(pt.x() - last.x(), pt.y() - last.y()) >= 0.008) {
						this.activeFreehandPts.add(pt);
					}
				}
			}
			return true;
		}
		if (this.activeDragPage < 0 || this.activeDragWidgetId.isEmpty() || this.activeHandle == HandleHit.NONE) {
			return false;
		}

		int leftIdx = controller.leftPageIndex();
		int rightIdx = controller.rightPageIndex();
		if (this.activeHandle == HandleHit.BODY) {
			int targetPage = this.activeDragPage;
			Rect targetRect = this.activeDragPage == leftIdx ? layout.leftPage() : layout.rightPage();
			if (this.activeDragPage == leftIdx && mouseX >= layout.rightPage().x()) {
				targetPage = rightIdx;
				targetRect = layout.rightPage();
			} else if (this.activeDragPage == rightIdx && mouseX <= layout.leftPage().right()) {
				targetPage = leftIdx;
				targetRect = layout.leftPage();
			}
			if (targetPage != this.activeDragPage && targetPage < controller.activeBook().pageCount()) {
				double nx = BookLayoutCalculator.screenToPageX(targetRect, mouseX) - this.origWidgetW / 2.0;
				double ny = BookLayoutCalculator.screenToPageY(targetRect, mouseY) - this.origWidgetH / 2.0;
				if (controller.transferWidgetToPage(this.activeDragPage, targetPage, this.activeDragWidgetId, nx, ny)) {
					this.activeDragPage = targetPage;
					this.dragStartMouseX = mouseX;
					this.dragStartMouseY = mouseY;
					this.origWidgetX = Math.max(0.0, Math.min(1.0 - this.origWidgetW, nx));
					this.origWidgetY = Math.max(0.0, Math.min(1.0 - this.origWidgetH, ny));
					JournalSounds.playPlaceWidget();
					return true;
				}
			}
		}

		Rect pageRect = this.activeDragPage == leftIdx ? layout.leftPage() : layout.rightPage();
		double dxNorm = (mouseX - this.dragStartMouseX) / Math.max(1, pageRect.width());
		double dyNorm = (mouseY - this.dragStartMouseY) / Math.max(1, pageRect.height());

		switch (this.activeHandle) {
			case BODY -> controller.moveWidget(
					this.activeDragPage, this.activeDragWidgetId,
					this.origWidgetX + dxNorm, this.origWidgetY + dyNorm);
			case RESIZE_TL -> applyCornerResize(controller, dxNorm, dyNorm, true, true);
			case RESIZE_TR -> applyCornerResize(controller, dxNorm, dyNorm, false, true);
			case RESIZE_BL -> applyCornerResize(controller, dxNorm, dyNorm, true, false);
			case RESIZE_BR -> applyCornerResize(controller, dxNorm, dyNorm, false, false);
			case ROTATE -> {
				int cx = BookLayoutCalculator.pageToScreenX(pageRect, this.origWidgetX + this.origWidgetW / 2.0);
				int cy = BookLayoutCalculator.pageToScreenY(pageRect, this.origWidgetY + this.origWidgetH / 2.0);
				float angleDeg = (float) Math.toDegrees(Math.atan2(mouseY - cy, mouseX - cx)) + 90.0f;
				controller.setWidgetRotation(this.activeDragPage, this.activeDragWidgetId, Math.max(-45f, Math.min(45f, angleDeg)));
			}
			default -> {
			}
		}
		return true;
	}

	private void applyCornerResize(
			AlbumSessionController controller,
			double dxNorm,
			double dyNorm,
			boolean dragLeft,
			boolean dragTop) {
		NormalizedBounds bounds = AlbumSessionController.calculateCornerResize(
				this.origWidgetX, this.origWidgetY, this.origWidgetW, this.origWidgetH,
				dxNorm, dyNorm, dragLeft, dragTop);
		controller.resizeWidgetBounds(
				this.activeDragPage, this.activeDragWidgetId,
				bounds.x(), bounds.y(), bounds.width(), bounds.height());
	}

	public boolean mouseReleased(AlbumSessionController controller) {
		if (this.drawingPage >= 0) {
			if (this.drawingTool == StrokeTool.PEN && this.activeFreehandPts.size() >= 2) {
				controller.addStroke(this.drawingPage, new DrawStroke(
						controller.nextWidgetId("pen"),
						StrokeTool.PEN,
						this.activeInkColor,
						2.0f,
						List.copyOf(this.activeFreehandPts)));
			} else if (this.drawingTool == StrokeTool.ARROW && this.drawStartPt != null && this.drawCurPt != null) {
				float dist = (float) Math.hypot(this.drawCurPt.x() - this.drawStartPt.x(), this.drawCurPt.y() - this.drawStartPt.y());
				if (dist > 0.03f) {
					controller.addStroke(this.drawingPage, new DrawStroke(
							controller.nextWidgetId("stroke"),
							StrokeTool.ARROW,
							this.activeInkColor,
							2.0f,
							List.of(this.drawStartPt, this.drawCurPt)));
				}
			}
			this.drawingPage = -1;
			this.drawStartPt = null;
			this.drawCurPt = null;
			this.activeFreehandPts.clear();
			return true;
		}
		if (this.activeHandle != HandleHit.NONE) {
			controller.commitCurrentGesture();
			this.activeHandle = HandleHit.NONE;
			this.activeDragWidgetId = "";
			this.activeDragPage = -1;
			return true;
		}
		return false;
	}

	private void openWidgetContextMenu(
			int pageIndex,
			Rect box,
			CanvasWidget widget,
			int x,
			int y,
			Screen owner,
			AlbumSessionController controller,
			InlineTextEditor inlineEditor,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		controller.setSelectedWidgetId(widget.id);
		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.menu.widget_header")));

		if ("photo".equals(widget.typeId) || "clip".equals(widget.typeId)) {
			items.add(MenuItem.item(Component.translatable("melt_tape.menu.cycle_frame"), () -> {
				List<String> allFrames = new ArrayList<>(FRAME_STYLES);
				for (CustomAsset customFrame : CustomAssetCatalog.listFrames(controller.library().rootDir())) {
					allFrames.add("custom:" + customFrame.id());
				}
				int idx = allFrames.indexOf(widget.frameId);
				String next = allFrames.get((idx + 1) % allFrames.size());
				controller.setWidgetFrame(pageIndex, widget.id, next);
			}));
			if (inlineEditor != null) {
				items.add(MenuItem.item(Component.translatable("melt_tape.menu.edit_caption"), () -> {
					ScrapbookEntryMetadata entry = findWidgetEntry(controller, widget, controller.selectedEntry().orElse(null));
					Rect capRect = new Rect(box.x() + 4, box.bottom() - 13, box.width() - 8, 14);
					inlineEditor.openInPlace(
							owner,
							capRect,
							controller.activePaperStyle(),
							resolveMediaCaption(widget, entry),
							60,
							false,
							nextCap -> controller.updateWidgetCaption(pageIndex, widget.id, nextCap));
				}));
			}
		}
		if (("text".equals(widget.typeId) || "sticker".equals(widget.typeId) || "pip_note".equals(widget.typeId))
				&& inlineEditor != null) {
			items.add(MenuItem.item(Component.translatable("melt_tape.menu.edit_text"), () ->
					inlineEditor.openInPlace(
							owner,
							box,
							controller.activePaperStyle(),
							widget.properties.getOrDefault("text", ""),
							240,
							!"sticker".equals(widget.typeId),
							nextText -> controller.updateWidgetText(pageIndex, widget.id, nextText))));
		}
		if ("pip_note".equals(widget.typeId) && inlineEditor != null) {
			items.add(MenuItem.item(Component.translatable("melt_tape.menu.edit_title"), () ->
					inlineEditor.openInPlace(
							owner,
							new Rect(box.x(), box.y(), box.width(), 16),
							controller.activePaperStyle(),
							widget.properties.getOrDefault("title", "Note"),
							64,
							false,
							nextTitle -> controller.updatePipNoteTitle(pageIndex, widget.id, nextTitle))));
		}

		int otherPage = pageIndex == controller.leftPageIndex()
				? controller.rightPageIndex() : controller.leftPageIndex();
		if (otherPage >= 0 && otherPage < controller.activeBook().pageCount()) {
			items.add(MenuItem.item(Component.translatable("melt_tape.menu.move_other_page"), () -> {
				if (controller.transferWidgetToPage(pageIndex, otherPage, widget.id, widget.x, widget.y)) {
					controller.commitCurrentGesture();
					JournalSounds.playPlaceWidget();
				}
			}));
		}
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.bring_front"),
				() -> controller.bringWidgetToFront(pageIndex, widget.id)));
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.send_back"),
				() -> controller.sendWidgetToBack(pageIndex, widget.id)));
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.reset_rotation"), () -> {
			controller.setWidgetRotation(pageIndex, widget.id, 0.0f);
			controller.commitCurrentGesture();
		}));
		if ("pip_note".equals(widget.typeId)) {
			items.add(MenuItem.item(Component.translatable("melt_tape.menu.toggle_pip_kind"),
					() -> controller.togglePipKind(pageIndex, widget.id)));
		}
		if ("clip".equals(widget.typeId)) {
			items.add(MenuItem.colored(Component.translatable("melt_tape.menu.export_mp4"), SlateTheme.ACCENT_CYAN,
					() -> exportSelectedClip(controller, "mp4")));
			items.add(MenuItem.colored(Component.translatable("melt_tape.menu.export_gif"), SlateTheme.ACCENT_CYAN,
					() -> exportSelectedClip(controller, "gif")));
		}
		items.add(MenuItem.colored(Component.translatable("melt_tape.menu.delete_widget"), SlateTheme.DANGER, () -> {
			controller.setSelectedWidgetId(widget.id);
			controller.deleteSelectedWidget();
		}));
		contextMenu.open(x, y, items, font, screenW, screenH);
	}

	private void openPageContextMenu(
			int pageIndex,
			Rect pageRect,
			int x,
			int y,
			Screen owner,
			AlbumSessionController controller,
			InlineTextEditor inlineEditor,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		double nx = Math.min(0.65, BookLayoutCalculator.screenToPageX(pageRect, x));
		double ny = Math.min(0.75, BookLayoutCalculator.screenToPageY(pageRect, y));

		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.menu.page_header")));
		if (inlineEditor != null) {
			ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);
			if (entry != null) {
				items.add(MenuItem.item(Component.translatable("melt_tape.menu.rename_entry"), () ->
						inlineEditor.openInPlace(
								owner,
								this.entryTitleRect.width() > 0 ? this.entryTitleRect : new Rect(pageRect.x() + 8, pageRect.y() + 4, 140, 14),
								controller.activePaperStyle(),
								entry.title,
								80,
								false,
								controller::renameSelectedEntry)));
			}
			items.add(MenuItem.item(Component.translatable("melt_tape.menu.insert_text_note"), () ->
					inlineEditor.openInPlace(
							owner,
							new Rect(x, y, 130, 52),
							controller.activePaperStyle(),
							"",
							240,
							true,
							text -> {
								if (!text.isBlank()) {
									controller.addWidget(pageIndex, new CanvasWidget(
											controller.nextWidgetId("text"), "text", nx, ny, 0.56, 0.22, 0.0f, 4, "",
											Map.of("text", text)));
									JournalSounds.playPlaceWidget();
								}
							})));
		}
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.insert_held_item"), () -> {
			insertHeldItemChip(pageIndex, nx, ny, controller);
			JournalSounds.playPlaceWidget();
		}));
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.insert_pip_note"), () -> {
			insertBookOrSignPip(pageIndex, nx, ny, controller);
			JournalSounds.playPlaceWidget();
		}));
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.insert_sticker"), () -> {
			this.stickerTargetPage = pageIndex;
			this.stickerTargetNx = nx;
			this.stickerTargetNy = ny;
			this.stickerPickerRect = new Rect(x, y, 140, 120);
			this.stickerPickerOpen = true;
		}));

		// Paste moments from filtered timeline onto this Story Book page
		List<ScrapbookEntryMetadata> candidates = controller.filteredEntries().isEmpty()
				? controller.allEntries() : controller.filteredEntries();
		if (!candidates.isEmpty()) {
			items.add(MenuItem.header(Component.translatable("melt_tape.menu.paste_moment_header")));
			for (int i = 0; i < Math.min(4, candidates.size()); i++) {
				ScrapbookEntryMetadata cand = candidates.get(i);
				String label = cand.title.isBlank() ? cand.id : cand.title;
				items.add(MenuItem.item(Component.literal("+ " + label), () -> {
					if (controller.pasteMomentIntoActiveStory(cand.id, pageIndex, nx, ny)) {
						JournalSounds.playPlaceWidget();
					}
				}));
			}
		}

		items.add(MenuItem.item(Component.translatable("melt_tape.menu.paper_style"), () ->
				openPaperStyleMenu(x, y, controller, contextMenu, font, screenW, screenH)));
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.cover_style"), () ->
				openCoverStyleMenu(x, y, controller, contextMenu, font, screenW, screenH)));
		if (controller.activeBook().spreadCount() > 1) {
			items.add(MenuItem.colored(Component.translatable("melt_tape.menu.remove_spread"), SlateTheme.DANGER, () -> {
				if (controller.removeCurrentSpread()) {
					JournalSounds.playClick();
				}
			}));
		}

		for (MeltTapeAddon addon : MeltTapeClientMod.addonRegistry().registeredAddons()) {
			items.add(MenuItem.header(Component.literal("🧩 " + addon.displayName())));
		}
		contextMenu.open(x, y, items, font, screenW, screenH);
	}

	private static void openPaperStyleMenu(
			int x,
			int y,
			AlbumSessionController controller,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		PaperStyle current = controller.activePaperStyle();
		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.menu.paper_style")));
		for (PaperStyle style : PaperStyle.values()) {
			boolean active = style == current;
			String label = (active ? "✓ " : "   ") + Component.translatable(style.translationKey()).getString();
			items.add(MenuItem.colored(Component.literal(label),
					active ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY,
					() -> {
						controller.setActivePaperStyle(style);
						JournalSounds.playClick();
					}));
		}
		contextMenu.open(x, y, items, font, screenW, screenH);
	}

	private static void openCoverStyleMenu(
			int x,
			int y,
			AlbumSessionController controller,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		BookCoverStyle current = controller.activeCoverStyle();
		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.menu.cover_style")));
		for (BookCoverStyle style : BookCoverStyle.values()) {
			boolean active = style == current;
			String label = (active ? "✓ " : "   ") + Component.translatable(style.translationKey()).getString();
			items.add(MenuItem.colored(Component.literal(label),
					active ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY,
					() -> {
						controller.setActiveCoverStyle(style);
						JournalSounds.playClick();
					}));
		}
		contextMenu.open(x, y, items, font, screenW, screenH);
	}

	private void openPasteIntoStoryMenu(
			String entryId,
			int x,
			int y,
			Screen owner,
			AlbumSessionController controller,
			InlineTextEditor inlineEditor,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.moment.paste_into_story")));
		for (StoryCollection story : controller.stories()) {
			items.add(MenuItem.item(Component.literal("📖 " + story.title), () -> {
				if (controller.pasteMomentIntoStory(entryId, story.id)) {
					controller.openStoryBook(story.id);
					JournalSounds.playPlaceWidget();
				}
			}));
		}
		items.add(MenuItem.colored(Component.translatable("melt_tape.editor.new_story"), SlateTheme.ACCENT_CYAN, () -> {
			String defaultName = "Story " + (controller.stories().size() + 1);
			if (inlineEditor != null) {
				inlineEditor.open(
						owner,
						Component.translatable("melt_tape.editor.new_story"),
						defaultName,
						48,
						name -> {
							if (!name.isBlank()) {
								StoryCollection created = controller.createStory(name);
								controller.pasteMomentIntoStory(entryId, created.id);
								JournalSounds.playPlaceWidget();
							}
						});
			} else {
				StoryCollection created = controller.createStory(defaultName);
				controller.pasteMomentIntoStory(entryId, created.id);
			}
		}));
		contextMenu.open(x, y, items, font, screenW, screenH);
	}

	private static void insertHeldItemChip(int pageIndex, double nx, double ny, AlbumSessionController controller) {
		Minecraft mc = Minecraft.getInstance();
		ItemStack held = mc.player != null && !mc.player.getMainHandItem().isEmpty()
				? mc.player.getMainHandItem()
				: new ItemStack(Items.NETHERITE_SWORD);
		String itemId = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
		String itemName = held.getHoverName().getString();
		StringBuilder tipBuilder = new StringBuilder();
		if (mc.level != null) {
			List<Component> lines = held.getTooltipLines(
					Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
			for (Component line : lines) {
				if (!tipBuilder.isEmpty()) {
					tipBuilder.append('\n');
				}
				tipBuilder.append(line.getString());
			}
		} else {
			tipBuilder.append(itemName);
		}
		controller.addWidget(pageIndex, new CanvasWidget(
				controller.nextWidgetId("chip"), "item_chip", nx, ny, 0.48, 0.16, 0.0f, 3, "",
				Map.of("itemId", itemId, "itemName", itemName, "tooltipLines", tipBuilder.toString())));
	}

	private static void insertBookOrSignPip(int pageIndex, double nx, double ny, AlbumSessionController controller) {
		Minecraft mc = Minecraft.getInstance();
		String kind = "book";
		String title = "Note";
		String text = "Adventure memory note";
		boolean foundBook = false;

		if (mc.player != null) {
			ItemStack held = mc.player.getMainHandItem();
			WrittenBookContent bookContent = held.get(DataComponents.WRITTEN_BOOK_CONTENT);
			if (bookContent != null) {
				foundBook = true;
				title = held.getHoverName().getString();
				List<Component> pages = bookContent.getPages(false);
				if (!pages.isEmpty()) {
					text = pages.get(0).getString();
				}
			}
		}

		if (!foundBook && mc.level != null && mc.hitResult instanceof BlockHitResult blockHit
				&& mc.level.getBlockEntity(blockHit.getBlockPos()) instanceof SignBlockEntity sign) {
			kind = "sign";
			SignTextSlot slot = mc.player != null ? sign.getSlotPlayerIsFacing(mc.player) : SignTextSlot.FRONT;
			String signBody = extractSignMessages(sign.getText(slot));
			if (signBody.isEmpty()) {
				SignTextSlot fallback = slot == SignTextSlot.FRONT ? SignTextSlot.BACK : SignTextSlot.FRONT;
				signBody = extractSignMessages(sign.getText(fallback));
			}
			var pos = blockHit.getBlockPos();
			title = "Sign (" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
			if (!signBody.isEmpty()) {
				text = signBody;
			}
		}

		controller.addWidget(pageIndex, new CanvasWidget(
				controller.nextWidgetId("pip"), "pip_note", nx, ny, 0.72, 0.30, 0.0f, 4, "",
				Map.of("kind", kind, "collapsed", "false", "title", title, "text", text)));
	}

	private static String extractSignMessages(SignText signText) {
		if (signText == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		for (Component line : signText.getMessages(false)) {
			String s = line.getString().trim();
			if (!s.isEmpty()) {
				if (!sb.isEmpty()) {
					sb.append('\n');
				}
				sb.append(s);
			}
		}
		return sb.toString();
	}

	private static void exportSelectedClip(AlbumSessionController controller, String formatId) {
		ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);
		if (entry == null || entry.kind != EntryKind.CLIP) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		for (MediaExporter exporter : MeltTapeClientMod.addonRegistry().exporters()) {
			if (formatId.equals(exporter.formatId()) && exporter.isAvailable()) {
				Path dir = controller.library().entryDirectory(entry.id);
				Path src = dir.resolve(entry.mediaFileName);
				Path out = dir.resolve(entry.id + "." + exporter.fileExtension());
				if (mc.player != null) {
					mc.player.sendOverlayMessage(Component.translatable("melt_tape.toast.export_started", out.getFileName().toString()));
				}
				CompletableFuture.runAsync(() -> {
					try {
						exporter.export(src, out);
						mc.execute(() -> {
							if (mc.player != null) {
								mc.player.sendOverlayMessage(Component.translatable("melt_tape.toast.export_done", out.getFileName().toString()));
							}
						});
					} catch (Exception ex) {
						LOGGER.warn("Async export failed for {}", src, ex);
						mc.execute(() -> {
							if (mc.player != null) {
								mc.player.sendOverlayMessage(Component.translatable("melt_tape.toast.export_failed"));
							}
						});
					}
				}, EXPORT_EXECUTOR);
				return;
			}
		}
		if (mc.player != null) {
			mc.player.sendOverlayMessage(Component.translatable("melt_tape.toast.ffmpeg_missing"));
		}
	}

	private void renderMomentsViewerSpread(
			GuiGraphicsExtractor graphics,
			Font font,
			DraftCLayout layout,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			PageMusicPlayer musicPlayer,
			ScrapbookEntryMetadata entry,
			PaperStyle paper,
			int mouseX,
			int mouseY) {
		Rect leftPage = layout.leftPage();
		Rect rightPage = layout.rightPage();

		if (entry == null) {
			String empty = SlateTheme.ellipsize(font,
					Component.translatable("melt_tape.screen.timeline.empty").getString(), leftPage.width() - 20);
			SlateTheme.drawPaperText(graphics, font, empty,
					leftPage.x() + Math.max(8, (leftPage.width() - font.width(empty)) / 2),
					leftPage.y() + leftPage.height() / 2 - 4, paper.textMuted(), paper);
			return;
		}

		// Left page: Moment title, favorite toggle, and large Polaroid player/photo preview
		this.favBtnRect = new Rect(leftPage.right() - 18, leftPage.y() + 3, 12, 11);
		String header = SlateTheme.ellipsize(font, entry.title.isEmpty() ? entry.id : entry.title, leftPage.width() - 30);
		this.entryTitleRect = new Rect(leftPage.x() + 6, leftPage.y() + 3, Math.max(40, font.width(header) + 6), 12);
		SlateTheme.drawPaperText(graphics, font, header, leftPage.x() + 8, leftPage.y() + 5, paper.textPrimary(), paper);
		int starColor = entry.favorite ? 0xFFD97706
				: (this.favBtnRect.contains(mouseX, mouseY) ? paper.textPrimary() : paper.textMuted());
		SlateTheme.drawPaperText(graphics, font, entry.favorite ? "★" : "☆",
				this.favBtnRect.x() + 2, leftPage.y() + 5, starColor, paper);
		drawEditorialHeaderRule(graphics, leftPage, paper);

		int cardW = Math.max(48, leftPage.width() - 22);
		int srcW = entry.width > 0 ? entry.width : 16;
		int srcH = entry.height > 0 ? entry.height : 9;
		int innerW = cardW - 8;
		int innerH = Math.min(Math.max(40, leftPage.height() - 68), Math.max(36, (int) Math.round(innerW * (srcH / (double) srcW))));
		int cardH = innerH + 17;
		int cardX = leftPage.x() + (leftPage.width() - cardW) / 2;
		int availY0 = leftPage.y() + 24;
		int availH = Math.max(cardH, leftPage.bottom() - 18 - availY0);
		int cardY = availY0 + Math.max(0, (availH - cardH) / 2);
		Rect previewBox = new Rect(cardX, cardY, cardW, cardH);
		graphics.fill(previewBox.x() + 2, previewBox.y() + 2, previewBox.right() + 2, previewBox.bottom() + 2, 0x2E000000);
		String previewType = entry.kind == EntryKind.CLIP ? "clip" : "photo";
		CanvasWidget previewWidget = new CanvasWidget(
				"moment_preview_" + entry.id,
				previewType,
				0.08, 0.14, 0.84, 0.68, 0.0f, 1, "polaroid",
				Map.of(
						"entryId", entry.id,
						"media", entry.mediaFileName,
						"caption", !entry.caption.isBlank() ? entry.caption : entry.biome.replace("minecraft:", "")));
		renderMediaWidget(graphics, font, previewBox, 0, previewWidget, controller, player, entry, paper);

		String leftFooter = entry.kind == EntryKind.CLIP ? "CLIP · " + formatDuration(entry.durationMs) : "PHOTO";
		SlateTheme.drawPaperText(graphics, font, leftFooter, leftPage.x() + 8, leftPage.bottom() - 12, paper.textMuted(), paper);

		// Right page: Metadata details card (World, Instance, Biome, Date) + Paste into Story & Export actions
		String track = !entry.musicTrackId.isEmpty() ? entry.musicTrackId : "Track";
		boolean playingMusic = musicPlayer != null && musicPlayer.isPlaying()
				&& Objects.equals(musicPlayer.activeTrackId(), entry.musicTrackId);
		String musicStr = SlateTheme.ellipsize(font, (playingMusic ? "♫ " : "♪ ") + track, Math.max(36, rightPage.width() / 2));
		int musicW = font.width(musicStr) + 4;
		this.musicPillRect = new Rect(rightPage.right() - musicW - 6, rightPage.y() + 3, musicW, 12);
		int musicColor = playingMusic ? 0xFF0284C7
				: (this.musicPillRect.contains(mouseX, mouseY) ? paper.textPrimary() : paper.textMuted());
		SlateTheme.drawPaperText(graphics, font, musicStr, this.musicPillRect.x() + 2, rightPage.y() + 5, musicColor, paper);

		String worldHeader = SlateTheme.ellipsize(font, entry.world.displayName(), Math.max(24, rightPage.width() - musicW - 20));
		SlateTheme.drawPaperText(graphics, font, worldHeader, rightPage.x() + 8, rightPage.y() + 5, paper.textMuted(), paper);
		drawEditorialHeaderRule(graphics, rightPage, paper);

		int rx = rightPage.x() + 10;
		int rw = Math.max(60, rightPage.width() - 20);
		int ry = rightPage.y() + 26;

		ry = drawMomentMetaRow(graphics, font, rx, ry, rw,
				Component.translatable("melt_tape.moment.meta_instance").getString(),
				entry.instanceName.isEmpty() ? "Default" : entry.instanceName, paper);
		ry = drawMomentMetaRow(graphics, font, rx, ry, rw,
				Component.translatable("melt_tape.moment.meta_world").getString(),
				entry.world.displayName(), paper);
		ry = drawMomentMetaRow(graphics, font, rx, ry, rw,
				Component.translatable("melt_tape.moment.meta_biome").getString(),
				entry.biome.replace("minecraft:", ""), paper);
		String dateVal = MOMENT_DATE_FMT.format(Instant.ofEpochMilli(entry.createdEpochMs));
		if (entry.kind == EntryKind.CLIP) {
			dateVal += " · " + formatDuration(entry.durationMs);
		}
		ry = drawMomentMetaRow(graphics, font, rx, ry, rw,
				Component.translatable("melt_tape.moment.meta_duration").getString(),
				dateVal, paper);

		ry += 8;
		this.momentPasteStoryRect = new Rect(rx, ry, rw, 16);
		drawPaperButton(graphics, font, this.momentPasteStoryRect,
				Component.translatable("melt_tape.moment.paste_into_story").getString(),
				SlateTheme.ACCENT_CYAN, this.momentPasteStoryRect.contains(mouseX, mouseY), paper);
		ry += 20;

		if (entry.kind == EntryKind.CLIP) {
			int halfW = (rw - 4) / 2;
			this.momentExportMp4Rect = new Rect(rx, ry, halfW, 15);
			this.momentExportGifRect = new Rect(rx + halfW + 4, ry, rw - halfW - 4, 15);
			drawPaperButton(graphics, font, this.momentExportMp4Rect,
					Component.translatable("melt_tape.menu.export_mp4").getString(),
					paper.textPrimary(), this.momentExportMp4Rect.contains(mouseX, mouseY), paper);
			drawPaperButton(graphics, font, this.momentExportGifRect,
					Component.translatable("melt_tape.menu.export_gif").getString(),
					paper.textPrimary(), this.momentExportGifRect.contains(mouseX, mouseY), paper);
			ry += 19;
		}

		this.momentDeleteRect = new Rect(rx, Math.max(ry + 4, rightPage.bottom() - 28), rw, 14);
		drawPaperButton(graphics, font, this.momentDeleteRect,
				Component.translatable("melt_tape.menu.delete_moment").getString(),
				SlateTheme.DANGER, this.momentDeleteRect.contains(mouseX, mouseY), paper);
	}

	private static int drawMomentMetaRow(
			GuiGraphicsExtractor graphics,
			Font font,
			int x,
			int y,
			int w,
			String key,
			String value,
			PaperStyle paper) {
		SlateTheme.drawPaperText(graphics, font, SlateTheme.ellipsize(font, key, w / 2), x, y, paper.textMuted(), paper);
		String vEll = SlateTheme.ellipsize(font, value == null ? "" : value, w - w / 3 - 4);
		int vw = font.width(vEll);
		SlateTheme.drawPaperText(graphics, font, vEll, x + w - vw, y, paper.textPrimary(), paper);
		graphics.fill(x, y + 11, x + w, y + 12, SlateTheme.withAlpha(paper.borderColor(), 0x44));
		return y + 16;
	}

	private static void drawPaperButton(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect rect,
			String text,
			int accentColor,
			boolean hovered,
			PaperStyle paper) {
		int bg = hovered ? SlateTheme.withAlpha(SlateTheme.ACCENT_FILL, 0xCC) : paper.cardBg();
		int border = hovered ? SlateTheme.ACCENT_CYAN : SlateTheme.withAlpha(paper.borderColor(), 0xAA);
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(), bg, border);
		String ell = SlateTheme.ellipsize(font, text, rect.width() - 8);
		int textColor = hovered ? 0xFFF8FAFC : accentColor;
		SlateTheme.drawPaperText(graphics, font, ell,
				rect.x() + (rect.width() - font.width(ell)) / 2,
				rect.y() + (rect.height() - font.lineHeight) / 2,
				textColor, paper);
	}

	private static Rect fitAspect(int x, int y, int w, int h, int srcW, int srcH) {
		if (w <= 0 || h <= 0 || srcW <= 0 || srcH <= 0) {
			return new Rect(x, y, Math.max(1, w), Math.max(1, h));
		}
		double boxRatio = w / (double) h;
		double srcRatio = srcW / (double) srcH;
		int outW;
		int outH;
		if (srcRatio >= boxRatio) {
			outW = w;
			outH = Math.max(1, (int) Math.round(w / srcRatio));
		} else {
			outH = h;
			outW = Math.max(1, (int) Math.round(h * srcRatio));
		}
		return new Rect(x + (w - outW) / 2, y + (h - outH) / 2, outW, outH);
	}

	private static String formatDuration(long durationMs) {
		long totalSec = Math.max(0L, durationMs / 1000L);
		return (totalSec / 60L) + ":" + String.format("%02d", totalSec % 60L);
	}

	private static double[] toUnrotatedPoint(Rect box, float rotationDeg, double mouseX, double mouseY) {
		if (Math.abs(rotationDeg) <= 0.01f) {
			return new double[] {mouseX, mouseY};
		}
		double cx = box.x() + box.width() / 2.0;
		double cy = box.y() + box.height() / 2.0;
		double rad = -Math.toRadians(rotationDeg);
		double cos = Math.cos(rad);
		double sin = Math.sin(rad);
		double dx = mouseX - cx;
		double dy = mouseY - cy;
		return new double[] {cx + dx * cos - dy * sin, cy + dx * sin + dy * cos};
	}

	private static Rect widgetScreenRect(Rect pageRect, CanvasWidget widget) {
		int x = BookLayoutCalculator.pageToScreenX(pageRect, widget.x);
		int y = BookLayoutCalculator.pageToScreenY(pageRect, widget.y);
		int w = Math.max(16, (int) Math.round(widget.width * pageRect.width()));
		int minH = "item_chip".equals(widget.typeId) ? 22 : 14;
		int h = Math.max(minH, (int) Math.round(widget.height * pageRect.height()));
		return new Rect(x, y, w, h);
	}

	private static void drawArrowStroke(GuiGraphicsExtractor graphics, Rect pageRect, StrokePoint a, StrokePoint b, int color) {
		int x0 = BookLayoutCalculator.pageToScreenX(pageRect, a.x());
		int y0 = BookLayoutCalculator.pageToScreenY(pageRect, a.y());
		int x1 = BookLayoutCalculator.pageToScreenX(pageRect, b.x());
		int y1 = BookLayoutCalculator.pageToScreenY(pageRect, b.y());
		SlateTheme.drawLine(graphics, x0, y0, x1, y1, 2, color);

		double angle = Math.atan2(y1 - y0, x1 - x0);
		int hx1 = x1 - (int) Math.round(6 * Math.cos(angle - Math.PI / 6));
		int hy1 = y1 - (int) Math.round(6 * Math.sin(angle - Math.PI / 6));
		int hx2 = x1 - (int) Math.round(6 * Math.cos(angle + Math.PI / 6));
		int hy2 = y1 - (int) Math.round(6 * Math.sin(angle + Math.PI / 6));
		SlateTheme.drawLine(graphics, x1, y1, hx1, hy1, 2, color);
		SlateTheme.drawLine(graphics, x1, y1, hx2, hy2, 2, color);
	}
}
