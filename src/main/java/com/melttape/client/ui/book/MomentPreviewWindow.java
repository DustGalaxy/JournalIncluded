package com.melttape.client.ui.book;

import com.melttape.client.ui.context.ContextMenuOverlay;
import com.melttape.client.ui.context.ContextMenuOverlay.MenuItem;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.ConfirmDialogOverlay;
import com.melttape.client.ui.slate.InlineTextEditor;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.media.SbClipTrimmer;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.DragPhysicsSpring;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.NearbyPlayer;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.StoryCollection;
import com.mojang.blaze3d.platform.InputConstants;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.gui.Font;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.compat.McCompat.TexId;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Detached, draggable floating Moment preview modal window.
 * Allows previewing clips/photos, editing titles/notes, and 1-click pasting into any Story Book
 * while keeping the physical book open and movable alongside it.
 */
public final class MomentPreviewWindow {
	private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("dd.MM HH:mm")
			.withZone(ZoneId.systemDefault());

	private boolean open = false;
	private boolean positioned = false;
	private int winX = 24;
	private int winY = 24;
	private int winW = 246;
	private int winH = 212;

	private enum DragHandle {
		NONE,
		PLAYHEAD,
		TRIM_START,
		TRIM_END
	}

	private boolean dragging = false;
	private double dragOffsetX = 0.0;
	private double dragOffsetY = 0.0;
	private DragHandle activeDrag = DragHandle.NONE;
	private boolean trimMode = false;
	private String trimEntryId = "";
	private double trimStartFrac = 0.0;
	private double trimEndFrac = 1.0;
	private long coverSavedFeedbackUntilMs = 0L;
	private String activeMediaKey = "";
	private final DragPhysicsSpring dragSpring = DragPhysicsSpring.forFloatingWindow();
	private float openAnimProgress = 1.0f;
	private long lastNanos = 0L;

	private Runnable onOpenLightbox;
	private Rect windowRect = new Rect(0, 0, 0, 0);
	private Rect titleBarRect = new Rect(0, 0, 0, 0);
	private Rect titleTextRect = new Rect(0, 0, 0, 0);
	private Rect expandBtnRect = new Rect(0, 0, 0, 0);
	private Rect prevBtnRect = new Rect(0, 0, 0, 0);
	private Rect nextBtnRect = new Rect(0, 0, 0, 0);
	private Rect favBtnRect = new Rect(0, 0, 0, 0);
	private Rect closeBtnRect = new Rect(0, 0, 0, 0);
	private Rect mediaRect = new Rect(0, 0, 0, 0);
	private Rect playBtnRect = new Rect(0, 0, 0, 0);
	private Rect scrubRect = new Rect(0, 0, 0, 0);
	private Rect trimStartHandleRect = new Rect(0, 0, 0, 0);
	private Rect trimEndHandleRect = new Rect(0, 0, 0, 0);
	private Rect trimModeBtnRect = new Rect(0, 0, 0, 0);
	private Rect setCoverBtnRect = new Rect(0, 0, 0, 0);
	private Rect trimApplyBtnRect = new Rect(0, 0, 0, 0);
	private Rect trimCancelBtnRect = new Rect(0, 0, 0, 0);
	private Rect noteRect = new Rect(0, 0, 0, 0);
	private Rect pasteBtnRect = new Rect(0, 0, 0, 0);
	private Rect deleteBtnRect = new Rect(0, 0, 0, 0);

	public void setOnOpenLightbox(Runnable callback) {
		this.onOpenLightbox = callback;
	}

	public boolean isOpen() {
		return this.open;
	}

	public void open() {
		if (!this.open) {
			this.openAnimProgress = 0.0f;
			this.dragSpring.reset();
		}
		this.open = true;
	}

	public void close() {
		this.open = false;
		this.dragging = false;
		this.activeDrag = DragHandle.NONE;
		this.trimMode = false;
		this.trimStartFrac = 0.0;
		this.trimEndFrac = 1.0;
	}

	public void close(SbClipTexturePlayer player) {
		if (player != null && !this.activeMediaKey.isEmpty()) {
			player.clearLoopRange(this.activeMediaKey);
			player.pause(this.activeMediaKey);
		}
		close();
	}

	private void resetTrimState(SbClipTexturePlayer player) {
		this.trimMode = false;
		this.trimStartFrac = 0.0;
		this.trimEndFrac = 1.0;
		this.activeDrag = DragHandle.NONE;
		if (player != null && !this.activeMediaKey.isEmpty()) {
			player.clearLoopRange(this.activeMediaKey);
		}
	}

	public void toggle() {
		if (this.open) {
			close();
		} else {
			open();
		}
	}

	public Rect windowRect() {
		return this.windowRect;
	}

	public Rect titleBarRect() {
		return this.titleBarRect;
	}

	public Rect pasteBtnRect() {
		return this.pasteBtnRect;
	}

	public boolean contains(double mx, double my) {
		return this.open && this.windowRect.contains(mx, my);
	}

	public void render(
			GuiDraw graphics,
			Font font,
			int screenW,
			int screenH,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			int mouseX,
			int mouseY) {
		if (!this.open) {
			this.lastNanos = 0L;
			return;
		}
		long now = System.nanoTime();
		if (this.lastNanos == 0L) {
			this.lastNanos = now;
		}
		double dtSec = Math.max(0.0, Math.min(0.05, (now - this.lastNanos) / 1_000_000_000.0));
		this.lastNanos = now;
		if (this.openAnimProgress < 1.0f) {
			this.openAnimProgress = Math.min(1.0f, this.openAnimProgress + (float) (dtSec * 7.0));
		}

		ScrapbookEntryMetadata activeEntry = controller.selectedEntry().orElse(null);
		boolean hasNearby = activeEntry != null && activeEntry.nearbyPlayers != null && !activeEntry.nearbyPlayers.isEmpty();
		boolean isClip = activeEntry != null && activeEntry.kind == EntryKind.CLIP;
		this.winW = Math.max(204, Math.min(276, (int) Math.round(screenW * 0.42)));
		int mediaH = Math.max(88, Math.min(138, (int) Math.round((this.winW - 14) * 9.0 / 16.0)));
		this.winH = Math.min(screenH - 40, 22 + mediaH + (hasNearby ? 78 : 64) + (isClip ? 18 : 0));

		if (!this.positioned) {
			this.winX = Math.max(12, (screenW - this.winW) / 2);
			this.winY = Math.max(22, (screenH - this.winH) / 2 - 8);
			this.positioned = true;
		}
		clampPosition(screenW, screenH);
		this.dragSpring.update(dtSec, this.dragging, this.winX);
		this.windowRect = new Rect(this.winX, this.winY, this.winW, this.winH);
		this.titleBarRect = new Rect(this.winX, this.winY, this.winW, 20);

		boolean animate = this.openAnimProgress < 1.0f || !this.dragSpring.isResting();
		if (animate) {
			float cx = this.winX + this.winW / 2.0f;
			float cy = this.winY + this.winH / 2.0f;
			float openEased = DragPhysicsSpring.easeOutCubic(this.openAnimProgress);
			float lift = this.dragSpring.liftProgress();
			float scale = (0.93f + 0.07f * openEased) * (1.0f + 0.015f * lift);
			float tiltRad = (float) Math.toRadians(this.dragSpring.tiltDeg());
			graphics.pushPose();
			graphics.translate(cx, cy - 2.0f * lift);
			if (Math.abs(tiltRad) > 0.0005f) {
				graphics.rotate(tiltRad);
			}
			if (Math.abs(scale - 1.0f) > 0.0005f) {
				graphics.scale(scale, scale);
			}
			graphics.translate(-cx, -cy);
		}
		try {
			renderWindowContents(graphics, font, controller, player, mediaH, mouseX, mouseY);
		} finally {
			if (animate) {
				graphics.popPose();
			}
		}
	}

	private void renderWindowContents(
			GuiDraw graphics,
			Font font,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			int mediaH,
			int mouseX,
			int mouseY) {
		// Drop shadow + modal card frame (deeper when lifted)
		int shOff = 3 + Math.round(3.0f * this.dragSpring.liftProgress());
		graphics.fill(this.winX + shOff, this.winY + shOff, this.winX + this.winW + shOff, this.winY + this.winH + shOff,
				SlateTheme.DROPDOWN_SHADOW);
		boolean hoverHeader = this.titleBarRect.contains(mouseX, mouseY) || this.dragging;
		SlateTheme.drawCard(graphics, this.winX, this.winY, this.winW, this.winH,
				SlateTheme.SURFACE_BG, hoverHeader ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);

		// Title bar background strip
		graphics.fill(this.winX + 1, this.winY + 1, this.winX + this.winW - 1, this.winY + 20, SlateTheme.INPUT_BG);
		graphics.fill(this.winX + 1, this.winY + 20, this.winX + this.winW - 1, this.winY + 21, SlateTheme.BORDER_SUBTLE);

		ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);

		// Right-side titlebar buttons: ⛶ < > ★ ✕
		int bx = this.winX + this.winW - 16;
		int by = this.winY + 4;
		this.closeBtnRect = new Rect(bx, by, 12, 12);
		bx -= 14;
		this.favBtnRect = new Rect(bx, by, 12, 12);
		bx -= 14;
		this.nextBtnRect = new Rect(bx, by, 12, 12);
		bx -= 13;
		this.prevBtnRect = new Rect(bx, by, 12, 12);
		bx -= 14;
		this.expandBtnRect = entry != null ? new Rect(bx, by, 12, 12) : new Rect(0, 0, 0, 0);

		// Drag grip dots + title
		int gx = this.winX + 5;
		int gy = this.winY + 6;
		int gripCol = hoverHeader ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_MUTED;
		for (int r = 0; r < 3; r++) {
			graphics.fill(gx, gy + r * 3, gx + 1, gy + r * 3 + 1, gripCol);
			graphics.fill(gx + 3, gy + r * 3, gx + 4, gy + r * 3 + 1, gripCol);
		}

		int titleMaxW = Math.max(40, (entry != null ? this.expandBtnRect.x() : this.prevBtnRect.x()) - (this.winX + 14) - 4);
		String rawTitle = entry != null
				? (entry.title.isEmpty() ? entry.id : entry.title)
				: Component.translatable("melt_tape.tab.moments").getString();
		String titleStr = SlateTheme.ellipsize(font, rawTitle, titleMaxW);
		this.titleTextRect = new Rect(this.winX + 13, this.winY + 3, Math.min(titleMaxW, font.width(titleStr) + 6), 14);
		SlateTheme.drawText(graphics, font, titleStr, this.winX + 14, this.winY + 6, SlateTheme.TEXT_PRIMARY);

		if (entry != null) {
			SlateTheme.drawCenteredText(graphics, font, "⛶", this.expandBtnRect.x() + 6, by + 2,
					this.expandBtnRect.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_SECONDARY);
		}

		boolean hasMany = controller.filteredEntries().size() > 1;
		SlateTheme.drawCenteredText(graphics, font, "‹", this.prevBtnRect.x() + 6, by + 2,
				!hasMany ? SlateTheme.TEXT_MUTED
						: (this.prevBtnRect.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_SECONDARY));
		SlateTheme.drawCenteredText(graphics, font, "›", this.nextBtnRect.x() + 6, by + 2,
				!hasMany ? SlateTheme.TEXT_MUTED
						: (this.nextBtnRect.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_SECONDARY));
		int starColor = entry != null && entry.favorite ? 0xFFF59E0B
				: (this.favBtnRect.contains(mouseX, mouseY) ? SlateTheme.TEXT_PRIMARY : SlateTheme.TEXT_MUTED);
		SlateTheme.drawCenteredText(graphics, font, entry != null && entry.favorite ? "★" : "☆",
				this.favBtnRect.x() + 6, by + 2, starColor);
		SlateTheme.drawCenteredText(graphics, font, "✕", this.closeBtnRect.x() + 6, by + 2,
				this.closeBtnRect.contains(mouseX, mouseY) ? SlateTheme.DANGER : SlateTheme.TEXT_SECONDARY);

		// Empty state
		if (entry == null) {
			this.mediaRect = new Rect(0, 0, 0, 0);
			this.playBtnRect = new Rect(0, 0, 0, 0);
			this.scrubRect = new Rect(0, 0, 0, 0);
			this.trimStartHandleRect = new Rect(0, 0, 0, 0);
			this.trimEndHandleRect = new Rect(0, 0, 0, 0);
			this.trimModeBtnRect = new Rect(0, 0, 0, 0);
			this.setCoverBtnRect = new Rect(0, 0, 0, 0);
			this.trimApplyBtnRect = new Rect(0, 0, 0, 0);
			this.trimCancelBtnRect = new Rect(0, 0, 0, 0);
			this.noteRect = new Rect(0, 0, 0, 0);
			this.pasteBtnRect = new Rect(0, 0, 0, 0);
			this.deleteBtnRect = new Rect(0, 0, 0, 0);
			this.activeMediaKey = "";
			this.trimEntryId = "";
			resetTrimState(player);
			String empty = SlateTheme.ellipsize(font,
					Component.translatable("melt_tape.screen.timeline.empty").getString(), this.winW - 20);
			SlateTheme.drawCenteredText(graphics, font, empty,
					this.winX + this.winW / 2, this.winY + this.winH / 2 - 4, SlateTheme.TEXT_MUTED);
			return;
		}
		if (!Objects.equals(this.trimEntryId, entry.id)) {
			this.trimEntryId = entry.id;
			resetTrimState(player);
		}

		// 16:9 media preview viewport
		int mx = this.winX + 7;
		int my = this.winY + 25;
		int mw = this.winW - 14;
		this.mediaRect = new Rect(mx, my, mw, mediaH);
		graphics.fill(mx, my, mx + mw, my + mediaH, 0xFF0B111E);
		graphics.outline(mx, my, mw, mediaH, SlateTheme.BORDER_SUBTLE);

		CanvasWidget previewWidget = new CanvasWidget(
				"modal_preview_" + entry.id,
				entry.kind == EntryKind.CLIP ? "clip" : "photo",
				0.0, 0.0, 1.0, 1.0, 0.0f, 1, "clean",
				Map.of("entryId", entry.id, "media", entry.mediaFileName));
		this.activeMediaKey = SbClipTexturePlayer.mediaKey(entry, previewWidget);
		TexId texId = player.textureIdFor(controller.library(), entry, previewWidget);
		if (texId == null) {
			texId = player.thumbTextureIdFor(controller.library(), entry);
		}
		if (texId != null) {
			int srcW = player.mediaWidth(this.activeMediaKey) > 0
					? player.mediaWidth(this.activeMediaKey) : Math.max(16, entry.width);
			int srcH = player.mediaHeight(this.activeMediaKey) > 0
					? player.mediaHeight(this.activeMediaKey) : Math.max(9, entry.height);
			Rect fit = fitAspect(mx + 1, my + 1, mw - 2, mediaH - 2, srcW, srcH);
			graphics.blit(texId, fit.x(), fit.y(), fit.width(), fit.height());
		} else {
			SlateTheme.drawCenteredText(graphics, font, "No Media",
					mx + mw / 2, my + mediaH / 2 - 4, SlateTheme.TEXT_MUTED);
		}

		// Video controls overlay for clips
		if (entry.kind == EntryKind.CLIP) {
			int barH = 14;
			int barY = my + mediaH - barH - 2;
			graphics.fill(mx + 2, barY, mx + mw - 2, barY + barH, 0xBB0B111E);
			this.playBtnRect = new Rect(mx + 4, barY + 1, 14, 12);
			boolean playing = player.isPlaying(this.activeMediaKey);
			SlateTheme.drawCenteredText(graphics, font, playing ? "❚❚" : "▶",
					this.playBtnRect.x() + 7, this.playBtnRect.y() + 2,
					this.playBtnRect.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : 0xFFFFFFFF);

			long curMs = player.playheadMs(this.activeMediaKey);
			long totMs = Math.max(1L, player.totalDurationMs(this.activeMediaKey) > 0
					? player.totalDurationMs(this.activeMediaKey) : entry.durationMs);
			String durText = formatDuration(curMs) + "/" + formatDuration(totMs);
			int durW = font.width(durText) + 4;
			SlateTheme.drawText(graphics, font, durText, mx + mw - durW - 3, barY + 3, 0xFFE2E8F0);

			int sx = this.playBtnRect.right() + 4;
			int sw = Math.max(20, (mx + mw - durW - 6) - sx);
			this.scrubRect = new Rect(sx, barY + 4, sw, 6);
			graphics.fill(sx, barY + 6, sx + sw, barY + 8, 0x8864748B);
			double frac = Math.max(0.0, Math.min(1.0, (double) curMs / totMs));
			int fillW = (int) Math.round(sw * frac);
			if (this.trimMode) {
				int startX = sx + (int) Math.round(sw * this.trimStartFrac);
				int endX = sx + (int) Math.round(sw * this.trimEndFrac);
				if (startX > sx) {
					graphics.fill(sx, barY + 5, startX, barY + 9, 0xCC090D16);
				}
				if (endX < sx + sw) {
					graphics.fill(endX, barY + 5, sx + sw, barY + 9, 0xCC090D16);
				}
				graphics.fill(startX, barY + 6, Math.max(startX + 1, endX), barY + 8, 0xFFF59E0B);
				this.trimStartHandleRect = new Rect(startX - 3, barY + 2, 6, 10);
				this.trimEndHandleRect = new Rect(endX - 3, barY + 2, 6, 10);
				boolean hoverStart = this.trimStartHandleRect.contains(mouseX, mouseY)
						|| this.activeDrag == DragHandle.TRIM_START;
				boolean hoverEnd = this.trimEndHandleRect.contains(mouseX, mouseY)
						|| this.activeDrag == DragHandle.TRIM_END;
				graphics.fill(startX - 1, barY + 2, startX + 2, barY + 12,
						hoverStart ? 0xFFFFFFFF : 0xFFF59E0B);
				graphics.fill(endX - 1, barY + 2, endX + 2, barY + 12,
						hoverEnd ? 0xFFFFFFFF : 0xFFF59E0B);
			} else {
				this.trimStartHandleRect = new Rect(0, 0, 0, 0);
				this.trimEndHandleRect = new Rect(0, 0, 0, 0);
				graphics.fill(sx, barY + 6, sx + fillW, barY + 8, SlateTheme.ACCENT_CYAN);
			}
			int knobX = Math.max(sx, Math.min(sx + sw - 3, sx + fillW - 1));
			graphics.fill(knobX, barY + 4, knobX + 3, barY + 10, 0xFFFFFFFF);
		} else {
			this.playBtnRect = new Rect(0, 0, 0, 0);
			this.scrubRect = new Rect(0, 0, 0, 0);
			this.trimStartHandleRect = new Rect(0, 0, 0, 0);
			this.trimEndHandleRect = new Rect(0, 0, 0, 0);
		}

		// Metadata line: date · world · biome
		int iy = my + mediaH + 5;
		if (entry.kind == EntryKind.CLIP) {
			long totMs = Math.max(1L, player.totalDurationMs(this.activeMediaKey) > 0
					? player.totalDurationMs(this.activeMediaKey) : entry.durationMs);
			if (!this.trimMode) {
				int halfW = (mw - 4) / 2;
				this.trimModeBtnRect = new Rect(mx, iy, halfW, 14);
				this.setCoverBtnRect = new Rect(mx + halfW + 4, iy, mw - halfW - 4, 14);
				this.trimApplyBtnRect = new Rect(0, 0, 0, 0);
				this.trimCancelBtnRect = new Rect(0, 0, 0, 0);

				boolean hoverTrim = this.trimModeBtnRect.contains(mouseX, mouseY);
				SlateTheme.drawCard(graphics, this.trimModeBtnRect.x(), this.trimModeBtnRect.y(),
						this.trimModeBtnRect.width(), 14,
						hoverTrim ? SlateTheme.SURFACE_HOVER : SlateTheme.INPUT_BG,
						hoverTrim ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
				SlateTheme.drawCenteredText(graphics, font,
						SlateTheme.ellipsize(font, Component.translatable("melt_tape.clip.trim_mode").getString(),
								this.trimModeBtnRect.width() - 6),
						this.trimModeBtnRect.x() + this.trimModeBtnRect.width() / 2, iy + 3,
						hoverTrim ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY);

				boolean savedFlash = System.currentTimeMillis() < this.coverSavedFeedbackUntilMs;
				boolean hoverCover = this.setCoverBtnRect.contains(mouseX, mouseY);
				SlateTheme.drawCard(graphics, this.setCoverBtnRect.x(), this.setCoverBtnRect.y(),
						this.setCoverBtnRect.width(), 14,
						hoverCover ? SlateTheme.SURFACE_HOVER : SlateTheme.INPUT_BG,
						savedFlash ? SlateTheme.ACCENT_CYAN
								: (hoverCover ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE));
				String coverKey = savedFlash ? "melt_tape.clip.cover_saved" : "melt_tape.clip.set_cover";
				SlateTheme.drawCenteredText(graphics, font,
						SlateTheme.ellipsize(font, Component.translatable(coverKey).getString(),
								this.setCoverBtnRect.width() - 6),
						this.setCoverBtnRect.x() + this.setCoverBtnRect.width() / 2, iy + 3,
						savedFlash || hoverCover ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY);
			} else {
				this.trimModeBtnRect = new Rect(0, 0, 0, 0);
				this.setCoverBtnRect = new Rect(0, 0, 0, 0);
				long startMs = Math.round(this.trimStartFrac * totMs);
				long endMs = Math.round(this.trimEndFrac * totMs);
				String rangeStr = formatDuration(startMs) + "–" + formatDuration(endMs);
				int cancelW = Math.max(40, Math.min(54, font.width(
						Component.translatable("melt_tape.clip.trim_cancel").getString()) + 10));
				int applyW = Math.max(46, Math.min(62, font.width(
						Component.translatable("melt_tape.clip.trim_apply").getString()) + 10));
				this.trimCancelBtnRect = new Rect(mx + mw - cancelW, iy, cancelW, 14);
				this.trimApplyBtnRect = new Rect(mx + mw - cancelW - applyW - 3, iy, applyW, 14);

				int rangeMaxW = Math.max(20, this.trimApplyBtnRect.x() - mx - 4);
				SlateTheme.drawText(graphics, font, SlateTheme.ellipsize(font, rangeStr, rangeMaxW),
						mx, iy + 3, 0xFFF59E0B);

				boolean hoverApply = this.trimApplyBtnRect.contains(mouseX, mouseY);
				SlateTheme.drawCard(graphics, this.trimApplyBtnRect.x(), this.trimApplyBtnRect.y(),
						applyW, 14,
						hoverApply ? SlateTheme.ACCENT_FILL_HOVER : SlateTheme.ACCENT_FILL,
						SlateTheme.ACCENT_CYAN);
				SlateTheme.drawCenteredText(graphics, font,
						SlateTheme.ellipsize(font, Component.translatable("melt_tape.clip.trim_apply").getString(), applyW - 6),
						this.trimApplyBtnRect.x() + applyW / 2, iy + 3, SlateTheme.TEXT_PRIMARY);

				boolean hoverCancel = this.trimCancelBtnRect.contains(mouseX, mouseY);
				SlateTheme.drawCard(graphics, this.trimCancelBtnRect.x(), this.trimCancelBtnRect.y(),
						cancelW, 14,
						hoverCancel ? SlateTheme.SURFACE_HOVER : SlateTheme.INPUT_BG,
						hoverCancel ? SlateTheme.DANGER : SlateTheme.BORDER_SUBTLE);
				SlateTheme.drawCenteredText(graphics, font,
						SlateTheme.ellipsize(font, Component.translatable("melt_tape.clip.trim_cancel").getString(), cancelW - 6),
						this.trimCancelBtnRect.x() + cancelW / 2, iy + 3,
						hoverCancel ? SlateTheme.DANGER : SlateTheme.TEXT_SECONDARY);
			}
			iy += 18;
		} else {
			this.trimModeBtnRect = new Rect(0, 0, 0, 0);
			this.setCoverBtnRect = new Rect(0, 0, 0, 0);
			this.trimApplyBtnRect = new Rect(0, 0, 0, 0);
			this.trimCancelBtnRect = new Rect(0, 0, 0, 0);
		}
		String dateStr = SHORT_DATE.format(Instant.ofEpochMilli(entry.createdEpochMs));
		String biomeClean = entry.biome != null ? entry.biome.replace("minecraft:", "") : "";
		String meta = dateStr + " · " + entry.world.displayName()
				+ (biomeClean.isEmpty() ? "" : " · " + biomeClean);
		SlateTheme.drawText(graphics, font, SlateTheme.ellipsize(font, meta, mw), mx, iy, SlateTheme.TEXT_MUTED);
		iy += 12;

		if (entry.nearbyPlayers != null && !entry.nearbyPlayers.isEmpty()) {
			String lbl = Component.translatable("melt_tape.moment.nearby_with").getString() + " ";
			int lw = Math.min(mw / 2, font.width(lbl));
			SlateTheme.drawText(graphics, font, SlateTheme.ellipsize(font, lbl, lw), mx, iy + 1, SlateTheme.TEXT_MUTED);
			int hx = mx + lw + 1;
			int maxHeads = Math.max(1, (mw - lw - 4) / 11);
			Rect rowRect = PlayerAvatarRenderer.renderAvatarRow(
					graphics, font, entry.nearbyPlayers, hx, iy, 9, maxHeads, SlateTheme.TEXT_MUTED);
			if (rowRect.contains(mouseX, mouseY)) {
				StringBuilder sb = new StringBuilder();
				for (int i = 0; i < entry.nearbyPlayers.size(); i++) {
					if (i > 0) {
						sb.append(", ");
					}
					sb.append(entry.nearbyPlayers.get(i).name());
				}
				graphics.tooltip(font, Component.literal(sb.toString()), mouseX, mouseY);
			}
			iy += 13;
		}

		// Editable note box
		this.noteRect = new Rect(mx, iy, mw, 16);
		boolean hoverNote = this.noteRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, mx, iy, mw, 16, SlateTheme.INPUT_BG,
				hoverNote ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		String noteText = entry.caption != null && !entry.caption.isBlank()
				? entry.caption
				: Component.translatable("melt_tape.moment.note_placeholder").getString();
		SlateTheme.drawText(graphics, font, SlateTheme.ellipsize(font, noteText, mw - 8),
				mx + 4, iy + 4,
				entry.caption != null && !entry.caption.isBlank() ? SlateTheme.TEXT_PRIMARY : SlateTheme.TEXT_MUTED);
		iy += 20;

		// Action row: Paste to Book + Delete
		int delW = 20;
		this.pasteBtnRect = new Rect(mx, iy, mw - delW - 4, 16);
		this.deleteBtnRect = new Rect(mx + mw - delW, iy, delW, 16);

		boolean hoverPaste = this.pasteBtnRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.pasteBtnRect.x(), this.pasteBtnRect.y(),
				this.pasteBtnRect.width(), this.pasteBtnRect.height(),
				hoverPaste ? SlateTheme.ACCENT_FILL_HOVER : SlateTheme.ACCENT_FILL,
				SlateTheme.ACCENT_CYAN);
		String pasteLabel = SlateTheme.ellipsize(font,
				Component.translatable("melt_tape.moment.paste_into_story").getString(),
				this.pasteBtnRect.width() - 8);
		SlateTheme.drawCenteredText(graphics, font, pasteLabel,
				this.pasteBtnRect.x() + this.pasteBtnRect.width() / 2,
				this.pasteBtnRect.y() + 4, SlateTheme.ACCENT_CYAN);

		boolean hoverDel = this.deleteBtnRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.deleteBtnRect.x(), this.deleteBtnRect.y(),
				this.deleteBtnRect.width(), this.deleteBtnRect.height(),
				hoverDel ? 0x44EF4444 : SlateTheme.INPUT_BG,
				hoverDel ? SlateTheme.DANGER : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font, "✕",
				this.deleteBtnRect.x() + this.deleteBtnRect.width() / 2,
				this.deleteBtnRect.y() + 4, SlateTheme.DANGER);
	}

	public boolean mouseClicked(
			double mx,
			double my,
			int button,
			boolean doubleClick,
			Screen owner,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			InlineTextEditor inlineEditor,
			ContextMenuOverlay contextMenu,
			ConfirmDialogOverlay confirmDialog,
			Font font,
			int screenW,
			int screenH) {
		if (!this.open || !this.windowRect.contains(mx, my)) {
			return false;
		}
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}

		if (this.closeBtnRect.contains(mx, my)) {
			close(player);
			JournalSounds.playClick();
			return true;
		}

		ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);

		if (entry != null && this.expandBtnRect.contains(mx, my)) {
			if (player != null && !this.activeMediaKey.isEmpty()) {
				player.pause(this.activeMediaKey);
			}
			if (this.onOpenLightbox != null) {
				this.onOpenLightbox.run();
			}
			JournalSounds.playClick();
			return true;
		}

		if (this.prevBtnRect.contains(mx, my)) {
			if (player != null && !this.activeMediaKey.isEmpty()) {
				player.pause(this.activeMediaKey);
			}
			resetTrimState(player);
			stepEntry(controller, -1);
			JournalSounds.playClick();
			return true;
		}
		if (this.nextBtnRect.contains(mx, my)) {
			if (player != null && !this.activeMediaKey.isEmpty()) {
				player.pause(this.activeMediaKey);
			}
			resetTrimState(player);
			stepEntry(controller, 1);
			JournalSounds.playClick();
			return true;
		}
		if (entry != null && this.favBtnRect.contains(mx, my)) {
			controller.toggleSelectedFavorite();
			JournalSounds.playClick();
			return true;
		}
		if (doubleClick && entry != null && this.titleTextRect.contains(mx, my) && inlineEditor != null) {
			inlineEditor.open(owner, Component.translatable("melt_tape.menu.rename_entry"),
					entry.title, 80, controller::renameSelectedEntry);
			return true;
		}
		if (this.titleBarRect.contains(mx, my)) {
			this.dragging = true;
			this.dragOffsetX = mx - this.winX;
			this.dragOffsetY = my - this.winY;
			return true;
		}

		if (entry == null) {
			return true;
		}

		if (entry.kind == EntryKind.CLIP) {
			if (this.trimMode) {
				if (this.trimStartHandleRect.contains(mx, my)) {
					this.activeDrag = DragHandle.TRIM_START;
					return true;
				}
				if (this.trimEndHandleRect.contains(mx, my)) {
					this.activeDrag = DragHandle.TRIM_END;
					return true;
				}
				if (this.trimApplyBtnRect.contains(mx, my)) {
					long totMs = Math.max(1L, player.totalDurationMs(this.activeMediaKey) > 0
							? player.totalDurationMs(this.activeMediaKey) : entry.durationMs);
					long startMs = Math.round(this.trimStartFrac * totMs);
					long endMs = Math.round(this.trimEndFrac * totMs);
					player.invalidateClip(this.activeMediaKey, entry.id);
					controller.trimSelectedClip(startMs, endMs);
					resetTrimState(player);
					JournalSounds.playClick();
					return true;
				}
				if (this.trimCancelBtnRect.contains(mx, my)) {
					resetTrimState(player);
					JournalSounds.playClick();
					return true;
				}
			} else {
				if (this.trimModeBtnRect.contains(mx, my)) {
					this.trimMode = true;
					this.trimEntryId = entry.id;
					this.trimStartFrac = 0.0;
					this.trimEndFrac = 1.0;
					long totMs = Math.max(1L, player.totalDurationMs(this.activeMediaKey) > 0
							? player.totalDurationMs(this.activeMediaKey) : entry.durationMs);
					player.setLoopRange(this.activeMediaKey, 0L, totMs);
					JournalSounds.playClick();
					return true;
				}
				if (this.setCoverBtnRect.contains(mx, my)) {
					long atMs = player != null ? player.playheadMs(this.activeMediaKey) : 0L;
					if (controller.setSelectedClipCoverFrame(atMs)) {
						if (player != null) {
							player.invalidateThumbnail(entry.id);
						}
						this.coverSavedFeedbackUntilMs = System.currentTimeMillis() + 1800L;
						JournalSounds.playClick();
					}
					return true;
				}
			}
			if (this.playBtnRect.contains(mx, my)) {
				player.togglePlay(this.activeMediaKey);
				JournalSounds.playClick();
				return true;
			}
			if (this.scrubRect.contains(mx, my)) {
				double frac = (mx - this.scrubRect.x()) / Math.max(1.0, this.scrubRect.width());
				if (this.trimMode) {
					frac = Math.clamp(frac, this.trimStartFrac, this.trimEndFrac);
				}
				player.seekFraction(this.activeMediaKey, frac);
				this.activeDrag = DragHandle.PLAYHEAD;
				return true;
			}
		}

		if (this.mediaRect.contains(mx, my) && entry.kind == EntryKind.CLIP) {
			player.togglePlay(this.activeMediaKey);
			JournalSounds.playClick();
			return true;
		}

		if (this.noteRect.contains(mx, my) && inlineEditor != null) {
			inlineEditor.open(owner, Component.translatable("melt_tape.moment.edit_note"),
					entry.caption != null ? entry.caption : "", 240, controller::updateSelectedEntryCaption);
			return true;
		}

		if (this.pasteBtnRect.contains(mx, my)) {
			handlePasteClick(entry, owner, controller, inlineEditor, contextMenu, font, screenW, screenH);
			return true;
		}

		if (this.deleteBtnRect.contains(mx, my)) {
			String title = entry.title.isEmpty() ? entry.id : entry.title;
			if (confirmDialog != null) {
				confirmDialog.open(
						Component.translatable("melt_tape.menu.delete_moment"),
						Component.literal(title),
						Component.translatable("melt_tape.confirm.delete"),
						Component.translatable("melt_tape.confirm.cancel"),
						true,
						() -> {
							controller.deleteSelectedEntry();
							JournalSounds.playClick();
						});
			} else {
				controller.deleteSelectedEntry();
				JournalSounds.playClick();
			}
			return true;
		}

		return true;
	}

	private void handlePasteClick(
			ScrapbookEntryMetadata entry,
			Screen owner,
			AlbumSessionController controller,
			InlineTextEditor inlineEditor,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		// If a Story Book is already open, paste directly into it in 1 click!
		if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK
				&& controller.activeStoryBookId() != null
				&& !controller.activeStoryBookId().isEmpty()) {
			if (controller.pasteMomentIntoStory(entry.id, controller.activeStoryBookId())) {
				JournalSounds.playPlaceWidget();
				return;
			}
		}
		if (contextMenu == null || font == null) {
			return;
		}
		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.moment.paste_into_story")));
		for (StoryCollection st : controller.stories()) {
			items.add(MenuItem.colored(Component.literal(st.title), st.accentHex | 0xFF000000, () -> {
				if (controller.pasteMomentIntoStory(entry.id, st.id)) {
					controller.openStoryBook(st.id);
					JournalSounds.playPlaceWidget();
				}
			}));
		}
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.new_story"), () -> {
			String def = "Story " + (controller.stories().size() + 1);
			if (inlineEditor != null) {
				inlineEditor.open(owner, Component.translatable("melt_tape.editor.new_story"), def, 48, name -> {
					if (!name.isBlank()) {
						StoryCollection created = controller.createStory(name);
						controller.pasteMomentIntoStory(entry.id, created.id);
						controller.openStoryBook(created.id);
						JournalSounds.playPlaceWidget();
					}
				});
			}
		}));
		contextMenu.open(this.pasteBtnRect.x(), Math.max(12, this.pasteBtnRect.y() - 16), items, font, screenW, screenH);
	}

	public boolean mouseDragged(double mx, double my, int screenW, int screenH, SbClipTexturePlayer player) {
		if (!this.open) {
			return false;
		}
		if (this.dragging) {
			this.winX = (int) Math.round(mx - this.dragOffsetX);
			this.winY = (int) Math.round(my - this.dragOffsetY);
			clampPosition(screenW, screenH);
			return true;
		}
		if (this.activeDrag != DragHandle.NONE && this.scrubRect.width() > 0) {
			double frac = (mx - this.scrubRect.x()) / Math.max(1.0, this.scrubRect.width());
			long totMs = Math.max(1L, player.totalDurationMs(this.activeMediaKey));
			if (this.activeDrag == DragHandle.TRIM_START) {
				this.trimStartFrac = SbClipTrimmer.clampTrimStart(frac, this.trimEndFrac);
				player.seekFraction(this.activeMediaKey, this.trimStartFrac);
				player.setLoopRange(this.activeMediaKey,
						Math.round(this.trimStartFrac * totMs),
						Math.round(this.trimEndFrac * totMs));
			} else if (this.activeDrag == DragHandle.TRIM_END) {
				this.trimEndFrac = SbClipTrimmer.clampTrimEnd(this.trimStartFrac, frac);
				player.seekFraction(this.activeMediaKey, this.trimEndFrac);
				player.setLoopRange(this.activeMediaKey,
						Math.round(this.trimStartFrac * totMs),
						Math.round(this.trimEndFrac * totMs));
			} else {
				if (this.trimMode) {
					frac = Math.clamp(frac, this.trimStartFrac, this.trimEndFrac);
				}
				player.seekFraction(this.activeMediaKey, frac);
			}
			return true;
		}
		return false;
	}

	public boolean mouseReleased() {
		boolean wasActive = this.dragging || this.activeDrag != DragHandle.NONE;
		this.dragging = false;
		this.activeDrag = DragHandle.NONE;
		return wasActive;
	}

	private void clampPosition(int screenW, int screenH) {
		this.winX = Math.max(6, Math.min(Math.max(6, screenW - this.winW - 6), this.winX));
		this.winY = Math.max(18, Math.min(Math.max(18, screenH - this.winH - 28), this.winY));
	}

	private static void stepEntry(AlbumSessionController controller, int delta) {
		List<ScrapbookEntryMetadata> list = controller.filteredEntries();
		if (list.size() <= 1) {
			return;
		}
		String curId = controller.selectedEntry().map(e -> e.id).orElse("");
		int idx = 0;
		for (int i = 0; i < list.size(); i++) {
			if (Objects.equals(list.get(i).id, curId)) {
				idx = i;
				break;
			}
		}
		int next = Math.floorMod(idx + delta, list.size());
		controller.selectEntry(list.get(next).id);
	}

	private static Rect fitAspect(int x, int y, int w, int h, int srcW, int srcH) {
		if (w <= 0 || h <= 0 || srcW <= 0 || srcH <= 0) {
			return new Rect(x, y, Math.max(1, w), Math.max(1, h));
		}
		double boxRatio = (double) w / h;
		double srcRatio = (double) srcW / srcH;
		int fw;
		int fh;
		if (srcRatio > boxRatio) {
			fw = w;
			fh = Math.max(1, (int) Math.round(w / srcRatio));
		} else {
			fh = h;
			fw = Math.max(1, (int) Math.round(h * srcRatio));
		}
		return new Rect(x + (w - fw) / 2, y + (h - fh) / 2, fw, fh);
	}

	private static String formatDuration(long ms) {
		long sec = Math.max(0L, ms / 1000L);
		return String.format("%d:%02d", sec / 60L, sec % 60L);
	}
}
