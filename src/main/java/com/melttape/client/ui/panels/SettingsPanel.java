package com.melttape.client.ui.panels;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.config.CaptureHudMode;
import com.melttape.config.ConfigManager;
import com.melttape.config.MeltTapeConfig;
import com.melttape.config.UiTheme;
import com.melttape.core.media.FfmpegLocator;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.mojang.blaze3d.platform.InputConstants;
import java.net.URI;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Modular 2-column settings panel inside Draft C's main workspace.
 */
public final class SettingsPanel {
	private Rect backBtn = new Rect(0, 0, 0, 0);
	private Rect preMinusBtn = new Rect(0, 0, 0, 0);
	private Rect prePlusBtn = new Rect(0, 0, 0, 0);
	private Rect postMinusBtn = new Rect(0, 0, 0, 0);
	private Rect postPlusBtn = new Rect(0, 0, 0, 0);
	private Rect hudModeBtn = new Rect(0, 0, 0, 0);
	private Rect autoMomentsBtn = new Rect(0, 0, 0, 0);
	private Rect spyglassBtn = new Rect(0, 0, 0, 0);

	private Rect uiThemeBtn = new Rect(0, 0, 0, 0);
	private Rect coverBtn = new Rect(0, 0, 0, 0);
	private Rect paperBtn = new Rect(0, 0, 0, 0);
	private Rect ffmpegBtn = new Rect(0, 0, 0, 0);

	public void render(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect area,
			AlbumSessionController controller,
			int mouseX,
			int mouseY) {
		MeltTapeConfig cfg = controller.config();
		int pad = 10;
		int x = area.x() + pad;
		int y = area.y() + 8;
		int w = area.width() - pad * 2;

		SlateTheme.drawText(graphics, font, Component.translatable("melt_tape.screen.settings.title"),
				x, y + 2, SlateTheme.TEXT_PRIMARY);
		this.backBtn = new Rect(area.right() - pad - 64, y, 64, 15);
		drawBtn(graphics, font, this.backBtn, Component.translatable("melt_tape.screen.settings.back"),
				true, mouseX, mouseY);
		y += 22;

		int colGap = 8;
		int colW = Math.max(80, (w - colGap) / 2);
		int colH = Math.max(100, area.bottom() - y - 10);
		Rect leftCard = new Rect(x, y, colW, colH);
		Rect rightCard = new Rect(x + colW + colGap, y, w - colW - colGap, colH);

		SlateTheme.drawCard(graphics, leftCard.x(), leftCard.y(), leftCard.width(), leftCard.height(),
				SlateTheme.SURFACE_BG, SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCard(graphics, rightCard.x(), rightCard.y(), rightCard.width(), rightCard.height(),
				SlateTheme.SURFACE_BG, SlateTheme.BORDER_SUBTLE);

		// Left card: Capture & Moments
		int lx = leftCard.x() + 6;
		int lw = leftCard.width() - 12;
		int ly = leftCard.y() + 6;

		this.preMinusBtn = new Rect(lx + lw - 34, ly, 15, 13);
		this.prePlusBtn = new Rect(lx + lw - 16, ly, 15, 13);
		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.screen.settings.pre_seconds").getString() + ": " + cfg.preSeconds + "s", lw - 38),
				lx, ly + 3, SlateTheme.TEXT_SECONDARY);
		drawBtn(graphics, font, this.preMinusBtn, Component.literal("-"), false, mouseX, mouseY);
		drawBtn(graphics, font, this.prePlusBtn, Component.literal("+"), false, mouseX, mouseY);
		ly += 18;

		this.postMinusBtn = new Rect(lx + lw - 34, ly, 15, 13);
		this.postPlusBtn = new Rect(lx + lw - 16, ly, 15, 13);
		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.screen.settings.post_seconds").getString() + ": " + cfg.postSeconds + "s", lw - 38),
				lx, ly + 3, SlateTheme.TEXT_SECONDARY);
		drawBtn(graphics, font, this.postMinusBtn, Component.literal("-"), false, mouseX, mouseY);
		drawBtn(graphics, font, this.postPlusBtn, Component.literal("+"), false, mouseX, mouseY);
		ly += 18;

		this.hudModeBtn = new Rect(lx, ly, lw, 15);
		drawBtn(graphics, font, this.hudModeBtn,
				Component.translatable(cfg.captureHudMode.translationKey()), false, mouseX, mouseY);
		ly += 19;

		this.autoMomentsBtn = new Rect(lx, ly, lw, 15);
		drawBtn(graphics, font, this.autoMomentsBtn,
				Component.translatable(cfg.autoMomentsEnabled ? "melt_tape.settings.auto_on" : "melt_tape.settings.auto_off"),
				cfg.autoMomentsEnabled, mouseX, mouseY);
		ly += 19;

		this.spyglassBtn = new Rect(lx, ly, lw, 15);
		drawBtn(graphics, font, this.spyglassBtn,
				Component.translatable(cfg.spyglassCameraEnabled ? "melt_tape.settings.spyglass_on" : "melt_tape.settings.spyglass_off"),
				cfg.spyglassCameraEnabled, mouseX, mouseY);

		// Right card: Decoupled Themes, Storage & FFmpeg
		int rx = rightCard.x() + 6;
		int rw = rightCard.width() - 12;
		int ry = rightCard.y() + 6;

		this.uiThemeBtn = new Rect(rx, ry, rw, 15);
		drawBtn(graphics, font, this.uiThemeBtn, Component.translatable(cfg.uiTheme.translationKey()), false, mouseX, mouseY);
		SlateTheme.drawThemeSwatch(graphics, rx + 3, ry + 3, 9, cfg.uiTheme);
		ry += 19;

		this.coverBtn = new Rect(rx, ry, rw, 15);
		drawBtn(graphics, font, this.coverBtn,
				Component.translatable(controller.activeCoverStyle().translationKey()), false, mouseX, mouseY);
		ry += 19;

		this.paperBtn = new Rect(rx, ry, rw, 15);
		drawBtn(graphics, font, this.paperBtn,
				Component.translatable(controller.activePaperStyle().translationKey()), false, mouseX, mouseY);
		ry += 19;

		String libPath = SlateTheme.ellipsize(font, controller.library().rootDir().toString(), rw - 6);
		SlateTheme.drawCard(graphics, rx, ry, rw, 14, SlateTheme.INPUT_BG, SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawText(graphics, font, libPath, rx + 3, ry + 3, SlateTheme.TEXT_MUTED);
		ry += 18;

		boolean ffmpegReady = ClientCaptureController.instance() != null
				&& ClientCaptureController.instance().resolveFfmpeg().isPresent();
		this.ffmpegBtn = new Rect(rx, ry, rw, 15);
		drawBtn(graphics, font, this.ffmpegBtn,
				Component.translatable(ffmpegReady ? "melt_tape.status.available" : "melt_tape.screen.settings.ffmpeg_download"),
				ffmpegReady, mouseX, mouseY);
	}

	public boolean mouseClicked(
			double mouseX,
			double mouseY,
			int button,
			Screen parentScreen,
			AlbumSessionController controller) {
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return false;
		}
		ConfigManager cfgMgr = MeltTapeClientMod.configManager();
		MeltTapeConfig cfg = cfgMgr.config();

		if (this.backBtn.contains(mouseX, mouseY)) {
			controller.setSettingsOpen(false);
			return true;
		}
		if (this.preMinusBtn.contains(mouseX, mouseY)) {
			cfg.preSeconds -= 5;
			cfgMgr.save();
			reconfigureCapture();
			return true;
		}
		if (this.prePlusBtn.contains(mouseX, mouseY)) {
			cfg.preSeconds += 5;
			cfgMgr.save();
			reconfigureCapture();
			return true;
		}
		if (this.postMinusBtn.contains(mouseX, mouseY)) {
			cfg.postSeconds -= 5;
			cfgMgr.save();
			return true;
		}
		if (this.postPlusBtn.contains(mouseX, mouseY)) {
			cfg.postSeconds += 5;
			cfgMgr.save();
			return true;
		}
		if (this.hudModeBtn.contains(mouseX, mouseY)) {
			cfg.captureHudMode = cfg.captureHudMode == CaptureHudMode.POST_HUD
					? CaptureHudMode.PRE_HUD : CaptureHudMode.POST_HUD;
			cfgMgr.save();
			return true;
		}
		if (this.autoMomentsBtn.contains(mouseX, mouseY)) {
			cfg.autoMomentsEnabled = !cfg.autoMomentsEnabled;
			cfgMgr.save();
			return true;
		}
		if (this.spyglassBtn.contains(mouseX, mouseY)) {
			cfg.spyglassCameraEnabled = !cfg.spyglassCameraEnabled;
			cfgMgr.save();
			return true;
		}
		if (this.uiThemeBtn.contains(mouseX, mouseY)) {
			UiTheme next = cfg.uiTheme.next();
			MeltTapeClientMod.applyAndSaveTheme(next);
			return true;
		}
		if (this.coverBtn.contains(mouseX, mouseY)) {
			controller.setActiveCoverStyle(controller.activeCoverStyle().next());
			return true;
		}
		if (this.paperBtn.contains(mouseX, mouseY)) {
			controller.setActivePaperStyle(controller.activePaperStyle().next());
			return true;
		}
		if (this.ffmpegBtn.contains(mouseX, mouseY)) {
			String url = FfmpegLocator.recommendedDownloadForCurrentOs().downloadUrl();
			ConfirmLinkScreen.confirmLinkNow(parentScreen, URI.create(url));
			return true;
		}
		return false;
	}

	private static void reconfigureCapture() {
		ClientCaptureController capture = ClientCaptureController.instance();
		if (capture != null) {
			capture.reloadFromConfig();
		}
	}

	private static void drawBtn(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect rect,
			Component label,
			boolean active,
			int mouseX,
			int mouseY) {
		boolean hover = rect.contains(mouseX, mouseY);
		int bg = active ? SlateTheme.ACCENT_FILL : (hover ? SlateTheme.SURFACE_HOVER : SlateTheme.INPUT_BG);
		int border = active ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE;
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(), bg, border);
		SlateTheme.drawCenteredText(graphics, font,
				SlateTheme.ellipsize(font, label, rect.width() - 8),
				rect.x() + rect.width() / 2, rect.y() + 3,
				active ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY);
	}
}
