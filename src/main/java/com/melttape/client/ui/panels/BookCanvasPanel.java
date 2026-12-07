package com.melttape.client.ui.panels;

import com.melttape.MeltTapeClientMod;
import com.melttape.api.MediaExporter;
import com.melttape.api.MeltTapeAddon;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.capture.SpreadPngExporter;
import com.melttape.client.capture.VanillaNoteBridge;
import com.melttape.client.ui.book.BookToolbarIcons;
import com.melttape.client.ui.book.ClientArmorBadgeRenderer;
import com.melttape.client.ui.book.ClientCardBackRenderer;
import com.melttape.client.ui.book.ClientItemBadgeRenderer;
import com.melttape.client.ui.book.ClientPipNoteRenderer;
import com.melttape.client.ui.book.DeskNotesPileWidget;
import com.melttape.client.ui.book.FrameStylePicker;
import com.melttape.client.ui.book.InkColorPicker;
import com.melttape.client.ui.book.ItemBadgeStylePicker;
import com.melttape.client.ui.book.PageFlipAnimator;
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
import com.melttape.core.scrapbook.TextWrapHelper;
import com.melttape.core.scrapbook.TextWrapHelper.WrappedLine;
import com.melttape.core.storage.CustomAssetCatalog;
import com.melttape.core.storage.CustomAssetCatalog.CustomAsset;
import com.melttape.core.storage.CustomAssetCatalog.StickerAsset;
import com.melttape.core.storage.CustomAssetCatalog.StickerPack;
import com.melttape.core.storage.EmbeddedAssetPool;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.SamplePackGenerator;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.StoryBundleArchive;
import com.melttape.core.storage.StoryCollection;
import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.compat.McCompat.TexId;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Files;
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

	private record BuiltinSticker(String text, int bgHex, int borderHex) {
	}

	private record StickerChoiceHit(Rect rect, String text, int bgHex, int borderHex, String assetId) {
	}

	private record PackTabHit(Rect rect, String packId) {
	}

	private record CardFlipHit(Rect localRect, Rect widgetBox, float rotationDeg, String widgetId) {
	}

	private record CardBackNoteHit(Rect localRect, Rect widgetBox, float rotationDeg, int pageIndex, CanvasWidget widget, String currentNote) {
	}

	private record MediaZoomHit(Rect imgRect, Rect widgetBox, Rect resetBadgeRect, float rotationDeg, int pageIndex, String widgetId) {
	}

	private final ClientStickerPackCatalog stickerCatalog = new ClientStickerPackCatalog();
	private final ItemBadgeStylePicker badgeStylePicker = new ItemBadgeStylePicker();
	private final InkColorPicker inkColorPicker = new InkColorPicker();
	private final StyleBookmarkDrawer styleBookmarkDrawer = new StyleBookmarkDrawer();
	private final ClientPipNoteRenderer pipNoteRenderer = new ClientPipNoteRenderer();
	private final DeskNotesPileWidget deskNotesPileWidget = new DeskNotesPileWidget();
	private final FrameStylePicker frameStylePicker = new FrameStylePicker();
	private final ClientArmorBadgeRenderer armorBadgeRenderer = new ClientArmorBadgeRenderer();
	private final CardFlipAnimator cardFlipAnimator = new CardFlipAnimator();
	private final ClientCardBackRenderer cardBackRenderer = new ClientCardBackRenderer();
	private long lastFlipNanos = 0L;
	private boolean editMode = false;
	private Rect musicPillRect = new Rect(0, 0, 0, 0);
	private Rect favBtnRect = new Rect(0, 0, 0, 0);
	private Rect editBtnRect = new Rect(0, 0, 0, 0);
	private Rect toolSelRect = new Rect(0, 0, 0, 0);
	private Rect toolPenRect = new Rect(0, 0, 0, 0);
	private Rect toolArrowRect = new Rect(0, 0, 0, 0);
	private Rect toolEraserRect = new Rect(0, 0, 0, 0);
	private Rect toolUndoRect = new Rect(0, 0, 0, 0);
	private Rect toolColorRect = new Rect(0, 0, 0, 0);
	private Rect entryTitleRect = new Rect(0, 0, 0, 0);
	private Rect allStoriesTabRect = new Rect(0, 0, 0, 0);
	private Rect newStoryTabRect = new Rect(0, 0, 0, 0);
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
	private final List<StickerChoiceHit> stickerChoiceHits = new ArrayList<>();
	private final List<PackTabHit> stickerPackTabHits = new ArrayList<>();
	private final List<CardFlipHit> cardFlipHits = new ArrayList<>();
	private final List<CardBackNoteHit> cardBackNoteHits = new ArrayList<>();
	private final List<MediaZoomHit> mediaZoomHits = new ArrayList<>();

	private boolean panningMedia = false;
	private int panPageIndex = -1;
	private String panWidgetId = "";
	private Rect panImgRect = new Rect(0, 0, 0, 0);
	private Rect panWidgetBox = new Rect(0, 0, 0, 0);
	private float panRotationDeg = 0f;
	private double panLastLocalX = 0.0;
	private double panLastLocalY = 0.0;

	private boolean stickerPickerOpen = false;
	private Rect stickerPickerRect = new Rect(0, 0, 0, 0);
	private Rect stickerOpenFolderRect = new Rect(0, 0, 0, 0);
	private Rect stickerRefreshRect = new Rect(0, 0, 0, 0);
	private Rect stickerSampleRect = new Rect(0, 0, 0, 0);
	private String activeStickerPackId = "res:melt_tape:starter";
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

	private int erasingPage = -1;
	private double lastEraseNx;
	private double lastEraseNy;
	private boolean erasedAnyInGesture = false;

	public boolean isEditMode() {
		return this.editMode;
	}

	public boolean isStickerPickerOpen() {
		return this.stickerPickerOpen;
	}

	public void closeStickerPicker() {
		this.stickerPickerOpen = false;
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

	public Rect editBtnRect() {
		return this.editBtnRect;
	}

	public Rect toolSelRect() {
		return this.toolSelRect;
	}

	public Rect toolPenRect() {
		return this.toolPenRect;
	}

	public Rect toolArrowRect() {
		return this.toolArrowRect;
	}

	public Rect toolEraserRect() {
		return this.toolEraserRect;
	}

	public Rect toolUndoRect() {
		return this.toolUndoRect;
	}

	public Rect toolColorRect() {
		return this.toolColorRect;
	}

	public Rect nextCurlRect() {
		return this.nextCurlRect;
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

	public ClientArmorBadgeRenderer armorBadgeRenderer() {
		return this.armorBadgeRenderer;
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
		for (PackTabHit hit : this.stickerPackTabHits) {
			if (!"stamps".equals(hit.packId()) && !"res:melt_tape:starter".equals(hit.packId())) {
				return Optional.of(hit.rect());
			}
		}
		return Optional.empty();
	}

	public Optional<Rect> stickerPackTabRect(String packId) {
		for (PackTabHit hit : this.stickerPackTabHits) {
			if (Objects.equals(hit.packId(), packId)) {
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
		this.allStoriesTabRect = new Rect(0, 0, 0, 0);
		this.newStoryTabRect = new Rect(0, 0, 0, 0);

		BookCoverStyle coverStyle = controller.activeCoverStyle();
		PaperStyle paperStyle = controller.activePaperStyle();
		int ribbonColor = resolveRibbonColor(controller, entry);
		this.styleBookmarkDrawer.renderTabs(graphics, layout.bookCover(), coverStyle, paperStyle, mouseX, mouseY);
		if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK) {
			renderRightEdgeQuillTabs(graphics, font, layout.bookCover(), coverStyle, controller, mouseX, mouseY);
		} else {
			this.editBtnRect = new Rect(0, 0, 0, 0);
			this.toolSelRect = new Rect(0, 0, 0, 0);
			this.toolPenRect = new Rect(0, 0, 0, 0);
			this.toolArrowRect = new Rect(0, 0, 0, 0);
			this.toolEraserRect = new Rect(0, 0, 0, 0);
			this.toolUndoRect = new Rect(0, 0, 0, 0);
			this.toolColorRect = new Rect(0, 0, 0, 0);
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
					&& !this.stickerPickerOpen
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

		// Corner 3D Armor micro-badge & hover/click popover (rendered outside page scissor so 3D figure floats cleanly)
		boolean allowArmorPopover = allowTooltips
				&& !this.inkColorPicker.isOpen()
				&& !this.stickerPickerOpen
				&& !this.badgeStylePicker.isOpen()
				&& !this.frameStylePicker.isOpen()
				&& !this.deskNotesPileWidget.isOpen();
		this.armorBadgeRenderer.renderCornerBadgeAndPopover(
				graphics, font, layout.leftPage(), controller.selectedEntry().orElse(null),
				paperStyle, controller.spreadIndex() > 0, allowArmorPopover, mouseX, mouseY);

		boolean allowEdgeTooltips = allowTooltips
				&& !this.stickerPickerOpen
				&& !this.badgeStylePicker.isOpen()
				&& !this.frameStylePicker.isOpen()
				&& !this.inkColorPicker.isOpen()
				&& !this.deskNotesPileWidget.isOpen();
		this.styleBookmarkDrawer.renderDrawer(graphics, font, layout, controller, allowEdgeTooltips, mouseX, mouseY);
		if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK) {
			this.deskNotesPileWidget.renderPileIcon(
					graphics, font, layout, graphics.guiWidth(), graphics.guiHeight(), allowEdgeTooltips, mouseX, mouseY);
		}

		if (this.inkColorPicker.isOpen()) {
			this.inkColorPicker.render(graphics, font, layout, mouseX, mouseY);
		}
		if (this.stickerPickerOpen) {
			renderStickerPicker(graphics, font, controller, layout, player, mouseX, mouseY);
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

		if (allowTooltips && !this.inkColorPicker.isOpen() && !this.stickerPickerOpen
				&& !this.badgeStylePicker.isOpen() && !this.frameStylePicker.isOpen()
				&& !this.styleBookmarkDrawer.isOpen()
				&& !this.deskNotesPileWidget.isOpen()
				&& controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK) {
			renderRightEdgeTooltip(graphics, font, layout, mouseX, mouseY);
		}

		boolean anyPopupOpen = this.inkColorPicker.isOpen()
				|| this.stickerPickerOpen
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

	private void renderRightEdgeQuillTabs(
			GuiDraw graphics,
			Font font,
			Rect bookCover,
			BookCoverStyle coverStyle,
			AlbumSessionController controller,
			int mouseX,
			int mouseY) {
		int tx = bookCover.right() - 1;
		int ty = bookCover.y() + 14;
		int tabW = 19;
		int tabH = 19;

		this.editBtnRect = new Rect(tx, ty, tabW, tabH);
		boolean hoverEdit = this.editBtnRect.contains(mouseX, mouseY);
		int quillBg = this.editMode ? SlateTheme.ACCENT_FILL : coverStyle.coverBg();
		int quillBorder = this.editMode ? SlateTheme.ACCENT_CYAN
				: (hoverEdit ? 0xFFFFFFFF : coverStyle.trimColor());
		graphics.fill(tx + 1, ty + 2, tx + tabW + 2, ty + tabH + 2, 0x44000000);
		SlateTheme.drawCard(graphics, tx, ty, tabW, tabH, quillBg, quillBorder);
		BookToolbarIcons.drawIcon(graphics,
				this.editMode ? BookToolbarIcons.Icon.CHECK : BookToolbarIcons.Icon.QUILL,
				tx + 4, ty + 4,
				this.editMode ? SlateTheme.ACCENT_CYAN : coverStyle.trimColor(),
				0xFFFDE68A);

		if (this.editMode) {
			int toolW = 17;
			int toolH = 17;
			int gap = bookCover.height() < 170 ? 2 : 3;
			int cy = ty + tabH + 4;
			this.toolSelRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + gap;
			this.toolPenRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + gap;
			this.toolArrowRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + gap;
			this.toolEraserRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + gap;
			this.toolUndoRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + gap + 1;

			boolean isSel = controller.activeTool() == AlbumSessionController.Tool.SELECT;
			boolean isPen = controller.activeTool() == AlbumSessionController.Tool.PEN;
			boolean isArr = controller.activeTool() == AlbumSessionController.Tool.ARROW;
			boolean isEra = controller.activeTool() == AlbumSessionController.Tool.ERASER;
			int activeInk = this.inkColorPicker.activeColor();

			drawEdgeToolTab(graphics, this.toolSelRect, BookToolbarIcons.Icon.CURSOR, isSel,
					this.toolSelRect.contains(mouseX, mouseY),
					isSel ? SlateTheme.ACCENT_CYAN : 0xFFF8FAFC, 0xFF94A3B8, coverStyle);
			drawEdgeToolTab(graphics, this.toolPenRect, BookToolbarIcons.Icon.PEN, isPen,
					this.toolPenRect.contains(mouseX, mouseY),
					isPen ? SlateTheme.ACCENT_CYAN : activeInk, 0xFFF59E0B, coverStyle);
			drawEdgeToolTab(graphics, this.toolArrowRect, BookToolbarIcons.Icon.ARROW, isArr,
					this.toolArrowRect.contains(mouseX, mouseY),
					isArr ? SlateTheme.ACCENT_CYAN : 0xFFE2E8F0, 0xFF38BDF8, coverStyle);
			drawEdgeToolTab(graphics, this.toolEraserRect, BookToolbarIcons.Icon.ERASER, isEra,
					this.toolEraserRect.contains(mouseX, mouseY),
					0xFFF472B6, isEra ? SlateTheme.ACCENT_CYAN : 0xFF60A5FA, coverStyle);
			drawEdgeToolTab(graphics, this.toolUndoRect, BookToolbarIcons.Icon.UNDO, false,
					this.toolUndoRect.contains(mouseX, mouseY),
					controller.canUndo() ? 0xFFF8FAFC : 0x6694A3B8,
					controller.canUndo() ? 0xFF38BDF8 : 0x4494A3B8, coverStyle);

			if (isPen || isArr) {
				this.toolColorRect = new Rect(tx, cy, toolW, toolH);
				BookToolbarIcons.drawColorSwatchButton(graphics, this.toolColorRect, activeInk,
						this.inkColorPicker.isOpen(), this.toolColorRect.contains(mouseX, mouseY), coverStyle);
			} else {
				this.toolColorRect = new Rect(0, 0, 0, 0);
			}
		} else {
			this.toolSelRect = new Rect(0, 0, 0, 0);
			this.toolPenRect = new Rect(0, 0, 0, 0);
			this.toolArrowRect = new Rect(0, 0, 0, 0);
			this.toolEraserRect = new Rect(0, 0, 0, 0);
			this.toolUndoRect = new Rect(0, 0, 0, 0);
			this.toolColorRect = new Rect(0, 0, 0, 0);
		}
	}

	private static void drawEdgeToolTab(
			GuiDraw graphics,
			Rect rect,
			BookToolbarIcons.Icon icon,
			boolean active,
			boolean hovered,
			int mainColor,
			int secondaryColor,
			BookCoverStyle coverStyle) {
		graphics.fill(rect.x() + 1, rect.y() + 1, rect.right() + 2, rect.bottom() + 2, 0x38000000);
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(),
				active ? SlateTheme.ACCENT_FILL : coverStyle.coverBg(),
				active ? SlateTheme.ACCENT_CYAN : (hovered ? 0xFFFFFFFF : coverStyle.trimColor()));
		BookToolbarIcons.drawIcon(graphics, icon, rect.x() + 3, rect.y() + 3, mainColor, secondaryColor);
	}

	private void renderRightEdgeTooltip(
			GuiDraw graphics,
			Font font,
			DraftCLayout layout,
			int mouseX,
			int mouseY) {
		String key = null;
		Rect target = null;
		if (this.editBtnRect.contains(mouseX, mouseY)) {
			key = this.editMode ? "melt_tape.tool.done" : "melt_tape.tool.edit";
			target = this.editBtnRect;
		} else if (this.editMode) {
			if (this.toolSelRect.contains(mouseX, mouseY)) {
				key = "melt_tape.tool.select";
				target = this.toolSelRect;
			} else if (this.toolPenRect.contains(mouseX, mouseY)) {
				key = "melt_tape.tool.pen";
				target = this.toolPenRect;
			} else if (this.toolArrowRect.contains(mouseX, mouseY)) {
				key = "melt_tape.tool.arrow";
				target = this.toolArrowRect;
			} else if (this.toolEraserRect.contains(mouseX, mouseY)) {
				key = "melt_tape.tool.eraser";
				target = this.toolEraserRect;
			} else if (this.toolUndoRect.contains(mouseX, mouseY)) {
				key = "melt_tape.tool.undo";
				target = this.toolUndoRect;
			} else if (this.toolColorRect.contains(mouseX, mouseY)) {
				key = "melt_tape.tool.color";
				target = this.toolColorRect;
			}
		}
		if (key == null || target == null) {
			return;
		}
		String label = Component.translatable(key).getString();
		int tw = font.width(label) + 8;
		int th = 13;
		int tx = Math.max(layout.outerPanel().x() + 4, target.x() - tw - 4);
		int ty = target.y() + (target.height() - th) / 2;
		graphics.fill(tx + 1, ty + 1, tx + tw + 1, ty + th + 1, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, tx, ty, tw, th, SlateTheme.SURFACE_BG, SlateTheme.ACCENT_CYAN);
		SlateTheme.drawText(graphics, font, label, tx + 4, ty + 3, SlateTheme.TEXT_PRIMARY);
	}

	private void renderStoryBookmarks(
			GuiDraw graphics,
			Font font,
			Rect bookCover,
			AlbumSessionController controller,
			int mouseX,
			int mouseY) {
		this.storyBookmarkHits.clear();
		this.allStoriesTabRect = new Rect(0, 0, 0, 0);
		int lx = bookCover.x() + 12;
		int maxX = bookCover.x() + bookCover.width() / 2 - 4;
		int baseY = bookCover.y() - 10;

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
			String sub = story != null ? formatMomentCount(controller.storyEntryCount(story.id)) : "";
			String leftMeta = SlateTheme.ellipsize(font, sub, Math.max(24, pageRect.width() - musicW - 20));
			SlateTheme.drawPaperText(graphics, font, leftMeta, pageRect.x() + 8, pageRect.y() + 5, paper.textMuted(), paper);
			drawEditorialHeaderRule(graphics, pageRect, paper);
		}

		// Render widgets
		for (CanvasWidget widget : page.widgets) {
			Rect box = widgetScreenRect(pageRect, widget);
			renderWidget(graphics, font, box, pageIndex, widget, controller, player, entry, paper, allowTooltips, mouseX, mouseY);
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

		// Corner Player Skin Micro-Badge on left page (shifted right of prev-spread curl when spreadIndex > 0)
		if (isLeftPage) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null) {
				// Corner 3D Armor micro-badge rendered by ClientArmorBadgeRenderer outside page scissor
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
			GuiDraw graphics,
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

	private static void drawEditorialHeaderRule(GuiDraw graphics, Rect pageRect, PaperStyle paper) {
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
			GuiDraw graphics,
			Font font,
			Rect box,
			int pageIndex,
			CanvasWidget widget,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			ScrapbookEntryMetadata entry,
			PaperStyle paper,
			boolean allowTooltips,
			int mouseX,
			int mouseY) {
		boolean rotated = Math.abs(widget.rotationDeg) > 0.01f;
		if (rotated) {
			float cx = box.x() + box.width() / 2.0f;
			float cy = box.y() + box.height() / 2.0f;
			graphics.pushPose();
			graphics.rotateAbout((float) Math.toRadians(widget.rotationDeg), cx, cy);
		}
		try {
			boolean imageSticker = "sticker".equals(widget.typeId)
					&& !widget.properties.getOrDefault("assetId", "").isBlank();
			boolean iconOnlyItem = "item_chip".equals(widget.typeId)
					&& ClientItemBadgeRenderer.isIconOnly(widget);
			if (!imageSticker && !iconOnlyItem) {
				boolean collapsedPip = "pip_note".equals(widget.typeId)
						&& "true".equalsIgnoreCase(widget.properties.get("collapsed"));
				int shadowH = collapsedPip ? 16 : box.height();
				graphics.fill(box.x() + 2, box.y() + 2, box.right() + 2, box.y() + shadowH + 2, 0x2E000000);
				graphics.fill(box.x() + 3, box.y() + 3, box.right() + 3, box.y() + shadowH + 3, 0x16000000);
			}

			switch (widget.typeId) {
				case "photo", "clip" -> {
					float flipScaleX = this.cardFlipAnimator.horizontalScale(widget.id);
					boolean flipping = flipScaleX < 0.999f;
					if (flipping) {
						float cx = box.x() + box.width() / 2.0f;
						float cy = box.y() + box.height() / 2.0f;
						graphics.pushPose();
						graphics.translate(cx, cy);
						graphics.scale(flipScaleX, 1.0f);
						graphics.translate(-cx, -cy);
					}
					try {
						if (this.cardFlipAnimator.isShowingBack(widget.id)) {
							ScrapbookEntryMetadata widgetEntry = findWidgetEntry(controller, widget, entry);
							ClientCardBackRenderer.BackRenderResult backRes = this.cardBackRenderer.renderCardBack(
									graphics, font, box, widget, widgetEntry, paper, rotated || flipping,
									this.editMode, allowTooltips, mouseX, mouseY);
							if (backRes.flipBtnRect().width() > 0) {
								this.cardFlipHits.add(new CardFlipHit(backRes.flipBtnRect(), box, widget.rotationDeg, widget.id));
							}
							if (backRes.noteRect().width() > 0) {
								String existingNote = widget.properties.getOrDefault("backNote",
										widgetEntry != null && widgetEntry.caption != null ? widgetEntry.caption : "");
								this.cardBackNoteHits.add(new CardBackNoteHit(
										backRes.noteRect(), box, widget.rotationDeg, pageIndex, widget, existingNote));
							}
						} else {
							renderMediaWidget(graphics, font, box, pageIndex, widget, controller, player, entry, paper);
							if (box.width() >= 28 && box.height() >= 24) {
								Rect flipBtn = new Rect(box.right() - 15, box.y() + 3, 12, 11);
								double[] localMouse = WidgetHandleRenderer.screenToLocal(box, widget.rotationDeg, mouseX, mouseY);
								boolean cardHover = box.contains(localMouse[0], localMouse[1]);
								boolean btnHover = flipBtn.contains(localMouse[0], localMouse[1]);
								boolean selected = Objects.equals(widget.id, controller.selectedWidgetId());
								if (cardHover || selected) {
									int accent = paper.isLight() ? 0xFF0284C7 : SlateTheme.ACCENT_CYAN;
									graphics.fill(flipBtn.x(), flipBtn.y(), flipBtn.right(), flipBtn.bottom(),
											btnHover ? 0xDD0F172A : 0x990F172A);
									graphics.outline(flipBtn.x(), flipBtn.y(), flipBtn.width(), flipBtn.height(),
											btnHover ? accent : 0x88FFFFFF);
									SlateTheme.drawCenteredText(graphics, font, "↻", flipBtn.x() + 6, flipBtn.y() + 2,
											btnHover ? accent : 0xFFE2E8F0);
								}
								this.cardFlipHits.add(new CardFlipHit(flipBtn, box, widget.rotationDeg, widget.id));
							}
						}
					} finally {
						if (flipping) {
							graphics.popPose();
						}
					}
				}
				case "item_chip" -> ClientItemBadgeRenderer.renderItemChip(
						graphics, font, box, widget, paper, controller.library().rootDir(),
						player, this.editMode, allowTooltips, mouseX, mouseY);
				case "pip_note" -> this.pipNoteRenderer.render(
						graphics, font, pageIndex, box, widget, paper, this.editMode, mouseX, mouseY);
				case "sticker" -> renderStickerWidget(graphics, font, box, widget, controller, player);
				default -> renderTextWidget(graphics, font, box, widget, paper);
			}
		} finally {
			if (rotated) {
				graphics.popPose();
			}
		}
	}

	private void renderMediaWidget(
			GuiDraw graphics,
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
			switch (frame) {
				case "oak_wood" -> SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), 0xFFB6925C, 0xFF6B4C27);
				case "gilded_gold" -> SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), 0xFFD99B26, 0xFF78350F);
				case "netherite" -> SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), 0xFF3A353C, 0xFF1F1C22);
				case "filmstrip" -> SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), 0xFF18181B, 0xFF3F3F46);
				default -> SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), paper.cardBg(), paper.borderColor());
			}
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
		TexId texId = player.textureIdFor(controller.library(), contextKey, widgetEntry, widget);
		graphics.fill(imgX, imgY, imgX + imgW, imgY + imgH, 0xFF0B111E);
		MediaZoomCrop crop = MediaZoomCrop.fromProperties(widget.properties);
		if (texId != null) {
			int srcW = player.mediaWidth(mediaKey) > 0 ? player.mediaWidth(mediaKey)
					: (widgetEntry != null && widgetEntry.width > 0 ? widgetEntry.width : 16);
			int srcH = player.mediaHeight(mediaKey) > 0 ? player.mediaHeight(mediaKey)
					: (widgetEntry != null && widgetEntry.height > 0 ? widgetEntry.height : 9);
			Rect fit = fitAspect(imgX, imgY, imgW, imgH, srcW, srcH);
			if (crop.isZoomed()) {
				MediaZoomCrop.UvRegion uv = crop.computeUvRegion();
				graphics.blitRegion(texId, fit.x(), fit.y(), fit.width(), fit.height(),
						uv.u(), uv.v(), uv.regionW(), uv.regionH(), uv.texW(), uv.texH());
			} else {
				graphics.blit(texId, fit.x(), fit.y(), fit.width(), fit.height());
			}
		} else {
			SlateTheme.drawCenteredText(graphics, font, "No Media", imgX + imgW / 2, imgY + imgH / 2 - 4, SlateTheme.TEXT_MUTED);
		}
		Rect resetBadgeRect = new Rect(0, 0, 0, 0);
		if (crop.isZoomed() && imgW >= 32 && imgH >= 20) {
			String zoomLabel = String.format(java.util.Locale.ROOT, "%.1f×", crop.zoom());
			int badgeW = font.width(zoomLabel) + 6;
			resetBadgeRect = new Rect(imgX + 3, imgY + 3, badgeW, 11);
			graphics.fill(resetBadgeRect.x(), resetBadgeRect.y(), resetBadgeRect.right(), resetBadgeRect.bottom(), 0xBB0F172A);
			graphics.outline(resetBadgeRect.x(), resetBadgeRect.y(), resetBadgeRect.width(), resetBadgeRect.height(),
					paper.isLight() ? 0xFF0284C7 : SlateTheme.ACCENT_CYAN);
			graphics.text(font, zoomLabel, resetBadgeRect.x() + 3, resetBadgeRect.y() + 2, 0xFFF8FAFC, false);
		}
		this.mediaZoomHits.add(new MediaZoomHit(
				new Rect(imgX, imgY, imgW, imgH), box, resetBadgeRect, widget.rotationDeg, pageIndex, widget.id));

		boolean hasEmbeddedImage = !widget.properties.getOrDefault("embeddedHash", "").isBlank();
		boolean isClip = !hasEmbeddedImage && ("clip".equals(widget.typeId)
				|| (widget.properties.getOrDefault("entryId", "").isEmpty() && entry != null && entry.kind == EntryKind.CLIP && !widget.properties.getOrDefault("media", "").endsWith(".png")));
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
		} else if ("oak_wood".equals(frame)) {
			graphics.fill(box.x() + 2, box.y() + 2, box.x() + 4, box.y() + 4, 0xFF4A3319);
			graphics.fill(box.right() - 4, box.y() + 2, box.right() - 2, box.y() + 4, 0xFF4A3319);
			graphics.fill(box.x() + 2, box.bottom() - 4, box.x() + 4, box.bottom() - 2, 0xFF4A3319);
			graphics.fill(box.right() - 4, box.bottom() - 4, box.right() - 2, box.bottom() - 2, 0xFF4A3319);
		} else if ("gilded_gold".equals(frame)) {
			graphics.fill(box.x() + 1, box.y() + 1, box.right() - 1, box.y() + 2, 0xFFFDE68A);
			graphics.fill(box.x() + 2, box.y() + 2, box.x() + 5, box.y() + 5, 0xFFFEF3C7);
			graphics.fill(box.right() - 5, box.y() + 2, box.right() - 2, box.y() + 5, 0xFFFEF3C7);
			graphics.fill(box.x() + 2, box.bottom() - 5, box.x() + 5, box.bottom() - 2, 0xFFFEF3C7);
			graphics.fill(box.right() - 5, box.bottom() - 5, box.right() - 2, box.bottom() - 2, 0xFFFEF3C7);
		} else if ("netherite".equals(frame)) {
			graphics.outline(box.x() + 1, box.y() + 1, box.width() - 2, box.height() - 2, 0xFF57505A);
			graphics.fill(box.x() + 2, box.y() + 2, box.x() + 4, box.y() + 4, 0xFFA855F7);
			graphics.fill(box.right() - 4, box.y() + 2, box.right() - 2, box.y() + 4, 0xFFA855F7);
			graphics.fill(box.x() + 2, box.bottom() - 4, box.x() + 4, box.bottom() - 2, 0xFFA855F7);
			graphics.fill(box.right() - 4, box.bottom() - 4, box.right() - 2, box.bottom() - 2, 0xFFA855F7);
		} else if ("filmstrip".equals(frame)) {
			for (int sx = box.x() + 4; sx < box.right() - 4; sx += 9) {
				graphics.fill(sx, box.y() + 1, sx + 4, box.y() + 3, 0xFFE4E4E7);
				graphics.fill(sx, box.bottom() - 3, sx + 4, box.bottom() - 1, 0xFFE4E4E7);
			}
		} else if (frame.startsWith("custom:")) {
			String frameId = frame.substring("custom:".length());
			String embHash = widget.properties.getOrDefault("frameEmbeddedHash", "");
			Optional<Path> resolved = controller.library().embeddedPool().resolveOrHeal(
					embHash,
					() -> {
						if (!CustomAssetCatalog.isSafeAssetId(frameId)) {
							return null;
						}
						Path customPath = controller.library().framesDir().resolve(frameId + ".png");
						try {
							return Files.isRegularFile(customPath) ? Files.readAllBytes(customPath) : null;
						} catch (IOException ignored) {
							return null;
						}
					},
					EmbeddedAssetPool.MAX_FRAME_BADGE_DIM);
			if (resolved.isPresent()) {
				TexId customTex = player.customAssetTextureId(resolved.get());
				if (customTex != null) {
					graphics.blit(customTex, box.x(), box.y(), box.width(), box.height());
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
			if (!widget.properties.getOrDefault("embeddedHash", "").isBlank()) {
				return null;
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

	private static void drawWashiTape(GuiDraw graphics, int x, int y, int w, int h, int argb) {
		graphics.fill(x + 1, y + 1, x + w + 1, y + h + 1, 0x22000000);
		graphics.fill(x, y, x + w, y + h, argb);
		graphics.fill(x + 1, y + 1, x + w - 1, y + 2, 0x38FFFFFF);
	}

	private static void drawPhotoCornerMount(
			GuiDraw graphics, int cx, int cy, boolean left, boolean top, int color) {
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
			GuiDraw graphics,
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

	private void renderPipNoteWidget(
			GuiDraw graphics,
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
			GuiDraw graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			AlbumSessionController controller,
			SbClipTexturePlayer player) {
		String assetId = widget.properties.getOrDefault("assetId", "");
		String embeddedHash = widget.properties.getOrDefault("embeddedHash", "");
		if (!assetId.isBlank() || !embeddedHash.isBlank()) {
			TexId stickerTex = null;
			if (!embeddedHash.isBlank()) {
				Optional<Path> resolved = controller.library().embeddedPool().resolveOrHeal(
						embeddedHash,
						() -> this.stickerCatalog.readAssetBytes(controller.library().rootDir(), assetId),
						EmbeddedAssetPool.MAX_STICKER_DIM);
				if (resolved.isPresent()) {
					stickerTex = player.customAssetTextureId(resolved.get());
				}
			}
			if (stickerTex == null && !assetId.isBlank()) {
				stickerTex = this.stickerCatalog.resolveTextureByAssetId(
						controller.library().rootDir(), assetId, player);
			}
			if (stickerTex != null) {
				if (assetId.startsWith("res:melt_tape:")) {
					Rect sq = fitAspect(box.x(), box.y(), box.width(), box.height(), 1, 1);
					graphics.blit(stickerTex, sq.x(), sq.y(), sq.width(), sq.height());
				} else {
					graphics.blit(stickerTex, box.x(), box.y(), box.width(), box.height());
				}
				return;
			}
			// Tier-3 safe non-crashing placeholder when asset is missing everywhere
			graphics.fill(box.x(), box.y(), box.right(), box.bottom(), 0x551E293B);
			graphics.outline(box.x(), box.y(), box.width(), box.height(), 0xCCF59E0B);
			SlateTheme.drawCenteredText(graphics, font, "?",
					box.x() + box.width() / 2, box.y() + Math.max(2, box.height() / 2 - 8), 0xFFF59E0B);
			String savedName = widget.properties.getOrDefault("text", "Missing");
			SlateTheme.drawCenteredText(graphics, font, SlateTheme.ellipsize(font, savedName, box.width() - 4),
					box.x() + box.width() / 2, box.y() + Math.max(10, box.height() / 2 + 2), 0xFFE2E8F0);
			return;
		}

		int stampBg = parseHexColor(widget.properties.get("bgHex"), 0xE67C2D12);
		int stampBorder = parseHexColor(widget.properties.get("borderHex"), 0xFFF59E0B);
		drawRoundedSticker(graphics, box.x(), box.y(), box.width(), box.height(), stampBg, stampBorder, false);
		String text = widget.properties.getOrDefault("text", "★ GG!");
		String ellipsized = SlateTheme.ellipsize(font, text, box.width() - 10);
		graphics.text(font,
				ellipsized,
				box.x() + (box.width() - font.width(ellipsized)) / 2,
				box.y() + (box.height() - font.lineHeight) / 2,
				0xFFFEF3C7, true);
	}

	private static void drawRoundedSticker(
			GuiDraw graphics,
			int x,
			int y,
			int w,
			int h,
			int bg,
			int border,
			boolean hovered) {
		if (w < 8 || h < 8) {
			SlateTheme.drawCard(graphics, x, y, w, h, bg, hovered ? 0xFFFFFFFF : border);
			return;
		}
		int right = x + w;
		int bottom = y + h;
		int dieCut = 0xFFFFFFFF;
		// 1px white rounded die-cut outer silhouette (2px corner cut)
		graphics.fill(x + 2, y, right - 2, y + 1, dieCut);
		graphics.fill(x + 1, y + 1, right - 1, y + 2, dieCut);
		graphics.fill(x, y + 2, right, bottom - 2, dieCut);
		graphics.fill(x + 1, bottom - 2, right - 1, bottom - 1, dieCut);
		graphics.fill(x + 2, bottom - 1, right - 2, bottom, dieCut);

		// Inner colored sticker body (rounded 1px inset)
		graphics.fill(x + 2, y + 1, right - 2, bottom - 1, bg);
		graphics.fill(x + 1, y + 2, right - 1, bottom - 2, bg);

		// Inner accent trim
		int innerTrim = hovered ? 0xFFFFFFFF : SlateTheme.withAlpha(border, 0xCC);
		graphics.fill(x + 3, y + 2, right - 3, y + 3, innerTrim);
		graphics.fill(x + 3, bottom - 3, right - 3, bottom - 2, innerTrim);
		graphics.fill(x + 2, y + 3, x + 3, bottom - 3, innerTrim);
		graphics.fill(right - 3, y + 3, right - 2, bottom - 3, innerTrim);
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

	private void renderTextWidget(GuiDraw graphics, Font font, Rect box, CanvasWidget widget, PaperStyle paper) {
		SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), paper.cardBg(), paper.borderColor());
		String text = widget.properties.getOrDefault("text", "Note");
		List<WrappedLine> lines = TextWrapHelper.wrap(text, Math.max(16, box.width() - 8), font::width);
		int textY = box.y() + 4;
		boolean shadow = !paper.isLight();
		for (WrappedLine line : lines) {
			if (textY + font.lineHeight > box.bottom() - 2) {
				break;
			}
			graphics.text(font, line.text(), box.x() + 4, textY, paper.textPrimary(), shadow);
			textY += font.lineHeight + 2;
		}
	}

	private void renderStickerPicker(
			GuiDraw graphics,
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

		// Pre-measure wrapped pack tabs: Starter pack first, then Stamps, then remaining packs
		record TabEntry(String id, String label, int width) {}
		List<TabEntry> tabs = new ArrayList<>();
		for (StickerPack pack : allPacks) {
			if ("res:melt_tape:starter".equals(pack.id())) {
				String ell = SlateTheme.ellipsize(font, pack.displayName(), 96);
				tabs.add(new TabEntry(pack.id(), ell, Math.min(106, Math.max(36, font.width(ell) + 10))));
				break;
			}
		}
		String stampsLbl = Component.translatable("melt_tape.sticker.pack.stamps").getString();
		tabs.add(new TabEntry("stamps", stampsLbl, Math.min(82, Math.max(36, font.width(stampsLbl) + 10))));
		for (StickerPack pack : allPacks) {
			if ("res:melt_tape:starter".equals(pack.id())) {
				continue;
			}
			String lbl = "custom".equals(pack.id())
					? Component.translatable("melt_tape.sticker.pack.custom").getString()
					: pack.displayName();
			String ell = SlateTheme.ellipsize(font, lbl, 84);
			tabs.add(new TabEntry(pack.id(), ell, Math.min(94, Math.max(36, font.width(ell) + 10))));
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

		// Header: title + Sample Pack + Open Stickers Folder + Reload Sticker Packs icons
		this.stickerSampleRect = new Rect(sx + w - 54, sy + 3, 14, 12);
		this.stickerOpenFolderRect = new Rect(sx + w - 37, sy + 3, 14, 12);
		this.stickerRefreshRect = new Rect(sx + w - 20, sy + 3, 14, 12);
		String headerTitle = Component.translatable("melt_tape.menu.insert_sticker").getString();
		if (this.stickerSampleRect.contains(mouseX, mouseY)) {
			headerTitle = Component.translatable("melt_tape.assets.create_sample").getString();
		} else if (this.stickerOpenFolderRect.contains(mouseX, mouseY)) {
			headerTitle = Component.translatable("melt_tape.sticker.open_folder").getString();
		} else if (this.stickerRefreshRect.contains(mouseX, mouseY)) {
			headerTitle = Component.translatable("melt_tape.sticker.refresh").getString();
		}
		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, headerTitle, w - 64),
				sx + pad, sy + 5, SlateTheme.TEXT_MUTED);

		SlateTheme.drawCard(graphics,
				this.stickerSampleRect.x(), this.stickerSampleRect.y(),
				this.stickerSampleRect.width(), this.stickerSampleRect.height(),
				SlateTheme.INPUT_BG,
				this.stickerSampleRect.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		graphics.text(font, "+", this.stickerSampleRect.x() + 4, this.stickerSampleRect.y() + 2,
				SlateTheme.ACCENT_CYAN, SlateTheme.TEXT_SHADOW);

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
				drawRoundedSticker(graphics, cx, cy, cellW, cellH, bs.bgHex(), bs.borderHex(), hover);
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
				TexId previewTex = player.customAssetTextureId(asset);
				if (previewTex != null) {
					graphics.blit(previewTex, cx + (cellW - 30) / 2, cy + 3, 30, 30);
				} else {
					graphics.text(font, "...", cx + (cellW - font.width("...")) / 2, cy + 14,
							SlateTheme.TEXT_MUTED, SlateTheme.TEXT_SHADOW);
				}
				String lbl = SlateTheme.ellipsize(font, asset.displayName(), cellW - 6);
				graphics.text(font, lbl,
						cx + (cellW - font.width(lbl)) / 2,
						cy + 36,
						SlateTheme.TEXT_PRIMARY, SlateTheme.TEXT_SHADOW);
				if (hover && !asset.displayName().isBlank()) {
					graphics.tooltip(font, Component.literal(asset.displayName()), mouseX, mouseY);
				}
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
		if (this.stickerPickerOpen && this.stickerPickerRect.contains((int) mouseX, (int) mouseY)) {
			if (this.stickerPickerMaxScroll > 0 && verticalAmount != 0.0) {
				int delta = verticalAmount < 0 ? 1 : -1;
				this.stickerPickerScrollRow = Math.max(0, Math.min(this.stickerPickerMaxScroll, this.stickerPickerScrollRow + delta));
			}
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
		if (this.stickerPickerOpen) {
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				if (this.stickerSampleRect.contains(mouseX, mouseY)) {
					try {
						SamplePackGenerator.SampleResult res = SamplePackGenerator.generateSamples(controller.library());
						player.clearCustomAssetCache();
						this.stickerCatalog.refresh(controller.library().rootDir());
						this.stickerPickerScrollRow = 0;
						JournalSounds.playPlaceWidget();
						Minecraft mc = Minecraft.getInstance();
						if (mc != null && mc.player != null) {
							McCompat.sendOverlayMessage(mc.player, Component.translatable(
									"melt_tape.toast.sample_created", res.createdCount()));
						}
					} catch (IOException ex) {
						LOGGER.warn("Failed to generate sample pack", ex);
					}
					return true;
				}
				if (this.stickerOpenFolderRect.contains(mouseX, mouseY)) {
					try {
						Path dir = controller.library().stickersDir();
						Files.createDirectories(dir);
						McCompat.openPath(dir);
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
						Map<String, String> props;
						if (hit.assetId().isEmpty()) {
							props = Map.of(
									"text", hit.text(),
									"bgHex", Integer.toHexString(hit.bgHex()),
									"borderHex", Integer.toHexString(hit.borderHex()));
						} else {
							String embeddedHash = "";
							if (!hit.assetId().startsWith("res:")) {
								byte[] raw = this.stickerCatalog.readAssetBytes(controller.library().rootDir(), hit.assetId());
								if (raw != null && raw.length > 0) {
									try {
										embeddedHash = controller.library().embeddedPool()
												.storeImageBytes(raw, EmbeddedAssetPool.MAX_STICKER_DIM);
									} catch (IOException ignored) {
										// Keep assetId fallback
									}
								}
							}
							props = embeddedHash.isEmpty()
									? Map.of("assetId", hit.assetId(), "text", hit.text())
									: Map.of("assetId", hit.assetId(), "text", hit.text(), "embeddedHash", embeddedHash);
						}
						double w;
						double h;
						if (hit.assetId().isEmpty()) {
							w = 0.28;
							h = 0.14;
						} else {
							Rect targetPageRect = this.stickerTargetPage == controller.leftPageIndex()
									? layout.leftPage() : layout.rightPage();
							w = 0.20;
							h = Math.min(0.50, w * targetPageRect.width() / Math.max(1.0, targetPageRect.height()));
						}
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

		if (button == InputConstants.MOUSE_BUTTON_LEFT
				&& this.armorBadgeRenderer.badgeRect().contains(mouseX, mouseY)) {
			this.armorBadgeRenderer.togglePinned();
			JournalSounds.playClick();
			return true;
		}
		if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK
				&& this.deskNotesPileWidget.mouseClicked(mouseX, mouseY, button, controller)) {
			return true;
		}

		if (this.styleBookmarkDrawer.mouseClicked(mouseX, mouseY, button, controller)) {
			this.inkColorPicker.close();
			this.stickerPickerOpen = false;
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
				this.inkColorPicker.close();
				controller.setActiveTool(AlbumSessionController.Tool.SELECT);
				JournalSounds.playClick();
				return true;
			}
			if (this.editMode) {
				if (this.toolSelRect.contains(mouseX, mouseY)) {
					this.inkColorPicker.close();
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
				if (this.toolEraserRect.contains(mouseX, mouseY)) {
					this.inkColorPicker.close();
					controller.setActiveTool(AlbumSessionController.Tool.ERASER);
					JournalSounds.playClick();
					return true;
				}
				if (this.toolUndoRect.contains(mouseX, mouseY)) {
					if (controller.undo()) {
						JournalSounds.playClick();
					}
					return true;
				}
				if (this.toolColorRect.contains(mouseX, mouseY)) {
					this.styleBookmarkDrawer.close();
					this.stickerPickerOpen = false;
					this.badgeStylePicker.close();
					if (this.inkColorPicker.isOpen()) {
						this.inkColorPicker.close();
					} else {
						this.inkColorPicker.open(this.toolColorRect);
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

		// Interactive buttons inside expanded/collapsed pip_note widgets (page flip, collapse, sign side, export)
		if (button == InputConstants.MOUSE_BUTTON_LEFT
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
			openPageContextMenu(pageIndex, pageRect, (int) mouseX, (int) mouseY,
					owner, controller, inlineEditor, contextMenu, confirmDialog, font, screenW, screenH);
			return true;
		}

		if (this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT) {
			controller.setSelectedWidgetId("");
			return true;
		}
		return false;
	}

	public boolean mouseDragged(double mouseX, double mouseY, DraftCLayout layout, AlbumSessionController controller) {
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
			boolean flipped = this.cardFlipAnimator.isTargetFlipped(widget.id);
			items.add(MenuItem.colored(
					Component.translatable(flipped ? "melt_tape.menu.flip_card_front" : "melt_tape.menu.flip_card"),
					SlateTheme.ACCENT_CYAN,
					() -> {
						this.cardFlipAnimator.toggle(widget.id);
						JournalSounds.playPageTurn();
					}));
			if (MediaZoomCrop.fromProperties(widget.properties).isZoomed()) {
				items.add(MenuItem.item(Component.translatable("melt_tape.menu.reset_zoom"), () -> {
					controller.updateWidgetZoom(pageIndex, widget.id, MediaZoomCrop.IDENTITY);
					JournalSounds.playClick();
				}));
			}
			items.add(MenuItem.item(Component.translatable("melt_tape.menu.frame_style"), () ->
					this.frameStylePicker.open(pageIndex, widget.id, widget.frameId, controller.library().rootDir())));
			items.add(MenuItem.colored(Component.translatable("melt_tape.menu.export_card_png"),
					SlateTheme.ACCENT_CYAN,
					() -> SpreadPngExporter.exportRegion(
							Minecraft.getInstance(), box, controller.library(),
							widget.properties.getOrDefault("caption", "card"))));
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
		if (("text".equals(widget.typeId) || "sticker".equals(widget.typeId))
				&& inlineEditor != null) {
			items.add(MenuItem.item(Component.translatable("melt_tape.menu.edit_text"), () ->
					inlineEditor.openInPlace(
							owner,
							box,
							controller.activePaperStyle(),
							widget.properties.getOrDefault("text", ""),
							"sticker".equals(widget.typeId) ? 64 : 600,
							!"sticker".equals(widget.typeId),
							nextText -> controller.updateWidgetText(pageIndex, widget.id, nextText))));
		}
		if ("pip_note".equals(widget.typeId)) {
			PipNoteData pip = PipNoteData.fromProperties(widget.properties);
			if (inlineEditor != null) {
				items.add(MenuItem.item(Component.translatable(pip.isSign()
						? "melt_tape.menu.edit_sign_text" : "melt_tape.menu.edit_page_text"), () -> {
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
								controller.updatePipNoteData(pageIndex, widget.id, updated);
							});
				}));
				items.add(MenuItem.item(Component.translatable("melt_tape.menu.edit_title"), () ->
						inlineEditor.openInPlace(
								owner,
								new Rect(box.x(), box.y(), box.width(), 16),
								controller.activePaperStyle(),
								pip.title(),
								64,
								false,
								nextTitle -> controller.updatePipNoteData(pageIndex, widget.id, pip.withTitle(nextTitle)))));
			}
			if (pip.isBook()) {
				items.add(MenuItem.item(Component.translatable("melt_tape.menu.pip_add_page"), () -> {
					controller.updatePipNoteData(pageIndex, widget.id, pip.withAddedPage());
					JournalSounds.playPageTurn();
				}));
				if (pip.pageCount() > 1) {
					items.add(MenuItem.item(Component.translatable("melt_tape.menu.pip_remove_page"), () -> {
						controller.updatePipNoteData(pageIndex, widget.id, pip.withRemovedCurrentPage());
						JournalSounds.playClick();
					}));
				}
				items.add(MenuItem.colored(Component.translatable("melt_tape.menu.export_writable_book"),
						SlateTheme.ACCENT_CYAN,
						() -> VanillaNoteBridge.exportBookToHand(Minecraft.getInstance(), pip, false)));
				items.add(MenuItem.item(Component.translatable("melt_tape.menu.export_signed_book"),
						() -> VanillaNoteBridge.exportBookToHand(Minecraft.getInstance(), pip, true)));
			} else {
				items.add(MenuItem.item(Component.translatable("melt_tape.menu.pip_flip_sign"), () -> {
					controller.updatePipNoteData(pageIndex, widget.id, pip.withToggledSignSide());
					JournalSounds.playClick();
				}));
			}
			items.add(MenuItem.item(Component.translatable(pip.collapsed()
					? "melt_tape.menu.pip_expand" : "melt_tape.menu.pip_collapse"), () -> {
				controller.updatePipNoteData(pageIndex, widget.id, pip.withCollapsed(!pip.collapsed()));
				JournalSounds.playPageTurn();
			}));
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
		if ("item_chip".equals(widget.typeId)) {
			boolean iconOnly = ClientItemBadgeRenderer.isIconOnly(widget);
			items.add(MenuItem.item(
					Component.translatable(iconOnly
							? "melt_tape.menu.item_mode_badge"
							: "melt_tape.menu.item_mode_icon_only"),
					() -> {
						controller.toggleItemChipDisplayMode(pageIndex, widget.id);
						JournalSounds.playClick();
					}));
			items.add(MenuItem.item(Component.translatable("melt_tape.menu.item_badge_style"), () ->
					this.badgeStylePicker.open(pageIndex, widget.id, widget, x, y, controller.library().rootDir())));
			if (inlineEditor != null) {
				items.add(MenuItem.item(Component.translatable("melt_tape.menu.edit_description"), () ->
						inlineEditor.open(
								owner,
								Component.translatable("melt_tape.editor.edit_description"),
								widget.properties.getOrDefault("description", ""),
								200,
								nextDesc -> controller.updateItemChipDescription(pageIndex, widget.id, nextDesc))));
			}
			items.add(MenuItem.item(Component.translatable("melt_tape.menu.replace_held_item"), () -> {
				replaceWithHeldItem(pageIndex, widget.id, controller);
			}));
		}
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
			ConfirmDialogOverlay confirmDialog,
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
							600,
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
		Optional<ItemStack> heldOpt = ClientItemBadgeRenderer.findHeldItem(Minecraft.getInstance());
		if (heldOpt.isPresent()) {
			items.add(MenuItem.item(
					Component.translatable("melt_tape.menu.insert_held_item_named",
							heldOpt.get().getHoverName().getString()),
					() -> {
						if (insertHeldItemChip(pageIndex, nx, ny, controller)) {
							JournalSounds.playPlaceWidget();
						}
					}));
		} else {
			items.add(MenuItem.colored(
					Component.translatable("melt_tape.menu.insert_held_item_empty"),
					SlateTheme.TEXT_MUTED,
					() -> insertHeldItemChip(pageIndex, nx, ny, controller)));
		}
		Optional<PipNoteData> heldBook = VanillaNoteBridge.extractHeldBook(Minecraft.getInstance());
		if (heldBook.isPresent()) {
			PipNoteData bookData = heldBook.get();
			items.add(MenuItem.colored(
					Component.translatable("melt_tape.menu.paste_held_book",
							bookData.displayTitle(), bookData.pageCount()),
					SlateTheme.ACCENT_CYAN,
					() -> {
						controller.addWidget(pageIndex, new CanvasWidget(
								controller.nextWidgetId("pip"), "pip_note",
								nx, ny, 0.76, 0.42, 0.0f, 4, "", bookData.toProperties()));
						JournalSounds.playPlaceWidget();
					}));
		}
		Optional<PipNoteData> targetSign = VanillaNoteBridge.extractTargetedSign(Minecraft.getInstance());
		if (targetSign.isPresent()) {
			PipNoteData signData = targetSign.get();
			items.add(MenuItem.colored(
					Component.translatable("melt_tape.menu.paste_targeted_sign", signData.displayTitle()),
					SlateTheme.ACCENT_CYAN,
					() -> {
						controller.addWidget(pageIndex, new CanvasWidget(
								controller.nextWidgetId("pip"), "pip_note",
								nx, ny, 0.74, 0.28, 0.0f, 4, "", signData.toProperties()));
						JournalSounds.playPlaceWidget();
					}));
		}
		ClientCaptureController capture = ClientCaptureController.instance();
		int pileCount = capture != null && capture.deskNotesPile() != null ? capture.deskNotesPile().size() : 0;
		if (pileCount > 0) {
			items.add(MenuItem.item(
					Component.translatable("melt_tape.menu.from_desk_pile", pileCount),
					() -> this.deskNotesPileWidget.open()));
		}
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.insert_blank_note"), () -> {
			PipNoteData blank = PipNoteData.forBook("Note", "", List.of(""), false);
			controller.addWidget(pageIndex, new CanvasWidget(
					controller.nextWidgetId("pip"), "pip_note",
					nx, ny, 0.74, 0.36, 0.0f, 4, "", blank.toProperties()));
			JournalSounds.playPlaceWidget();
		}));
		items.add(MenuItem.colored(Component.translatable("melt_tape.menu.export_spread_png"),
				SlateTheme.ACCENT_CYAN,
				() -> {
					DraftCLayout curLayout = BookLayoutCalculator.calculate(screenW, screenH);
					String base = controller.activeStoryBookId().isBlank() ? "spread" : controller.activeStoryBookId();
					SpreadPngExporter.exportRegion(Minecraft.getInstance(), curLayout.bookCover(), controller.library(), base);
				}));
		if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK) {
			controller.stories().stream()
					.filter(s -> s.id.equals(controller.activeStoryBookId()))
					.findFirst()
					.ifPresent(activeStory -> items.add(MenuItem.colored(
							Component.translatable("melt_tape.menu.export_story_bundle"),
							SlateTheme.ACCENT_CYAN,
							() -> exportStoryBundle(controller, activeStory))));
		}
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.insert_sticker"), () -> {
			this.stickerTargetPage = pageIndex;
			this.stickerTargetNx = nx;
			this.stickerTargetNy = ny;
			this.stickerPickerRect = new Rect(x, y, 140, 120);
			this.stickerPickerOpen = true;
		}));

		for (var action : MeltTapeClientMod.addonRegistry().pageContextActions()) {
			try {
				if (action.isAvailable(controller, pageIndex)) {
					Component label = Component.translatable(action.labelTranslationKey());
					Runnable run = () -> action.execute(controller, pageIndex, nx, ny);
					if (action.accentColor() != 0) {
						items.add(MenuItem.colored(label, action.accentColor(), run));
					} else {
						items.add(MenuItem.item(label, run));
					}
				}
			} catch (RuntimeException ex) {
				LOGGER.warn("PageContextActionContributor {} failed", action.actionId(), ex);
			}
		}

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

		if (controller.activeBook().spreadCount() > 1) {
			items.add(MenuItem.colored(Component.translatable("melt_tape.menu.remove_spread"), SlateTheme.DANGER, () -> {
				if (controller.isCurrentSpreadEmpty() || confirmDialog == null) {
					if (controller.removeCurrentSpread()) {
						JournalSounds.playClick();
					}
				} else {
					int leftNum = controller.leftPageIndex() + 1;
					int rightNum = controller.rightPageIndex() + 1;
					int widgets = controller.currentSpreadWidgetCount();
					int strokes = controller.currentSpreadStrokeCount();
					confirmDialog.open(
							Component.translatable("melt_tape.confirm.delete_spread_title"),
							Component.translatable("melt_tape.confirm.delete_spread_body",
									leftNum, rightNum, widgets, strokes),
							Component.translatable("melt_tape.confirm.delete"),
							Component.translatable("melt_tape.confirm.cancel"),
							true,
							() -> {
								if (controller.removeCurrentSpread()) {
									JournalSounds.playClick();
								}
							});
				}
			}));
		}

		for (MeltTapeAddon addon : MeltTapeClientMod.addonRegistry().registeredAddons()) {
			items.add(MenuItem.header(Component.literal("🧩 " + addon.displayName())));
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

	private static void exportStoryBundle(AlbumSessionController controller, StoryCollection story) {
		try {
			String safe = story.title == null || story.title.isBlank() ? story.id : story.title.replaceAll("[^a-zA-Z0-9_-]", "_");
			Path out = controller.library().exportsDir().resolve(safe + ".journal");
			StoryBundleArchive.ExportResult res = StoryBundleArchive.exportStory(controller.library(), story, out);
			JournalSounds.playPlaceWidget();
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.player != null) {
				McCompat.sendOverlayMessage(mc.player, Component.translatable(
						"melt_tape.toast.story_exported", res.archiveFile().getFileName().toString()));
			}
		} catch (IOException ex) {
			LOGGER.warn("Failed to export .melttape story bundle", ex);
		}
	}

	private static boolean insertHeldItemChip(int pageIndex, double nx, double ny, AlbumSessionController controller) {
		Minecraft mc = Minecraft.getInstance();
		Optional<ItemStack> heldOpt = ClientItemBadgeRenderer.findHeldItem(mc);
		if (heldOpt.isEmpty()) {
			if (mc != null && mc.player != null) {
				McCompat.sendOverlayMessage(mc.player, Component.translatable("melt_tape.toast.no_held_item"));
			}
			return false;
		}
		Map<String, String> props = ClientItemBadgeRenderer.serializeItemStack(mc, heldOpt.get());
		props.put("displayMode", AlbumSessionController.ITEM_MODE_BADGE);
		controller.addWidget(pageIndex, new CanvasWidget(
				controller.nextWidgetId("chip"), "item_chip", nx, ny, 0.48, 0.12, 0.0f, 3, "classic",
				props));
		return true;
	}

	private static void replaceWithHeldItem(int pageIndex, String widgetId, AlbumSessionController controller) {
		Minecraft mc = Minecraft.getInstance();
		Optional<ItemStack> heldOpt = ClientItemBadgeRenderer.findHeldItem(mc);
		if (heldOpt.isEmpty()) {
			if (mc != null && mc.player != null) {
				McCompat.sendOverlayMessage(mc.player, Component.translatable("melt_tape.toast.no_held_item"));
			}
			return;
		}
		controller.replaceItemChipData(pageIndex, widgetId, ClientItemBadgeRenderer.serializeItemStack(mc, heldOpt.get()));
		JournalSounds.playPlaceWidget();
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
		drawEditorialHeaderRule(graphics, rightPage, paper);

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
		boolean iconOnly = "item_chip".equals(widget.typeId) && ClientItemBadgeRenderer.isIconOnly(widget);
		boolean isSticker = "sticker".equals(widget.typeId);
		int minW = isSticker ? 8 : (iconOnly ? 20 : 16);
		int minH = isSticker ? 8 : (iconOnly ? 20 : ("item_chip".equals(widget.typeId) ? 22 : 14));
		int w = Math.max(minW, (int) Math.round(widget.width * pageRect.width()));
		int h = Math.max(minH, (int) Math.round(widget.height * pageRect.height()));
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
