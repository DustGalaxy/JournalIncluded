package com.melttape.client.ui;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.ui.book.AdvancementFilterOverlay;
import com.melttape.client.ui.book.BookCoverAnimator;
import com.melttape.client.ui.book.BookshelfDrawer;
import com.melttape.client.ui.book.MediaLightboxOverlay;
import com.melttape.client.ui.book.MomentPreviewWindow;
import com.melttape.client.ui.book.PageFlipAnimator;
import com.melttape.client.ui.book.StoryPlaybackOverlay;
import com.melttape.client.ui.context.ContextMenuOverlay;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.media.PageMusicPlayer;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.panels.BookCanvasPanel;
import com.melttape.client.ui.panels.SettingsPanel;
import com.melttape.client.ui.panels.TimelineRailPanel;
import com.melttape.client.ui.slate.ConfirmDialogOverlay;
import com.melttape.client.ui.slate.InlineTextEditor;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.config.CaptureHudMode;
import com.melttape.config.MeltTapeConfig;
import com.melttape.core.media.FfmpegLocator;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator;
import com.melttape.core.scrapbook.BookLayoutCalculator.BookResizeCorner;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.DragPhysicsSpring;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.CustomAssetImporter;
import com.melttape.core.storage.CustomAssetImporter.TargetKind;
import com.melttape.core.storage.StoryBundleArchive;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//? } else if >=1.21.9 {
/*import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;*/
//? } else {
/*import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.StringUtil;*/
//? }

/**
 * Windowless, diegetic in-game journal screen floating directly over the live Minecraft world.
 */
public final class MeltTapeScreen extends Screen {
	private final AlbumSessionController controller;
	private final TimelineRailPanel timelinePanel = new TimelineRailPanel();
	private final BookCanvasPanel bookPanel = new BookCanvasPanel();
	private final SettingsPanel settingsPanel = new SettingsPanel();
	private final ContextMenuOverlay contextMenu = new ContextMenuOverlay();
	private final SbClipTexturePlayer clipPlayer = new SbClipTexturePlayer();
	private final PageMusicPlayer musicPlayer = new PageMusicPlayer();
	private final PageFlipAnimator flipAnimator = new PageFlipAnimator();
	private final BookCoverAnimator bookCoverAnimator = new BookCoverAnimator();
	private final InlineTextEditor inlineEditor = new InlineTextEditor();
	private final ConfirmDialogOverlay confirmDialog = new ConfirmDialogOverlay();
	private final AdvancementFilterOverlay advancementFilter = new AdvancementFilterOverlay();
	private final MomentPreviewWindow momentPreviewWindow = new MomentPreviewWindow();
	private final MediaLightboxOverlay lightbox = new MediaLightboxOverlay();
	private final StoryPlaybackOverlay storyPlayback = new StoryPlaybackOverlay();
	private final BookshelfDrawer bookshelfDrawer = new BookshelfDrawer();

	private DraftCLayout layout;
	private long lastFrameMs = System.currentTimeMillis();
	private long lastFrameNanos = 0L;

	private final DragPhysicsSpring bookDragSpring = DragPhysicsSpring.forBook();
	private final DragPhysicsSpring timelineCardSpring = DragPhysicsSpring.forPhotoCard();
	private boolean hasPlayedOpenAnim = false;
	private boolean sessionInitialized = false;
	private boolean closingScreen = false;
	private boolean recenteringBook = false;
	private double bookOffsetFloatX = 0.0;
	private double bookOffsetFloatY = 0.0;

	private int bookOffsetX = 0;
	private int bookOffsetY = 0;
	private boolean bookShelved = false;
	private float bookScaleW = MeltTapeConfig.DEFAULT_BOOK_SCALE;
	private float bookScaleH = MeltTapeConfig.DEFAULT_BOOK_SCALE;
	private CanvasBook lastSyncedBook = null;
	private boolean draggingBook = false;
	private double bookDragStartMouseX = 0.0;
	private double bookDragStartMouseY = 0.0;
	private int bookDragOrigOffsetX = 0;
	private int bookDragOrigOffsetY = 0;
	private BookResizeCorner resizingCorner = BookResizeCorner.NONE;
	private double resizeStartMouseX = 0.0;
	private double resizeStartMouseY = 0.0;
	private int resizeStartCoverW = 0;
	private int resizeStartCoverH = 0;
	private int resizeDefaultCoverW = 1;
	private int resizeDefaultCoverH = 1;

	private Rect headerHudToggleRect = new Rect(0, 0, 0, 0);
	private Rect headerSettingsRect = new Rect(0, 0, 0, 0);
	private Rect headerCloseRect = new Rect(0, 0, 0, 0);
	//? if <1.21.9 {
	/*private long lastClickTimeMs = 0L;
	private double lastClickX = -1000.0;
	private double lastClickY = -1000.0;*/
	//? }

	public MeltTapeScreen() {
		super(Component.translatable("mod.melt_tape.name"));
		ClientCaptureController capture = ClientCaptureController.instance();
		CrossInstanceLibrary lib = capture != null
				? capture.library()
				: new CrossInstanceLibrary(CrossInstanceLibrary.defaultRootDir());
		this.controller = new AlbumSessionController(
				lib,
				MeltTapeClientMod.configManager(),
				MeltTapeClientMod.addonRegistry().timelineFilters());
	}

	public Rect editBtnRect() {
		return this.bookPanel.editBtnRect();
	}

	public Rect settingsBtnRect() {
		return this.headerSettingsRect;
	}

	public BookCanvasPanel bookPanel() {
		return this.bookPanel;
	}

	public AlbumSessionController controller() {
		return this.controller;
	}

	public ContextMenuOverlay contextMenu() {
		return this.contextMenu;
	}

	public TimelineRailPanel timelinePanel() {
		return this.timelinePanel;
	}

	public ConfirmDialogOverlay confirmDialog() {
		return this.confirmDialog;
	}

	public SettingsPanel settingsPanel() {
		return this.settingsPanel;
	}

	public AdvancementFilterOverlay advancementFilter() {
		return this.advancementFilter;
	}

	public MomentPreviewWindow momentPreviewWindow() {
		return this.momentPreviewWindow;
	}

	public BookshelfDrawer bookshelfDrawer() {
		return this.bookshelfDrawer;
	}

	public Rect headerMomentsRect() {
		return this.timelinePanel.momentsBtnRect();
	}

	public int bookOffsetX() {
		return this.bookOffsetX;
	}

	public int bookOffsetY() {
		return this.bookOffsetY;
	}

	public void resetBookPosition() {
		this.bookOffsetX = 0;
		this.bookOffsetY = 0;
	}

	public float bookScaleW() {
		return this.bookScaleW;
	}

	public float bookScaleH() {
		return this.bookScaleH;
	}

	public boolean isBookShelved() {
		return this.bookShelved;
	}

	public void setBookShelved(boolean shelved) {
		this.bookShelved = shelved;
	}

	private String activeDeskStoryId() {
		if (this.bookShelved || this.controller.viewMode() != AlbumSessionController.ViewMode.STORY_BOOK) {
			return "";
		}
		return this.controller.activeStoryBookId();
	}

	private void syncBookScaleFromActiveBook() {
		CanvasBook active = this.controller.activeBook();
		if (this.resizingCorner == BookResizeCorner.NONE && active != this.lastSyncedBook) {
			this.lastSyncedBook = active;
			this.bookScaleW = this.controller.activeBookScaleW();
			this.bookScaleH = this.controller.activeBookScaleH();
		}
	}

	@Override
	protected void init() {
		super.init();
		MeltTapeConfig cfg = MeltTapeClientMod.configManager().config();
		SlateTheme.apply(cfg.uiTheme);
		if (!this.sessionInitialized) {
			this.sessionInitialized = true;
			this.bookShelved = cfg.lastBookShelved;
			this.controller.refreshFromLibrary();
			this.controller.restoreLastOpenedStory(cfg.lastOpenedStoryId, cfg.lastOpenedSpreadIndex);
		}
		syncBookScaleFromActiveBook();
		this.timelinePanel.setOnOpenMomentPreview(this.momentPreviewWindow::open);
		this.bookPanel.setOnOpenLightbox(this.lightbox::openSpread);
		this.bookPanel.setOnStartStoryPlayback(() -> {
			this.momentPreviewWindow.close(this.clipPlayer);
			this.storyPlayback.start(this.controller, this.clipPlayer, this.musicPlayer);
		});
		this.momentPreviewWindow.setOnOpenLightbox(() -> this.lightbox.openFromMoments(
				this.controller.filteredEntries(),
				this.controller.selectedEntry().map(e -> e.id).orElse("")));
		this.timelinePanel.setOnToggleMomentPreview(() -> {
			if (this.momentPreviewWindow.isOpen()) {
				this.momentPreviewWindow.close(this.clipPlayer);
			} else {
				this.momentPreviewWindow.open();
			}
		});
		this.bookshelfDrawer.setOnBookOpened(() -> {
			this.bookShelved = false;
			this.bookOffsetX = 0;
			this.bookOffsetY = 0;
			this.recenteringBook = false;
			this.bookDragSpring.reset();
			this.bookCoverAnimator.triggerOpen(true);
			syncBookScaleFromActiveBook();
			persistLastOpenedBookState();
		});
		syncBookScaleFromActiveBook();
		this.layout = BookLayoutCalculator.calculate(
				this.width, this.height, this.bookOffsetX, this.bookOffsetY, this.bookScaleW, this.bookScaleH);
		if (!this.hasPlayedOpenAnim) {
			this.hasPlayedOpenAnim = true;
			if (!this.bookShelved) {
				this.bookCoverAnimator.triggerOpen(false);
			} else {
				JournalSounds.playPageTurn();
			}
		}
	}

	//? if >=26.1 {
	@Override
	public void extractRenderState(GuiGraphicsExtractor rawGraphics, int mouseX, int mouseY, float delta) {
		renderContent(new GuiDraw(rawGraphics), mouseX, mouseY, delta);
	}
	//? } else {
	/*@Override
	public void render(GuiGraphics rawGraphics, int mouseX, int mouseY, float delta) {
		renderContent(new GuiDraw(rawGraphics), mouseX, mouseY, delta);
	}

	@Override
	public void renderBackground(GuiGraphics rawGraphics, int mouseX, int mouseY, float delta) {
		// Windowless diegetic journal floats directly over the live world
	}*/
	//? }

	private void renderContent(GuiDraw graphics, int mouseX, int mouseY, float delta) {
		long nowMs = System.currentTimeMillis();
		long dt = Math.max(0L, Math.min(100L, nowMs - this.lastFrameMs));
		this.lastFrameMs = nowMs;
		long nowNanos = System.nanoTime();
		if (this.lastFrameNanos == 0L) {
			this.lastFrameNanos = nowNanos;
		}
		double dtSec = Math.max(0.0, Math.min(0.05, (nowNanos - this.lastFrameNanos) / 1_000_000_000.0));
		this.lastFrameNanos = nowNanos;

		if (this.recenteringBook && !this.draggingBook) {
			double alpha = 1.0 - Math.exp(-14.0 * dtSec);
			this.bookOffsetFloatX += (0.0 - this.bookOffsetFloatX) * alpha;
			this.bookOffsetFloatY += (0.0 - this.bookOffsetFloatY) * alpha;
			if (Math.hypot(this.bookOffsetFloatX, this.bookOffsetFloatY) < 0.6) {
				this.bookOffsetFloatX = 0.0;
				this.bookOffsetFloatY = 0.0;
				this.recenteringBook = false;
			}
			this.bookOffsetX = (int) Math.round(this.bookOffsetFloatX);
			this.bookOffsetY = (int) Math.round(this.bookOffsetFloatY);
		}
		this.clipPlayer.tick(dt);
		this.musicPlayer.tick();
		this.flipAnimator.tick(dt);
		this.bookCoverAnimator.tick();
		this.storyPlayback.tick(dt, this.controller, this.clipPlayer, this.musicPlayer, this.flipAnimator);
		this.bookPanel.setPresentationMode(this.storyPlayback.isActive());

		syncBookScaleFromActiveBook();
		this.layout = BookLayoutCalculator.calculate(
				this.width, this.height, this.bookOffsetX, this.bookOffsetY, this.bookScaleW, this.bookScaleH);
		this.bookDragSpring.update(dtSec, this.draggingBook, this.layout.bookCover().x());
		this.timelineCardSpring.update(dtSec, this.timelinePanel.isActivelyDragging(), mouseX);

		// Soft ambient world vignette (no window chrome or panels)
		boolean lightUi = SlateTheme.currentTheme().isLight();
		int topTint = lightUi ? 0x48101620 : 0x55080C14;
		int botTint = lightUi ? 0x6C080C14 : 0x8804060C;
		graphics.fillGradient(0, 0, this.width, this.height, topTint, botTint);

		if (!this.storyPlayback.isActive()) {
			renderCornerControls(graphics, this.layout.header(), mouseX, mouseY);
		}

		if (this.controller.isSettingsOpen()) {
			this.settingsPanel.render(graphics, this.font, this.layout, this.controller,
					this.flipAnimator, mouseX, mouseY);
		} else if (!this.bookShelved) {
			boolean allowTooltips = !this.contextMenu.isOpen()
					&& !this.inlineEditor.isActive()
					&& !this.confirmDialog.isOpen()
					&& !this.bookCoverAnimator.isAnimating()
					&& !this.momentPreviewWindow.contains(mouseX, mouseY)
					&& !this.bookshelfDrawer.contains(mouseX, mouseY);
			Runnable drawOpenBook = () -> {
				this.bookPanel.render(graphics, this.font, this.layout, this.controller,
						this.clipPlayer, this.musicPlayer, this.flipAnimator, allowTooltips, mouseX, mouseY);
				if (!this.storyPlayback.isActive()) {
					renderBookResizeHandles(graphics, mouseX, mouseY);
				}
			};

			if (this.bookCoverAnimator.isAnimating()) {
				String activeId = this.controller.activeStoryBookId();
				var activeStory = this.controller.stories().stream()
						.filter(s -> s.id.equals(activeId))
						.findFirst()
						.orElse(null);
				BookCoverStyle coverStyle = this.controller.coverStyleForStory(activeStory);
				PaperStyle paperStyle = this.controller.paperStyleForStory(activeStory);
				String title = activeStory != null && activeStory.title != null ? activeStory.title : "";
				this.bookCoverAnimator.renderAnimatedBook(
						graphics, this.font, this.layout, coverStyle, paperStyle, title, drawOpenBook);
			} else if (!this.bookDragSpring.isResting()) {
				Rect bc = this.layout.bookCover();
				float cx = bc.x() + bc.width() / 2.0f;
				float cy = bc.y() + bc.height() / 2.0f;
				float lift = this.bookDragSpring.liftProgress();
				float scale = 1.0f + 0.018f * lift;
				float liftY = -3.0f * lift;
				float tiltRad = (float) Math.toRadians(this.bookDragSpring.tiltDeg());

				// Soft elevated drop shadow under the lifted book
				if (lift > 0.02f) {
					int shOff = Math.max(2, Math.round(6.0f * lift));
					int shAlpha = Math.min(0x55, Math.round(0x55 * lift)) << 24;
					graphics.fill(bc.x() + shOff, bc.y() + shOff + 2,
							bc.right() + shOff, bc.bottom() + shOff + 2, shAlpha);
				}

				graphics.pushPose();
				try {
					graphics.translate(cx, cy + liftY);
					if (Math.abs(tiltRad) > 0.0005f) {
						graphics.rotate(tiltRad);
					}
					if (Math.abs(scale - 1.0f) > 0.0005f) {
						graphics.scale(scale, scale);
					}
					graphics.translate(-cx, -cy);
					drawOpenBook.run();
				} finally {
					graphics.popPose();
				}
			} else {
				drawOpenBook.run();
			}
		}

		if (this.storyPlayback.isActive()) {
			this.storyPlayback.render(graphics, this.font, this.width, this.height,
					this.controller, mouseX, mouseY);
		} else {
			// Render bottom horizontal dot-timeline + floating Focus Fan above the lower book edge
			this.timelinePanel.setMomentPreviewOpen(this.momentPreviewWindow.isOpen());
			this.timelinePanel.render(graphics, this.font, this.layout.timelineRail(), this.controller,
					this.clipPlayer, mouseX, mouseY);

			// Drag-to-paste ghost preview when dragging a Moment card onto a Story Book
			if (this.timelinePanel.isActivelyDragging()
					&& !this.controller.isSettingsOpen()
					&& !this.bookShelved
					&& this.controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK) {
				renderTimelineDragGhost(graphics, mouseX, mouseY);
			}

			// Left-edge slide-out multi-tier Bookshelf drawer (shows only books physically on the shelf)
			this.bookshelfDrawer.render(graphics, this.font, this.width, this.height,
					this.controller, activeDeskStoryId(), this.draggingBook, this.contextMenu.isOpen(), mouseX, mouseY);

			// Detached, draggable Moment preview modal floating above book, shelf & timeline
			this.momentPreviewWindow.render(graphics, this.font, this.width, this.height,
					this.controller, this.clipPlayer, mouseX, mouseY);
		}

		// Render context menu, inline editor, confirm dialog & advancement filter last so they sit above every widget
		this.contextMenu.render(graphics, this.font, mouseX, mouseY);
		this.inlineEditor.render(graphics, this.font, this.width, this.height, mouseX, mouseY);
		this.confirmDialog.render(graphics, this.font, this.width, this.height, mouseX, mouseY);
		this.advancementFilter.render(graphics, this.font, this.width, this.height, mouseX, mouseY);
		this.lightbox.render(graphics, this.font, this.width, this.height,
				this.controller, this.clipPlayer, mouseX, mouseY);
	}

	private void renderTimelineDragGhost(GuiDraw graphics, int mouseX, int mouseY) {
		int gx = mouseX - 24;
		int gy = mouseY - 17;
		int gw = 48;
		int gh = 34;
		float tiltRad = (float) Math.toRadians(this.timelineCardSpring.tiltDeg());
		float cx = gx + gw / 2.0f;
		float cy = gy + gh / 2.0f;
		graphics.pushPose();
		try {
			if (Math.abs(tiltRad) > 0.0005f) {
				graphics.rotateAbout(tiltRad, cx, cy);
			}
			graphics.fill(gx + 3, gy + 4, gx + gw + 3, gy + gh + 4, 0x66000000);
			SlateTheme.drawCard(graphics, gx, gy, gw, gh, 0xEEFAF6EE, SlateTheme.ACCENT_CYAN);
			String dragId = this.timelinePanel.draggingEntryId();
			var found = this.controller.allEntries().stream()
					.filter(e -> e.id.equals(dragId))
					.findFirst();
			if (found.isPresent()) {
				var thumbId = this.clipPlayer.thumbTextureIdFor(this.controller.library(), found.get());
				if (thumbId != null) {
					graphics.blit(thumbId, gx + 3, gy + 3, gw - 6, gh - 12);
				}
				String cap = SlateTheme.ellipsize(this.font, "+ " + found.get().title, gw - 6);
				graphics.text(this.font, cap, gx + 3, gy + gh - 9, 0xFF0F172A, false);
			}
		} finally {
			graphics.popPose();
		}
	}

	private void renderBookResizeHandles(GuiDraw graphics, int mouseX, int mouseY) {
		if (this.layout == null) {
			return;
		}
		Rect c = this.layout.bookCover();
		BookResizeCorner hovered = BookLayoutCalculator.hitResizeCorner(this.layout, mouseX, mouseY);
		boolean activeBL = this.resizingCorner == BookResizeCorner.BOTTOM_LEFT || hovered == BookResizeCorner.BOTTOM_LEFT;
		boolean activeBR = this.resizingCorner == BookResizeCorner.BOTTOM_RIGHT || hovered == BookResizeCorner.BOTTOM_RIGHT;

		int colBL = activeBL ? SlateTheme.ACCENT_CYAN : 0x66CBD5E1;
		int colBR = activeBR ? SlateTheme.ACCENT_CYAN : 0x66CBD5E1;

		// Subtle L-bracket grip on bottom-left corner of the cover
		graphics.fill(c.x(), c.bottom() - 7, c.x() + 2, c.bottom(), colBL);
		graphics.fill(c.x(), c.bottom() - 2, c.x() + 7, c.bottom(), colBL);

		// Subtle L-bracket grip on bottom-right corner of the cover
		graphics.fill(c.right() - 2, c.bottom() - 7, c.right(), c.bottom(), colBR);
		graphics.fill(c.right() - 7, c.bottom() - 2, c.right(), c.bottom(), colBR);
	}

	private void renderCornerControls(GuiDraw graphics, Rect header, int mouseX, int mouseY) {
		int y = header.y() + 2;

		this.headerCloseRect = new Rect(header.right() - 14, y, 12, 12);
		this.headerSettingsRect = new Rect(this.headerCloseRect.x() - 16, y, 12, 12);

		MeltTapeConfig cfg = this.controller.config();
		String recLabel = cfg.preSeconds + "+" + cfg.postSeconds + "s "
				+ (cfg.captureHudMode == CaptureHudMode.PRE_HUD ? "PRE" : "HUD");
		int recW = this.font.width(recLabel) + 12;
		this.headerHudToggleRect = new Rect(this.headerSettingsRect.x() - recW - 6, y, recW, 12);

		boolean hoverRec = this.headerHudToggleRect.contains(mouseX, mouseY);
		graphics.fill(this.headerHudToggleRect.x() + 2, y + 4, this.headerHudToggleRect.x() + 5, y + 7, SlateTheme.DANGER);
		graphics.text(this.font, recLabel, this.headerHudToggleRect.x() + 8, y + 2,
				hoverRec ? 0xFFFFFFFF : 0xBBE2E8F0, true);

		boolean settingsOpen = this.controller.isSettingsOpen();
		boolean hoverSet = this.headerSettingsRect.contains(mouseX, mouseY);
		drawGearIcon(graphics, this.headerSettingsRect.x() + 1, y + 1,
				settingsOpen ? SlateTheme.ACCENT_CYAN : (hoverSet ? 0xFFFFFFFF : 0xCCCBD5E1));

		boolean hoverClose = this.headerCloseRect.contains(mouseX, mouseY);
		graphics.text(this.font, "✕", this.headerCloseRect.x() + 2, y + 2,
				hoverClose ? SlateTheme.DANGER : 0xCCCBD5E1, true);
	}

	private static void drawGearIcon(GuiDraw graphics, int x, int y, int color) {
		// Crisp 9x9 pixel-art gear icon with 8 symmetric teeth and hollow center
		graphics.fill(x + 4, y, x + 5, y + 2, color);         // top tooth
		graphics.fill(x + 4, y + 7, x + 5, y + 9, color);     // bottom tooth
		graphics.fill(x, y + 4, x + 2, y + 5, color);         // left tooth
		graphics.fill(x + 7, y + 4, x + 9, y + 5, color);     // right tooth
		graphics.fill(x + 1, y + 1, x + 3, y + 3, color);     // top-left tooth
		graphics.fill(x + 6, y + 1, x + 8, y + 3, color);     // top-right tooth
		graphics.fill(x + 1, y + 6, x + 3, y + 8, color);     // bottom-left tooth
		graphics.fill(x + 6, y + 6, x + 8, y + 8, color);     // bottom-right tooth
		// Inner ring around hollow 3x3 center
		graphics.fill(x + 2, y + 2, x + 7, y + 3, color);
		graphics.fill(x + 2, y + 6, x + 7, y + 7, color);
		graphics.fill(x + 2, y + 3, x + 3, y + 6, color);
		graphics.fill(x + 6, y + 3, x + 7, y + 6, color);
	}

	//? if >=1.21.9 {
	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (handleMouseClicked(event.x(), event.y(), event.button(), doubleClick)) {
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}
	//? } else {
	/*@Override
	public boolean mouseClicked(double mx, double my, int button) {
		long now = System.currentTimeMillis();
		boolean doubleClick = button == InputConstants.MOUSE_BUTTON_LEFT
				&& (now - this.lastClickTimeMs) < 320L
				&& Math.hypot(mx - this.lastClickX, my - this.lastClickY) < 6.0;
		this.lastClickTimeMs = now;
		this.lastClickX = mx;
		this.lastClickY = my;
		if (handleMouseClicked(mx, my, button, doubleClick)) {
			return true;
		}
		return super.mouseClicked(mx, my, button);
	}*/
	//? }

	private boolean handleMouseClicked(double mx, double my, int button, boolean doubleClick) {
		if (this.lightbox.isOpen()) {
			return this.lightbox.mouseClicked(mx, my, button, doubleClick, this.clipPlayer);
		}
		if (this.storyPlayback.isActive()) {
			return this.storyPlayback.mouseClicked(mx, my, button,
					this.controller, this.clipPlayer, this.musicPlayer, this.flipAnimator);
		}
		if (this.advancementFilter.isOpen()) {
			return this.advancementFilter.mouseClicked(mx, my, button);
		}
		if (this.confirmDialog.isOpen()) {
			return this.confirmDialog.mouseClicked(mx, my, button);
		}
		if (this.inlineEditor.isActive()) {
			return this.inlineEditor.mouseClicked(mx, my, button);
		}
		if (this.contextMenu.isOpen() && this.contextMenu.mouseClicked(mx, my, button)) {
			return true;
		}
		if (this.layout == null) {
			return false;
		}

		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			if (this.headerCloseRect.contains(mx, my)) {
				onClose();
				return true;
			}
			if (this.headerSettingsRect.contains(mx, my)) {
				boolean next = !this.controller.isSettingsOpen();
				this.controller.setSettingsOpen(next);
				this.flipAnimator.trigger(next ? 1 : -1);
				return true;
			}
			if (this.headerHudToggleRect.contains(mx, my)) {
				MeltTapeConfig cfg = MeltTapeClientMod.configManager().config();
				cfg.captureHudMode = cfg.captureHudMode == CaptureHudMode.POST_HUD
						? CaptureHudMode.PRE_HUD : CaptureHudMode.POST_HUD;
				MeltTapeClientMod.configManager().save();
				JournalSounds.playClick();
				return true;
			}
		}

		if (this.momentPreviewWindow.mouseClicked(mx, my, button, doubleClick, this, this.controller,
				this.clipPlayer, this.inlineEditor, this.contextMenu, this.confirmDialog,
				this.font, this.width, this.height)) {
			return true;
		}

		if (this.bookshelfDrawer.mouseClicked(mx, my, button, this, this.controller,
				this.flipAnimator, this.inlineEditor, this.contextMenu, this.confirmDialog,
				this.font, this.width, this.height)) {
			return true;
		}

		if (this.timelinePanel.mouseClicked(mx, my, button, this.layout.timelineRail(),
				this, this.controller, this.flipAnimator, this.contextMenu, this.font, this.width, this.height)) {
			return true;
		}

		if (this.controller.isSettingsOpen()) {
			if (this.settingsPanel.mouseClicked(mx, my, button, this, this.controller, this.flipAnimator,
					this.contextMenu, this.advancementFilter, this.font, this.width, this.height)) {
				return true;
			}
		} else if (!this.bookShelved) {
			if (this.bookPanel.mouseClicked(mx, my, button, doubleClick, this, this.layout, this.controller,
					this.clipPlayer, this.musicPlayer, this.flipAnimator, this.inlineEditor,
					this.contextMenu, this.confirmDialog, this.font, this.width, this.height)) {
				return true;
			}
		}

		// Drag bottom-left or bottom-right book cover corners to resize the book (double-click resets to 100%)
		if (button == InputConstants.MOUSE_BUTTON_LEFT && !this.controller.isSettingsOpen() && !this.bookShelved) {
			BookResizeCorner corner = BookLayoutCalculator.hitResizeCorner(this.layout, mx, my);
			if (corner != BookResizeCorner.NONE) {
				if (doubleClick) {
					this.bookScaleW = MeltTapeConfig.DEFAULT_BOOK_SCALE;
					this.bookScaleH = MeltTapeConfig.DEFAULT_BOOK_SCALE;
					this.controller.setActiveBookScale(this.bookScaleW, this.bookScaleH);
					this.layout = BookLayoutCalculator.calculate(
							this.width, this.height, this.bookOffsetX, this.bookOffsetY, this.bookScaleW, this.bookScaleH);
					JournalSounds.playPageTurn();
					return true;
				}
				DraftCLayout base = BookLayoutCalculator.calculate(this.width, this.height, 0, 0, 1.0f, 1.0f);
				this.resizingCorner = corner;
				this.resizeStartMouseX = mx;
				this.resizeStartMouseY = my;
				this.resizeStartCoverW = this.layout.bookCover().width();
				this.resizeStartCoverH = this.layout.bookCover().height();
				this.resizeDefaultCoverW = Math.max(1, base.bookCover().width());
				this.resizeDefaultCoverH = Math.max(1, base.bookCover().height());
				return true;
			}
		}

		// Grab outer book cover or spine to move the physical book across the desk (double-click smoothly glides to center)
		if (button == InputConstants.MOUSE_BUTTON_LEFT
				&& !this.controller.isSettingsOpen()
				&& !this.bookShelved
				&& BookLayoutCalculator.isBookDragHandle(this.layout, mx, my)) {
			if (doubleClick) {
				this.bookOffsetFloatX = this.bookOffsetX;
				this.bookOffsetFloatY = this.bookOffsetY;
				this.recenteringBook = true;
				JournalSounds.playPageTurn();
				return true;
			}
			this.recenteringBook = false;
			this.draggingBook = true;
			this.bookDragStartMouseX = mx;
			this.bookDragStartMouseY = my;
			this.bookDragOrigOffsetX = this.bookOffsetX;
			this.bookDragOrigOffsetY = this.bookOffsetY;
			return true;
		}
		return false;
	}

	//? if >=1.21.9 {
	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (handleMouseDragged(event.x(), event.y())) {
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}
	//? } else {
	/*@Override
	public boolean mouseDragged(double mx, double my, int button, double dragX, double dragY) {
		if (handleMouseDragged(mx, my)) {
			return true;
		}
		return super.mouseDragged(mx, my, button, dragX, dragY);
	}*/
	//? }

	private boolean handleMouseDragged(double mx, double my) {
		if (this.lightbox.isOpen()) {
			return this.lightbox.mouseDragged(mx, my, this.clipPlayer);
		}
		if (this.confirmDialog.isOpen()) {
			return true;
		}
		if (this.momentPreviewWindow.mouseDragged(mx, my, this.width, this.height, this.clipPlayer)) {
			return true;
		}
		if (this.resizingCorner != BookResizeCorner.NONE) {
			double dx = mx - this.resizeStartMouseX;
			double dy = my - this.resizeStartMouseY;
			double targetW = this.resizingCorner == BookResizeCorner.BOTTOM_RIGHT
					? this.resizeStartCoverW + dx * 2.0
					: this.resizeStartCoverW - dx * 2.0;
			double targetH = this.resizeStartCoverH + dy * 2.0;
			this.bookScaleW = Math.max(BookLayoutCalculator.MIN_BOOK_SCALE,
					Math.min(BookLayoutCalculator.MAX_BOOK_SCALE, (float) (targetW / this.resizeDefaultCoverW)));
			this.bookScaleH = Math.max(BookLayoutCalculator.MIN_BOOK_SCALE,
					Math.min(BookLayoutCalculator.MAX_BOOK_SCALE, (float) (targetH / this.resizeDefaultCoverH)));
			this.layout = BookLayoutCalculator.calculate(
					this.width, this.height, this.bookOffsetX, this.bookOffsetY, this.bookScaleW, this.bookScaleH);
			return true;
		}
		if (this.draggingBook) {
			int nextOffsetX = this.bookDragOrigOffsetX + (int) Math.round(mx - this.bookDragStartMouseX);
			int nextOffsetY = this.bookDragOrigOffsetY + (int) Math.round(my - this.bookDragStartMouseY);
			DraftCLayout centered = BookLayoutCalculator.calculate(
					this.width, this.height, 0, 0, this.bookScaleW, this.bookScaleH);
			this.layout = BookLayoutCalculator.calculate(
					this.width, this.height, nextOffsetX, nextOffsetY, this.bookScaleW, this.bookScaleH);
			this.bookOffsetX = this.layout.bookCover().x() - centered.bookCover().x();
			this.bookOffsetY = this.layout.bookCover().y() - centered.bookCover().y();
			return true;
		}
		if (this.timelinePanel.mouseDragged(mx, my)) {
			return true;
		}
		if (!this.controller.isSettingsOpen() && !this.bookShelved && this.layout != null
				&& this.bookPanel.mouseDragged(mx, my, this.layout, this.controller)) {
			return true;
		}
		return false;
	}

	//? if >=1.21.9 {
	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (handleMouseReleased(event.x(), event.y())) {
			return true;
		}
		return super.mouseReleased(event);
	}
	//? } else {
	/*@Override
	public boolean mouseReleased(double mx, double my, int button) {
		if (handleMouseReleased(mx, my)) {
			return true;
		}
		return super.mouseReleased(mx, my, button);
	}*/
	//? }

	private boolean handleMouseReleased(double mx, double my) {
		if (this.lightbox.isOpen()) {
			return this.lightbox.mouseReleased();
		}
		if (this.confirmDialog.isOpen()) {
			return true;
		}
		if (this.momentPreviewWindow.mouseReleased()) {
			return true;
		}
		if (this.resizingCorner != BookResizeCorner.NONE) {
			this.resizingCorner = BookResizeCorner.NONE;
			this.controller.setActiveBookScale(this.bookScaleW, this.bookScaleH);
			return true;
		}
		if (this.draggingBook) {
			this.draggingBook = false;
			if (this.bookshelfDrawer.isDropZone(mx, my)) {
				this.controller.saveActiveBook();
				this.bookDragSpring.reset();
				this.bookCoverAnimator.triggerClose(true, () -> {
					this.bookShelved = true;
					this.bookOffsetX = 0;
					this.bookOffsetY = 0;
					this.layout = BookLayoutCalculator.calculate(
							this.width, this.height, 0, 0, this.bookScaleW, this.bookScaleH);
					persistLastOpenedBookState();
				});
			}
			return true;
		}
		if (this.timelinePanel.isActivelyDragging()) {
			String dragId = this.timelinePanel.draggingEntryId();
			this.timelinePanel.clearDrag();
			if (!this.controller.isSettingsOpen()
					&& !this.bookShelved
					&& this.controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK
					&& this.layout != null) {
				int targetPage = -1;
				Rect pageRect = null;
				if (this.layout.leftPage().contains(mx, my)) {
					targetPage = this.controller.leftPageIndex();
					pageRect = this.layout.leftPage();
				} else if (this.layout.rightPage().contains(mx, my)) {
					targetPage = this.controller.rightPageIndex();
					pageRect = this.layout.rightPage();
				}
				if (targetPage >= 0 && pageRect != null) {
					double nx = BookLayoutCalculator.screenToPageX(pageRect, mx);
					double ny = BookLayoutCalculator.screenToPageY(pageRect, my);
					if (this.controller.pasteMomentIntoActiveStory(dragId, targetPage, nx, ny)) {
						JournalSounds.playPlaceWidget();
					}
					return true;
				}
			}
			return true;
		}
		this.timelinePanel.clearDrag();
		if (!this.controller.isSettingsOpen() && this.bookPanel.mouseReleased(this.controller)) {
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (this.lightbox.isOpen()) {
			return this.lightbox.mouseScrolled(mouseX, mouseY, verticalAmount);
		}
		if (this.advancementFilter.isOpen()) {
			return this.advancementFilter.mouseScrolled(mouseX, mouseY, verticalAmount);
		}
		if (this.confirmDialog.isOpen()) {
			return true;
		}
		if (!this.controller.isSettingsOpen() && !this.bookShelved
				&& this.bookPanel.mouseScrolled(mouseX, mouseY, verticalAmount, this.controller)) {
			return true;
		}
		if (this.timelinePanel.mouseScrolled(mouseX, mouseY, verticalAmount, this.controller)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	//? if >=1.21.9 {
	@Override
	public boolean keyPressed(KeyEvent event) {
		if (handleKeyPressed(event.key(), event.modifiers())) {
			return true;
		}
		return super.keyPressed(event);
	}
	//? } else {
	/*@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (handleKeyPressed(keyCode, modifiers)) {
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}*/
	//? }

	private boolean handleKeyPressed(int key, int modifiers) {
		if (this.lightbox.isOpen()) {
			return this.lightbox.keyPressed(key, this.clipPlayer);
		}
		if (this.storyPlayback.isActive()) {
			return this.storyPlayback.keyPressed(key,
					this.controller, this.clipPlayer, this.musicPlayer, this.flipAnimator);
		}
		if (this.advancementFilter.isOpen()) {
			return this.advancementFilter.keyPressed(key);
		}
		if (this.confirmDialog.isOpen()) {
			return this.confirmDialog.keyPressed(key);
		}
		if (this.inlineEditor.isActive()) {
			return this.inlineEditor.keyPressed(key, modifiers);
		}
		if (key == InputConstants.KEY_ESCAPE) {
			if (this.momentPreviewWindow.isOpen()) {
				this.momentPreviewWindow.close(this.clipPlayer);
				return true;
			}
			if (this.bookPanel.isFrameStylePickerOpen()) {
				this.bookPanel.closeFrameStylePicker();
				return true;
			}
			if (this.bookPanel.isDeskPileOpen()) {
				this.bookPanel.closeDeskPile();
				return true;
			}
			if (this.bookPanel.isBadgeStylePickerOpen()) {
				this.bookPanel.closeBadgeStylePicker();
				return true;
			}
			if (this.bookPanel.isInkColorPickerOpen()) {
				this.bookPanel.closeInkColorPicker();
				return true;
			}
			if (this.bookPanel.isStickerPickerOpen()) {
				this.bookPanel.closeStickerPicker();
				return true;
			}
			if (this.bookPanel.isStyleBookmarkDrawerOpen()) {
				this.bookPanel.closeStyleBookmarkDrawer();
				return true;
			}
			if (this.contextMenu.isOpen()) {
				this.contextMenu.close();
				return true;
			}
			if (this.bookshelfDrawer.isSearchFocused()) {
				this.bookshelfDrawer.unfocusSearch(this);
				return true;
			}
			if (this.timelinePanel.isSearchFocused()) {
				this.timelinePanel.unfocusSearch(this);
				return true;
			}
			if (this.controller.isSettingsOpen()) {
				this.controller.setSettingsOpen(false);
				this.flipAnimator.trigger(-1);
				return true;
			}
			onClose();
			return true;
		}
		if (this.bookshelfDrawer.handleKeyPressed(key, this)) {
			return true;
		}
		if (this.timelinePanel.handleKeyPressed(key, this.controller, this)) {
			return true;
		}
		if (this.contextMenu.isOpen()
				|| this.bookPanel.isFrameStylePickerOpen()
				|| this.bookPanel.isDeskPileOpen()
				|| this.bookPanel.isBadgeStylePickerOpen()
				|| this.bookPanel.isInkColorPickerOpen()
				|| this.bookPanel.isStickerPickerOpen()
				|| this.bookPanel.isStyleBookmarkDrawerOpen()) {
			return true;
		}
		if ((modifiers & 2) != 0) {
			if (key == InputConstants.KEY_Z) {
				boolean changed = (modifiers & 1) != 0 ? this.controller.redo() : this.controller.undo();
				if (changed) {
					JournalSounds.playClick();
				}
				return true;
			}
			if (key == InputConstants.KEY_Y) {
				if (this.controller.redo()) {
					JournalSounds.playClick();
				}
				return true;
			}
			if (key == InputConstants.KEY_D
					&& !this.controller.isSettingsOpen()
					&& !this.bookShelved
					&& this.bookPanel.isEditMode()
					&& !this.controller.selectedWidgetId().isEmpty()) {
				String selId = this.controller.selectedWidgetId();
				for (int pIdx : new int[] {this.controller.leftPageIndex(), this.controller.rightPageIndex()}) {
					if (this.controller.duplicateWidget(pIdx, selId).isPresent()) {
						JournalSounds.playDuplicate();
						return true;
					}
				}
			}
		}
		if (!this.controller.isSettingsOpen()
				&& !this.bookShelved
				&& this.bookPanel.isEditMode()
				&& !this.controller.selectedWidgetId().isEmpty()) {
			if (key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE) {
				this.controller.deleteSelectedWidget();
				JournalSounds.playDelete();
				return true;
			}
			if (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT
					|| key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN) {
				double step = (modifiers & 1) != 0 ? 0.03 : 0.01;
				double dx = key == InputConstants.KEY_LEFT ? -step : (key == InputConstants.KEY_RIGHT ? step : 0.0);
				double dy = key == InputConstants.KEY_UP ? -step : (key == InputConstants.KEY_DOWN ? step : 0.0);
				String selId = this.controller.selectedWidgetId();
				for (int pIdx : new int[] {this.controller.leftPageIndex(), this.controller.rightPageIndex()}) {
					Optional<CanvasWidget> found = this.controller.findWidget(pIdx, selId);
					if (found.isPresent()) {
						CanvasWidget w = found.get();
						this.controller.moveWidget(pIdx, w.id, w.x + dx, w.y + dy);
						this.controller.commitCurrentGesture();
						JournalSounds.playClick();
						return true;
					}
				}
			}
		}
		if (!this.controller.isSettingsOpen() && !this.bookShelved) {
			if (key == InputConstants.KEY_LEFT) {
				int before = this.controller.spreadIndex();
				this.controller.prevSpread();
				if (this.controller.spreadIndex() != before) {
					this.flipAnimator.trigger(-1);
				}
				return true;
			}
			if (key == InputConstants.KEY_RIGHT) {
				int before = this.controller.spreadIndex();
				this.controller.nextSpread();
				if (this.controller.spreadIndex() != before) {
					this.flipAnimator.trigger(1);
				}
				return true;
			}
		}
		return false;
	}

	//? if >=1.21.9 {
	@Override
	public boolean charTyped(CharacterEvent event) {
		if (handleCharTyped(event.isAllowedChatCharacter(), event.codepointAsString())) {
			return true;
		}
		return super.charTyped(event);
	}
	//? } else {
	/*@Override
	public boolean charTyped(char codePoint, int modifiers) {
		if (handleCharTyped(StringUtil.isAllowedChatCharacter(codePoint), Character.toString(codePoint))) {
			return true;
		}
		return super.charTyped(codePoint, modifiers);
	}*/
	//? }

	private boolean handleCharTyped(boolean allowed, String chars) {
		if (this.advancementFilter.isOpen()) {
			if (allowed) {
				return this.advancementFilter.charTyped(chars);
			}
			return true;
		}
		if (this.confirmDialog.isOpen()) {
			return true;
		}
		if (this.inlineEditor.isActive()) {
			if (allowed) {
				return this.inlineEditor.charTyped(chars);
			}
			return true;
		}
		if (this.bookshelfDrawer.isSearchFocused() && allowed) {
			return this.bookshelfDrawer.handleCharTyped(chars);
		}
		if (this.timelinePanel.isSearchFocused() && allowed) {
			return this.timelinePanel.handleCharTyped(chars, this.controller);
		}
		return false;
	}

	@Override
	public void onFilesDrop(List<Path> files) {
		if (files == null || files.isEmpty()) {
			return;
		}
		List<Path> bundles = files.stream()
				.filter(p -> {
					if (p == null) {
						return false;
					}
					String lower = p.getFileName().toString().toLowerCase(Locale.ROOT);
					return lower.endsWith(".journal") || lower.endsWith(".melttape");
				})
				.toList();
		if (!bundles.isEmpty()) {
			for (Path bundle : bundles) {
				try {
					StoryBundleArchive.ImportResult res = StoryBundleArchive.importStory(
							this.controller.library(), bundle);
					this.controller.refreshFromLibrary();
					this.controller.openStoryBook(res.importedStory().id);
					this.bookShelved = false;
					JournalSounds.playPlaceWidget();
					Minecraft mc = Minecraft.getInstance();
					if (mc != null && mc.player != null) {
						McCompat.sendOverlayMessage(mc.player, Component.translatable(
								"melt_tape.toast.story_imported", res.importedStory().title));
					}
				} catch (IOException ignored) {
					// Invalid or unsafe .melttape bundle
				}
			}
			return;
		}
		List<Path> ffmpegDrops = files.stream()
				.filter(FfmpegLocator::isFfmpegDropCandidate)
				.toList();
		if (!ffmpegDrops.isEmpty()) {
			Path candidate = ffmpegDrops.get(0);
			Minecraft mc = Minecraft.getInstance();
			try {
				FfmpegLocator.installFromDrop(candidate, this.controller.library().rootDir());
				JournalSounds.playPlaceWidget();
				if (mc != null && mc.player != null) {
					McCompat.sendOverlayMessage(mc.player, Component.translatable("melt_tape.toast.ffmpeg_installed"));
				}
			} catch (IOException ignored) {
				if (mc != null && mc.player != null) {
					McCompat.sendOverlayMessage(mc.player, Component.translatable("melt_tape.toast.ffmpeg_install_failed"));
				}
			}
			return;
		}
		if (this.bookPanel.isStickerPickerOpen()) {
			performAssetDrop(files, TargetKind.STICKER);
			return;
		}
		if (this.bookPanel.isFrameStylePickerOpen()) {
			performAssetDrop(files, TargetKind.FRAME);
			return;
		}
		if (this.bookPanel.isBadgeStylePickerOpen()) {
			performAssetDrop(files, TargetKind.BADGE);
			return;
		}
		boolean hasZip = files.stream()
				.anyMatch(p -> p != null && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip"));
		if (hasZip) {
			performAssetDrop(files, TargetKind.STICKER);
			return;
		}
		List<Path> copy = List.copyOf(files);
		this.contextMenu.open(
				this.width / 2 - 70,
				this.height / 2 - 36,
				List.of(
						ContextMenuOverlay.MenuItem.header(Component.translatable("melt_tape.drop.choose_kind", copy.size())),
						ContextMenuOverlay.MenuItem.item(Component.translatable("melt_tape.drop.as_sticker"),
								() -> performAssetDrop(copy, TargetKind.STICKER)),
						ContextMenuOverlay.MenuItem.item(Component.translatable("melt_tape.drop.as_frame"),
								() -> performAssetDrop(copy, TargetKind.FRAME)),
						ContextMenuOverlay.MenuItem.item(Component.translatable("melt_tape.drop.as_badge"),
								() -> performAssetDrop(copy, TargetKind.BADGE))),
				this.font,
				this.width,
				this.height);
	}

	private void performAssetDrop(List<Path> files, TargetKind targetKind) {
		try {
			CustomAssetImporter.ImportResult res = CustomAssetImporter.importFiles(
					files, targetKind, this.controller.library());
			if (res.importedCount() > 0) {
				this.bookPanel.reloadCustomAssets(this.controller.library().rootDir(), this.clipPlayer);
				JournalSounds.playPlaceWidget();
				Minecraft mc = Minecraft.getInstance();
				if (mc != null && mc.player != null) {
					McCompat.sendOverlayMessage(mc.player, Component.translatable(
							"melt_tape.toast.assets_imported", res.importedCount()));
				}
			}
		} catch (IOException ignored) {
			// Best-effort drag-and-drop import
		}
	}

	@Override
	public void onClose() {
		if (this.closingScreen) {
			this.bookCoverAnimator.finishImmediately();
			return;
		}
		if (!this.bookShelved && !this.controller.isSettingsOpen()) {
			this.closingScreen = true;
			this.bookCoverAnimator.triggerClose(false, super::onClose);
			return;
		}
		super.onClose();
	}

	public MediaLightboxOverlay lightbox() {
		return this.lightbox;
	}

	public StoryPlaybackOverlay storyPlayback() {
		return this.storyPlayback;
	}

	private void persistLastOpenedBookState() {
		MeltTapeConfig cfg = MeltTapeClientMod.configManager().config();
		cfg.lastBookShelved = this.bookShelved;
		if (this.controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK
				&& !this.controller.activeStoryBookId().isEmpty()) {
			cfg.lastOpenedStoryId = this.controller.activeStoryBookId();
			cfg.lastOpenedSpreadIndex = Math.max(0, this.controller.spreadIndex());
		}
		MeltTapeClientMod.configManager().save();
	}

	@Override
	public void removed() {
		McCompat.setTextInputFocus(this, false);
		this.inlineEditor.close();
		this.controller.saveActiveBook();
		persistLastOpenedBookState();
		this.musicPlayer.close();
		this.clipPlayer.close();
		SlateTheme.releaseBookCache();
		if (!this.closingScreen) {
			JournalSounds.playBookClose();
		}
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
