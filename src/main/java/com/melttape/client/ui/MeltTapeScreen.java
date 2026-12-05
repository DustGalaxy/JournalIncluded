package com.melttape.client.ui;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.ui.book.AdvancementFilterOverlay;
import com.melttape.client.ui.book.BookshelfDrawer;
import com.melttape.client.ui.book.MomentPreviewWindow;
import com.melttape.client.ui.book.PageFlipAnimator;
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
import com.melttape.core.scrapbook.BookLayoutCalculator;
import com.melttape.core.scrapbook.BookLayoutCalculator.BookResizeCorner;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.DragPhysicsSpring;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.CustomAssetImporter;
import com.melttape.core.storage.CustomAssetImporter.TargetKind;
import com.melttape.core.storage.StoryBundleArchive;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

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
	private final InlineTextEditor inlineEditor = new InlineTextEditor();
	private final ConfirmDialogOverlay confirmDialog = new ConfirmDialogOverlay();
	private final AdvancementFilterOverlay advancementFilter = new AdvancementFilterOverlay();
	private final MomentPreviewWindow momentPreviewWindow = new MomentPreviewWindow();
	private final BookshelfDrawer bookshelfDrawer = new BookshelfDrawer();

	private DraftCLayout layout;
	private long lastFrameMs = System.currentTimeMillis();
	private long lastFrameNanos = 0L;

	private final DragPhysicsSpring bookDragSpring = DragPhysicsSpring.forBook();
	private final DragPhysicsSpring timelineCardSpring = DragPhysicsSpring.forPhotoCard();
	private float bookLandProgress = 1.0f;
	private boolean recenteringBook = false;
	private double bookOffsetFloatX = 0.0;
	private double bookOffsetFloatY = 0.0;

	private int bookOffsetX = 0;
	private int bookOffsetY = 0;
	private boolean bookShelved = false;
	private float bookScaleW = MeltTapeConfig.DEFAULT_BOOK_SCALE;
	private float bookScaleH = MeltTapeConfig.DEFAULT_BOOK_SCALE;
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

	@Override
	protected void init() {
		super.init();
		MeltTapeConfig cfg = MeltTapeClientMod.configManager().config();
		SlateTheme.apply(cfg.uiTheme);
		this.bookScaleW = cfg.bookScaleW;
		this.bookScaleH = cfg.bookScaleH;
		this.controller.refreshFromLibrary();
		if (this.controller.viewMode() == AlbumSessionController.ViewMode.MOMENTS
				&& !this.controller.stories().isEmpty()) {
			this.controller.openStoryBook(this.controller.stories().get(0).id);
		}
		this.timelinePanel.setOnOpenMomentPreview(this.momentPreviewWindow::open);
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
			this.bookLandProgress = 0.0f;
			this.bookDragSpring.reset();
		});
		this.layout = BookLayoutCalculator.calculate(
				this.width, this.height, this.bookOffsetX, this.bookOffsetY, this.bookScaleW, this.bookScaleH);
		JournalSounds.playPageTurn();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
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
		if (this.bookLandProgress < 1.0f) {
			this.bookLandProgress = Math.min(1.0f, this.bookLandProgress + (float) (dtSec * 5.0));
		}

		this.clipPlayer.tick(dt);
		this.musicPlayer.tick();
		this.flipAnimator.tick(dt);

		this.layout = BookLayoutCalculator.calculate(
				this.width, this.height, this.bookOffsetX, this.bookOffsetY, this.bookScaleW, this.bookScaleH);
		this.bookDragSpring.update(dtSec, this.draggingBook, this.layout.bookCover().x());
		this.timelineCardSpring.update(dtSec, this.timelinePanel.isActivelyDragging(), mouseX);

		// Soft ambient world vignette (no window chrome or panels)
		boolean lightUi = SlateTheme.currentTheme().isLight();
		int topTint = lightUi ? 0x48101620 : 0x55080C14;
		int botTint = lightUi ? 0x6C080C14 : 0x8804060C;
		graphics.fillGradient(0, 0, this.width, this.height, topTint, botTint);

		renderCornerControls(graphics, this.layout.header(), mouseX, mouseY);

		if (this.controller.isSettingsOpen()) {
			this.settingsPanel.render(graphics, this.font, this.layout, this.controller,
					this.flipAnimator, mouseX, mouseY);
		} else if (!this.bookShelved) {
			boolean allowTooltips = !this.contextMenu.isOpen()
					&& !this.inlineEditor.isActive()
					&& !this.confirmDialog.isOpen()
					&& !this.momentPreviewWindow.contains(mouseX, mouseY)
					&& !this.bookshelfDrawer.contains(mouseX, mouseY);
			boolean animateBook = !this.bookDragSpring.isResting() || this.bookLandProgress < 1.0f;
			if (animateBook) {
				Rect bc = this.layout.bookCover();
				float cx = bc.x() + bc.width() / 2.0f;
				float cy = bc.y() + bc.height() / 2.0f;
				float landEased = DragPhysicsSpring.easeOutCubic(this.bookLandProgress);
				float lift = this.bookDragSpring.liftProgress();
				float scale = (0.90f + 0.10f * landEased) * (1.0f + 0.018f * lift);
				float slideX = -28.0f * (1.0f - landEased);
				float liftY = -3.0f * lift;
				float tiltRad = (float) Math.toRadians(this.bookDragSpring.tiltDeg());

				// Soft elevated drop shadow under the lifted book
				if (lift > 0.02f) {
					int shOff = Math.max(2, Math.round(6.0f * lift));
					int shAlpha = Math.min(0x55, Math.round(0x55 * lift)) << 24;
					graphics.fill(bc.x() + shOff, bc.y() + shOff + 2,
							bc.right() + shOff, bc.bottom() + shOff + 2, shAlpha);
				}

				graphics.pose().pushMatrix();
				try {
					graphics.pose().translate(cx + slideX, cy + liftY);
					if (Math.abs(tiltRad) > 0.0005f) {
						graphics.pose().rotate(tiltRad);
					}
					if (Math.abs(scale - 1.0f) > 0.0005f) {
						graphics.pose().scale(scale, scale);
					}
					graphics.pose().translate(-cx, -cy);
					this.bookPanel.render(graphics, this.font, this.layout, this.controller,
							this.clipPlayer, this.musicPlayer, this.flipAnimator, allowTooltips, mouseX, mouseY);
					renderBookResizeHandles(graphics, mouseX, mouseY);
				} finally {
					graphics.pose().popMatrix();
				}
			} else {
				this.bookPanel.render(graphics, this.font, this.layout, this.controller,
						this.clipPlayer, this.musicPlayer, this.flipAnimator, allowTooltips, mouseX, mouseY);
				renderBookResizeHandles(graphics, mouseX, mouseY);
			}
		}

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

		// Render context menu, inline editor, confirm dialog & advancement filter last so they sit above every widget
		this.contextMenu.render(graphics, this.font, mouseX, mouseY);
		this.inlineEditor.render(graphics, this.font, this.width, this.height, mouseX, mouseY);
		this.confirmDialog.render(graphics, this.font, this.width, this.height, mouseX, mouseY);
		this.advancementFilter.render(graphics, this.font, this.width, this.height, mouseX, mouseY);
	}

	private void renderTimelineDragGhost(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int gx = mouseX - 24;
		int gy = mouseY - 17;
		int gw = 48;
		int gh = 34;
		float tiltRad = (float) Math.toRadians(this.timelineCardSpring.tiltDeg());
		float cx = gx + gw / 2.0f;
		float cy = gy + gh / 2.0f;
		graphics.pose().pushMatrix();
		try {
			if (Math.abs(tiltRad) > 0.0005f) {
				graphics.pose().rotateAbout(tiltRad, cx, cy);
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
					graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, thumbId,
							gx + 3, gy + 3, 0.0f, 0.0f, gw - 6, gh - 12, gw - 6, gh - 12);
				}
				String cap = SlateTheme.ellipsize(this.font, "+ " + found.get().title, gw - 6);
				graphics.text(this.font, cap, gx + 3, gy + gh - 9, 0xFF0F172A, false);
			}
		} finally {
			graphics.pose().popMatrix();
		}
	}

	private void renderBookResizeHandles(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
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

	private void renderCornerControls(GuiGraphicsExtractor graphics, Rect header, int mouseX, int mouseY) {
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

	private static void drawGearIcon(GuiGraphicsExtractor graphics, int x, int y, int color) {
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

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();
		int button = event.button();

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
			return super.mouseClicked(event, doubleClick);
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
					MeltTapeConfig cfg = MeltTapeClientMod.configManager().config();
					cfg.bookScaleW = this.bookScaleW;
					cfg.bookScaleH = this.bookScaleH;
					MeltTapeClientMod.configManager().save();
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
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (this.confirmDialog.isOpen()) {
			return true;
		}
		if (this.momentPreviewWindow.mouseDragged(event.x(), event.y(), this.width, this.height, this.clipPlayer)) {
			return true;
		}
		if (this.resizingCorner != BookResizeCorner.NONE) {
			double dx = event.x() - this.resizeStartMouseX;
			double dy = event.y() - this.resizeStartMouseY;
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
			int nextOffsetX = this.bookDragOrigOffsetX + (int) Math.round(event.x() - this.bookDragStartMouseX);
			int nextOffsetY = this.bookDragOrigOffsetY + (int) Math.round(event.y() - this.bookDragStartMouseY);
			DraftCLayout centered = BookLayoutCalculator.calculate(
					this.width, this.height, 0, 0, this.bookScaleW, this.bookScaleH);
			this.layout = BookLayoutCalculator.calculate(
					this.width, this.height, nextOffsetX, nextOffsetY, this.bookScaleW, this.bookScaleH);
			this.bookOffsetX = this.layout.bookCover().x() - centered.bookCover().x();
			this.bookOffsetY = this.layout.bookCover().y() - centered.bookCover().y();
			return true;
		}
		if (this.timelinePanel.mouseDragged(event.x(), event.y())) {
			return true;
		}
		if (!this.controller.isSettingsOpen() && !this.bookShelved && this.layout != null
				&& this.bookPanel.mouseDragged(event.x(), event.y(), this.layout, this.controller)) {
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (this.confirmDialog.isOpen()) {
			return true;
		}
		if (this.momentPreviewWindow.mouseReleased()) {
			return true;
		}
		if (this.resizingCorner != BookResizeCorner.NONE) {
			this.resizingCorner = BookResizeCorner.NONE;
			MeltTapeConfig cfg = MeltTapeClientMod.configManager().config();
			cfg.bookScaleW = this.bookScaleW;
			cfg.bookScaleH = this.bookScaleH;
			MeltTapeClientMod.configManager().save();
			return true;
		}
		if (this.draggingBook) {
			this.draggingBook = false;
			if (this.bookshelfDrawer.isDropZone(event.x(), event.y())) {
				this.controller.saveActiveBook();
				this.bookShelved = true;
				this.bookOffsetX = 0;
				this.bookOffsetY = 0;
				this.layout = BookLayoutCalculator.calculate(
						this.width, this.height, 0, 0, this.bookScaleW, this.bookScaleH);
				JournalSounds.playBookClose();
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
				double mx = event.x();
				double my = event.y();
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
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (this.advancementFilter.isOpen()) {
			return this.advancementFilter.mouseScrolled(mouseX, mouseY, verticalAmount);
		}
		if (this.confirmDialog.isOpen()) {
			return true;
		}
		if (!this.controller.isSettingsOpen() && !this.bookShelved && this.bookPanel.mouseScrolled(mouseX, mouseY, verticalAmount)) {
			return true;
		}
		if (this.timelinePanel.mouseScrolled(mouseX, mouseY, verticalAmount, this.controller)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (this.advancementFilter.isOpen()) {
			return this.advancementFilter.keyPressed(event);
		}
		if (this.confirmDialog.isOpen()) {
			return this.confirmDialog.keyPressed(event);
		}
		if (this.inlineEditor.isActive()) {
			return this.inlineEditor.keyPressed(event);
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
		if ((event.modifiers() & 2) != 0) {
			if (key == InputConstants.KEY_Z) {
				this.controller.undo();
				return true;
			}
			if (key == InputConstants.KEY_Y) {
				this.controller.redo();
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (this.advancementFilter.isOpen()) {
			if (event.isAllowedChatCharacter()) {
				return this.advancementFilter.charTyped(event.codepointAsString());
			}
			return true;
		}
		if (this.confirmDialog.isOpen()) {
			return true;
		}
		if (this.inlineEditor.isActive()) {
			if (event.isAllowedChatCharacter()) {
				return this.inlineEditor.charTyped(event.codepointAsString());
			}
			return true;
		}
		if (this.bookshelfDrawer.isSearchFocused() && event.isAllowedChatCharacter()) {
			return this.bookshelfDrawer.handleCharTyped(event.codepointAsString());
		}
		if (this.timelinePanel.isSearchFocused() && event.isAllowedChatCharacter()) {
			return this.timelinePanel.handleCharTyped(event.codepointAsString(), this.controller);
		}
		return super.charTyped(event);
	}

	@Override
	public void onFilesDrop(List<Path> files) {
		if (files == null || files.isEmpty()) {
			return;
		}
		List<Path> bundles = files.stream()
				.filter(p -> p != null && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".melttape"))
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
						mc.player.sendOverlayMessage(Component.translatable(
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
					mc.player.sendOverlayMessage(Component.translatable("melt_tape.toast.ffmpeg_installed"));
				}
			} catch (IOException ignored) {
				if (mc != null && mc.player != null) {
					mc.player.sendOverlayMessage(Component.translatable("melt_tape.toast.ffmpeg_install_failed"));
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
					mc.player.sendOverlayMessage(Component.translatable(
							"melt_tape.toast.assets_imported", res.importedCount()));
				}
			}
		} catch (IOException ignored) {
			// Best-effort drag-and-drop import
		}
	}

	@Override
	public void removed() {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null) {
			mc.onTextInputFocusChange(this, false);
		}
		this.inlineEditor.close();
		this.controller.saveActiveBook();
		this.musicPlayer.close();
		this.clipPlayer.close();
		JournalSounds.playBookClose();
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
