package com.melttape.client.ui;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.ui.context.ContextMenuOverlay;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.panels.BookCanvasPanel;
import com.melttape.client.ui.panels.SettingsPanel;
import com.melttape.client.ui.panels.TimelineRailPanel;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.config.CaptureHudMode;
import com.melttape.config.MeltTapeConfig;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookLayoutCalculator;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Thin Draft C screen shell coordinating the left dot-line timeline rail, physical 2-page book,
 * settings panel, autonomous {@code .sbclip} texture player, and right-click context menus.
 */
public final class MeltTapeScreen extends Screen {
	private final AlbumSessionController controller;
	private final TimelineRailPanel timelinePanel = new TimelineRailPanel();
	private final BookCanvasPanel bookPanel = new BookCanvasPanel();
	private final SettingsPanel settingsPanel = new SettingsPanel();
	private final ContextMenuOverlay contextMenu = new ContextMenuOverlay();
	private final SbClipTexturePlayer clipPlayer = new SbClipTexturePlayer();

	private DraftCLayout layout;
	private long lastFrameMs = System.currentTimeMillis();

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

	@Override
	protected void init() {
		super.init();
		SlateTheme.apply(MeltTapeClientMod.configManager().config().uiTheme);
		this.controller.refreshFromLibrary();
		this.layout = BookLayoutCalculator.calculate(this.width, this.height);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		long nowMs = System.currentTimeMillis();
		long dt = Math.max(0L, Math.min(100L, nowMs - this.lastFrameMs));
		this.lastFrameMs = nowMs;
		this.clipPlayer.tick(dt);

		this.layout = BookLayoutCalculator.calculate(this.width, this.height);
		SlateTheme.drawPanel(
				graphics,
				this.layout.outerPanel().x(), this.layout.outerPanel().y(),
				this.layout.outerPanel().width(), this.layout.outerPanel().height());

		renderHeader(graphics, this.layout.header(), mouseX, mouseY);
		this.timelinePanel.render(graphics, this.font, this.layout.timelineRail(), this.controller, mouseX, mouseY);

		if (this.controller.isSettingsOpen()) {
			this.settingsPanel.render(graphics, this.font, this.layout.mainArea(), this.controller, mouseX, mouseY);
		} else {
			this.bookPanel.render(graphics, this.font, this.layout, this.controller, this.clipPlayer, mouseX, mouseY);
		}

		// Render context menu last so it sits above every widget and handle
		this.contextMenu.render(graphics, this.font, mouseX, mouseY);
	}

	private void renderHeader(GuiGraphicsExtractor graphics, Rect header, int mouseX, int mouseY) {
		SlateTheme.drawCard(graphics, header.x(), header.y(), header.width(), header.height(),
				SlateTheme.HEADER_BG, SlateTheme.BORDER_SUBTLE);

		int x = header.x() + 6;
		int cy = header.y() + (header.height() - this.font.lineHeight) / 2;
		SlateTheme.drawCard(graphics, x, header.y() + 5, 16, 16, SlateTheme.ACCENT_FILL, SlateTheme.ACCENT_CYAN);
		SlateTheme.drawCenteredText(graphics, this.font, "MT", x + 8, header.y() + 9, SlateTheme.ACCENT_CYAN);
		x += 20;

		SlateTheme.drawText(graphics, this.font, Component.translatable("mod.melt_tape.name"), x, cy, SlateTheme.TEXT_PRIMARY);
		x += this.font.width(Component.translatable("mod.melt_tape.name")) + 8;

		// Compact REC buffer pill
		MeltTapeConfig cfg = this.controller.config();
		String recLabel = "● " + cfg.preSeconds + "+" + cfg.postSeconds + "s "
				+ (cfg.captureHudMode == CaptureHudMode.PRE_HUD ? "PRE" : "HUD");
		int recW = Math.min(100, this.font.width(recLabel) + 10);
		this.headerHudToggleRect = new Rect(x, header.y() + 5, recW, 16);
		if (this.headerHudToggleRect.right() < header.right() - 80) {
			SlateTheme.drawCard(graphics, x, header.y() + 5, recW, 16, SlateTheme.INPUT_BG, SlateTheme.BORDER_SUBTLE);
			graphics.fill(x + 4, header.y() + 11, x + 7, header.y() + 14, SlateTheme.DANGER);
			SlateTheme.drawText(graphics, this.font, SlateTheme.ellipsize(this.font, recLabel.substring(2), recW - 12),
					x + 10, header.y() + 9, SlateTheme.TEXT_SECONDARY);
		} else {
			this.headerHudToggleRect = new Rect(0, 0, 0, 0);
		}

		// Right controls: Settings & Close
		this.headerCloseRect = new Rect(header.right() - 22, header.y() + 5, 16, 16);
		this.headerSettingsRect = new Rect(this.headerCloseRect.x() - 56, header.y() + 5, 52, 16);

		boolean open = this.controller.isSettingsOpen();
		SlateTheme.drawCard(graphics, this.headerSettingsRect.x(), this.headerSettingsRect.y(),
				this.headerSettingsRect.width(), 16,
				open ? SlateTheme.ACCENT_FILL : SlateTheme.SURFACE_BG,
				open ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, this.font,
				SlateTheme.ellipsize(this.font, Component.translatable("melt_tape.header.settings"), 46),
				this.headerSettingsRect.x() + 26, header.y() + 9,
				open ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_SECONDARY);

		boolean hoverClose = this.headerCloseRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.headerCloseRect.x(), this.headerCloseRect.y(), 16, 16,
				hoverClose ? SlateTheme.SURFACE_HOVER : SlateTheme.SURFACE_BG, SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, this.font, "✕",
				this.headerCloseRect.x() + 8, header.y() + 9,
				hoverClose ? SlateTheme.DANGER : SlateTheme.TEXT_MUTED);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();
		int button = event.button();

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
				this.controller.setSettingsOpen(!this.controller.isSettingsOpen());
				return true;
			}
			if (this.headerHudToggleRect.contains(mx, my)) {
				MeltTapeConfig cfg = MeltTapeClientMod.configManager().config();
				cfg.captureHudMode = cfg.captureHudMode == CaptureHudMode.POST_HUD
						? CaptureHudMode.PRE_HUD : CaptureHudMode.POST_HUD;
				MeltTapeClientMod.configManager().save();
				return true;
			}
		}

		if (this.timelinePanel.mouseClicked(mx, my, button, this.layout.timelineRail(), this.controller)) {
			return true;
		}

		if (this.controller.isSettingsOpen()) {
			if (this.settingsPanel.mouseClicked(mx, my, button, this, this.controller)) {
				return true;
			}
		} else {
			if (this.bookPanel.mouseClicked(mx, my, button, this.layout, this.controller,
					this.clipPlayer, this.contextMenu, this.font, this.width, this.height)) {
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (!this.controller.isSettingsOpen() && this.layout != null
				&& this.bookPanel.mouseDragged(event.x(), event.y(), this.layout, this.controller)) {
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (!this.controller.isSettingsOpen() && this.bookPanel.mouseReleased(this.controller)) {
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (this.timelinePanel.mouseScrolled(mouseX, mouseY, verticalAmount, this.controller)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == InputConstants.KEY_ESCAPE) {
			if (this.contextMenu.isOpen()) {
				this.contextMenu.close();
				return true;
			}
			if (this.timelinePanel.isSearchFocused()) {
				this.timelinePanel.unfocusSearch();
				return true;
			}
			onClose();
			return true;
		}
		if (this.timelinePanel.handleKeyPressed(key, this.controller)) {
			return true;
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
		if (this.timelinePanel.isSearchFocused() && event.isAllowedChatCharacter()) {
			return this.timelinePanel.handleCharTyped(event.codepointAsString(), this.controller);
		}
		return super.charTyped(event);
	}

	@Override
	public void removed() {
		this.controller.saveActiveBook();
		this.clipPlayer.close();
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
