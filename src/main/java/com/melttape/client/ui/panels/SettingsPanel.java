package com.melttape.client.ui.panels;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.ui.book.PageFlipAnimator;
import com.melttape.client.ui.context.ContextMenuOverlay;
import com.melttape.client.ui.context.ContextMenuOverlay.MenuItem;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.config.CaptureHudMode;
import com.melttape.config.ConfigManager;
import com.melttape.config.MeltTapeConfig;
import com.melttape.config.UiTheme;
import com.melttape.core.media.FfmpegLocator;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.storage.WorldSource;
import com.mojang.blaze3d.platform.InputConstants;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Diegetic Settings & Archive Colophon rendered directly as a 2-page spread inside the physical book.
 */
public final class SettingsPanel {
	private record WorldToggleHit(Rect rect, String worldId) {
	}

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
	private final List<WorldToggleHit> worldHits = new ArrayList<>();

	public void render(
			GuiGraphicsExtractor graphics,
			Font font,
			DraftCLayout layout,
			AlbumSessionController controller,
			PageFlipAnimator flipAnimator,
			int mouseX,
			int mouseY) {
		MeltTapeConfig cfg = controller.config();
		BookCoverStyle coverStyle = controller.activeCoverStyle();
		PaperStyle paper = controller.activePaperStyle();

		SlateTheme.drawPhysicalBook(graphics, layout, coverStyle, paper, 0xFFC0392B);

		Rect left = layout.leftPage();
		Rect right = layout.rightPage();

		// Left Page: Capture & Moments
		graphics.enableScissor(left.x(), left.y(), left.right(), left.bottom());
		int lx = left.x() + 10;
		int lw = left.width() - 20;
		int ly = left.y() + 6;

		SlateTheme.drawPaperText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.screen.settings.title"), lw),
				lx, ly, paper.textPrimary(), paper);
		drawHeaderRule(graphics, left, paper);
		ly += 18;

		this.preMinusBtn = new Rect(lx + lw - 32, ly, 14, 13);
		this.prePlusBtn = new Rect(lx + lw - 15, ly, 14, 13);
		SlateTheme.drawPaperText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.screen.settings.pre_seconds").getString() + ": " + cfg.preSeconds + "s", lw - 38),
				lx, ly + 2, paper.textPrimary(), paper);
		drawInkChip(graphics, font, this.preMinusBtn, "-", false, paper, mouseX, mouseY);
		drawInkChip(graphics, font, this.prePlusBtn, "+", false, paper, mouseX, mouseY);
		ly += 20;

		this.postMinusBtn = new Rect(lx + lw - 32, ly, 14, 13);
		this.postPlusBtn = new Rect(lx + lw - 15, ly, 14, 13);
		SlateTheme.drawPaperText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.screen.settings.post_seconds").getString() + ": " + cfg.postSeconds + "s", lw - 38),
				lx, ly + 2, paper.textPrimary(), paper);
		drawInkChip(graphics, font, this.postMinusBtn, "-", false, paper, mouseX, mouseY);
		drawInkChip(graphics, font, this.postPlusBtn, "+", false, paper, mouseX, mouseY);
		ly += 20;

		this.hudModeBtn = new Rect(lx, ly, lw, 15);
		drawInkRowBtn(graphics, font, this.hudModeBtn,
				Component.translatable(cfg.captureHudMode.translationKey()), false, paper, mouseX, mouseY);
		ly += 20;

		this.autoMomentsBtn = new Rect(lx, ly, lw, 15);
		drawInkRowBtn(graphics, font, this.autoMomentsBtn,
				Component.translatable(cfg.autoMomentsEnabled ? "melt_tape.settings.auto_on" : "melt_tape.settings.auto_off"),
				cfg.autoMomentsEnabled, paper, mouseX, mouseY);
		ly += 20;

		this.spyglassBtn = new Rect(lx, ly, lw, 15);
		drawInkRowBtn(graphics, font, this.spyglassBtn,
				Component.translatable(cfg.spyglassCameraEnabled ? "melt_tape.settings.spyglass_on" : "melt_tape.settings.spyglass_off"),
				cfg.spyglassCameraEnabled, paper, mouseX, mouseY);

		String leftNum = "— I —";
		SlateTheme.drawPaperText(graphics, font, leftNum,
				left.right() - font.width(leftNum) - 8, left.bottom() - 12, paper.textMuted(), paper);
		graphics.disableScissor();

		// Right Page: Binding, World Filters & Archive
		graphics.enableScissor(right.x(), right.y(), right.right(), right.bottom());
		int rx = right.x() + 10;
		int rw = right.width() - 20;
		int ry = right.y() + 5;

		String backLabel = "← " + Component.translatable("melt_tape.screen.settings.back").getString();
		int backW = Math.min(64, font.width(backLabel) + 8);
		this.backBtn = new Rect(right.right() - 8 - backW, ry - 1, backW, 13);
		drawInkChip(graphics, font, this.backBtn, SlateTheme.ellipsize(font, backLabel, backW - 4),
				true, paper, mouseX, mouseY);

		SlateTheme.drawPaperText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.screen.timeline.all_worlds"), rw - backW - 6),
				rx, ry + 1, paper.textMuted(), paper);
		drawHeaderRule(graphics, right, paper);
		ry += 18;

		this.coverBtn = new Rect(rx, ry, rw, 15);
		drawInkRowBtn(graphics, font, this.coverBtn,
				Component.translatable(coverStyle.translationKey()), false, paper, mouseX, mouseY);
		ry += 19;

		this.paperBtn = new Rect(rx, ry, rw, 15);
		drawInkRowBtn(graphics, font, this.paperBtn,
				Component.translatable(paper.translationKey()), false, paper, mouseX, mouseY);
		ry += 19;

		this.uiThemeBtn = new Rect(rx, ry, rw, 15);
		drawInkRowBtn(graphics, font, this.uiThemeBtn,
				Component.translatable(cfg.uiTheme.translationKey()), false, paper, mouseX, mouseY);
		SlateTheme.drawThemeSwatch(graphics, rx + 4, ry + 3, 9, cfg.uiTheme);
		ry += 20;

		// World visibility checkboxes directly in the journal archive
		this.worldHits.clear();
		List<WorldSource> worlds = controller.distinctWorlds();
		for (int i = 0; i < Math.min(3, worlds.size()); i++) {
			WorldSource world = worlds.get(i);
			boolean excluded = controller.isWorldExcluded(world.worldId());
			Rect wRect = new Rect(rx, ry, rw, 13);
			this.worldHits.add(new WorldToggleHit(wRect, world.worldId()));
			boolean hoverW = wRect.contains(mouseX, mouseY);
			String check = excluded ? "[ ]" : "[✓]";
			int checkColor = excluded ? paper.textMuted() : (paper.isLight() ? 0xFF0284C7 : SlateTheme.ACCENT_CYAN);
			SlateTheme.drawPaperText(graphics, font, check, rx + 2, ry + 2, checkColor, paper);
			String wLabel = SlateTheme.ellipsize(font, world.displayName(), rw - 24);
			SlateTheme.drawPaperText(graphics, font, wLabel, rx + 20, ry + 2,
					excluded ? paper.textMuted() : (hoverW ? checkColor : paper.textPrimary()), paper);
			ry += 15;
		}

		// Library path & FFmpeg at bottom of right page
		int footerY = Math.max(ry + 4, right.bottom() - 48);
		String libPath = SlateTheme.ellipsize(font, controller.library().rootDir().toString(), rw);
		SlateTheme.drawPaperText(graphics, font, libPath, rx, footerY, paper.textMuted(), paper);

		boolean ffmpegReady = ClientCaptureController.instance() != null
				&& ClientCaptureController.instance().resolveFfmpeg().isPresent();
		this.ffmpegBtn = new Rect(rx, footerY + 13, rw, 15);
		drawInkRowBtn(graphics, font, this.ffmpegBtn,
				Component.translatable(ffmpegReady ? "melt_tape.status.available" : "melt_tape.screen.settings.ffmpeg_download"),
				ffmpegReady, paper, mouseX, mouseY);

		String rightNum = "— II —";
		SlateTheme.drawPaperText(graphics, font, rightNum,
				right.x() + 8, right.bottom() - 12, paper.textMuted(), paper);
		graphics.disableScissor();

		if (flipAnimator != null) {
			flipAnimator.render(graphics, layout, paper);
		}
	}

	public boolean mouseClicked(
			double mouseX,
			double mouseY,
			int button,
			Screen parentScreen,
			AlbumSessionController controller,
			PageFlipAnimator flipAnimator,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return false;
		}
		ConfigManager cfgMgr = MeltTapeClientMod.configManager();
		MeltTapeConfig cfg = cfgMgr.config();

		if (this.backBtn.contains(mouseX, mouseY)) {
			controller.setSettingsOpen(false);
			if (flipAnimator != null) {
				flipAnimator.trigger(-1);
			}
			return true;
		}
		if (this.preMinusBtn.contains(mouseX, mouseY)) {
			cfg.preSeconds -= 5;
			cfgMgr.save();
			reconfigureCapture();
			JournalSounds.playClick();
			return true;
		}
		if (this.prePlusBtn.contains(mouseX, mouseY)) {
			cfg.preSeconds += 5;
			cfgMgr.save();
			reconfigureCapture();
			JournalSounds.playClick();
			return true;
		}
		if (this.postMinusBtn.contains(mouseX, mouseY)) {
			cfg.postSeconds -= 5;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.postPlusBtn.contains(mouseX, mouseY)) {
			cfg.postSeconds += 5;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.hudModeBtn.contains(mouseX, mouseY)) {
			cfg.captureHudMode = cfg.captureHudMode == CaptureHudMode.POST_HUD
					? CaptureHudMode.PRE_HUD : CaptureHudMode.POST_HUD;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.autoMomentsBtn.contains(mouseX, mouseY)) {
			cfg.autoMomentsEnabled = !cfg.autoMomentsEnabled;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.spyglassBtn.contains(mouseX, mouseY)) {
			cfg.spyglassCameraEnabled = !cfg.spyglassCameraEnabled;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.uiThemeBtn.contains(mouseX, mouseY)) {
			UiTheme next = cfg.uiTheme.next();
			MeltTapeClientMod.applyAndSaveTheme(next);
			JournalSounds.playClick();
			return true;
		}
		if (this.coverBtn.contains(mouseX, mouseY)) {
			if (contextMenu != null && font != null) {
				BookCoverStyle current = controller.activeCoverStyle();
				List<MenuItem> items = new ArrayList<>();
				items.add(MenuItem.header(Component.translatable("melt_tape.menu.cover_style")));
				for (BookCoverStyle style : BookCoverStyle.values()) {
					boolean active = style == current;
					String lbl = (active ? "✓ " : "   ") + Component.translatable(style.translationKey()).getString();
					items.add(MenuItem.colored(Component.literal(lbl),
							active ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY,
							() -> {
								controller.setActiveCoverStyle(style);
								JournalSounds.playClick();
							}));
				}
				contextMenu.open(this.coverBtn.x(), this.coverBtn.bottom(), items, font, screenW, screenH);
			} else {
				controller.setActiveCoverStyle(controller.activeCoverStyle().next());
			}
			JournalSounds.playClick();
			return true;
		}
		if (this.paperBtn.contains(mouseX, mouseY)) {
			if (contextMenu != null && font != null) {
				PaperStyle current = controller.activePaperStyle();
				List<MenuItem> items = new ArrayList<>();
				items.add(MenuItem.header(Component.translatable("melt_tape.menu.paper_style")));
				for (PaperStyle style : PaperStyle.values()) {
					boolean active = style == current;
					String lbl = (active ? "✓ " : "   ") + Component.translatable(style.translationKey()).getString();
					items.add(MenuItem.colored(Component.literal(lbl),
							active ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY,
							() -> {
								controller.setActivePaperStyle(style);
								JournalSounds.playClick();
							}));
				}
				contextMenu.open(this.paperBtn.x(), this.paperBtn.bottom(), items, font, screenW, screenH);
			} else {
				controller.setActivePaperStyle(controller.activePaperStyle().next());
			}
			JournalSounds.playClick();
			return true;
		}
		for (WorldToggleHit hit : this.worldHits) {
			if (hit.rect().contains(mouseX, mouseY)) {
				controller.toggleWorldExcluded(hit.worldId());
				JournalSounds.playClick();
				return true;
			}
		}
		if (this.ffmpegBtn.contains(mouseX, mouseY)) {
			String url = FfmpegLocator.recommendedDownloadForCurrentOs().downloadUrl();
			ConfirmLinkScreen.confirmLinkNow(parentScreen, URI.create(url));
			return true;
		}
		return false;
	}

	private static void drawHeaderRule(GuiGraphicsExtractor graphics, Rect pageRect, PaperStyle paper) {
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

	private static void drawInkChip(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect rect,
			String text,
			boolean highlight,
			PaperStyle paper,
			int mouseX,
			int mouseY) {
		boolean hover = rect.contains(mouseX, mouseY);
		int border = (highlight || hover) ? (paper.isLight() ? 0xFF0284C7 : SlateTheme.ACCENT_CYAN) : paper.borderColor();
		int bg = hover ? SlateTheme.withAlpha(border, 0x22) : paper.cardBg();
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(), bg, border);
		int tx = rect.x() + Math.max(2, (rect.width() - font.width(text)) / 2);
		SlateTheme.drawPaperText(graphics, font, text, tx, rect.y() + 3,
				highlight ? border : paper.textPrimary(), paper);
	}

	private static void drawInkRowBtn(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect rect,
			Component label,
			boolean active,
			PaperStyle paper,
			int mouseX,
			int mouseY) {
		boolean hover = rect.contains(mouseX, mouseY);
		int accent = paper.isLight() ? 0xFF0284C7 : SlateTheme.ACCENT_CYAN;
		int border = active ? accent : (hover ? paper.textPrimary() : paper.borderColor());
		int bg = active ? SlateTheme.withAlpha(accent, 0x1E)
				: (hover ? SlateTheme.withAlpha(paper.borderColor(), 0x28) : SlateTheme.withAlpha(paper.cardBg(), 0xAA));
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(), bg, border);
		String txt = SlateTheme.ellipsize(font, label, rect.width() - 22);
		int tx = rect.x() + Math.max(4, (rect.width() - font.width(txt)) / 2);
		SlateTheme.drawPaperText(graphics, font, txt, tx, rect.y() + 3,
				active ? accent : paper.textPrimary(), paper);
	}

	private static void reconfigureCapture() {
		ClientCaptureController capture = ClientCaptureController.instance();
		if (capture != null) {
			capture.reloadFromConfig();
		}
	}
}
