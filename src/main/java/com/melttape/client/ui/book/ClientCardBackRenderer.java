package com.melttape.client.ui.book;

import com.melttape.MeltTapeClientMod;
import com.melttape.api.CardBackSectionProvider;
import com.melttape.api.CardBackSectionProvider.SectionRow;
import com.melttape.api.MeltTapeAddonRegistry;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.capture.ChatQuoteBuffer;
import com.melttape.core.capture.ChatQuoteBuffer.ChatLine;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.InkStampCatalog;
import com.melttape.core.scrapbook.InkStampCatalog.IconCell;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.scrapbook.TextWrapHelper;
import com.melttape.core.scrapbook.TextWrapHelper.WrappedLine;
import com.melttape.core.storage.NearbyPlayer;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * Renders the postcard-style back of a flipped {@code photo} or {@code clip} card,
 * including capture metadata, nearby SMP players, an editable note area, and
 * addon-contributed {@link CardBackSectionProvider} sections.
 */
public final class ClientCardBackRenderer {
	private static final DateTimeFormatter DATE_FMT =
			DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());

	public record BackRenderResult(Rect flipBtnRect, Rect noteRect, Rect nearbyRowRect) {
	}

	public BackRenderResult renderCardBack(
			GuiDraw graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			ScrapbookEntryMetadata entry,
			PaperStyle paper,
			boolean rotated,
			boolean editMode,
			boolean allowTooltips,
			int mouseX,
			int mouseY) {
		int bg = paper.isLight() ? 0xFFFBF7EE : 0xFF172030;
		int border = paper.borderColor();
		int accent = paper.isLight() ? 0xFF0284C7 : SlateTheme.ACCENT_CYAN;
		SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), bg, border);
		if (box.width() > 12 && box.height() > 12) {
			graphics.outline(box.x() + 2, box.y() + 2, box.width() - 4, box.height() - 4,
					SlateTheme.withAlpha(border, 0x55));
		}

		Rect flipBtn = new Rect(Math.max(box.x() + 2, box.right() - 15), box.y() + 3, 12, 11);
		double[] localMouse = WidgetHandleRenderer.screenToLocal(box, widget.rotationDeg, mouseX, mouseY);
		boolean hoverFlip = flipBtn.contains(localMouse[0], localMouse[1]);
		graphics.fill(flipBtn.x(), flipBtn.y(), flipBtn.right(), flipBtn.bottom(),
				hoverFlip ? SlateTheme.withAlpha(accent, 0x33) : SlateTheme.withAlpha(border, 0x22));
		graphics.outline(flipBtn.x(), flipBtn.y(), flipBtn.width(), flipBtn.height(),
				hoverFlip ? accent : SlateTheme.withAlpha(border, 0x77));
		BookToolbarIcons.drawFlipCard(graphics, flipBtn.x() + 2, flipBtn.y() + 2,
				hoverFlip ? accent : paper.textMuted());

		int innerX = box.x() + 6;
		int innerW = Math.max(24, box.width() - 12);
		int y = box.y() + 5;
		int maxY = box.bottom() - 5;

		Rect noteRect = new Rect(0, 0, 0, 0);
		Rect nearbyRect = new Rect(0, 0, 0, 0);

		if (!rotated && box.width() > 8 && box.height() > 8) {
			graphics.enableScissor(box.x() + 3, box.y() + 3, box.right() - 3, box.bottom() - 3);
		}
		try {
			// Title & date stamp
			String title = resolveTitle(widget, entry);
			if (!title.isEmpty() && y + 9 <= maxY) {
				String shownTitle = SlateTheme.ellipsize(font, title, Math.max(16, innerW - 16));
				SlateTheme.drawPaperText(graphics, font, shownTitle, innerX, y, paper.textPrimary(), paper);
				y += 10;
			}
			if (entry != null && entry.createdEpochMs > 0 && y + 9 <= maxY) {
				String dateStr = DATE_FMT.format(Instant.ofEpochMilli(entry.createdEpochMs));
				SlateTheme.drawPaperText(graphics, font,
						SlateTheme.ellipsize(font, dateStr, innerW), innerX, y, accent, paper);
				y += 10;
			}
			if (y + 3 <= maxY) {
				graphics.fill(innerX, y, innerX + innerW, y + 1, SlateTheme.withAlpha(border, 0x66));
				y += 4;
			}

			// Compact metadata lines
			if (entry != null) {
				String worldName = entry.world != null ? entry.world.displayName() : "";
				if (!worldName.isEmpty() && y + 9 <= maxY) {
					y = drawMetaRow(graphics, font, innerX, y, innerW,
							Component.translatable("melt_tape.card_back.world").getString(),
							worldName, paper);
				}
				if (!entry.instanceName.isEmpty() && !"Default".equals(entry.instanceName) && y + 9 <= maxY) {
					y = drawMetaRow(graphics, font, innerX, y, innerW,
							Component.translatable("melt_tape.card_back.instance").getString(),
							entry.instanceName, paper);
				}
				String biome = formatBiome(entry.biome);
				if (!biome.isEmpty() && y + 9 <= maxY) {
					y = drawMetaRow(graphics, font, innerX, y, innerW,
							Component.translatable("melt_tape.card_back.biome").getString(),
							biome, paper);
				}

				// Day & Weather context line
				if (entry.extraFields != null
						&& (entry.extraFields.containsKey("journal:day")
								|| entry.extraFields.containsKey("journal:weather"))
						&& y + 11 <= maxY) {
					long dayNum = parseLongOr(entry.extraFields.get("journal:day"), 0L);
					long ticks = parseLongOr(entry.extraFields.get("journal:time_ticks"), 6000L);
					String weatherId = entry.extraFields.getOrDefault("journal:weather", "clear_day");
					int moon = (int) parseLongOr(entry.extraFields.get("journal:moon"), 0L);
					IconCell icon = InkStampCatalog.weatherIconCell(weatherId, moon);
					ClientInkStampRenderer.drawWeatherIcon(graphics, icon, innerX, y - 1, 10);

					StringBuilder ctx = new StringBuilder();
					if (dayNum > 0L) {
						ctx.append(Component.translatable("melt_tape.stamp.day_fmt", dayNum).getString());
					}
					if (!weatherId.isBlank()) {
						if (ctx.length() > 0) {
							ctx.append(" · ");
						}
						ctx.append(Component.translatable(InkStampCatalog.weatherTranslationKey(weatherId)).getString());
					}
					if (entry.extraFields.containsKey("journal:time_ticks")) {
						ctx.append(" · ").append(InkStampCatalog.formatGameClock(ticks));
					}
					SlateTheme.drawPaperText(
							graphics,
							font,
							SlateTheme.ellipsize(font, ctx.toString(), Math.max(10, innerW - 13)),
							innerX + 13,
							y,
							paper.textMuted(),
							paper);
					y += 11;
				}

				// Last captured chat quote line
				if (entry.extraFields != null && entry.extraFields.containsKey("journal:chat") && y + 10 <= maxY) {
					List<ChatLine> chatLines = ChatQuoteBuffer.decodeLines(entry.extraFields.get("journal:chat"));
					if (!chatLines.isEmpty()) {
						ChatLine last = chatLines.get(chatLines.size() - 1);
						String quoted = "\u201C" + last.displayCompact() + "\u201D";
						SlateTheme.drawPaperText(
								graphics,
								font,
								SlateTheme.ellipsize(font, quoted, innerW),
								innerX,
								y,
								accent,
								paper);
						y += 10;
					}
				}

				// Nearby players row
				if (entry.nearbyPlayers != null && !entry.nearbyPlayers.isEmpty() && y + 13 <= maxY) {
					String nearbyLbl = Component.translatable("melt_tape.card_back.nearby").getString() + ": ";
					int lblW = Math.min(innerW / 2, font.width(nearbyLbl));
					SlateTheme.drawPaperText(graphics, font,
							SlateTheme.ellipsize(font, nearbyLbl, lblW),
							innerX, y + 1, paper.textMuted(), paper);
					int headsX = innerX + lblW + 1;
					int availHeadsW = Math.max(10, innerX + innerW - headsX);
					int maxHeads = Math.max(1, availHeadsW / 12);
					nearbyRect = PlayerAvatarRenderer.renderAvatarRow(
							graphics, font, entry.nearbyPlayers, headsX, y, 10, maxHeads, paper.textMuted());
					y += 13;
				}
			}

			// Addon sections
			MeltTapeAddonRegistry registry = MeltTapeClientMod.addonRegistry();
			if (registry != null) {
				for (CardBackSectionProvider provider : registry.cardBackProviders()) {
					if (y + 18 > maxY) {
						break;
					}
					List<SectionRow> rows = provider.buildRows(entry, widget);
					if (rows == null || rows.isEmpty()) {
						continue;
					}
					graphics.fill(innerX, y, innerX + innerW, y + 1, SlateTheme.withAlpha(border, 0x44));
					y += 3;
					String secTitle = Component.translatable(provider.titleTranslationKey()).getString();
					SlateTheme.drawPaperText(graphics, font,
							SlateTheme.ellipsize(font, secTitle, innerW), innerX, y, accent, paper);
					y += 9;
					for (SectionRow row : rows) {
						if (row == null || y + 9 > maxY) {
							break;
						}
						int valColor = row.accentColor() != 0 ? row.accentColor() : paper.textPrimary();
						String line = row.label().isEmpty() ? row.value() : row.label() + ": " + row.value();
						SlateTheme.drawPaperText(graphics, font,
								SlateTheme.ellipsize(font, line, innerW), innerX, y, valColor, paper);
						y += 9;
					}
				}
			}

			// Editable note box in remaining space
			int remainH = maxY - y;
			if (remainH >= 14) {
				noteRect = new Rect(innerX, y + 1, innerW, remainH - 1);
				boolean hoverNote = noteRect.contains(localMouse[0], localMouse[1]);
				graphics.fill(noteRect.x(), noteRect.y(), noteRect.right(), noteRect.bottom(),
						SlateTheme.withAlpha(paper.paperBg(), hoverNote ? 0xCC : 0x88));
				graphics.outline(noteRect.x(), noteRect.y(), noteRect.width(), noteRect.height(),
						hoverNote ? accent : SlateTheme.withAlpha(border, 0x55));

				String note = resolveNote(widget, entry);
				boolean isPlaceholder = note.isEmpty();
				String shown = isPlaceholder
						? Component.translatable("melt_tape.card_back.note_placeholder").getString()
						: note;
				int textCol = isPlaceholder ? paper.textMuted() : paper.textPrimary();
				List<WrappedLine> lines = TextWrapHelper.wrap(
						shown, Math.max(16, noteRect.width() - 6), font::width);
				int ly = noteRect.y() + 3;
				for (WrappedLine wl : lines) {
					if (ly + 8 > noteRect.bottom() - 2) {
						break;
					}
					SlateTheme.drawPaperText(graphics, font, wl.text(), noteRect.x() + 3, ly, textCol, paper);
					ly += 9;
				}
			}
		} finally {
			if (!rotated && box.width() > 8 && box.height() > 8) {
				graphics.disableScissor();
			}
		}

		if (allowTooltips && entry != null && entry.nearbyPlayers != null && !entry.nearbyPlayers.isEmpty()
				&& nearbyRect.contains(localMouse[0], localMouse[1])) {
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < entry.nearbyPlayers.size(); i++) {
				if (i > 0) {
					sb.append(", ");
				}
				sb.append(entry.nearbyPlayers.get(i).name());
			}
			graphics.tooltip(font, Component.literal(sb.toString()), mouseX, mouseY);
		}
		return new BackRenderResult(flipBtn, noteRect, nearbyRect);
	}

	private static int drawMetaRow(
			GuiDraw graphics, Font font, int x, int y, int maxW, String label, String value, PaperStyle paper) {
		String prefix = label + ": ";
		int pw = font.width(prefix);
		SlateTheme.drawPaperText(graphics, font, prefix, x, y, paper.textMuted(), paper);
		String shownVal = SlateTheme.ellipsize(font, value, Math.max(12, maxW - pw));
		SlateTheme.drawPaperText(graphics, font, shownVal, x + pw, y, paper.textPrimary(), paper);
		return y + 9;
	}

	private static String resolveTitle(CanvasWidget widget, ScrapbookEntryMetadata entry) {
		String cap = widget.properties.getOrDefault("caption", "").trim();
		if (!cap.isEmpty()) {
			return cap;
		}
		return entry != null && entry.title != null ? entry.title.trim() : "";
	}

	private static String resolveNote(CanvasWidget widget, ScrapbookEntryMetadata entry) {
		String backNote = widget.properties.getOrDefault("backNote", "").trim();
		if (!backNote.isEmpty()) {
			return backNote;
		}
		return entry != null && entry.caption != null ? entry.caption.trim() : "";
	}

	private static String formatBiome(String raw) {
		if (raw == null || raw.isBlank()) {
			return "";
		}
		int colon = raw.indexOf(':');
		String path = colon >= 0 ? raw.substring(colon + 1) : raw;
		String[] parts = path.replace('_', ' ').trim().split("\\s+");
		StringBuilder sb = new StringBuilder();
		for (String part : parts) {
			if (part.isEmpty()) {
				continue;
			}
			if (!sb.isEmpty()) {
				sb.append(' ');
			}
			sb.append(Character.toUpperCase(part.charAt(0)));
			if (part.length() > 1) {
				sb.append(part.substring(1));
			}
		}
		return sb.toString();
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
