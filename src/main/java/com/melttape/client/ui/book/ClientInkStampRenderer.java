package com.melttape.client.ui.book;

import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.compat.McCompat.TexId;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.InkStampCatalog;
import com.melttape.core.scrapbook.InkStampCatalog.IconCell;
import com.melttape.core.scrapbook.InkStampCatalog.StampKind;
import com.melttape.core.scrapbook.PaperStyle;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * Renders contextual postmarks (day, time, weather, biome) and manual ink seal stamps
 * on scrapbook pages using pixel-art icons from {@code weather_icons.png}.
 */
public final class ClientInkStampRenderer {
	public static final TexId TEX_WEATHER_ICONS =
			McCompat.texId("journal_included", "textures/gui/weather_icons.png");
	public static final TexId TEX_POSTMARK_FRAME =
			McCompat.texId("journal_included", "textures/gui/postmark_frame.png");

	private ClientInkStampRenderer() {
	}

	public static void drawWeatherIcon(GuiDraw graphics, IconCell cell, int x, int y, int size) {
		if (graphics == null || cell == null || size <= 0) {
			return;
		}
		graphics.blitRegion(
				TEX_WEATHER_ICONS,
				x,
				y,
				size,
				size,
				cell.col() * 16.0f,
				cell.row() * 16.0f,
				16,
				16,
				128,
				128);
	}

	public static void renderStampWidget(
			GuiDraw graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			PaperStyle paper) {
		if (graphics == null || font == null || box == null || widget == null) {
			return;
		}
		Map<String, String> props = widget.properties != null ? widget.properties : Map.of();
		StampKind kind = StampKind.fromId(props.get("stampKind"));
		int baseInk = InkStampCatalog.parseInkColor(props.get("inkColor"), InkStampCatalog.DEFAULT_INK_COLOR);
		int ink = adjustInkForPaper(baseInk, paper);

		if (kind == StampKind.SEAL) {
			renderSealStamp(graphics, font, box, props, ink, paper);
		} else {
			renderPostmarkStamp(graphics, font, box, kind, props, ink, paper);
		}
	}

	private static void renderSealStamp(
			GuiDraw graphics,
			Font font,
			Rect box,
			Map<String, String> props,
			int ink,
			PaperStyle paper) {
		int x = box.x();
		int y = box.y();
		int w = Math.max(24, box.width());
		int h = Math.max(18, box.height());

		// Ink wash fill + double border with notched corners
		boolean darkPaper = paper != null && !paper.isLight();
		graphics.fill(x, y, x + w, y + h, SlateTheme.withAlpha(ink, darkPaper ? 0x2A : 0x18));
		graphics.outline(x, y, w, h, SlateTheme.withAlpha(ink, 0xDD));
		if (w >= 14 && h >= 12) {
			graphics.outline(x + 2, y + 2, w - 4, h - 4, SlateTheme.withAlpha(ink, 0x77));
		}

		String text = props.getOrDefault("text", "STAMP").trim();
		if (text.isEmpty()) {
			text = "STAMP";
		}
		String upper = text.toUpperCase(Locale.ROOT);
		String subtitle = props.getOrDefault("subtitle", "").trim();

		int innerW = Math.max(12, w - 10);
		String shown = SlateTheme.ellipsize(font, upper, innerW);
		if (!subtitle.isEmpty() && h >= 28) {
			int ty = y + Math.max(4, (h - 20) / 2);
			SlateTheme.drawPaperText(graphics, font, shown, x + (w - font.width(shown)) / 2, ty, ink, paper);
			String subShown = SlateTheme.ellipsize(font, subtitle.toUpperCase(Locale.ROOT), innerW);
			SlateTheme.drawPaperText(
					graphics, font, subShown, x + (w - font.width(subShown)) / 2, ty + 11, SlateTheme.withAlpha(ink, 0xBB), paper);
		} else {
			int ty = y + (h - 8) / 2;
			SlateTheme.drawPaperText(graphics, font, shown, x + (w - font.width(shown)) / 2, ty, ink, paper);
		}
	}

	private static void renderPostmarkStamp(
			GuiDraw graphics,
			Font font,
			Rect box,
			StampKind kind,
			Map<String, String> props,
			int ink,
			PaperStyle paper) {
		int x = box.x();
		int y = box.y();
		int w = Math.max(48, box.width());
		int h = Math.max(24, box.height());

		graphics.blit(TEX_POSTMARK_FRAME, x, y, w, h);

		long day = parseLongOr(props.get("day"), 1L);
		long timeTicks = parseLongOr(props.get("timeTicks"), 6000L);
		String weatherId = props.getOrDefault("weather", "clear_day");
		int moon = (int) parseLongOr(props.get("moon"), 0L);
		String biome = InkStampCatalog.formatBiomeShort(props.getOrDefault("biome", ""));

		int iconSize = h >= 32 ? 16 : 12;
		int padX = Math.max(8, w / 14);
		int iconX = x + padX;
		int iconY = y + (h - iconSize) / 2;
		IconCell cell = kind == StampKind.DAY
				? InkStampCatalog.CALENDAR_CELL
				: InkStampCatalog.weatherIconCell(weatherId, moon);
		drawWeatherIcon(graphics, cell, iconX, iconY, iconSize);

		int textX = iconX + iconSize + 5;
		int textW = Math.max(14, x + w - textX - padX);

		String line1;
		String line2;
		String line3 = "";
		if (kind == StampKind.DAY) {
			line1 = Component.translatable("melt_tape.stamp.day_fmt", day).getString();
			line2 = Component.translatable(InkStampCatalog.timeOfDayTranslationKey(timeTicks)).getString()
					+ " · " + InkStampCatalog.formatGameClock(timeTicks);
		} else if (kind == StampKind.WEATHER) {
			line1 = Component.translatable(InkStampCatalog.weatherTranslationKey(weatherId)).getString();
			line2 = Component.translatable(InkStampCatalog.timeOfDayTranslationKey(timeTicks)).getString()
					+ " · " + InkStampCatalog.formatGameClock(timeTicks);
		} else {
			line1 = Component.translatable("melt_tape.stamp.day_fmt", day).getString()
					+ " · " + InkStampCatalog.formatGameClock(timeTicks);
			line2 = Component.translatable(InkStampCatalog.weatherTranslationKey(weatherId)).getString();
			line3 = biome;
		}

		boolean hasLine3 = !line3.isEmpty() && h >= 42;
		int totalTextH = hasLine3 ? 28 : 18;
		int ty = y + Math.max(5, (h - totalTextH) / 2);

		int primaryCol = 0xFF3E2718;
		int secondaryCol = 0xFF6B4C32;
		int mutedCol = 0xFF8C6B4B;
		SlateTheme.drawPaperText(graphics, font, SlateTheme.ellipsize(font, line1, textW), textX, ty, primaryCol, PaperStyle.PARCHMENT);
		SlateTheme.drawPaperText(
				graphics,
				font,
				SlateTheme.ellipsize(font, line2, textW),
				textX,
				ty + 10,
				secondaryCol,
				PaperStyle.PARCHMENT);
		if (hasLine3) {
			SlateTheme.drawPaperText(
					graphics,
					font,
					SlateTheme.ellipsize(font, line3, textW),
					textX,
					ty + 20,
					mutedCol,
					PaperStyle.PARCHMENT);
		}
	}

	private static int adjustInkForPaper(int rgb, PaperStyle paper) {
		int opaque = rgb | 0xFF000000;
		if (paper == null || paper.isLight()) {
			return opaque;
		}
		int r = Math.min(255, ((opaque >> 16) & 0xFF) + 95);
		int g = Math.min(255, ((opaque >> 8) & 0xFF) + 95);
		int b = Math.min(255, (opaque & 0xFF) + 95);
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	private static long parseLongOr(String raw, long fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		try {
			return Long.parseLong(raw.trim());
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}
}
