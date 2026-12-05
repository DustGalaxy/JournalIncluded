package com.melttape.client.ui.panels;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.ui.book.AdvancementFilterOverlay;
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
import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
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

	private static final int[] FPS_PRESETS = {10, 15, 20, 24, 30, 45, 60};

	private Rect backBtn = new Rect(0, 0, 0, 0);
	private Rect preMinusBtn = new Rect(0, 0, 0, 0);
	private Rect prePlusBtn = new Rect(0, 0, 0, 0);
	private Rect postMinusBtn = new Rect(0, 0, 0, 0);
	private Rect postPlusBtn = new Rect(0, 0, 0, 0);
	private Rect fpsMinusBtn = new Rect(0, 0, 0, 0);
	private Rect fpsPlusBtn = new Rect(0, 0, 0, 0);
	private Rect cooldownMinusBtn = new Rect(0, 0, 0, 0);
	private Rect cooldownPlusBtn = new Rect(0, 0, 0, 0);
	private Rect hudModeBtn = new Rect(0, 0, 0, 0);
	private Rect autoMomentsBtn = new Rect(0, 0, 0, 0);
	private Rect triggerAdvBtn = new Rect(0, 0, 0, 0);
	private Rect triggerDeathBtn = new Rect(0, 0, 0, 0);
	private Rect triggerClutchBtn = new Rect(0, 0, 0, 0);
	private Rect triggerDimBtn = new Rect(0, 0, 0, 0);
	private Rect triggerBossBtn = new Rect(0, 0, 0, 0);
	private Rect advConfigBtn = new Rect(0, 0, 0, 0);
	private Rect spyglassBtn = new Rect(0, 0, 0, 0);
	private Rect soundBtn = new Rect(0, 0, 0, 0);
	private Rect flashBtn = new Rect(0, 0, 0, 0);
	private Rect signPromptBtn = new Rect(0, 0, 0, 0);

	private Rect uiThemeBtn = new Rect(0, 0, 0, 0);
	private Rect coverBtn = new Rect(0, 0, 0, 0);
	private Rect paperBtn = new Rect(0, 0, 0, 0);
	private Rect ffmpegBtn = new Rect(0, 0, 0, 0);
	private Rect ffmpegBinBtn = new Rect(0, 0, 0, 0);
	private final List<WorldToggleHit> worldHits = new ArrayList<>();

	public Rect advConfigBtnRect() {
		return this.advConfigBtn;
	}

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

		// Left Page: Capture, Auto-Moments & Feedback
		graphics.enableScissor(left.x(), left.y(), left.right(), left.bottom());
		int lx = left.x() + 10;
		int lw = left.width() - 20;
		int ly = left.y() + 6;

		SlateTheme.drawPaperText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.screen.settings.title"), lw),
				lx, ly, paper.textPrimary(), paper);
		drawHeaderRule(graphics, left, paper);
		ly += 17;

		this.preMinusBtn = new Rect(lx + lw - 30, ly, 13, 12);
		this.prePlusBtn = new Rect(lx + lw - 14, ly, 13, 12);
		SlateTheme.drawPaperText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.screen.settings.pre_seconds").getString() + ": " + cfg.preSeconds + "s", lw - 34),
				lx, ly + 2, paper.textPrimary(), paper);
		drawInkChip(graphics, font, this.preMinusBtn, "-", false, paper, mouseX, mouseY);
		drawInkChip(graphics, font, this.prePlusBtn, "+", false, paper, mouseX, mouseY);
		ly += 15;

		this.postMinusBtn = new Rect(lx + lw - 30, ly, 13, 12);
		this.postPlusBtn = new Rect(lx + lw - 14, ly, 13, 12);
		SlateTheme.drawPaperText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.screen.settings.post_seconds").getString() + ": " + cfg.postSeconds + "s", lw - 34),
				lx, ly + 2, paper.textPrimary(), paper);
		drawInkChip(graphics, font, this.postMinusBtn, "-", false, paper, mouseX, mouseY);
		drawInkChip(graphics, font, this.postPlusBtn, "+", false, paper, mouseX, mouseY);
		ly += 15;

		this.fpsMinusBtn = new Rect(lx + lw - 30, ly, 13, 12);
		this.fpsPlusBtn = new Rect(lx + lw - 14, ly, 13, 12);
		SlateTheme.drawPaperText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.screen.settings.capture_fps").getString() + ": " + cfg.targetFps + " fps", lw - 34),
				lx, ly + 2, paper.textPrimary(), paper);
		drawInkChip(graphics, font, this.fpsMinusBtn, "-", false, paper, mouseX, mouseY);
		drawInkChip(graphics, font, this.fpsPlusBtn, "+", false, paper, mouseX, mouseY);
		ly += 15;

		this.cooldownMinusBtn = new Rect(lx + lw - 30, ly, 13, 12);
		this.cooldownPlusBtn = new Rect(lx + lw - 14, ly, 13, 12);
		SlateTheme.drawPaperText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.settings.cooldown").getString() + ": " + cfg.autoMomentCooldownSeconds + "s", lw - 34),
				lx, ly + 2, paper.textPrimary(), paper);
		drawInkChip(graphics, font, this.cooldownMinusBtn, "-", false, paper, mouseX, mouseY);
		drawInkChip(graphics, font, this.cooldownPlusBtn, "+", false, paper, mouseX, mouseY);
		ly += 16;

		this.hudModeBtn = new Rect(lx, ly, lw, 14);
		drawInkRowBtn(graphics, font, this.hudModeBtn,
				Component.translatable(cfg.captureHudMode.translationKey()), false, paper, mouseX, mouseY);
		ly += 17;

		this.autoMomentsBtn = new Rect(lx, ly, lw, 14);
		drawInkRowBtn(graphics, font, this.autoMomentsBtn,
				Component.translatable(cfg.autoMomentsEnabled ? "melt_tape.settings.auto_on" : "melt_tape.settings.auto_off"),
				cfg.autoMomentsEnabled, paper, mouseX, mouseY);
		ly += 16;

		// Per-trigger 2-column checkboxes
		int halfW = (lw - 4) / 2;
		int col2X = lx + halfW + 4;
		boolean masterOn = cfg.autoMomentsEnabled;

		this.triggerAdvBtn = new Rect(lx, ly, halfW, 12);
		this.triggerDeathBtn = new Rect(col2X, ly, halfW, 12);
		drawInkCheck(graphics, font, this.triggerAdvBtn,
				Component.translatable("melt_tape.settings.trigger.advancements"),
				cfg.autoTriggerAdvancements, masterOn, paper, mouseX, mouseY);
		drawInkCheck(graphics, font, this.triggerDeathBtn,
				Component.translatable("melt_tape.settings.trigger.death"),
				cfg.autoTriggerDeath, masterOn, paper, mouseX, mouseY);
		ly += 13;

		this.triggerClutchBtn = new Rect(lx, ly, halfW, 12);
		this.triggerDimBtn = new Rect(col2X, ly, halfW, 12);
		drawInkCheck(graphics, font, this.triggerClutchBtn,
				Component.translatable("melt_tape.settings.trigger.clutch"),
				cfg.autoTriggerClutch, masterOn, paper, mouseX, mouseY);
		drawInkCheck(graphics, font, this.triggerDimBtn,
				Component.translatable("melt_tape.settings.trigger.dimension"),
				cfg.autoTriggerDimension, masterOn, paper, mouseX, mouseY);
		ly += 13;

		this.triggerBossBtn = new Rect(lx, ly, halfW, 12);
		drawInkCheck(graphics, font, this.triggerBossBtn,
				Component.translatable("melt_tape.settings.trigger.boss"),
				cfg.autoTriggerBoss, masterOn, paper, mouseX, mouseY);
		ly += 14;

		this.advConfigBtn = new Rect(lx, ly, lw, 14);
		String presetName = Component.translatable(cfg.advancementPreset.translationKey()).getString();
		Component advBtnLabel = Component.translatable("melt_tape.settings.configure_advancements", presetName);
		drawInkRowBtn(graphics, font, this.advConfigBtn, advBtnLabel,
				masterOn && cfg.autoTriggerAdvancements, paper, mouseX, mouseY);
		ly += 17;

		// Compact 4-chip row: Spyglass | Sound | Flash | Signs
		int chipGap = 3;
		int chipW = (lw - chipGap * 3) / 4;
		this.spyglassBtn = new Rect(lx, ly, chipW, 14);
		this.soundBtn = new Rect(lx + chipW + chipGap, ly, chipW, 14);
		this.flashBtn = new Rect(lx + (chipW + chipGap) * 2, ly, chipW, 14);
		this.signPromptBtn = new Rect(lx + (chipW + chipGap) * 3, ly, lw - (chipW + chipGap) * 3, 14);
		drawInkChip(graphics, font, this.spyglassBtn,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.settings.chip.spyglass").getString(), chipW - 4),
				cfg.spyglassCameraEnabled, paper, mouseX, mouseY);
		drawInkChip(graphics, font, this.soundBtn,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.settings.chip.sound").getString(), chipW - 4),
				cfg.captureSoundEnabled, paper, mouseX, mouseY);
		drawInkChip(graphics, font, this.flashBtn,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.settings.chip.flash").getString(), chipW - 4),
				cfg.captureFlashEnabled, paper, mouseX, mouseY);
		drawInkChip(graphics, font, this.signPromptBtn,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.settings.chip.signs").getString(), this.signPromptBtn.width() - 4),
				cfg.signDwellPromptEnabled, paper, mouseX, mouseY);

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
		int footerY = Math.max(ry + 4, right.bottom() - 56);
		String libPath = SlateTheme.ellipsize(font, controller.library().rootDir().toString(), rw);
		SlateTheme.drawPaperText(graphics, font, libPath, rx, footerY, paper.textMuted(), paper);

		boolean ffmpegReady = ClientCaptureController.instance() != null
				&& ClientCaptureController.instance().resolveFfmpeg().isPresent();
		int binW = 34;
		this.ffmpegBtn = new Rect(rx, footerY + 12, Math.max(40, rw - binW - 4), 15);
		this.ffmpegBinBtn = new Rect(rx + rw - binW, footerY + 12, binW, 15);
		drawInkRowBtn(graphics, font, this.ffmpegBtn,
				Component.translatable(ffmpegReady
						? "melt_tape.screen.settings.ffmpeg_ready"
						: "melt_tape.screen.settings.ffmpeg_download"),
				ffmpegReady, paper, mouseX, mouseY);
		drawInkChip(graphics, font, this.ffmpegBinBtn,
				Component.translatable("melt_tape.screen.settings.ffmpeg_bin").getString(),
				false, paper, mouseX, mouseY);
		if (!ffmpegReady) {
			String hint = SlateTheme.ellipsize(font,
					Component.translatable("melt_tape.screen.settings.ffmpeg_hint").getString(), rw);
			SlateTheme.drawPaperText(graphics, font, hint, rx, footerY + 30, paper.textMuted(), paper);
		}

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
			AdvancementFilterOverlay advancementFilter,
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
		if (this.fpsMinusBtn.contains(mouseX, mouseY)) {
			cfg.targetFps = stepFps(cfg.targetFps, -1);
			cfgMgr.save();
			reconfigureCapture();
			JournalSounds.playClick();
			return true;
		}
		if (this.fpsPlusBtn.contains(mouseX, mouseY)) {
			cfg.targetFps = stepFps(cfg.targetFps, 1);
			cfgMgr.save();
			reconfigureCapture();
			JournalSounds.playClick();
			return true;
		}
		if (this.cooldownMinusBtn.contains(mouseX, mouseY)) {
			cfg.autoMomentCooldownSeconds -= 15;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.cooldownPlusBtn.contains(mouseX, mouseY)) {
			cfg.autoMomentCooldownSeconds += 15;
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
		if (this.triggerAdvBtn.contains(mouseX, mouseY)) {
			cfg.autoTriggerAdvancements = !cfg.autoTriggerAdvancements;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.triggerDeathBtn.contains(mouseX, mouseY)) {
			cfg.autoTriggerDeath = !cfg.autoTriggerDeath;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.triggerClutchBtn.contains(mouseX, mouseY)) {
			cfg.autoTriggerClutch = !cfg.autoTriggerClutch;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.triggerDimBtn.contains(mouseX, mouseY)) {
			cfg.autoTriggerDimension = !cfg.autoTriggerDimension;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.triggerBossBtn.contains(mouseX, mouseY)) {
			cfg.autoTriggerBoss = !cfg.autoTriggerBoss;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.advConfigBtn.contains(mouseX, mouseY)) {
			if (advancementFilter != null) {
				advancementFilter.open();
			}
			return true;
		}
		if (this.spyglassBtn.contains(mouseX, mouseY)) {
			cfg.spyglassCameraEnabled = !cfg.spyglassCameraEnabled;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.soundBtn.contains(mouseX, mouseY)) {
			cfg.captureSoundEnabled = !cfg.captureSoundEnabled;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.flashBtn.contains(mouseX, mouseY)) {
			cfg.captureFlashEnabled = !cfg.captureFlashEnabled;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}
		if (this.signPromptBtn.contains(mouseX, mouseY)) {
			cfg.signDwellPromptEnabled = !cfg.signDwellPromptEnabled;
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
		if (this.ffmpegBinBtn.contains(mouseX, mouseY)) {
			try {
				Path binDir = controller.library().rootDir().resolve("bin");
				Files.createDirectories(binDir);
				Blaze3D.openPath(binDir);
			} catch (IOException ignored) {
				// Ignore OS explorer launch failure
			}
			JournalSounds.playClick();
			return true;
		}
		if (this.ffmpegBtn.contains(mouseX, mouseY)) {
			boolean ffmpegReady = ClientCaptureController.instance() != null
					&& ClientCaptureController.instance().resolveFfmpeg().isPresent();
			if (ffmpegReady) {
				try {
					Path binDir = controller.library().rootDir().resolve("bin");
					Files.createDirectories(binDir);
					Blaze3D.openPath(binDir);
				} catch (IOException ignored) {
					// Ignore OS explorer launch failure
				}
				JournalSounds.playClick();
				return true;
			}
			String url = FfmpegLocator.recommendedDownloadForCurrentOs().downloadUrl();
			ConfirmLinkScreen.confirmLinkNow(parentScreen, URI.create(url));
			return true;
		}
		return false;
	}

	private static void drawInkCheck(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect rect,
			Component label,
			boolean checked,
			boolean enabled,
			PaperStyle paper,
			int mouseX,
			int mouseY) {
		boolean hover = rect.contains(mouseX, mouseY);
		int accent = paper.isLight() ? 0xFF0284C7 : SlateTheme.ACCENT_CYAN;
		String box = checked ? "[x]" : "[ ]";
		int boxColor = !enabled ? paper.textMuted() : (checked ? accent : paper.textMuted());
		int textColor = !enabled ? paper.textMuted() : (hover ? accent : paper.textPrimary());
		SlateTheme.drawPaperText(graphics, font, box, rect.x(), rect.y() + 2, boxColor, paper);
		String txt = SlateTheme.ellipsize(font, label, rect.width() - 18);
		SlateTheme.drawPaperText(graphics, font, txt, rect.x() + 17, rect.y() + 2, textColor, paper);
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
		int bg = highlight ? SlateTheme.withAlpha(border, 0x20)
				: (hover ? SlateTheme.withAlpha(border, 0x16) : paper.cardBg());
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(), bg, border);
		int tx = rect.x() + Math.max(2, (rect.width() - font.width(text)) / 2);
		SlateTheme.drawPaperText(graphics, font, text, tx, rect.y() + 2,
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
		String txt = SlateTheme.ellipsize(font, label, rect.width() - 12);
		int tx = rect.x() + Math.max(4, (rect.width() - font.width(txt)) / 2);
		SlateTheme.drawPaperText(graphics, font, txt, tx, rect.y() + 3,
				active ? accent : paper.textPrimary(), paper);
	}

	private static int stepFps(int current, int delta) {
		if (delta < 0) {
			for (int i = FPS_PRESETS.length - 1; i >= 0; i--) {
				if (FPS_PRESETS[i] < current) {
					return FPS_PRESETS[i];
				}
			}
			return FPS_PRESETS[0];
		}
		for (int preset : FPS_PRESETS) {
			if (preset > current) {
				return preset;
			}
		}
		return FPS_PRESETS[FPS_PRESETS.length - 1];
	}

	private static void reconfigureCapture() {
		ClientCaptureController capture = ClientCaptureController.instance();
		if (capture != null) {
			capture.reloadFromConfig();
		}
	}
}
