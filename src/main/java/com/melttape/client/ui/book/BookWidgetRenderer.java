package com.melttape.client.ui.book;

import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.compat.McCompat.TexId;
import com.melttape.client.ui.book.BookHitRegions.CaptionHit;
import com.melttape.client.ui.book.BookHitRegions.CardBackNoteHit;
import com.melttape.client.ui.book.BookHitRegions.CardFlipHit;
import com.melttape.client.ui.book.BookHitRegions.ClipControlHit;
import com.melttape.client.ui.book.BookHitRegions.CompareSliderHit;
import com.melttape.client.ui.book.BookHitRegions.MediaZoomHit;
import com.melttape.client.ui.media.ClientStickerPackCatalog;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BeforeAfterSlider;
import com.melttape.core.scrapbook.BeforeAfterSlider.SplitRegions;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.CardFlipAnimator;
import com.melttape.core.scrapbook.MediaZoomCrop;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.scrapbook.TextWrapHelper;
import com.melttape.core.scrapbook.TextWrapHelper.WrappedLine;
import com.melttape.core.storage.CustomAssetCatalog;
import com.melttape.core.storage.EmbeddedAssetPool;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.gui.Font;

/**
 * Renders all canvas widget types on a journal page (photos, clips, before/after sliders,
 * card-flip backs, item chips, pip notes, stickers, ink stamps, chat quotes, and text notes)
 * and collects interactive hit regions for {@link com.melttape.client.ui.panels.BookCanvasPanel}.
 */
public final class BookWidgetRenderer {
	public record HitCollector(
			List<ClipControlHit> clipControls,
			List<CaptionHit> captions,
			List<CardFlipHit> cardFlips,
			List<CardBackNoteHit> cardBackNotes,
			List<MediaZoomHit> mediaZooms,
			List<CompareSliderHit> compareSliders) {}

	private BookWidgetRenderer() {}

	public static void renderWidget(
			GuiDraw graphics,
			Font font,
			Rect box,
			int pageIndex,
			CanvasWidget widget,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			ScrapbookEntryMetadata entry,
			PaperStyle paper,
			boolean editMode,
			boolean allowTooltips,
			int mouseX,
			int mouseY,
			CardFlipAnimator cardFlipAnimator,
			ClientCardBackRenderer cardBackRenderer,
			ClientPipNoteRenderer pipNoteRenderer,
			ClientStickerPackCatalog stickerCatalog,
			HitCollector hits) {
		boolean rotated = Math.abs(widget.rotationDeg) > 0.01f;
		if (rotated) {
			float cx = box.x() + box.width() / 2.0f;
			float cy = box.y() + box.height() / 2.0f;
			graphics.pushPose();
			graphics.rotateAbout((float) Math.toRadians(widget.rotationDeg), cx, cy);
		}
		try {
			boolean imageSticker = "sticker".equals(widget.typeId)
					&& (!widget.properties.getOrDefault("assetId", "").isBlank()
						|| !widget.properties.getOrDefault("embeddedHash", "").isBlank());
			boolean iconOnlyItem = "item_chip".equals(widget.typeId)
					&& ClientItemBadgeRenderer.isIconOnly(widget);
			if (!imageSticker && !iconOnlyItem) {
				boolean collapsedPip = "pip_note".equals(widget.typeId)
						&& widget.properties != null
						&& "true".equalsIgnoreCase(widget.properties.get("collapsed"));
				int shadowH = collapsedPip ? 16 : box.height();
				graphics.fill(box.x() + 2, box.y() + 2, box.right() + 2, box.y() + shadowH + 2, 0x2E000000);
				graphics.fill(box.x() + 3, box.y() + 3, box.right() + 3, box.y() + shadowH + 3, 0x16000000);
			}

			switch (widget.typeId) {
				case "photo", "clip" -> {
					float flipScaleX = cardFlipAnimator.horizontalScale(widget.id);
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
						if (cardFlipAnimator.isShowingBack(widget.id)) {
							ScrapbookEntryMetadata widgetEntry = findWidgetEntry(controller, widget, entry);
							ClientCardBackRenderer.BackRenderResult backRes = cardBackRenderer.renderCardBack(
									graphics, font, box, widget, widgetEntry, paper, rotated || flipping,
									editMode, allowTooltips, mouseX, mouseY);
							if (backRes.flipBtnRect().width() > 0) {
								hits.cardFlips().add(new CardFlipHit(backRes.flipBtnRect(), box, widget.rotationDeg, widget.id));
							}
							if (backRes.noteRect().width() > 0) {
								String existingNote = widget.properties.getOrDefault("backNote",
										widgetEntry != null && widgetEntry.caption != null ? widgetEntry.caption : "");
								hits.cardBackNotes().add(new CardBackNoteHit(
										backRes.noteRect(), box, widget.rotationDeg, pageIndex, widget, existingNote));
							}
						} else {
							renderMediaWidget(graphics, font, box, pageIndex, widget, controller, player, entry, paper, editMode, hits);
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
									BookToolbarIcons.drawFlipCard(graphics, flipBtn.x() + 2, flipBtn.y() + 2,
											btnHover ? accent : 0xFFE2E8F0);
								}
								hits.cardFlips().add(new CardFlipHit(flipBtn, box, widget.rotationDeg, widget.id));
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
						player, editMode, allowTooltips, mouseX, mouseY);
				case "pip_note" -> pipNoteRenderer.render(
						graphics, font, pageIndex, box, widget, paper, editMode, mouseX, mouseY);
				case "sticker" -> renderStickerWidget(graphics, font, box, widget, controller, player, stickerCatalog);
				case "stamp" -> ClientInkStampRenderer.renderStampWidget(graphics, font, box, widget, paper);
				case "chat_quote" -> ClientChatQuoteRenderer.renderChatQuoteWidget(graphics, font, box, widget, paper);
				default -> renderTextWidget(graphics, font, box, widget, paper);
			}
		} finally {
			if (rotated) {
				graphics.popPose();
			}
		}
	}

	public static void renderMediaWidget(
			GuiDraw graphics,
			Font font,
			Rect box,
			int pageIndex,
			CanvasWidget widget,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			ScrapbookEntryMetadata entry,
			PaperStyle paper,
			boolean editMode,
			HitCollector hits) {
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
			Rect fit = BookHitRegions.fitAspect(imgX, imgY, imgW, imgH, srcW, srcH);
			TexId afterTex = null;
			if ("photo".equals(widget.typeId) && BeforeAfterSlider.hasCompare(widget.properties)) {
				String cmpId = BeforeAfterSlider.compareEntryId(widget.properties);
				ScrapbookEntryMetadata afterEntry = controller.allEntries().stream()
						.filter(e -> Objects.equals(e.id, cmpId))
						.findFirst()
						.orElse(null);
				if (afterEntry != null) {
					CanvasWidget afterWidget = new CanvasWidget(
							widget.id + "_cmp", "photo", 0.0, 0.0, 1.0, 1.0, 0.0f, 1, "clean",
							Map.of("entryId", afterEntry.id, "media", BeforeAfterSlider.compareMedia(widget.properties)));
					afterTex = player.textureIdFor(controller.library(), contextKey, afterEntry, afterWidget);
				}
			}
			if (afterTex != null && !crop.isZoomed() && fit.width() >= 12) {
				SplitRegions reg = BeforeAfterSlider.computeRegions(fit, BeforeAfterSlider.split(widget.properties));
				graphics.blitRegion(texId, fit.x(), fit.y(), reg.leftW(), fit.height(),
						reg.leftRegionU(), 0, reg.leftRegionW(), reg.texScale(), reg.texScale(), reg.texScale());
				graphics.blitRegion(afterTex, reg.rightX(), fit.y(), reg.rightW(), fit.height(),
						reg.rightRegionU(), 0, reg.rightRegionW(), reg.texScale(), reg.texScale(), reg.texScale());
				graphics.fill(reg.splitPx() - 1, fit.y(), reg.splitPx() + 2, fit.bottom(), 0xCC0F172A);
				graphics.fill(reg.splitPx(), fit.y(), reg.splitPx() + 1, fit.bottom(), 0xFFFFFFFF);
				int hy = fit.y() + fit.height() / 2 - 6;
				graphics.fill(reg.splitPx() - 5, hy, reg.splitPx() + 6, hy + 12, 0xEE0F172A);
				graphics.outline(reg.splitPx() - 5, hy, 11, 12, SlateTheme.ACCENT_CYAN);
				SlateTheme.drawCenteredText(graphics, font, "↔", reg.splitPx(), hy + 2, 0xFFFFFFFF);
				hits.compareSliders().add(new CompareSliderHit(fit, box, widget.rotationDeg, pageIndex, widget.id));
			} else if (crop.isZoomed()) {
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
		hits.mediaZooms().add(new MediaZoomHit(
				new Rect(imgX, imgY, imgW, imgH), box, resetBadgeRect, widget.rotationDeg, pageIndex, widget.id));

		boolean hasEmbeddedImage = !widget.properties.getOrDefault("embeddedHash", "").isBlank();
		boolean isClip = !hasEmbeddedImage && ("clip".equals(widget.typeId)
				|| (widget.properties.getOrDefault("entryId", "").isEmpty() && entry != null && entry.kind == EntryKind.CLIP && !widget.properties.getOrDefault("media", "").endsWith(".png")));
		if (isClip) {
			drawClipFilmstripOverlay(graphics, font, imgX, imgY, imgW, imgH, box, widget.rotationDeg, player, mediaKey, hits);
		}

		if ("polaroid".equals(frame)) {
			int tapeW = Math.min(30, box.width() / 3);
			drawWashiTape(graphics, box.x() + box.width() / 2 - tapeW / 2, box.y() - 3, tapeW, 6, 0xCCF59E0B);
			if (box.height() > 28) {
				String rawCap = resolveMediaCaption(widget, entry);
				String shown = rawCap.isEmpty() && editMode ? "..." : rawCap;
				if (!shown.isEmpty()) {
					String cap = SlateTheme.ellipsize(font, shown, box.width() - 10);
					SlateTheme.drawPaperText(graphics, font, cap, box.x() + 5, box.bottom() - 10, paper.textMuted(), paper);
				}
				hits.captions().add(new CaptionHit(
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

	public static ScrapbookEntryMetadata findWidgetEntry(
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

	public static String resolveMediaCaption(CanvasWidget widget, ScrapbookEntryMetadata entry) {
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

	private static void drawClipFilmstripOverlay(
			GuiDraw graphics,
			Font font,
			int imgX,
			int imgY,
			int imgW,
			int imgH,
			Rect box,
			float rotationDeg,
			SbClipTexturePlayer player,
			String mediaKey,
			HitCollector hits) {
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
			hits.clipControls().add(new ClipControlHit(playRect, scrubRect, box, rotationDeg, mediaKey));
		}
	}

	private static String formatClipTime(long durationMs) {
		long totalSec = Math.max(0L, durationMs / 1000L);
		return (totalSec / 60L) + ":" + String.format("%02d", totalSec % 60L);
	}

	private static void renderStickerWidget(
			GuiDraw graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			ClientStickerPackCatalog stickerCatalog) {
		String assetId = widget.properties.getOrDefault("assetId", "");
		String embeddedHash = widget.properties.getOrDefault("embeddedHash", "");
		if (!assetId.isBlank() || !embeddedHash.isBlank()) {
			TexId stickerTex = null;
			if (!embeddedHash.isBlank()) {
				Optional<Path> resolved = controller.library().embeddedPool().resolveOrHeal(
						embeddedHash,
						() -> stickerCatalog.readAssetBytes(controller.library().rootDir(), assetId),
						EmbeddedAssetPool.MAX_STICKER_DIM);
				if (resolved.isPresent()) {
					stickerTex = player.customAssetTextureId(resolved.get());
				}
			}
			if (stickerTex == null && !assetId.isBlank()) {
				stickerTex = stickerCatalog.resolveTextureByAssetId(
						controller.library().rootDir(), assetId, player);
			}
			if (stickerTex != null) {
				if (assetId.startsWith("res:melt_tape:")) {
					Rect sq = BookHitRegions.fitAspect(box.x(), box.y(), box.width(), box.height(), 1, 1);
					graphics.blit(stickerTex, sq.x(), sq.y(), sq.width(), sq.height());
				} else {
					graphics.blit(stickerTex, box.x(), box.y(), box.width(), box.height());
				}
				return;
			}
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
		StickerPickerOverlay.drawRoundedSticker(graphics, box.x(), box.y(), box.width(), box.height(), stampBg, stampBorder, false);
		String text = widget.properties.getOrDefault("text", "★ GG!");
		String ellipsized = SlateTheme.ellipsize(font, text, box.width() - 10);
		graphics.text(font,
				ellipsized,
				box.x() + (box.width() - font.width(ellipsized)) / 2,
				box.y() + (box.height() - font.lineHeight) / 2,
				0xFFFEF3C7, true);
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

	private static void renderTextWidget(GuiDraw graphics, Font font, Rect box, CanvasWidget widget, PaperStyle paper) {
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
}
