package com.melttape.client.ui.book;

import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.compat.McCompat.TexId;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.LightboxViewport;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * Fullscreen media lightbox overlay supporting smooth zoom/pan, clip scrubbing,
 * frame-by-frame stepping, and carousel navigation across spread or timeline items.
 */
public final class MediaLightboxOverlay {
	public record LightboxItem(
			String title,
			String subtitle,
			boolean isClip,
			ScrapbookEntryMetadata entry,
			CanvasWidget widget) {}

	private boolean open = false;
	private List<LightboxItem> items = List.of();
	private int currentIndex = 0;
	private String activeMediaKey = "";
	private final LightboxViewport viewport = new LightboxViewport();

	private long lastNanos = 0L;
	private long openNanos = 0L;
	private boolean panning = false;
	private double lastDragX = 0.0;
	private double lastDragY = 0.0;
	private boolean scrubbing = false;

	private Rect viewportRect = new Rect(0, 0, 0, 0);
	private Rect drawMediaRect = new Rect(0, 0, 0, 0);
	private Rect closeBtnRect = new Rect(0, 0, 0, 0);
	private Rect zoomOutBtnRect = new Rect(0, 0, 0, 0);
	private Rect zoomResetBtnRect = new Rect(0, 0, 0, 0);
	private Rect zoomInBtnRect = new Rect(0, 0, 0, 0);
	private Rect prevItemRect = new Rect(0, 0, 0, 0);
	private Rect nextItemRect = new Rect(0, 0, 0, 0);
	private Rect clipBarRect = new Rect(0, 0, 0, 0);
	private Rect playBtnRect = new Rect(0, 0, 0, 0);
	private Rect prevFrameBtnRect = new Rect(0, 0, 0, 0);
	private Rect nextFrameBtnRect = new Rect(0, 0, 0, 0);
	private Rect scrubRect = new Rect(0, 0, 0, 0);

	public boolean isOpen() {
		return this.open;
	}

	public Rect zoomInBtnRect() {
		return this.zoomInBtnRect;
	}

	public void openSpread(List<LightboxItem> spreadItems, int initialIndex) {
		if (spreadItems == null || spreadItems.isEmpty()) {
			return;
		}
		this.items = List.copyOf(spreadItems);
		this.currentIndex = Math.clamp(initialIndex, 0, this.items.size() - 1);
		this.viewport.reset();
		this.activeMediaKey = "";
		this.panning = false;
		this.scrubbing = false;
		this.lastNanos = 0L;
		this.openNanos = System.nanoTime();
		this.open = true;
	}

	public void openFromMoments(List<ScrapbookEntryMetadata> entries, String selectedEntryId) {
		if (entries == null || entries.isEmpty()) {
			return;
		}
		List<LightboxItem> list = new ArrayList<>(entries.size());
		int initial = 0;
		for (int i = 0; i < entries.size(); i++) {
			ScrapbookEntryMetadata entry = entries.get(i);
			if (entry == null) {
				continue;
			}
			if (Objects.equals(entry.id, selectedEntryId)) {
				initial = list.size();
			}
			boolean isClip = entry.kind == EntryKind.CLIP;
			CanvasWidget widget = new CanvasWidget(
					"lightbox_" + entry.id,
					isClip ? "clip" : "photo",
					0.0, 0.0, 1.0, 1.0, 0.0f, 1, "clean",
					Map.of("entryId", entry.id, "media", entry.mediaFileName != null ? entry.mediaFileName : ""));
			String title = entry.title != null && !entry.title.isBlank() ? entry.title : entry.id;
			String biomeClean = entry.biome != null ? entry.biome.replace("minecraft:", "") : "";
			String subtitle = entry.world != null ? entry.world.displayName() : "";
			if (!biomeClean.isEmpty()) {
				subtitle = subtitle.isEmpty() ? biomeClean : subtitle + " · " + biomeClean;
			}
			list.add(new LightboxItem(title, subtitle, isClip, entry, widget));
		}
		openSpread(list, initial);
	}

	public void close(SbClipTexturePlayer player) {
		if (player != null && !this.activeMediaKey.isEmpty()) {
			player.pause(this.activeMediaKey);
		}
		this.open = false;
		this.panning = false;
		this.scrubbing = false;
		this.viewport.reset();
		this.activeMediaKey = "";
		this.lastNanos = 0L;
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
		if (!this.open || this.items.isEmpty()) {
			return;
		}
		long now = System.nanoTime();
		if (this.lastNanos == 0L) {
			this.lastNanos = now;
		}
		double dtSec = Math.max(0.0, Math.min(0.05, (now - this.lastNanos) / 1_000_000_000.0));
		this.lastNanos = now;

		LightboxItem item = this.items.get(Math.clamp(this.currentIndex, 0, this.items.size() - 1));

		// Fullscreen dark scrim with smooth 110ms fade-in
		double openT = Math.clamp((now - this.openNanos) / 110_000_000.0, 0.0, 1.0);
		double ease = 1.0 - Math.pow(1.0 - openT, 3.0);
		int scrimAlpha = Math.max(0, Math.min(0xE8, (int) Math.round(0xE8 * ease)));
		graphics.fill(0, 0, screenW, screenH, (scrimAlpha << 24) | 0x090D16);

		// Top translucent bar (26px)
		int topBarH = 26;
		graphics.fill(0, 0, screenW, topBarH, 0xCC0F172A);
		graphics.fill(0, topBarH, screenW, topBarH + 1, SlateTheme.BORDER_SUBTLE);

		// Right-aligned top bar buttons: -  1.0x  +   ✕
		int rx = screenW - 22;
		this.closeBtnRect = new Rect(rx, 4, 18, 18);
		rx -= 24;
		this.zoomInBtnRect = new Rect(rx, 4, 18, 18);
		rx -= 40;
		this.zoomResetBtnRect = new Rect(rx, 4, 38, 18);
		rx -= 20;
		this.zoomOutBtnRect = new Rect(rx, 4, 18, 18);

		drawTopButton(graphics, font, this.zoomOutBtnRect, "-", mouseX, mouseY, false);
		String zoomLabel = String.format("%.1f×", this.viewport.targetZoom());
		drawTopButton(graphics, font, this.zoomResetBtnRect, zoomLabel, mouseX, mouseY, this.viewport.isZoomed());
		drawTopButton(graphics, font, this.zoomInBtnRect, "+", mouseX, mouseY, false);
		drawTopButton(graphics, font, this.closeBtnRect, "✕", mouseX, mouseY, false);

		// Left-aligned index badge & title/subtitle
		int lx = 10;
		if (this.items.size() > 1) {
			String idxStr = (this.currentIndex + 1) + "/" + this.items.size();
			int badgeW = font.width(idxStr) + 10;
			SlateTheme.drawCard(graphics, lx, 5, badgeW, 16, SlateTheme.ACCENT_FILL, SlateTheme.ACCENT_CYAN);
			SlateTheme.drawCenteredText(graphics, font, idxStr, lx + badgeW / 2, 9, SlateTheme.ACCENT_CYAN);
			lx += badgeW + 8;
		}
		int titleAvail = Math.max(40, this.zoomOutBtnRect.x() - lx - 10);
		String titleStr = item.title() == null || item.title().isBlank()
				? Component.translatable("melt_tape.lightbox.fallback_title").getString()
				: item.title();
		String subStr = item.subtitle() == null ? "" : item.subtitle();
		String headerLine = subStr.isBlank() ? titleStr : titleStr + "  ·  " + subStr;
		SlateTheme.drawText(graphics, font, SlateTheme.ellipsize(font, headerLine, titleAvail),
				lx, 9, SlateTheme.TEXT_PRIMARY);

		// Center media viewport
		int bottomBarH = item.isClip() ? 28 : 18;
		int padX = this.items.size() > 1 ? 36 : 16;
		int viewX = padX;
		int viewY = topBarH + 8;
		int viewW = Math.max(64, screenW - padX * 2);
		int viewH = Math.max(64, screenH - topBarH - bottomBarH - 16);
		this.viewportRect = new Rect(viewX, viewY, viewW, viewH);

		this.activeMediaKey = item.entry() != null
				? SbClipTexturePlayer.mediaKey(item.entry(), item.widget())
				: "";
		TexId texId = item.entry() != null
				? player.textureIdFor(controller.library(), item.entry(), item.widget())
				: null;
		if (texId == null && item.entry() != null) {
			texId = player.thumbTextureIdFor(controller.library(), item.entry());
		}

		int srcW = !this.activeMediaKey.isEmpty() && player.mediaWidth(this.activeMediaKey) > 0
				? player.mediaWidth(this.activeMediaKey)
				: (item.entry() != null && item.entry().width > 0 ? item.entry().width : 16);
		int srcH = !this.activeMediaKey.isEmpty() && player.mediaHeight(this.activeMediaKey) > 0
				? player.mediaHeight(this.activeMediaKey)
				: (item.entry() != null && item.entry().height > 0 ? item.entry().height : 9);

		Rect fitted = LightboxViewport.computeFittedRect(viewX, viewY, viewW, viewH, srcW, srcH);
		this.viewport.tick(dtSec, fitted.width(), fitted.height(), viewW, viewH);
		Rect drawRect = this.viewport.computeDrawRect(viewX, viewY, viewW, viewH, srcW, srcH);
		this.drawMediaRect = drawRect;

		graphics.enableScissor(viewX, viewY, viewX + viewW, viewY + viewH);
		try {
			if (texId != null) {
				graphics.blit(texId, drawRect.x(), drawRect.y(), drawRect.width(), drawRect.height());
				graphics.outline(drawRect.x(), drawRect.y(), drawRect.width(), drawRect.height(), 0x55FFFFFF);
			} else {
				SlateTheme.drawCenteredText(graphics, font,
						Component.translatable("melt_tape.lightbox.loading").getString(),
						viewX + viewW / 2, viewY + viewH / 2 - 4, SlateTheme.TEXT_MUTED);
			}
		} finally {
			graphics.disableScissor();
		}

		// Carousel arrows when multiple items exist
		if (this.items.size() > 1) {
			int arrowY = viewY + viewH / 2 - 14;
			this.prevItemRect = new Rect(8, arrowY, 22, 28);
			this.nextItemRect = new Rect(screenW - 30, arrowY, 22, 28);
			drawArrowButton(graphics, font, this.prevItemRect, "‹", mouseX, mouseY);
			drawArrowButton(graphics, font, this.nextItemRect, "›", mouseX, mouseY);
		} else {
			this.prevItemRect = new Rect(0, 0, 0, 0);
			this.nextItemRect = new Rect(0, 0, 0, 0);
		}

		// Bottom bar: Clip controls or subtle hint
		if (item.isClip()) {
			int barY = screenH - bottomBarH;
			this.clipBarRect = new Rect(0, barY, screenW, bottomBarH);
			graphics.fill(0, barY, screenW, screenH, 0xCC0F172A);
			graphics.fill(0, barY, screenW, barY + 1, SlateTheme.BORDER_SUBTLE);

			int bx = 12;
			int by = barY + 5;
			this.playBtnRect = new Rect(bx, by, 20, 18);
			bx += 24;
			this.prevFrameBtnRect = new Rect(bx, by, 20, 18);
			bx += 22;
			this.nextFrameBtnRect = new Rect(bx, by, 20, 18);
			bx += 26;

			boolean playing = !this.activeMediaKey.isEmpty() && player.isPlaying(this.activeMediaKey);
			drawTopButton(graphics, font, this.playBtnRect, playing ? "❚❚" : "▶", mouseX, mouseY, playing);
			drawTopButton(graphics, font, this.prevFrameBtnRect, "‹|", mouseX, mouseY, false);
			drawTopButton(graphics, font, this.nextFrameBtnRect, "|›", mouseX, mouseY, false);
			if (this.prevFrameBtnRect.contains(mouseX, mouseY)) {
				graphics.tooltip(font, Component.translatable("melt_tape.lightbox.prev_frame"), mouseX, mouseY);
			} else if (this.nextFrameBtnRect.contains(mouseX, mouseY)) {
				graphics.tooltip(font, Component.translatable("melt_tape.lightbox.next_frame"), mouseX, mouseY);
			}

			long curMs = !this.activeMediaKey.isEmpty() ? player.playheadMs(this.activeMediaKey) : 0L;
			long totMs = !this.activeMediaKey.isEmpty() && player.totalDurationMs(this.activeMediaKey) > 0
					? player.totalDurationMs(this.activeMediaKey)
					: (item.entry() != null ? Math.max(1L, item.entry().durationMs) : 1L);
			int fCount = !this.activeMediaKey.isEmpty() ? player.frameCount(this.activeMediaKey) : 0;
			int fCur = fCount > 0 ? player.currentFrameIndex(this.activeMediaKey) + 1 : 0;

			String infoStr = formatDuration(curMs) + " / " + formatDuration(totMs)
					+ (fCount > 0 ? "  ·  F " + fCur + "/" + fCount : "");
			int infoW = font.width(infoStr) + 8;
			SlateTheme.drawText(graphics, font, infoStr, screenW - infoW - 8, barY + 10, SlateTheme.TEXT_SECONDARY);

			int sw = Math.max(40, (screenW - infoW - 16) - bx);
			this.scrubRect = new Rect(bx, barY + 9, sw, 10);
			graphics.fill(bx, barY + 13, bx + sw, barY + 15, 0x8864748B);
			double frac = Math.max(0.0, Math.min(1.0, (double) curMs / totMs));
			int fillW = (int) Math.round(sw * frac);
			graphics.fill(bx, barY + 13, bx + fillW, barY + 15, SlateTheme.ACCENT_CYAN);
			int knobX = Math.max(bx, Math.min(bx + sw - 3, bx + fillW - 1));
			graphics.fill(knobX, barY + 10, knobX + 3, barY + 18, 0xFFFFFFFF);
		} else {
			this.clipBarRect = new Rect(0, 0, 0, 0);
			this.playBtnRect = new Rect(0, 0, 0, 0);
			this.prevFrameBtnRect = new Rect(0, 0, 0, 0);
			this.nextFrameBtnRect = new Rect(0, 0, 0, 0);
			this.scrubRect = new Rect(0, 0, 0, 0);
			String hint = Component.translatable("melt_tape.lightbox.hint").getString();
			SlateTheme.drawCenteredText(graphics, font, SlateTheme.ellipsize(font, hint, screenW - 24),
					screenW / 2, screenH - 13, SlateTheme.TEXT_MUTED);
		}
	}

	public boolean mouseClicked(
			double mx,
			double my,
			int button,
			boolean doubleClick,
			SbClipTexturePlayer player) {
		if (!this.open) {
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
		if (this.zoomOutBtnRect.contains(mx, my)) {
			this.viewport.zoomBy(0.8, 0.0, 0.0);
			JournalSounds.playClick();
			return true;
		}
		if (this.zoomResetBtnRect.contains(mx, my)) {
			this.viewport.reset();
			JournalSounds.playClick();
			return true;
		}
		if (this.zoomInBtnRect.contains(mx, my)) {
			this.viewport.zoomBy(1.25, 0.0, 0.0);
			JournalSounds.playClick();
			return true;
		}

		if (this.items.size() > 1) {
			if (this.prevItemRect.contains(mx, my)) {
				switchItem(-1, player);
				return true;
			}
			if (this.nextItemRect.contains(mx, my)) {
				switchItem(1, player);
				return true;
			}
		}

		LightboxItem item = this.items.get(Math.clamp(this.currentIndex, 0, this.items.size() - 1));
		if (item.isClip()) {
			if (this.playBtnRect.contains(mx, my)) {
				if (!this.activeMediaKey.isEmpty()) {
					player.togglePlay(this.activeMediaKey);
					JournalSounds.playClick();
				}
				return true;
			}
			if (this.prevFrameBtnRect.contains(mx, my)) {
				if (!this.activeMediaKey.isEmpty()) {
					player.stepFrame(this.activeMediaKey, -1);
					JournalSounds.playClick();
				}
				return true;
			}
			if (this.nextFrameBtnRect.contains(mx, my)) {
				if (!this.activeMediaKey.isEmpty()) {
					player.stepFrame(this.activeMediaKey, 1);
					JournalSounds.playClick();
				}
				return true;
			}
			if (this.scrubRect.contains(mx, my)) {
				if (!this.activeMediaKey.isEmpty()) {
					double frac = (mx - this.scrubRect.x()) / Math.max(1.0, this.scrubRect.width());
					player.seekFraction(this.activeMediaKey, frac);
					this.scrubbing = true;
				}
				return true;
			}
			if (this.clipBarRect.contains(mx, my)) {
				return true;
			}
		}

		if (this.viewportRect.contains(mx, my)) {
			if (doubleClick) {
				if (this.viewport.isZoomed()) {
					this.viewport.reset();
				} else {
					double cx = this.viewportRect.x() + this.viewportRect.width() * 0.5;
					double cy = this.viewportRect.y() + this.viewportRect.height() * 0.5;
					this.viewport.zoomBy(2.5, mx - cx, my - cy);
				}
				JournalSounds.playClick();
				return true;
			}
			if (this.viewport.isZoomed()) {
				this.panning = true;
				this.lastDragX = mx;
				this.lastDragY = my;
				return true;
			}
			if (!this.drawMediaRect.contains(mx, my)) {
				close(player);
				JournalSounds.playClick();
				return true;
			}
			return true;
		}

		if (my > 26 && !this.clipBarRect.contains(mx, my)) {
			close(player);
			JournalSounds.playClick();
		}
		return true;
	}

	public boolean mouseDragged(double mx, double my, SbClipTexturePlayer player) {
		if (!this.open) {
			return false;
		}
		if (this.scrubbing && this.scrubRect.width() > 0 && !this.activeMediaKey.isEmpty()) {
			double frac = (mx - this.scrubRect.x()) / Math.max(1.0, this.scrubRect.width());
			player.seekFraction(this.activeMediaKey, frac);
			return true;
		}
		if (this.panning) {
			this.viewport.panBy(mx - this.lastDragX, my - this.lastDragY);
			this.lastDragX = mx;
			this.lastDragY = my;
			return true;
		}
		return true;
	}

	public boolean mouseReleased() {
		if (!this.open) {
			return false;
		}
		this.panning = false;
		this.scrubbing = false;
		return true;
	}

	public boolean mouseScrolled(double mx, double my, double verticalAmount) {
		if (!this.open) {
			return false;
		}
		double cx = this.viewportRect.width() > 0
				? this.viewportRect.x() + this.viewportRect.width() * 0.5
				: mx;
		double cy = this.viewportRect.height() > 0
				? this.viewportRect.y() + this.viewportRect.height() * 0.5
				: my;
		this.viewport.zoomBy(verticalAmount > 0 ? 1.25 : 0.8, mx - cx, my - cy);
		return true;
	}

	public boolean keyPressed(int key, SbClipTexturePlayer player) {
		if (!this.open) {
			return false;
		}
		if (key == InputConstants.KEY_ESCAPE) {
			close(player);
			return true;
		}
		if (key == InputConstants.KEY_LEFT && this.items.size() > 1) {
			switchItem(-1, player);
			return true;
		}
		if (key == InputConstants.KEY_RIGHT && this.items.size() > 1) {
			switchItem(1, player);
			return true;
		}
		LightboxItem item = this.items.get(Math.clamp(this.currentIndex, 0, this.items.size() - 1));
		if (item.isClip() && !this.activeMediaKey.isEmpty()) {
			if (key == InputConstants.KEY_SPACE) {
				player.togglePlay(this.activeMediaKey);
				return true;
			}
			if (key == InputConstants.KEY_COMMA) {
				player.stepFrame(this.activeMediaKey, -1);
				return true;
			}
			if (key == InputConstants.KEY_PERIOD) {
				player.stepFrame(this.activeMediaKey, 1);
				return true;
			}
		}
		if (key == InputConstants.KEY_0) {
			this.viewport.reset();
			return true;
		}
		if (key == InputConstants.KEY_EQUALS) {
			this.viewport.zoomBy(1.25, 0.0, 0.0);
			return true;
		}
		if (key == InputConstants.KEY_MINUS) {
			this.viewport.zoomBy(0.8, 0.0, 0.0);
			return true;
		}
		return true;
	}

	private void switchItem(int delta, SbClipTexturePlayer player) {
		if (this.items.size() <= 1) {
			return;
		}
		if (player != null && !this.activeMediaKey.isEmpty()) {
			player.pause(this.activeMediaKey);
		}
		this.currentIndex = Math.floorMod(this.currentIndex + delta, this.items.size());
		this.viewport.reset();
		this.activeMediaKey = "";
		this.panning = false;
		this.scrubbing = false;
		JournalSounds.playPageTurn();
	}

	private static void drawTopButton(
			GuiDraw graphics,
			Font font,
			Rect rect,
			String label,
			int mouseX,
			int mouseY,
			boolean active) {
		boolean hover = rect.contains(mouseX, mouseY);
		int bg = active ? SlateTheme.ACCENT_FILL
				: (hover ? SlateTheme.SURFACE_HOVER : SlateTheme.INPUT_BG);
		int border = active || hover ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE;
		int fg = active || hover ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY;
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(), bg, border);
		SlateTheme.drawCenteredText(graphics, font, label, rect.x() + rect.width() / 2, rect.y() + 5, fg);
	}

	private static void drawArrowButton(
			GuiDraw graphics,
			Font font,
			Rect rect,
			String label,
			int mouseX,
			int mouseY) {
		boolean hover = rect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(),
				hover ? SlateTheme.ACCENT_FILL_HOVER : 0xAA0F172A,
				hover ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font, label, rect.x() + rect.width() / 2, rect.y() + 10,
				hover ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY);
	}

	private static String formatDuration(long ms) {
		long sec = Math.max(0L, ms / 1000L);
		return String.format("%d:%02d", sec / 60L, sec % 60L);
	}
}
