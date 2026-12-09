package com.melttape.client.ui.panels;

import com.melttape.MeltTapeClientMod;
import com.melttape.api.MediaExporter;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.capture.VanillaNoteBridge;
import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.compat.McCompat.TexId;
import com.melttape.client.ui.book.BookContextMenuBuilder;
import com.melttape.client.ui.book.BookContextMenuBuilder.MenuCallbacks;
import com.melttape.client.ui.book.BookEdgeToolbarRenderer;
import com.melttape.client.ui.book.BookEdgeToolbarRenderer.EdgeLayoutState;
import com.melttape.client.ui.book.BookHitRegions;
import com.melttape.client.ui.book.BookHitRegions.BookmarkHit;
import com.melttape.client.ui.book.BookHitRegions.CaptionHit;
import com.melttape.client.ui.book.BookHitRegions.CardBackNoteHit;
import com.melttape.client.ui.book.BookHitRegions.CardFlipHit;
import com.melttape.client.ui.book.BookHitRegions.ClipControlHit;
import com.melttape.client.ui.book.BookHitRegions.CompareSliderHit;
import com.melttape.client.ui.book.BookHitRegions.MediaZoomHit;
import com.melttape.client.ui.book.BookWidgetRenderer;
import com.melttape.client.ui.book.BookWidgetRenderer.HitCollector;
import com.melttape.client.ui.book.ClientCardBackRenderer;
import com.melttape.client.ui.book.ClientItemBadgeRenderer;
import com.melttape.client.ui.book.ClientPipNoteRenderer;
import com.melttape.client.ui.book.DeskNotesPileWidget;
import com.melttape.client.ui.book.FrameStylePicker;
import com.melttape.client.ui.book.InkColorPicker;
import com.melttape.client.ui.book.ItemBadgeStylePicker;
import com.melttape.client.ui.book.MediaLightboxOverlay.LightboxItem;
import com.melttape.client.ui.book.PageFlipAnimator;
import com.melttape.client.ui.book.StickerPickerOverlay;
import com.melttape.client.ui.book.StyleBookmarkDrawer;
import com.melttape.client.ui.book.WidgetHandleRenderer;
import com.melttape.client.ui.book.WidgetHandleRenderer.HandleHit;
import com.melttape.client.ui.context.ContextMenuOverlay;
import com.melttape.client.ui.context.ContextMenuOverlay.MenuItem;
import com.melttape.client.ui.media.ClientStickerPackCatalog;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.media.PageMusicPlayer;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.ConfirmDialogOverlay;
import com.melttape.client.ui.slate.InlineTextEditor;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.AlbumSessionController.NormalizedBounds;
import com.melttape.core.scrapbook.BeforeAfterSlider;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.CardFlipAnimator;
import com.melttape.core.scrapbook.DrawStroke;
import com.melttape.core.scrapbook.MediaZoomCrop;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.scrapbook.PipNoteData;
import com.melttape.core.scrapbook.ScrapbookPage;
import com.melttape.core.scrapbook.StrokeHitTester;
import com.melttape.core.scrapbook.StrokePoint;
import com.melttape.core.scrapbook.StrokeTool;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.StoryCollection;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
//? if >=26.1 {
import net.minecraft.world.level.block.entity.SignTextSlot;
//? }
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
	private static final DateTimeFormatter MOMENT_DATE_FMT =
			DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());
	private static final ExecutorService EXPORT_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "melt-tape-exporter");
		t.setDaemon(true);
		return t;
	});

	private final ClientStickerPackCatalog stickerCatalog = new ClientStickerPackCatalog();
	private final StickerPickerOverlay stickerPicker = new StickerPickerOverlay(this.stickerCatalog);
	private final ItemBadgeStylePicker badgeStylePicker = new ItemBadgeStylePicker();
	private final InkColorPicker inkColorPicker = new InkColorPicker();
	private final StyleBookmarkDrawer styleBookmarkDrawer = new StyleBookmarkDrawer();
	private final ClientPipNoteRenderer pipNoteRenderer = new ClientPipNoteRenderer();
	private final DeskNotesPileWidget deskNotesPileWidget = new DeskNotesPileWidget();
	private final FrameStylePicker frameStylePicker = new FrameStylePicker();
	private final CardFlipAnimator cardFlipAnimator = new CardFlipAnimator();
	private final ClientCardBackRenderer cardBackRenderer = new ClientCardBackRenderer();
	private final EdgeLayoutState edgeLayout = new EdgeLayoutState();
	private BiConsumer<List<LightboxItem>, Integer> onOpenLightbox;
	private Runnable onStartStoryPlayback;
	private long lastFlipNanos = 0L;
	private boolean editMode = false;
	private boolean presentationMode = false;
	private Rect musicPillRect = new Rect(0, 0, 0, 0);
	private Rect favBtnRect = new Rect(0, 0, 0, 0);
	private Rect entryTitleRect = new Rect(0, 0, 0, 0);
	private Rect prevCurlRect = new Rect(0, 0, 0, 0);
	private Rect nextCurlRect = new Rect(0, 0, 0, 0);
	private Rect momentPasteStoryRect = new Rect(0, 0, 0, 0);
	private Rect momentExportMp4Rect = new Rect(0, 0, 0, 0);
	private Rect momentExportGifRect = new Rect(0, 0, 0, 0);
	private Rect momentDeleteRect = new Rect(0, 0, 0, 0);
	private Rect momentNoteRect = new Rect(0, 0, 0, 0);
	private Rect momentTagsRect = new Rect(0, 0, 0, 0);

	private final List<BookmarkHit> storyBookmarkHits = new ArrayList<>();
	private final List<BookmarkHit> momentStoryChipHits = new ArrayList<>();
	private final List<ClipControlHit> clipControlHits = new ArrayList<>();
	private final List<CaptionHit> captionHits = new ArrayList<>();
	private final List<CardFlipHit> cardFlipHits = new ArrayList<>();
	private final List<CardBackNoteHit> cardBackNoteHits = new ArrayList<>();
	private final List<MediaZoomHit> mediaZoomHits = new ArrayList<>();
	private final List<CompareSliderHit> compareSliderHits = new ArrayList<>();
	private CompareSliderHit activeCompareSlider;

	private boolean panningMedia = false;
	private int panPageIndex = -1;
	private String panWidgetId = "";
	private Rect panImgRect = new Rect(0, 0, 0, 0);
	private Rect panWidgetBox = new Rect(0, 0, 0, 0);
	private float panRotationDeg = 0f;
	private double panLastLocalX = 0.0;
	private double panLastLocalY = 0.0;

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

	private int erasingPage = -1;
	private double lastEraseNx;
	private double lastEraseNy;
	private boolean erasedAnyInGesture = false;

	public boolean isEditMode() {
		return this.editMode;
	}

	public boolean isStickerPickerOpen() {
		return this.stickerPicker.isOpen();
	}

	public void closeStickerPicker() {
		this.stickerPicker.close();
	}

	public boolean isBadgeStylePickerOpen() {
		return this.badgeStylePicker.isOpen();
	}

	public void closeBadgeStylePicker() {
		this.badgeStylePicker.close();
	}

	public ItemBadgeStylePicker badgeStylePicker() {
		return this.badgeStylePicker;
	}

	public boolean isInkColorPickerOpen() {
		return this.inkColorPicker.isOpen();
	}

	public void closeInkColorPicker() {
		this.inkColorPicker.close();
	}

	public InkColorPicker inkColorPicker() {
		return this.inkColorPicker;
	}

	public boolean isStyleBookmarkDrawerOpen() {
		return this.styleBookmarkDrawer.isOpen();
	}

	public void closeStyleBookmarkDrawer() {
		this.styleBookmarkDrawer.close();
	}

	public StyleBookmarkDrawer styleBookmarkDrawer() {
		return this.styleBookmarkDrawer;
	}

	public void setPresentationMode(boolean presentationMode) {
		this.presentationMode = presentationMode;
		if (presentationMode) {
			this.editMode = false;
		}
	}

	public Rect editBtnRect() {
		return this.edgeLayout.editBtnRect;
	}

	public Rect watchBtnRect() {
		return this.edgeLayout.watchBtnRect;
	}

	public Rect toolSelRect() {
		return this.edgeLayout.toolSelRect;
	}

	public Rect toolPenRect() {
		return this.edgeLayout.toolPenRect;
	}

	public Rect toolArrowRect() {
		return this.edgeLayout.toolArrowRect;
	}

	public Rect toolEraserRect() {
		return this.edgeLayout.toolEraserRect;
	}

	public Rect toolUndoRect() {
		return this.edgeLayout.toolUndoRect;
	}

	public Rect toolColorRect() {
		return this.edgeLayout.toolColorRect;
	}

	public Rect nextCurlRect() {
		return this.nextCurlRect;
	}

	public Rect allStoriesTabRect() {
		return this.edgeLayout.allStoriesTabRect;
	}

	public Rect stickerPickerRect() {
		return this.stickerPicker.pickerRect();
	}

	public Rect momentPasteStoryRect() {
		return this.momentPasteStoryRect;
	}

	public DeskNotesPileWidget deskNotesPileWidget() {
		return this.deskNotesPileWidget;
	}

	public boolean isDeskPileOpen() {
		return this.deskNotesPileWidget.isOpen();
	}

	public void closeDeskPile() {
		this.deskNotesPileWidget.close();
	}

	public FrameStylePicker frameStylePicker() {
		return this.frameStylePicker;
	}

	public boolean isFrameStylePickerOpen() {
		return this.frameStylePicker.isOpen();
	}

	public void closeFrameStylePicker() {
		this.frameStylePicker.close();
	}

	public void reloadCustomAssets(Path libraryRoot, SbClipTexturePlayer player) {
		if (player != null) {
			player.clearCustomAssetCache();
		}
		this.stickerCatalog.refresh(libraryRoot);
		this.frameStylePicker.refreshChoices(libraryRoot);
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
		return this.stickerPicker.firstCustomPackTabRect();
	}

	public Optional<Rect> stickerPackTabRect(String packId) {
		return this.stickerPicker.packTabRect(packId);
	}

	public Optional<Rect> firstStickerChoiceRect() {
		return this.stickerPicker.firstChoiceRect();
	}

	public void render(
			GuiDraw graphics,
			Font font,
			DraftCLayout layout,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			PageMusicPlayer musicPlayer,
			PageFlipAnimator flipAnimator,
			boolean allowTooltips,
			int mouseX,
			int mouseY) {
		this.clipControlHits.clear();
		this.captionHits.clear();
		this.cardFlipHits.clear();
		this.cardBackNoteHits.clear();
		this.mediaZoomHits.clear();
		this.compareSliderHits.clear();
		this.pipNoteRenderer.clearHitRegions();
		long nowNanos = System.nanoTime();
		if (this.lastFlipNanos != 0L) {
			double dtSec = Math.max(0.0, Math.min(0.05, (nowNanos - this.lastFlipNanos) / 1_000_000_000.0));
			this.cardFlipAnimator.update(dtSec);
		}
		this.lastFlipNanos = nowNanos;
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

		// Top story tabs migrated to the slide-out BookshelfDrawer; keep book top edge clean
		this.storyBookmarkHits.clear();
		this.edgeLayout.allStoriesTabRect = new Rect(0, 0, 0, 0);
		this.edgeLayout.newStoryTabRect = new Rect(0, 0, 0, 0);

		BookCoverStyle coverStyle = controller.activeCoverStyle();
		PaperStyle paperStyle = controller.activePaperStyle();
		int ribbonColor = resolveRibbonColor(controller, entry);
		if (!this.presentationMode) {
			this.styleBookmarkDrawer.renderTabs(graphics, layout.bookCover(), coverStyle, paperStyle, mouseX, mouseY);
		}
		if (!this.presentationMode && controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK) {
			BookEdgeToolbarRenderer.renderRightEdgeQuillTabs(
					graphics, layout.bookCover(), coverStyle, controller,
					this.editMode, this.onStartStoryPlayback != null, this.inkColorPicker,
					this.edgeLayout, mouseX, mouseY);
		} else {
			this.edgeLayout.editBtnRect = new Rect(0, 0, 0, 0);
			this.edgeLayout.watchBtnRect = new Rect(0, 0, 0, 0);
			this.edgeLayout.toolSelRect = new Rect(0, 0, 0, 0);
			this.edgeLayout.toolPenRect = new Rect(0, 0, 0, 0);
			this.edgeLayout.toolArrowRect = new Rect(0, 0, 0, 0);
			this.edgeLayout.toolEraserRect = new Rect(0, 0, 0, 0);
			this.edgeLayout.toolUndoRect = new Rect(0, 0, 0, 0);
			this.edgeLayout.toolColorRect = new Rect(0, 0, 0, 0);
		}
		SlateTheme.drawPhysicalBook(graphics, layout, coverStyle, paperStyle, ribbonColor);

		// Subtle grip dots on the book spine when hovering the movable cover/spine area
		boolean hoverBookDrag = allowTooltips && BookLayoutCalculator.isBookDragHandle(layout, mouseX, mouseY);
		Rect sp = layout.spine();
		int gripX = sp.x() + sp.width() / 2 - 1;
		int gripY = sp.y() + 5;
		int gripCol = hoverBookDrag ? SlateTheme.ACCENT_CYAN : 0x55CBD5E1;
		for (int g = 0; g < 3; g++) {
			graphics.fill(gripX, gripY + g * 3, gripX + 2, gripY + g * 3 + 1, gripCol);
		}

		if (controller.viewMode() == AlbumSessionController.ViewMode.MOMENTS) {
			renderMomentsViewerSpread(graphics, font, layout, controller, player, musicPlayer, entry, paperStyle, mouseX, mouseY);
		} else {
			CanvasBook book = controller.activeBook();
			int leftIdx = controller.leftPageIndex();
			int rightIdx = controller.rightPageIndex();
			boolean pageTooltips = allowTooltips
					&& !this.stickerPicker.isOpen()
					&& !this.badgeStylePicker.isOpen()
					&& !this.inkColorPicker.isOpen()
					&& !this.styleBookmarkDrawer.isOpen();

			if (leftIdx < book.pageCount()) {
				renderPageContent(graphics, font, layout.leftPage(), book.page(leftIdx), leftIdx, controller, player, musicPlayer, entry, paperStyle, true, pageTooltips, mouseX, mouseY);
			}
			if (rightIdx < book.pageCount()) {
				renderPageContent(graphics, font, layout.rightPage(), book.page(rightIdx), rightIdx, controller, player, musicPlayer, entry, paperStyle, false, pageTooltips, mouseX, mouseY);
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

			// Live stroke preview while drawing freehand pen (dot or line) or arrow
			if (this.drawingPage == leftIdx || this.drawingPage == rightIdx) {
				Rect pageRect = this.drawingPage == leftIdx ? layout.leftPage() : layout.rightPage();
				int intThick = Math.max(1, Math.round(this.inkColorPicker.brushThickness()));
				int ink = this.inkColorPicker.activeColor();
				if (this.drawingTool == StrokeTool.PEN) {
					if (this.activeFreehandPts.size() == 1) {
						StrokePoint p = this.activeFreehandPts.get(0);
						SlateTheme.drawDot(graphics,
								BookLayoutCalculator.pageToScreenX(pageRect, p.x()),
								BookLayoutCalculator.pageToScreenY(pageRect, p.y()),
								intThick, ink);
					} else if (this.activeFreehandPts.size() >= 2) {
						for (int i = 1; i < this.activeFreehandPts.size(); i++) {
							StrokePoint a = this.activeFreehandPts.get(i - 1);
							StrokePoint b = this.activeFreehandPts.get(i);
							SlateTheme.drawLine(graphics,
									BookLayoutCalculator.pageToScreenX(pageRect, a.x()),
									BookLayoutCalculator.pageToScreenY(pageRect, a.y()),
									BookLayoutCalculator.pageToScreenX(pageRect, b.x()),
									BookLayoutCalculator.pageToScreenY(pageRect, b.y()),
									intThick, ink);
						}
					}
				} else if (this.drawingTool == StrokeTool.ARROW && this.drawStartPt != null && this.drawCurPt != null) {
					int x0 = BookLayoutCalculator.pageToScreenX(pageRect, this.drawStartPt.x());
					int y0 = BookLayoutCalculator.pageToScreenY(pageRect, this.drawStartPt.y());
					int x1 = BookLayoutCalculator.pageToScreenX(pageRect, this.drawCurPt.x());
					int y1 = BookLayoutCalculator.pageToScreenY(pageRect, this.drawCurPt.y());
					if (Math.hypot(x1 - x0, y1 - y0) < 4.0) {
						SlateTheme.drawDot(graphics, x0, y0, intThick, ink);
					} else {
						drawArrowStroke(graphics, pageRect, this.drawStartPt, this.drawCurPt, intThick, ink);
					}
				}
			}
		}

		if (flipAnimator != null) {
			flipAnimator.render(graphics, layout, paperStyle);
		}

		boolean allowEdgeTooltips = allowTooltips
				&& !this.stickerPicker.isOpen()
				&& !this.badgeStylePicker.isOpen()
				&& !this.frameStylePicker.isOpen()
				&& !this.inkColorPicker.isOpen()
				&& !this.deskNotesPileWidget.isOpen();
		if (!this.presentationMode) {
			this.styleBookmarkDrawer.renderDrawer(graphics, font, layout, controller, allowEdgeTooltips, mouseX, mouseY);
			if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK) {
				this.deskNotesPileWidget.renderPileIcon(
						graphics, font, layout, graphics.guiWidth(), graphics.guiHeight(), allowEdgeTooltips, mouseX, mouseY);
			}
		}

		if (this.inkColorPicker.isOpen()) {
			this.inkColorPicker.render(graphics, font, layout, mouseX, mouseY);
		}
		if (this.stickerPicker.isOpen()) {
			this.stickerPicker.render(graphics, font, controller, layout, player, mouseX, mouseY);
		}
		if (this.badgeStylePicker.isOpen()) {
			this.badgeStylePicker.render(graphics, font, controller, layout, player, mouseX, mouseY);
		}
		if (this.frameStylePicker.isOpen()) {
			this.frameStylePicker.render(graphics, font, controller, layout, player, mouseX, mouseY);
		}
		if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK
				&& this.deskNotesPileWidget.isOpen()) {
			this.deskNotesPileWidget.renderPopoverOverlay(
					graphics, font, graphics.guiWidth(), graphics.guiHeight(), mouseX, mouseY);
		}

		if (allowTooltips && !this.inkColorPicker.isOpen() && !this.stickerPicker.isOpen()
				&& !this.badgeStylePicker.isOpen() && !this.frameStylePicker.isOpen()
				&& !this.styleBookmarkDrawer.isOpen()
				&& !this.deskNotesPileWidget.isOpen()
				&& controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK) {
			BookEdgeToolbarRenderer.renderRightEdgeTooltip(
					graphics, font, layout, this.editMode, this.edgeLayout, mouseX, mouseY);
		}

		boolean anyPopupOpen = this.inkColorPicker.isOpen()
				|| this.stickerPicker.isOpen()
				|| this.badgeStylePicker.isOpen()
				|| this.frameStylePicker.isOpen()
				|| this.styleBookmarkDrawer.isOpen()
				|| this.deskNotesPileWidget.isOpen();
		if (this.editMode && allowTooltips && !anyPopupOpen && !layout.timelineRail().contains(mouseX, mouseY)) {
			String hintText = SlateTheme.ellipsize(
					font,
					Component.translatable("melt_tape.book.hint_edit").getString(),
					Math.max(40, layout.bookCover().width() - 8));
			int hx = layout.bookCover().x() + Math.max(2, (layout.bookCover().width() - font.width(hintText)) / 2);
			int hy = Math.min(layout.bookCover().bottom() + 11, layout.timelineRail().y() - 10);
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

	private void renderPageContent(
			GuiDraw graphics,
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
			boolean allowTooltips,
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
			BookEdgeToolbarRenderer.drawEditorialHeaderRule(graphics, pageRect, paper);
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
			String sub = story != null ? formatMomentCount(controller.storyEntryCount(story.id)) : "";
			String leftMeta = SlateTheme.ellipsize(font, sub, Math.max(24, pageRect.width() - musicW - 20));
			SlateTheme.drawPaperText(graphics, font, leftMeta, pageRect.x() + 8, pageRect.y() + 5, paper.textMuted(), paper);
			BookEdgeToolbarRenderer.drawEditorialHeaderRule(graphics, pageRect, paper);
		}

		// Render widgets
		HitCollector widgetHits = new HitCollector(
				this.clipControlHits, this.captionHits, this.cardFlipHits,
				this.cardBackNoteHits, this.mediaZoomHits, this.compareSliderHits);
		for (CanvasWidget widget : page.widgets) {
			Rect box = widgetScreenRect(pageRect, widget);
			BookWidgetRenderer.renderWidget(
					graphics, font, box, pageIndex, widget, controller, player, entry, paper,
					this.editMode, allowTooltips, mouseX, mouseY,
					this.cardFlipAnimator, this.cardBackRenderer, this.pipNoteRenderer,
					this.stickerCatalog, widgetHits);
		}

		// Render drawn strokes (freehand pen, dots, and arrows) + eraser hover highlight
		boolean eraserHoveringPage = this.editMode
				&& controller.activeTool() == AlbumSessionController.Tool.ERASER
				&& allowTooltips
				&& pageRect.contains(mouseX, mouseY);
		Set<String> hoveredEraseIds = eraserHoveringPage
				? new HashSet<>(StrokeHitTester.findHitStrokeIds(
						page.strokes,
						BookLayoutCalculator.screenToPageX(pageRect, mouseX),
						BookLayoutCalculator.screenToPageY(pageRect, mouseY),
						pageRect.width(), pageRect.height(), 7.0))
				: Set.of();

		for (DrawStroke stroke : page.strokes) {
			List<StrokePoint> pts = stroke.points;
			if (pts == null || pts.isEmpty()) {
				continue;
			}
			int intThick = Math.max(1, Math.round(stroke.thickness));
			boolean eraseHighlight = stroke.id != null && hoveredEraseIds.contains(stroke.id);
			if (pts.size() == 1 && stroke.tool != StrokeTool.ARROW) {
				int px = BookLayoutCalculator.pageToScreenX(pageRect, pts.get(0).x());
				int py = BookLayoutCalculator.pageToScreenY(pageRect, pts.get(0).y());
				if (eraseHighlight) {
					SlateTheme.drawDot(graphics, px, py, intThick + 3, 0xAAEF4444);
				}
				SlateTheme.drawDot(graphics, px, py, intThick, stroke.argbColor);
				continue;
			}
			for (int i = 1; i < pts.size(); i++) {
				StrokePoint a = pts.get(i - 1);
				StrokePoint b = pts.get(i);
				if (stroke.tool == StrokeTool.ARROW && i == pts.size() - 1) {
					if (eraseHighlight) {
						drawArrowStroke(graphics, pageRect, a, b, intThick + 2, 0xAAEF4444);
					}
					drawArrowStroke(graphics, pageRect, a, b, intThick, stroke.argbColor);
				} else {
					int x0 = BookLayoutCalculator.pageToScreenX(pageRect, a.x());
					int y0 = BookLayoutCalculator.pageToScreenY(pageRect, a.y());
					int x1 = BookLayoutCalculator.pageToScreenX(pageRect, b.x());
					int y1 = BookLayoutCalculator.pageToScreenY(pageRect, b.y());
					if (eraseHighlight) {
						SlateTheme.drawLine(graphics, x0, y0, x1, y1, intThick + 3, 0xAAEF4444);
					}
					SlateTheme.drawLine(graphics, x0, y0, x1, y1, intThick, stroke.argbColor);
				}
			}
		}

		if (eraserHoveringPage) {
			graphics.outline(mouseX - 7, mouseY - 7, 14, 14, 0xCCEF4444);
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
				BookEdgeToolbarRenderer.drawPageCornerCurl(graphics, font, this.prevCurlRect, true, "◀",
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
			BookEdgeToolbarRenderer.drawPageCornerCurl(graphics, font, this.nextCurlRect, false, hasNext ? "▶" : "+",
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

	public boolean mouseScrolled(
			double mouseX,
			double mouseY,
			double verticalAmount,
			AlbumSessionController controller) {
		if (this.frameStylePicker.isOpen()) {
			return this.frameStylePicker.mouseScrolled(mouseX, mouseY, verticalAmount);
		}
		if (this.deskNotesPileWidget.isOpen()
				&& this.deskNotesPileWidget.mouseScrolled(mouseX, mouseY, verticalAmount)) {
			return true;
		}
		if (this.badgeStylePicker.isOpen()) {
			return this.badgeStylePicker.mouseScrolled(mouseX, mouseY, verticalAmount);
		}
		if (this.inkColorPicker.isOpen() && this.inkColorPicker.pickerRect().contains((int) mouseX, (int) mouseY)) {
			return true;
		}
		if (this.styleBookmarkDrawer.isOpen() && this.styleBookmarkDrawer.drawerRect().contains((int) mouseX, (int) mouseY)) {
			return true;
		}
		if (this.stickerPicker.mouseScrolled(mouseX, mouseY, verticalAmount)) {
			return true;
		}
		if (controller != null && verticalAmount != 0.0) {
			for (int i = this.mediaZoomHits.size() - 1; i >= 0; i--) {
				MediaZoomHit hit = this.mediaZoomHits.get(i);
				double[] local = WidgetHandleRenderer.screenToLocal(hit.widgetBox(), hit.rotationDeg(), mouseX, mouseY);
				if (hit.imgRect().contains(local[0], local[1])) {
					Optional<CanvasWidget> found = controller.findWidget(hit.pageIndex(), hit.widgetId());
					if (found.isPresent()) {
						double ax = (local[0] - hit.imgRect().x()) / Math.max(1.0, hit.imgRect().width());
						double ay = (local[1] - hit.imgRect().y()) / Math.max(1.0, hit.imgRect().height());
						double factor = verticalAmount > 0 ? 1.20 : (1.0 / 1.20);
						MediaZoomCrop next = MediaZoomCrop.fromProperties(found.get().properties).zoomBy(factor, ax, ay);
						controller.updateWidgetZoom(hit.pageIndex(), hit.widgetId(), next);
						return true;
					}
				}
			}
		}
		return false;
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
			ConfirmDialogOverlay confirmDialog,
			Font font,
			int screenW,
			int screenH) {
		if (this.frameStylePicker.isOpen()) {
			return this.frameStylePicker.mouseClicked(mouseX, mouseY, button, controller, player);
		}
		if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK
				&& this.deskNotesPileWidget.isOpen()
				&& this.deskNotesPileWidget.mouseClicked(mouseX, mouseY, button, controller)) {
			return true;
		}
		if (this.badgeStylePicker.isOpen()) {
			return this.badgeStylePicker.mouseClicked(mouseX, mouseY, button, owner, controller, player, inlineEditor);
		}
		if (this.inkColorPicker.isOpen()) {
			return this.inkColorPicker.mouseClicked(mouseX, mouseY, button, owner, inlineEditor);
		}
		if (this.stickerPicker.isOpen()) {
			return this.stickerPicker.mouseClicked((int) mouseX, (int) mouseY, button, controller, layout, player);
		}

		if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK
				&& this.deskNotesPileWidget.mouseClicked(mouseX, mouseY, button, controller)) {
			return true;
		}

		if (this.styleBookmarkDrawer.mouseClicked(mouseX, mouseY, button, controller)) {
			this.inkColorPicker.close();
			this.stickerPicker.close();
			this.badgeStylePicker.close();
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

		if (button == InputConstants.MOUSE_BUTTON_LEFT && this.edgeLayout.allStoriesTabRect.contains(mouseX, mouseY)) {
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

		if (button == InputConstants.MOUSE_BUTTON_LEFT && this.edgeLayout.newStoryTabRect.contains(mouseX, mouseY)) {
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
				if (this.momentNoteRect.contains(mouseX, mouseY) && inlineEditor != null) {
					ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);
					if (entry != null) {
						inlineEditor.open(
								owner,
								Component.translatable("melt_tape.moment.edit_note"),
								entry.caption != null ? entry.caption : "",
								160,
								controller::updateSelectedEntryCaption);
						JournalSounds.playClick();
						return true;
					}
				}
				if (this.momentTagsRect.contains(mouseX, mouseY) && inlineEditor != null) {
					ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);
					if (entry != null) {
						String currentTags = entry.tags != null ? String.join(", ", entry.tags) : "";
						inlineEditor.open(
								owner,
								Component.translatable("melt_tape.moment.edit_tags"),
								currentTags,
								120,
								controller::updateSelectedEntryTags);
						JournalSounds.playClick();
						return true;
					}
				}
				for (BookmarkHit chip : this.momentStoryChipHits) {
					if (chip.rect().contains(mouseX, mouseY)) {
						controller.openStoryBook(chip.storyId());
						if (flipAnimator != null) {
							flipAnimator.trigger(1);
						}
						JournalSounds.playClick();
						return true;
					}
				}
				if (this.momentPasteStoryRect.contains(mouseX, mouseY) && contextMenu != null) {
					ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);
					if (entry != null) {
						BookContextMenuBuilder.openPasteIntoStoryMenu(entry.id, (int) mouseX, (int) mouseY, owner, controller,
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
			if (!this.editMode && this.edgeLayout.watchBtnRect.contains(mouseX, mouseY) && this.onStartStoryPlayback != null) {
				JournalSounds.playClick();
				this.onStartStoryPlayback.run();
				return true;
			}
			if (this.edgeLayout.editBtnRect.contains(mouseX, mouseY)) {
				this.editMode = !this.editMode;
				this.inkColorPicker.close();
				controller.setActiveTool(AlbumSessionController.Tool.SELECT);
				JournalSounds.playClick();
				return true;
			}
			if (this.editMode) {
				if (this.edgeLayout.toolSelRect.contains(mouseX, mouseY)) {
					this.inkColorPicker.close();
					controller.setActiveTool(AlbumSessionController.Tool.SELECT);
					JournalSounds.playClick();
					return true;
				}
				if (this.edgeLayout.toolPenRect.contains(mouseX, mouseY)) {
					controller.setActiveTool(AlbumSessionController.Tool.PEN);
					JournalSounds.playClick();
					return true;
				}
				if (this.edgeLayout.toolArrowRect.contains(mouseX, mouseY)) {
					controller.setActiveTool(AlbumSessionController.Tool.ARROW);
					JournalSounds.playClick();
					return true;
				}
				if (this.edgeLayout.toolEraserRect.contains(mouseX, mouseY)) {
					this.inkColorPicker.close();
					controller.setActiveTool(AlbumSessionController.Tool.ERASER);
					JournalSounds.playClick();
					return true;
				}
				if (this.edgeLayout.toolUndoRect.contains(mouseX, mouseY)) {
					if (controller.undo()) {
						JournalSounds.playClick();
					}
					return true;
				}
				if (this.edgeLayout.toolColorRect.contains(mouseX, mouseY)) {
					this.styleBookmarkDrawer.close();
					this.stickerPicker.close();
					this.badgeStylePicker.close();
					if (this.inkColorPicker.isOpen()) {
						this.inkColorPicker.close();
					} else {
						this.inkColorPicker.open(this.edgeLayout.toolColorRect);
					}
					JournalSounds.playClick();
					return true;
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
							BookWidgetRenderer.resolveMediaCaption(ch.widget(), entry),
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

		// Allow grabbing handles/rotate knobs of the currently selected widget even if protruding past page edge
		if (this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT
				&& controller.activeTool() == AlbumSessionController.Tool.SELECT
				&& !controller.selectedWidgetId().isEmpty()) {
			int leftIdx = controller.leftPageIndex();
			int rightIdx = controller.rightPageIndex();
			for (int pIdx : new int[] {leftIdx, rightIdx}) {
				if (pIdx < 0 || pIdx >= controller.activeBook().pageCount()) {
					continue;
				}
				Rect pRect = pIdx == leftIdx ? layout.leftPage() : layout.rightPage();
				for (CanvasWidget w : controller.activeBook().page(pIdx).widgets) {
					if (Objects.equals(w.id, controller.selectedWidgetId())) {
						Rect box = widgetScreenRect(pRect, w);
						HandleHit hit = WidgetHandleRenderer.hitTest(box, w.rotationDeg, mouseX, mouseY, true);
						if (hit != HandleHit.NONE && hit != HandleHit.BODY) {
							this.activeDragWidgetId = w.id;
							this.activeDragPage = pIdx;
							this.activeHandle = hit;
							this.dragStartMouseX = mouseX;
							this.dragStartMouseY = mouseY;
							this.origWidgetX = w.x;
							this.origWidgetY = w.y;
							this.origWidgetW = w.width;
							this.origWidgetH = w.height;
							return true;
						}
						break;
					}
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

		// Eraser tool: click or drag across strokes to erase them
		if (this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT
				&& controller.activeTool() == AlbumSessionController.Tool.ERASER) {
			double nx = BookLayoutCalculator.screenToPageX(pageRect, mouseX);
			double ny = BookLayoutCalculator.screenToPageY(pageRect, mouseY);
			this.erasingPage = pageIndex;
			this.lastEraseNx = nx;
			this.lastEraseNy = ny;
			this.erasedAnyInGesture = false;
			List<String> hitIds = StrokeHitTester.findHitStrokeIds(
					page.strokes, nx, ny, pageRect.width(), pageRect.height(), 7.0);
			if (!hitIds.isEmpty() && controller.eraseStrokesByIds(pageIndex, hitIds, false)) {
				this.erasedAnyInGesture = true;
				JournalSounds.playClick();
			}
			return true;
		}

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

		// Interactive buttons inside expanded/collapsed pip_note widgets (disabled in Edit Mode so collapsed chips can be selected & dragged)
		if (!this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT
				&& this.pipNoteRenderer.handleControlClick(mouseX, mouseY, controller)) {
			return true;
		}

		// Card flip corner button & back-of-card editable note
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			for (int i = this.cardFlipHits.size() - 1; i >= 0; i--) {
				CardFlipHit hit = this.cardFlipHits.get(i);
				double[] local = WidgetHandleRenderer.screenToLocal(hit.widgetBox(), hit.rotationDeg(), mouseX, mouseY);
				if (hit.localRect().contains(local[0], local[1])) {
					this.cardFlipAnimator.toggle(hit.widgetId());
					JournalSounds.playPageTurn();
					return true;
				}
			}
			if (inlineEditor != null) {
				for (int i = this.cardBackNoteHits.size() - 1; i >= 0; i--) {
					CardBackNoteHit hit = this.cardBackNoteHits.get(i);
					double[] local = WidgetHandleRenderer.screenToLocal(hit.widgetBox(), hit.rotationDeg(), mouseX, mouseY);
					if (hit.localRect().contains(local[0], local[1])) {
						inlineEditor.openInPlace(
								owner,
								hit.localRect(),
								controller.activePaperStyle(),
								hit.currentNote(),
								300,
								true,
								nextNote -> controller.updateWidgetBackNote(hit.pageIndex(), hit.widget().id, nextNote));
						return true;
					}
				}
			}
		}

		// Before/After comparison slider drag
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			for (int i = this.compareSliderHits.size() - 1; i >= 0; i--) {
				CompareSliderHit hit = this.compareSliderHits.get(i);
				double[] local = WidgetHandleRenderer.screenToLocal(hit.widgetBox(), hit.rotationDeg(), mouseX, mouseY);
				if (hit.fitRect().contains(local[0], local[1])) {
					Optional<CanvasWidget> found = controller.findWidget(hit.pageIndex(), hit.widgetId());
					double curSplit = found.map(w -> BeforeAfterSlider.split(w.properties))
							.orElse(BeforeAfterSlider.DEFAULT_SPLIT);
					int splitPx = hit.fitRect().x() + (int) Math.round(hit.fitRect().width() * curSplit);
					if (!this.editMode || Math.abs(local[0] - splitPx) <= 10.0) {
						this.activeCompareSlider = hit;
						updateCompareSplit(hit, local[0], controller);
						return true;
					}
				}
			}
		}

		// In-card media zoom badge reset (LMB) & pan-while-zoomed (MMB always, or LMB in view mode)
		if (button == InputConstants.MOUSE_BUTTON_LEFT || button == InputConstants.MOUSE_BUTTON_MIDDLE) {
			for (int i = this.mediaZoomHits.size() - 1; i >= 0; i--) {
				MediaZoomHit hit = this.mediaZoomHits.get(i);
				double[] local = WidgetHandleRenderer.screenToLocal(hit.widgetBox(), hit.rotationDeg(), mouseX, mouseY);
				if (button == InputConstants.MOUSE_BUTTON_LEFT
						&& hit.resetBadgeRect().width() > 0
						&& hit.resetBadgeRect().contains(local[0], local[1])) {
					controller.updateWidgetZoom(hit.pageIndex(), hit.widgetId(), MediaZoomCrop.IDENTITY);
					JournalSounds.playClick();
					return true;
				}
				if (hit.imgRect().contains(local[0], local[1])) {
					Optional<CanvasWidget> found = controller.findWidget(hit.pageIndex(), hit.widgetId());
					if (found.isPresent() && MediaZoomCrop.fromProperties(found.get().properties).isZoomed()
							&& (button == InputConstants.MOUSE_BUTTON_MIDDLE || !this.editMode)) {
						this.panningMedia = true;
						this.panPageIndex = hit.pageIndex();
						this.panWidgetId = hit.widgetId();
						this.panImgRect = hit.imgRect();
						this.panWidgetBox = hit.widgetBox();
						this.panRotationDeg = hit.rotationDeg();
						this.panLastLocalX = local[0];
						this.panLastLocalY = local[1];
						return true;
					}
				}
			}
		}

		// Hit test widgets top-to-bottom using rotation-aware hit testing
		for (int i = page.widgets.size() - 1; i >= 0; i--) {
			CanvasWidget widget = page.widgets.get(i);
			Rect box = widgetScreenRect(pageRect, widget);
			boolean selected = Objects.equals(widget.id, controller.selectedWidgetId());
			HandleHit hit = WidgetHandleRenderer.hitTest(box, widget.rotationDeg, mouseX, mouseY, this.editMode && selected);
			if (hit != HandleHit.NONE) {
				if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
					BookContextMenuBuilder.openWidgetContextMenu(pageIndex, box, widget, (int) mouseX, (int) mouseY,
							owner, controller, player, inlineEditor, contextMenu, font, screenW, screenH,
							menuCallbacks(controller));
					return true;
				}
				// Double-click any text, text-badge sticker, or pip_note edits it natively in place
				boolean editableSticker = "sticker".equals(widget.typeId)
						&& widget.properties.getOrDefault("assetId", "").isBlank()
						&& widget.properties.getOrDefault("embeddedHash", "").isBlank();
				if (doubleClick && button == InputConstants.MOUSE_BUTTON_LEFT && inlineEditor != null
						&& ("text".equals(widget.typeId) || editableSticker || "pip_note".equals(widget.typeId))) {
					boolean multiline = !"sticker".equals(widget.typeId);
					int targetPage = pageIndex;
					if ("pip_note".equals(widget.typeId)) {
						PipNoteData pip = PipNoteData.fromProperties(widget.properties);
						String initial = pip.isSign()
								? String.join("\n", pip.activeSignLines())
								: pip.currentPageText();
						inlineEditor.openInPlace(
								owner,
								box,
								controller.activePaperStyle(),
								initial,
								256,
								true,
								nextText -> {
									PipNoteData updated = pip.isSign()
											? pip.withActiveSignText(nextText)
											: pip.withCurrentPageText(nextText);
									controller.updatePipNoteData(targetPage, widget.id, updated);
								});
					} else {
						inlineEditor.openInPlace(
								owner,
								box,
								controller.activePaperStyle(),
								widget.properties.getOrDefault("text", ""),
								multiline ? 600 : 64,
								multiline,
								nextText -> controller.updateWidgetText(targetPage, widget.id, nextText));
					}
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
			BookContextMenuBuilder.openPageContextMenu(pageIndex, pageRect, (int) mouseX, (int) mouseY,
					owner, controller, player, inlineEditor, contextMenu, confirmDialog, font, screenW, screenH,
					menuCallbacks(controller));
			return true;
		}

		if (this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT) {
			controller.setSelectedWidgetId("");
			return true;
		}
		return false;
	}

	public boolean mouseDragged(double mouseX, double mouseY, DraftCLayout layout, AlbumSessionController controller) {
		if (this.activeCompareSlider != null) {
			double[] local = WidgetHandleRenderer.screenToLocal(
					this.activeCompareSlider.widgetBox(), this.activeCompareSlider.rotationDeg(), mouseX, mouseY);
			updateCompareSplit(this.activeCompareSlider, local[0], controller);
			return true;
		}
		if (this.panningMedia) {
			double[] local = WidgetHandleRenderer.screenToLocal(this.panWidgetBox, this.panRotationDeg, mouseX, mouseY);
			double dx = (local[0] - this.panLastLocalX) / Math.max(1.0, this.panImgRect.width());
			double dy = (local[1] - this.panLastLocalY) / Math.max(1.0, this.panImgRect.height());
			this.panLastLocalX = local[0];
			this.panLastLocalY = local[1];
			controller.findWidget(this.panPageIndex, this.panWidgetId).ifPresent(w -> {
				MediaZoomCrop next = MediaZoomCrop.fromProperties(w.properties).panBy(dx, dy);
				controller.updateWidgetZoom(this.panPageIndex, this.panWidgetId, next);
			});
			return true;
		}
		if (this.inkColorPicker.mouseDragged(mouseX, mouseY)) {
			return true;
		}
		if (this.erasingPage >= 0) {
			int leftIdx = controller.leftPageIndex();
			int rightIdx = controller.rightPageIndex();
			int targetPage = this.erasingPage;
			if (this.erasingPage == leftIdx && layout.rightPage().contains(mouseX, mouseY)
					&& rightIdx < controller.activeBook().pageCount()) {
				targetPage = rightIdx;
			} else if (this.erasingPage == rightIdx && layout.leftPage().contains(mouseX, mouseY)) {
				targetPage = leftIdx;
			}
			Rect pageRect = targetPage == leftIdx ? layout.leftPage() : layout.rightPage();
			double nx = BookLayoutCalculator.screenToPageX(pageRect, mouseX);
			double ny = BookLayoutCalculator.screenToPageY(pageRect, mouseY);
			if (targetPage != this.erasingPage) {
				this.erasingPage = targetPage;
				this.lastEraseNx = nx;
				this.lastEraseNy = ny;
			}
			ScrapbookPage page = controller.activeBook().page(this.erasingPage);
			List<String> hitIds = StrokeHitTester.findHitStrokeIdsAlongSegment(
					page.strokes, this.lastEraseNx, this.lastEraseNy, nx, ny,
					pageRect.width(), pageRect.height(), 7.0);
			if (!hitIds.isEmpty() && controller.eraseStrokesByIds(this.erasingPage, hitIds, false)) {
				if (!this.erasedAnyInGesture) {
					JournalSounds.playClick();
				}
				this.erasedAnyInGesture = true;
			}
			this.lastEraseNx = nx;
			this.lastEraseNy = ny;
			return true;
		}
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
					if (Math.hypot(pt.x() - last.x(), pt.y() - last.y()) >= 0.004) {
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
					this.origWidgetX = AlbumSessionController.clampWidgetX(nx, this.origWidgetW);
					this.origWidgetY = AlbumSessionController.clampWidgetY(ny, this.origWidgetH);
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
				controller.setWidgetRotation(this.activeDragPage, this.activeDragWidgetId,
						AlbumSessionController.snapRotation(angleDeg));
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
		String typeId = controller.findWidget(this.activeDragPage, this.activeDragWidgetId)
				.map(w -> w.typeId)
				.orElse("");
		double minW = AlbumSessionController.minWidgetWidth(typeId);
		double minH = AlbumSessionController.minWidgetHeight(typeId);
		NormalizedBounds bounds = AlbumSessionController.calculateCornerResize(
				this.origWidgetX, this.origWidgetY, this.origWidgetW, this.origWidgetH,
				dxNorm, dyNorm, dragLeft, dragTop, minW, minH);
		controller.resizeWidgetBounds(
				this.activeDragPage, this.activeDragWidgetId,
				bounds.x(), bounds.y(), bounds.width(), bounds.height());
	}

	public boolean mouseReleased(AlbumSessionController controller) {
		if (this.activeCompareSlider != null) {
			this.activeCompareSlider = null;
			return true;
		}
		if (this.panningMedia) {
			this.panningMedia = false;
			return true;
		}
		if (this.inkColorPicker.mouseReleased()) {
			return true;
		}
		if (this.erasingPage >= 0) {
			if (this.erasedAnyInGesture) {
				controller.commitCurrentGesture();
			}
			this.erasingPage = -1;
			this.erasedAnyInGesture = false;
			return true;
		}
		if (this.drawingPage >= 0) {
			float thickness = this.inkColorPicker.brushThickness();
			int color = this.inkColorPicker.activeColor();
			if (this.drawingTool == StrokeTool.PEN && !this.activeFreehandPts.isEmpty()) {
				if (this.drawCurPt != null) {
					StrokePoint last = this.activeFreehandPts.get(this.activeFreehandPts.size() - 1);
					if (Math.hypot(this.drawCurPt.x() - last.x(), this.drawCurPt.y() - last.y()) > 0.001) {
						this.activeFreehandPts.add(this.drawCurPt);
					}
				}
				controller.addStroke(this.drawingPage, new DrawStroke(
						controller.nextWidgetId("pen"),
						StrokeTool.PEN,
						color,
						thickness,
						List.copyOf(this.activeFreehandPts)));
			} else if (this.drawingTool == StrokeTool.ARROW && this.drawStartPt != null && this.drawCurPt != null) {
				float dist = (float) Math.hypot(this.drawCurPt.x() - this.drawStartPt.x(), this.drawCurPt.y() - this.drawStartPt.y());
				if (dist > 0.02f) {
					controller.addStroke(this.drawingPage, new DrawStroke(
							controller.nextWidgetId("stroke"),
							StrokeTool.ARROW,
							color,
							thickness,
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

	private MenuCallbacks menuCallbacks(AlbumSessionController controller) {
		return new MenuCallbacks(
				this.frameStylePicker,
				this.stickerPicker,
				this.badgeStylePicker,
				this.deskNotesPileWidget,
				this.cardFlipAnimator,
				this.entryTitleRect,
				this.onOpenLightbox != null,
				(pIdx, wId) -> openLightboxForSpread(controller, pIdx, wId),
				BookCanvasPanel::exportSelectedClip);
	}

	public void setOnOpenLightbox(BiConsumer<List<LightboxItem>, Integer> callback) {
		this.onOpenLightbox = callback;
	}

	public void setOnStartStoryPlayback(Runnable callback) {
		this.onStartStoryPlayback = callback;
	}

	private void openLightboxForSpread(AlbumSessionController controller, int clickedPage, String clickedWidgetId) {
		if (this.onOpenLightbox == null || controller.activeBook() == null) {
			return;
		}
		List<LightboxItem> items = new ArrayList<>();
		int initialIndex = 0;
		int[] spreadPages = {controller.leftPageIndex(), controller.rightPageIndex()};
		for (int pIdx : spreadPages) {
			if (pIdx < 0 || pIdx >= controller.activeBook().pageCount()) {
				continue;
			}
			for (CanvasWidget w : controller.activeBook().page(pIdx).widgets) {
				if (!"photo".equals(w.typeId) && !"clip".equals(w.typeId)) {
					continue;
				}
				ScrapbookEntryMetadata entry = BookWidgetRenderer.findWidgetEntry(controller, w, controller.selectedEntry().orElse(null));
				if (entry == null) {
					continue;
				}
				if (pIdx == clickedPage && Objects.equals(w.id, clickedWidgetId)) {
					initialIndex = items.size();
				}
				String caption = BookWidgetRenderer.resolveMediaCaption(w, entry);
				String title = !caption.isBlank() ? caption
						: (entry.title != null && !entry.title.isBlank() ? entry.title : entry.id);
				String biomeClean = entry.biome != null ? entry.biome.replace("minecraft:", "") : "";
				String subtitle = entry.world != null ? entry.world.displayName() : "";
				if (!biomeClean.isEmpty()) {
					subtitle = subtitle.isEmpty() ? biomeClean : subtitle + " · " + biomeClean;
				}
				items.add(new LightboxItem(title, subtitle, "clip".equals(w.typeId), entry, w));
			}
		}
		if (!items.isEmpty()) {
			this.onOpenLightbox.accept(items, initialIndex);
			JournalSounds.playClick();
		}
	}

	private static void updateCompareSplit(
			CompareSliderHit hit,
			double localX,
			AlbumSessionController controller) {
		double frac = (localX - hit.fitRect().x()) / Math.max(1.0, hit.fitRect().width());
		controller.updateWidgetProperty(
				hit.pageIndex(),
				hit.widgetId(),
				BeforeAfterSlider.KEY_COMPARE_SPLIT,
				BeforeAfterSlider.formatSplit(frac));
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
			//? if >=26.1 {
			SignTextSlot slot = mc.player != null ? sign.getSlotPlayerIsFacing(mc.player) : SignTextSlot.FRONT;
			String signBody = extractSignMessages(sign.getText(slot));
			if (signBody.isEmpty()) {
				SignTextSlot fallback = slot == SignTextSlot.FRONT ? SignTextSlot.BACK : SignTextSlot.FRONT;
				signBody = extractSignMessages(sign.getText(fallback));
			}
			//? } else {
			/*boolean facingFront = mc.player == null || sign.isFacingFrontText(mc.player);
			String signBody = extractSignMessages(sign.getText(facingFront));
			if (signBody.isEmpty()) {
				signBody = extractSignMessages(sign.getText(!facingFront));
			}*/
			//? }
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
					McCompat.sendOverlayMessage(mc.player, Component.translatable("melt_tape.toast.export_started", out.getFileName().toString()));
				}
				CompletableFuture.runAsync(() -> {
					try {
						exporter.export(src, out);
						mc.execute(() -> {
							if (mc.player != null) {
								McCompat.sendOverlayMessage(mc.player, Component.translatable("melt_tape.toast.export_done", out.getFileName().toString()));
							}
						});
					} catch (Exception ex) {
						LOGGER.warn("Async export failed for {}", src, ex);
						mc.execute(() -> {
							if (mc.player != null) {
								McCompat.sendOverlayMessage(mc.player, Component.translatable("melt_tape.toast.export_failed"));
							}
						});
					}
				}, EXPORT_EXECUTOR);
				return;
			}
		}
		if (mc.player != null) {
			McCompat.sendOverlayMessage(mc.player, Component.translatable("melt_tape.toast.ffmpeg_missing"));
		}
	}

	private void renderMomentsViewerSpread(
			GuiDraw graphics,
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
		BookEdgeToolbarRenderer.drawEditorialHeaderRule(graphics, leftPage, paper);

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
		BookWidgetRenderer.renderMediaWidget(
				graphics, font, previewBox, 0, previewWidget, controller, player, entry, paper,
				this.editMode, new HitCollector(
						this.clipControlHits, this.captionHits, this.cardFlipHits,
						this.cardBackNoteHits, this.mediaZoomHits, this.compareSliderHits));

		String leftFooter = entry.kind == EntryKind.CLIP ? "CLIP · " + formatDuration(entry.durationMs) : "PHOTO";
		SlateTheme.drawPaperText(graphics, font, leftFooter, leftPage.x() + 8, leftPage.bottom() - 12, paper.textMuted(), paper);

		// Right page: Editorial Moment Card (Stamps, Editable Note, Tags, Stories, & Actions)
		this.momentStoryChipHits.clear();
		this.momentNoteRect = new Rect(0, 0, 0, 0);
		this.momentTagsRect = new Rect(0, 0, 0, 0);
		this.momentExportMp4Rect = new Rect(0, 0, 0, 0);
		this.momentExportGifRect = new Rect(0, 0, 0, 0);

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
		BookEdgeToolbarRenderer.drawEditorialHeaderRule(graphics, rightPage, paper);

		int rx = rightPage.x() + 10;
		int rw = Math.max(60, rightPage.width() - 20);
		int ry = rightPage.y() + 21;

		// 1. Travelogue Stamps Row (Biome + Instance)
		String biomePretty = formatBiomeStamp(entry.biome);
		String instLabel = entry.instanceName.isEmpty() ? "Default" : entry.instanceName;
		int stampX = rx;
		stampX = drawMomentStampChip(graphics, font, stampX, ry, Math.max(40, rw / 2 - 2),
				biomePretty, paper.isLight() ? 0xFF059669 : 0xFF34D399, paper) + 4;
		if (stampX + 28 < rx + rw) {
			drawMomentStampChip(graphics, font, stampX, ry, (rx + rw) - stampX,
					instLabel, paper.isLight() ? 0xFF0284C7 : 0xFF38BDF8, paper);
		}
		ry += 16;

		// Subtle timestamp & duration subtitle
		String dateVal = MOMENT_DATE_FMT.format(Instant.ofEpochMilli(entry.createdEpochMs));
		if (entry.kind == EntryKind.CLIP) {
			dateVal += " · " + formatDuration(entry.durationMs);
		}
		SlateTheme.drawPaperText(graphics, font, SlateTheme.ellipsize(font, dateVal, rw), rx + 1, ry, paper.textMuted(), paper);
		ry += 12;

		// 2. Editable Personal Note Card
		int noteH = 38;
		this.momentNoteRect = new Rect(rx, ry, rw, noteH);
		boolean hoverNote = this.momentNoteRect.contains(mouseX, mouseY);
		int noteBg = paper.isLight()
				? SlateTheme.withAlpha(paper.edge1(), 0x88)
				: SlateTheme.withAlpha(paper.cardBg(), 0xCC);
		int noteBorder = hoverNote
				? (paper.isLight() ? 0xFF0284C7 : SlateTheme.ACCENT_CYAN)
				: SlateTheme.withAlpha(paper.borderColor(), 0xAA);
		SlateTheme.drawCard(graphics, rx, ry, rw, noteH, noteBg, noteBorder);
		// Faint notebook ruling lines inside note card
		int ruleCol = SlateTheme.withAlpha(paper.borderColor(), 0x35);
		graphics.fill(rx + 4, ry + 15, rx + rw - 4, ry + 16, ruleCol);
		graphics.fill(rx + 4, ry + 26, rx + rw - 4, ry + 27, ruleCol);
		String rawNote = entry.caption != null ? entry.caption.trim() : "";
		if (rawNote.isEmpty()) {
			String placeholder = SlateTheme.ellipsize(font,
					Component.translatable("melt_tape.moment.note_placeholder").getString(), rw - 10);
			SlateTheme.drawPaperText(graphics, font, placeholder, rx + 5, ry + 6, paper.textMuted(), paper);
		} else {
			List<FormattedCharSequence> lines = font.split(Component.literal(rawNote), Math.max(24, rw - 10));
			int lineY = ry + 5;
			for (int i = 0; i < Math.min(3, lines.size()); i++) {
				graphics.text(font, lines.get(i), rx + 5, lineY, paper.textPrimary(), !paper.isLight());
				lineY += 10;
			}
		}
		ry += noteH + 6;

		// 3. Tags Strip (clickable to edit tags)
		this.momentTagsRect = new Rect(rx, ry, rw, 14);
		boolean hoverTags = this.momentTagsRect.contains(mouseX, mouseY);
		int tagX = rx;
		if (entry.tags != null && !entry.tags.isEmpty()) {
			for (String tag : entry.tags) {
				String tLbl = "#" + tag;
				int tw = Math.min(rw - (tagX - rx) - 18, font.width(tLbl) + 8);
				if (tw < 18) {
					break;
				}
				SlateTheme.drawCard(graphics, tagX, ry, tw, 12,
						SlateTheme.withAlpha(paper.cardBg(), 0xCC),
						hoverTags ? SlateTheme.ACCENT_CYAN : SlateTheme.withAlpha(paper.borderColor(), 0x88));
				SlateTheme.drawPaperText(graphics, font, SlateTheme.ellipsize(font, tLbl, tw - 4),
						tagX + 4, ry + 2, paper.textMuted(), paper);
				tagX += tw + 3;
			}
		}
		String addTagLbl = (entry.tags == null || entry.tags.isEmpty())
				? Component.translatable("melt_tape.moment.add_tags").getString()
				: "+";
		int addTagW = Math.min(rx + rw - tagX, font.width(addTagLbl) + 8);
		if (addTagW >= 12) {
			SlateTheme.drawCard(graphics, tagX, ry, addTagW, 12,
					SlateTheme.withAlpha(paper.cardBg(), hoverTags ? 0xEE : 0x88),
					hoverTags ? SlateTheme.ACCENT_CYAN : SlateTheme.withAlpha(paper.borderColor(), 0x77));
			SlateTheme.drawPaperText(graphics, font, SlateTheme.ellipsize(font, addTagLbl, addTagW - 4),
					tagX + 4, ry + 2, hoverTags ? paper.textPrimary() : paper.textMuted(), paper);
		}
		ry += 17;

		// 4. "In Stories" clickable mini-bookmarks
		List<StoryCollection> linkedStories = controller.storiesContainingEntry(entry.id);
		String storiesLbl = Component.translatable("melt_tape.moment.in_stories").getString();
		SlateTheme.drawPaperText(graphics, font, storiesLbl, rx + 1, ry, paper.textMuted(), paper);
		ry += 10;
		if (linkedStories.isEmpty()) {
			String noneLbl = SlateTheme.ellipsize(font,
					Component.translatable("melt_tape.moment.no_stories").getString(), rw);
			SlateTheme.drawPaperText(graphics, font, noneLbl, rx + 1, ry, SlateTheme.withAlpha(paper.textMuted(), 0xAA), paper);
			ry += 13;
		} else {
			int chipX = rx;
			for (StoryCollection st : linkedStories) {
				String sLbl = SlateTheme.ellipsize(font, st.title, Math.min(82, rw / 2));
				int cw = font.width(sLbl) + 10;
				if (chipX > rx && chipX + cw > rx + rw) {
					break;
				}
				Rect chipRect = new Rect(chipX, ry, cw, 13);
				boolean hoverChip = chipRect.contains(mouseX, mouseY);
				int accent = st.accentHex | 0xFF000000;
				SlateTheme.drawCard(graphics, chipRect.x(), chipRect.y(), chipRect.width(), chipRect.height(),
						SlateTheme.withAlpha(accent, hoverChip ? 0xDD : 0xAA),
						hoverChip ? 0xFFFFFFFF : accent);
				graphics.text(font, sLbl, chipRect.x() + 5, chipRect.y() + 3, 0xFFF8FAFC, true);
				this.momentStoryChipHits.add(new BookmarkHit(chipRect, st.id));
				chipX += cw + 4;
			}
			ry += 16;
		}

		// 5. Action Footer anchored cleanly to bottom of right page
		int footerH = entry.kind == EntryKind.CLIP ? 54 : 36;
		int fy = Math.max(ry + 2, rightPage.bottom() - footerH - 8);
		graphics.fill(rx, fy - 4, rx + rw, fy - 3, SlateTheme.withAlpha(paper.borderColor(), 0x55));

		this.momentPasteStoryRect = new Rect(rx, fy, rw, 16);
		drawPrimaryPaperButton(graphics, font, this.momentPasteStoryRect,
				Component.translatable("melt_tape.moment.paste_into_story").getString(),
				this.momentPasteStoryRect.contains(mouseX, mouseY), paper);
		fy += 19;

		if (entry.kind == EntryKind.CLIP) {
			int halfW = (rw - 4) / 2;
			this.momentExportMp4Rect = new Rect(rx, fy, halfW, 14);
			this.momentExportGifRect = new Rect(rx + halfW + 4, fy, rw - halfW - 4, 14);
			drawPaperButton(graphics, font, this.momentExportMp4Rect,
					Component.translatable("melt_tape.menu.export_mp4").getString(),
					paper.textPrimary(), this.momentExportMp4Rect.contains(mouseX, mouseY), paper);
			drawPaperButton(graphics, font, this.momentExportGifRect,
					Component.translatable("melt_tape.menu.export_gif").getString(),
					paper.textPrimary(), this.momentExportGifRect.contains(mouseX, mouseY), paper);
			fy += 17;
		}

		this.momentDeleteRect = new Rect(rx, fy, rw, 13);
		boolean hoverDel = this.momentDeleteRect.contains(mouseX, mouseY);
		if (hoverDel) {
			SlateTheme.drawCard(graphics, this.momentDeleteRect.x(), this.momentDeleteRect.y(),
					this.momentDeleteRect.width(), this.momentDeleteRect.height(),
					0x33DC2626, SlateTheme.DANGER);
		}
		String delLbl = SlateTheme.ellipsize(font, Component.translatable("melt_tape.menu.delete_moment").getString(), rw - 8);
		SlateTheme.drawPaperText(graphics, font, delLbl,
				this.momentDeleteRect.x() + (this.momentDeleteRect.width() - font.width(delLbl)) / 2,
				this.momentDeleteRect.y() + 2,
				hoverDel ? SlateTheme.DANGER : SlateTheme.withAlpha(SlateTheme.DANGER, 0xCC), paper);
	}

	private static String formatMomentCount(int count) {
		int abs = Math.abs(count);
		int mod10 = abs % 10;
		int mod100 = abs % 100;
		String key;
		if (mod10 == 1 && mod100 != 11) {
			key = "melt_tape.story.moment_count_one";
		} else if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) {
			key = "melt_tape.story.moment_count_few";
		} else {
			key = "melt_tape.story.moment_count_many";
		}
		return Component.translatable(key, count).getString();
	}

	private static String formatBiomeStamp(String rawBiome) {
		if (rawBiome == null || rawBiome.isBlank()) {
			return "Plains";
		}
		String stripped = rawBiome.contains(":") ? rawBiome.substring(rawBiome.indexOf(':') + 1) : rawBiome;
		String[] parts = stripped.replace('-', '_').split("_");
		StringBuilder sb = new StringBuilder();
		for (String p : parts) {
			if (!p.isEmpty()) {
				if (!sb.isEmpty()) {
					sb.append(' ');
				}
				sb.append(Character.toUpperCase(p.charAt(0)));
				if (p.length() > 1) {
					sb.append(p.substring(1));
				}
			}
		}
		return sb.isEmpty() ? stripped : sb.toString();
	}

	private static int drawMomentStampChip(
			GuiDraw graphics,
			Font font,
			int x,
			int y,
			int maxW,
			String label,
			int accentColor,
			PaperStyle paper) {
		String ell = SlateTheme.ellipsize(font, label, Math.max(16, maxW - 10));
		int w = Math.min(maxW, font.width(ell) + 10);
		int bg = SlateTheme.withAlpha(accentColor, paper.isLight() ? 0x1A : 0x26);
		int border = SlateTheme.withAlpha(accentColor, 0xAA);
		SlateTheme.drawCard(graphics, x, y, w, 13, bg, border);
		graphics.fill(x + 1, y + 1, x + 3, y + 12, accentColor);
		SlateTheme.drawPaperText(graphics, font, ell, x + 6, y + 3, paper.textPrimary(), paper);
		return x + w;
	}

	private static void drawPrimaryPaperButton(
			GuiDraw graphics,
			Font font,
			Rect rect,
			String text,
			boolean hovered,
			PaperStyle paper) {
		int bg = hovered
				? (paper.isLight() ? 0xFF0369A1 : SlateTheme.ACCENT_FILL_HOVER)
				: (paper.isLight() ? 0xFF0284C7 : SlateTheme.ACCENT_FILL);
		int border = hovered ? SlateTheme.ACCENT_CYAN : (paper.isLight() ? 0xFF0369A1 : SlateTheme.BORDER_HOVER);
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(), bg, border);
		String ell = SlateTheme.ellipsize(font, text, rect.width() - 8);
		graphics.text(font, ell,
				rect.x() + (rect.width() - font.width(ell)) / 2,
				rect.y() + (rect.height() - font.lineHeight) / 2,
				0xFFF8FAFC, true);
	}

	private static void drawPaperButton(
			GuiDraw graphics,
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
		boolean iconOnly = "item_chip".equals(widget.typeId) && ClientItemBadgeRenderer.isIconOnly(widget);
		boolean isSticker = "sticker".equals(widget.typeId);
		int minW = isSticker ? 8 : (iconOnly ? 20 : 16);
		int minH = isSticker ? 8 : (iconOnly ? 20 : ("item_chip".equals(widget.typeId) ? 22 : 14));
		int w = Math.max(minW, (int) Math.round(widget.width * pageRect.width()));
		int h = Math.max(minH, (int) Math.round(widget.height * pageRect.height()));
		if ("pip_note".equals(widget.typeId)
				&& widget.properties != null
				&& "true".equalsIgnoreCase(widget.properties.get("collapsed"))) {
			h = Math.min(18, Math.max(15, h));
		}
		return new Rect(x, y, w, h);
	}

	private static void drawArrowStroke(GuiDraw graphics, Rect pageRect, StrokePoint a, StrokePoint b, int thickness, int color) {
		int x0 = BookLayoutCalculator.pageToScreenX(pageRect, a.x());
		int y0 = BookLayoutCalculator.pageToScreenY(pageRect, a.y());
		int x1 = BookLayoutCalculator.pageToScreenX(pageRect, b.x());
		int y1 = BookLayoutCalculator.pageToScreenY(pageRect, b.y());
		int t = Math.max(1, thickness);
		SlateTheme.drawLine(graphics, x0, y0, x1, y1, t, color);

		int barbLen = Math.max(6, 4 + t * 2);
		double angle = Math.atan2(y1 - y0, x1 - x0);
		int hx1 = x1 - (int) Math.round(barbLen * Math.cos(angle - Math.PI / 6));
		int hy1 = y1 - (int) Math.round(barbLen * Math.sin(angle - Math.PI / 6));
		int hx2 = x1 - (int) Math.round(barbLen * Math.cos(angle + Math.PI / 6));
		int hy2 = y1 - (int) Math.round(barbLen * Math.sin(angle + Math.PI / 6));
		SlateTheme.drawLine(graphics, x1, y1, hx1, hy1, t, color);
		SlateTheme.drawLine(graphics, x1, y1, hx2, hy2, t, color);
	}

}
