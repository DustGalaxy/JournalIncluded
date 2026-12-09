package com.melttape.client.ui.book;

import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.media.PageMusicPlayer;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.StoryPlaybackState;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * Floating bottom-center presentation controls for Story Playback mode:
 * auto-advances spreads, plays embedded clips sequentially in reading order, and starts attached book music.
 */
public final class StoryPlaybackOverlay {
	private record SpreadClip(String mediaKey, long durationMs) {}

	private final StoryPlaybackState state = new StoryPlaybackState();
	private List<SpreadClip> spreadClips = List.of();
	private int activeClipIdx = -1;

	private Rect barRect = new Rect(0, 0, 0, 0);
	private Rect prevBtnRect = new Rect(0, 0, 0, 0);
	private Rect pauseBtnRect = new Rect(0, 0, 0, 0);
	private Rect nextBtnRect = new Rect(0, 0, 0, 0);
	private Rect speedBtnRect = new Rect(0, 0, 0, 0);
	private Rect exitBtnRect = new Rect(0, 0, 0, 0);

	public boolean isActive() {
		return this.state.isActive();
	}

	public void start(
			AlbumSessionController controller,
			SbClipTexturePlayer clipPlayer,
			PageMusicPlayer musicPlayer) {
		if (controller == null || controller.activeBook() == null) {
			return;
		}
		resetSpreadClips(controller, clipPlayer);
		this.state.start(StoryPlaybackState.totalSequentialClipDurationMs(clipDurations()));
		String trackId = controller.activeMusicTrackId();
		if (musicPlayer != null && trackId != null && !trackId.isBlank()
				&& !Objects.equals(musicPlayer.activeTrackId(), trackId)) {
			musicPlayer.playTrack(trackId);
		}
		syncSequentialClips(clipPlayer);
		JournalSounds.playClick();
	}

	public void stop(SbClipTexturePlayer clipPlayer, PageMusicPlayer musicPlayer) {
		if (!this.state.isActive()) {
			return;
		}
		this.state.stop();
		this.spreadClips = List.of();
		this.activeClipIdx = -1;
		if (clipPlayer != null) {
			clipPlayer.pauseAll();
		}
		JournalSounds.playClick();
	}

	public void tick(
			long deltaMs,
			AlbumSessionController controller,
			SbClipTexturePlayer clipPlayer,
			PageMusicPlayer musicPlayer,
			PageFlipAnimator flipAnimator) {
		if (!this.state.isActive() || controller == null || controller.activeBook() == null) {
			return;
		}
		if (this.state.tick(deltaMs)) {
			stepSpread(1, controller, clipPlayer, flipAnimator);
			return;
		}
		if (!this.state.isPaused()) {
			syncSequentialClips(clipPlayer);
		}
	}

	public void render(
			GuiDraw graphics,
			Font font,
			int screenW,
			int screenH,
			AlbumSessionController controller,
			int mouseX,
			int mouseY) {
		if (!this.state.isActive() || controller == null || controller.activeBook() == null) {
			return;
		}
		int spreadCount = Math.max(1, controller.activeBook().spreadCount());
		int curSpread = Math.clamp(controller.spreadIndex(), 0, spreadCount - 1) + 1;
		String countStr = curSpread + " / " + spreadCount;
		String speedStr = this.state.speedLabel();

		int countW = font.width(countStr) + 8;
		int speedW = Math.max(28, font.width(speedStr) + 10);
		int pillW = 18 + 2 + 18 + 2 + 18 + 6 + speedW + 4 + countW + 4 + 18 + 12;
		int pillH = 24;
		int px = (screenW - pillW) / 2;
		int py = screenH - pillH - 12;
		this.barRect = new Rect(px, py, pillW, pillH);

		graphics.fill(px + 2, py + 2, px + pillW + 2, py + pillH + 2, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, px, py, pillW, pillH, 0xE60F172A, SlateTheme.ACCENT_CYAN);

		// Top 2px spread progress bar
		int progW = (int) Math.round((pillW - 2) * this.state.progress());
		if (progW > 0) {
			graphics.fill(px + 1, py + 1, px + 1 + progW, py + 3, SlateTheme.ACCENT_CYAN);
		}

		int bx = px + 6;
		int by = py + 5;
		this.prevBtnRect = new Rect(bx, by, 18, 15);
		bx += 20;
		this.pauseBtnRect = new Rect(bx, by, 18, 15);
		bx += 20;
		this.nextBtnRect = new Rect(bx, by, 18, 15);
		bx += 24;
		this.speedBtnRect = new Rect(bx, by, speedW, 15);
		bx += speedW + 4;
		Rect countRect = new Rect(bx, by, countW, 15);
		bx += countW + 4;
		this.exitBtnRect = new Rect(bx, by, 18, 15);

		drawControlButton(graphics, font, this.prevBtnRect, "‹", mouseX, mouseY, false);
		drawControlButton(graphics, font, this.pauseBtnRect,
				this.state.isPaused() ? "▶" : "❚❚", mouseX, mouseY, this.state.isPaused());
		drawControlButton(graphics, font, this.nextBtnRect, "›", mouseX, mouseY, false);
		drawControlButton(graphics, font, this.speedBtnRect, speedStr, mouseX, mouseY, false);
		SlateTheme.drawCenteredText(graphics, font, countStr,
				countRect.x() + countRect.width() / 2, by + 3, SlateTheme.TEXT_SECONDARY);
		drawControlButton(graphics, font, this.exitBtnRect, "✕", mouseX, mouseY, false);

		if (this.pauseBtnRect.contains(mouseX, mouseY)) {
			graphics.tooltip(font, Component.translatable(
					this.state.isPaused() ? "melt_tape.playback.resume" : "melt_tape.playback.pause"), mouseX, mouseY);
		} else if (this.speedBtnRect.contains(mouseX, mouseY)) {
			graphics.tooltip(font, Component.translatable("melt_tape.playback.speed"), mouseX, mouseY);
		} else if (this.exitBtnRect.contains(mouseX, mouseY)) {
			graphics.tooltip(font, Component.translatable("melt_tape.playback.exit"), mouseX, mouseY);
		}
	}

	public boolean mouseClicked(
			double mx,
			double my,
			int button,
			AlbumSessionController controller,
			SbClipTexturePlayer clipPlayer,
			PageMusicPlayer musicPlayer,
			PageFlipAnimator flipAnimator) {
		if (!this.state.isActive()) {
			return false;
		}
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		if (this.prevBtnRect.contains(mx, my)) {
			stepSpread(-1, controller, clipPlayer, flipAnimator);
			return true;
		}
		if (this.pauseBtnRect.contains(mx, my)) {
			this.state.togglePause();
			if (clipPlayer != null) {
				if (this.state.isPaused()) {
					clipPlayer.pauseAll();
				} else {
					syncSequentialClips(clipPlayer);
				}
			}
			JournalSounds.playClick();
			return true;
		}
		if (this.nextBtnRect.contains(mx, my)) {
			stepSpread(1, controller, clipPlayer, flipAnimator);
			return true;
		}
		if (this.speedBtnRect.contains(mx, my)) {
			this.state.cycleSpeed(StoryPlaybackState.totalSequentialClipDurationMs(clipDurations()));
			JournalSounds.playClick();
			return true;
		}
		if (this.exitBtnRect.contains(mx, my)) {
			stop(clipPlayer, musicPlayer);
			return true;
		}
		return this.barRect.contains(mx, my) || true;
	}

	public boolean keyPressed(
			int key,
			AlbumSessionController controller,
			SbClipTexturePlayer clipPlayer,
			PageMusicPlayer musicPlayer,
			PageFlipAnimator flipAnimator) {
		if (!this.state.isActive()) {
			return false;
		}
		if (key == InputConstants.KEY_ESCAPE) {
			stop(clipPlayer, musicPlayer);
			return true;
		}
		if (key == InputConstants.KEY_SPACE) {
			this.state.togglePause();
			if (clipPlayer != null) {
				if (this.state.isPaused()) {
					clipPlayer.pauseAll();
				} else {
					syncSequentialClips(clipPlayer);
				}
			}
			JournalSounds.playClick();
			return true;
		}
		if (key == InputConstants.KEY_LEFT) {
			stepSpread(-1, controller, clipPlayer, flipAnimator);
			return true;
		}
		if (key == InputConstants.KEY_RIGHT) {
			stepSpread(1, controller, clipPlayer, flipAnimator);
			return true;
		}
		return true;
	}

	private void stepSpread(
			int delta,
			AlbumSessionController controller,
			SbClipTexturePlayer clipPlayer,
			PageFlipAnimator flipAnimator) {
		CanvasBook book = controller.activeBook();
		if (book == null) {
			return;
		}
		int count = Math.max(1, book.spreadCount());
		int next = Math.floorMod(controller.spreadIndex() + delta, count);
		controller.setSpreadIndex(next);
		if (flipAnimator != null && count > 1) {
			flipAnimator.trigger(delta >= 0 ? 1 : -1);
		} else if (count > 1) {
			JournalSounds.playPageTurn();
		}
		resetSpreadClips(controller, clipPlayer);
		this.state.onSpreadChanged(StoryPlaybackState.totalSequentialClipDurationMs(clipDurations()));
		syncSequentialClips(clipPlayer);
	}

	private void resetSpreadClips(
			AlbumSessionController controller,
			SbClipTexturePlayer clipPlayer) {
		if (clipPlayer != null) {
			clipPlayer.pauseAll();
		}
		this.spreadClips = collectSpreadClips(controller);
		this.activeClipIdx = -1;
		if (clipPlayer != null) {
			for (SpreadClip clip : this.spreadClips) {
				if (!clip.mediaKey().isEmpty()) {
					clipPlayer.seekFraction(clip.mediaKey(), 0.0);
				}
			}
		}
	}

	private void syncSequentialClips(SbClipTexturePlayer clipPlayer) {
		if (clipPlayer == null || this.spreadClips.isEmpty()) {
			return;
		}
		int desired = StoryPlaybackState.activeClipIndex(this.state.elapsedMs(), clipDurations());
		if (desired != this.activeClipIdx) {
			if (this.activeClipIdx >= 0 && this.activeClipIdx < this.spreadClips.size()) {
				String prevKey = this.spreadClips.get(this.activeClipIdx).mediaKey();
				if (!prevKey.isEmpty()) {
					clipPlayer.pause(prevKey);
				}
			}
			this.activeClipIdx = desired;
			if (desired >= 0 && desired < this.spreadClips.size()) {
				String nextKey = this.spreadClips.get(desired).mediaKey();
				if (!nextKey.isEmpty()) {
					clipPlayer.seekFraction(nextKey, 0.0);
					clipPlayer.play(nextKey);
				}
			}
		} else if (desired >= 0 && desired < this.spreadClips.size()) {
			String curKey = this.spreadClips.get(desired).mediaKey();
			if (!curKey.isEmpty() && !clipPlayer.isPlaying(curKey)) {
				clipPlayer.play(curKey);
			}
		}
	}

	private List<Long> clipDurations() {
		List<Long> durs = new ArrayList<>(this.spreadClips.size());
		for (SpreadClip clip : this.spreadClips) {
			durs.add(clip.durationMs());
		}
		return durs;
	}

	private static List<SpreadClip> collectSpreadClips(AlbumSessionController controller) {
		CanvasBook book = controller.activeBook();
		if (book == null) {
			return List.of();
		}
		List<SpreadClip> result = new ArrayList<>();
		int[] spreadPages = {controller.leftPageIndex(), controller.rightPageIndex()};
		for (int pIdx : spreadPages) {
			if (pIdx < 0 || pIdx >= book.pageCount()) {
				continue;
			}
			List<CanvasWidget> pageClips = new ArrayList<>();
			for (CanvasWidget w : book.page(pIdx).widgets) {
				if ("clip".equals(w.typeId)) {
					pageClips.add(w);
				}
			}
			pageClips.sort(Comparator
					.<CanvasWidget>comparingLong(w -> Math.round(w.y * 6.0))
					.thenComparingDouble(w -> w.x));
			for (CanvasWidget w : pageClips) {
				String entryId = w.properties != null ? w.properties.getOrDefault("entryId", "") : "";
				ScrapbookEntryMetadata entry = null;
				if (!entryId.isBlank()) {
					for (ScrapbookEntryMetadata e : controller.allEntries()) {
						if (Objects.equals(e.id, entryId)) {
							entry = e;
							break;
						}
					}
				}
				String key = SbClipTexturePlayer.mediaKey(entry, w);
				long dur = entry != null && entry.durationMs > 0L ? entry.durationMs : 3000L;
				result.add(new SpreadClip(key, dur));
			}
		}
		return result;
	}

	private static void drawControlButton(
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
		SlateTheme.drawCenteredText(graphics, font, label, rect.x() + rect.width() / 2, rect.y() + 3, fg);
	}
}
