package com.melttape.client.ui.slate;

import com.melttape.config.UiTheme;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator;
import com.melttape.core.scrapbook.PaperStyle;
import java.util.Objects;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Active UI theme tokens, book rendering helpers, and text-shadow-aware drawing utilities.
 */
public final class SlateTheme {
	private static UiTheme currentTheme = UiTheme.DARK_SLATE;

	public static int PANEL_BG = UiTheme.DARK_SLATE.panelBg();
	public static int SURFACE_BG = UiTheme.DARK_SLATE.surfaceBg();
	public static int SURFACE_HOVER = UiTheme.DARK_SLATE.surfaceHover();
	public static int SURFACE_ACTIVE = UiTheme.DARK_SLATE.surfaceActive();
	public static int INPUT_BG = UiTheme.DARK_SLATE.inputBg();
	public static int HEADER_BG = UiTheme.DARK_SLATE.headerBg();

	public static int BORDER_SUBTLE = UiTheme.DARK_SLATE.borderSubtle();
	public static int BORDER_HOVER = UiTheme.DARK_SLATE.borderHover();
	public static int ACCENT_CYAN = UiTheme.DARK_SLATE.accentPrimary();
	public static int ACCENT_BLUE = UiTheme.DARK_SLATE.accentSecondary();
	public static int ACCENT_FILL = UiTheme.DARK_SLATE.accentFill();
	public static int ACCENT_FILL_HOVER = UiTheme.DARK_SLATE.accentFillHover();

	public static int SUCCESS = UiTheme.DARK_SLATE.success();
	public static int WARNING = UiTheme.DARK_SLATE.warning();
	public static int DANGER = UiTheme.DARK_SLATE.danger();

	public static int TEXT_PRIMARY = UiTheme.DARK_SLATE.textPrimary();
	public static int TEXT_SECONDARY = UiTheme.DARK_SLATE.textSecondary();
	public static int TEXT_MUTED = UiTheme.DARK_SLATE.textMuted();
	public static int TEXT_DISABLED = UiTheme.DARK_SLATE.textDisabled();
	public static int TEXT_ON_ACCENT = UiTheme.DARK_SLATE.textOnAccent();
	public static int DROPDOWN_SHADOW = UiTheme.DARK_SLATE.dropdownShadow();
	public static boolean TEXT_SHADOW = !UiTheme.DARK_SLATE.isLight();

	public static int BOOK_COVER_BG = UiTheme.DARK_SLATE.bookCoverBg();
	public static int BOOK_COVER_TRIM = UiTheme.DARK_SLATE.bookCoverTrim();
	public static int PAGE_PAPER_BG = UiTheme.DARK_SLATE.pagePaperBg();
	public static int PAGE_BORDER = UiTheme.DARK_SLATE.pageBorder();
	public static int PAGE_EDGE_1 = UiTheme.DARK_SLATE.pageEdge1();
	public static int PAGE_EDGE_2 = UiTheme.DARK_SLATE.pageEdge2();

	private SlateTheme() {
	}

	public static UiTheme currentTheme() {
		return currentTheme;
	}

	public static void apply(UiTheme theme) {
		UiTheme next = Objects.requireNonNull(theme, "theme");
		currentTheme = next;
		PANEL_BG = next.panelBg();
		SURFACE_BG = next.surfaceBg();
		SURFACE_HOVER = next.surfaceHover();
		SURFACE_ACTIVE = next.surfaceActive();
		INPUT_BG = next.inputBg();
		HEADER_BG = next.headerBg();
		BORDER_SUBTLE = next.borderSubtle();
		BORDER_HOVER = next.borderHover();
		ACCENT_CYAN = next.accentPrimary();
		ACCENT_BLUE = next.accentSecondary();
		ACCENT_FILL = next.accentFill();
		ACCENT_FILL_HOVER = next.accentFillHover();
		SUCCESS = next.success();
		WARNING = next.warning();
		DANGER = next.danger();
		TEXT_PRIMARY = next.textPrimary();
		TEXT_SECONDARY = next.textSecondary();
		TEXT_MUTED = next.textMuted();
		TEXT_DISABLED = next.textDisabled();
		TEXT_ON_ACCENT = next.textOnAccent();
		DROPDOWN_SHADOW = next.dropdownShadow();
		TEXT_SHADOW = !next.isLight();
		BOOK_COVER_BG = next.bookCoverBg();
		BOOK_COVER_TRIM = next.bookCoverTrim();
		PAGE_PAPER_BG = next.pagePaperBg();
		PAGE_BORDER = next.pageBorder();
		PAGE_EDGE_1 = next.pageEdge1();
		PAGE_EDGE_2 = next.pageEdge2();
	}

	public static void drawText(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
		graphics.text(font, text, x, y, color, TEXT_SHADOW);
	}

	public static void drawText(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color) {
		graphics.text(font, text, x, y, color, TEXT_SHADOW);
	}

	public static void drawCenteredText(GuiGraphicsExtractor graphics, Font font, String text, int centerX, int y, int color) {
		graphics.text(font, text, centerX - font.width(text) / 2, y, color, TEXT_SHADOW);
	}

	public static void drawCenteredText(GuiGraphicsExtractor graphics, Font font, Component text, int centerX, int y, int color) {
		graphics.text(font, text, centerX - font.width(text) / 2, y, color, TEXT_SHADOW);
	}

	/**
	 * Draws text inside a physical book page using the {@link PaperStyle}'s own light/dark polarity
	 * rather than the outer UI chrome theme.
	 */
	public static void drawPaperText(
			GuiGraphicsExtractor graphics,
			Font font,
			String text,
			int x,
			int y,
			int color,
			PaperStyle paper) {
		boolean shadow = paper != null && !paper.isLight();
		graphics.text(font, text, x, y, color, shadow);
	}

	public static void drawPaperText(
			GuiGraphicsExtractor graphics,
			Font font,
			Component text,
			int x,
			int y,
			int color,
			PaperStyle paper) {
		boolean shadow = paper != null && !paper.isLight();
		graphics.text(font, text, x, y, color, shadow);
	}

	public static void drawCard(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int bgColor, int borderColor) {
		graphics.fill(x, y, x + width, y + height, bgColor);
		graphics.outline(x, y, width, height, borderColor);
	}

	public static void drawPanel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		drawCard(graphics, x, y, width, height, PANEL_BG, BORDER_SUBTLE);
		if (width > 4 && height > 4) {
			graphics.fill(x + 1, y + 1, x + width - 1, y + 2, (ACCENT_CYAN & 0x00FFFFFF) | 0x88000000);
		}
	}

	public static void drawThemeSwatch(GuiGraphicsExtractor graphics, int x, int y, int size, UiTheme theme) {
		int half = Math.max(1, size / 2);
		graphics.fill(x, y, x + half, y + size, theme.panelBg() | 0xFF000000);
		graphics.fill(x + half, y, x + size, y + size, theme.accentPrimary() | 0xFF000000);
		graphics.outline(x, y, size, size, BORDER_HOVER);
	}

	public static void drawScrollbar(
			GuiGraphicsExtractor graphics,
			int x,
			int y,
			int height,
			int totalItems,
			int visibleItems,
			int scrollOffset) {
		if (totalItems <= visibleItems || height <= 8) {
			return;
		}
		graphics.fill(x, y, x + 4, y + height, INPUT_BG);
		int maxScroll = Math.max(1, totalItems - visibleItems);
		int thumbH = Math.max(12, (height * visibleItems) / totalItems);
		int thumbY = y + ((height - thumbH) * Math.min(scrollOffset, maxScroll)) / maxScroll;
		graphics.fill(x, thumbY, x + 4, thumbY + thumbH, BORDER_HOVER);
	}

	/**
	 * Renders the physical hardcover 2-page book using decoupled {@link BookCoverStyle} and {@link PaperStyle}.
	 */
	public static void drawPhysicalBook(
			GuiGraphicsExtractor graphics,
			BookLayoutCalculator.DraftCLayout layout,
			BookCoverStyle coverStyle,
			PaperStyle paperStyle) {
		BookCoverStyle coverSpec = coverStyle != null ? coverStyle : BookCoverStyle.LEATHER;
		PaperStyle paperSpec = paperStyle != null ? paperStyle : PaperStyle.PARCHMENT;

		BookLayoutCalculator.Rect cover = layout.bookCover();
		BookLayoutCalculator.Rect left = layout.leftPage();
		BookLayoutCalculator.Rect right = layout.rightPage();
		BookLayoutCalculator.Rect spine = layout.spine();

		int coverBg = coverSpec.coverBg();
		int trim = coverSpec.trimColor();
		int paperBg = paperSpec.paperBg();
		int paperBorder = paperSpec.borderColor();

		// Drop shadow beneath book cover
		graphics.fill(cover.x() + 4, cover.y() + 5, cover.right() + 4, cover.bottom() + 5, 0x66000000);

		// Outer leather/cloth hardcover
		drawCard(graphics, cover.x(), cover.y(), cover.width(), cover.height(), coverBg, trim);

		// Brass/metallic corner brackets on hardcover
		int corner = 8;
		graphics.fill(cover.x() + 1, cover.y() + 1, cover.x() + corner, cover.y() + 3, trim);
		graphics.fill(cover.x() + 1, cover.y() + 1, cover.x() + 3, cover.y() + corner, trim);
		graphics.fill(cover.right() - corner, cover.y() + 1, cover.right() - 1, cover.y() + 3, trim);
		graphics.fill(cover.right() - 3, cover.y() + 1, cover.right() - 1, cover.y() + corner, trim);
		graphics.fill(cover.x() + 1, cover.bottom() - 3, cover.x() + corner, cover.bottom() - 1, trim);
		graphics.fill(cover.x() + 1, cover.bottom() - corner, cover.x() + 3, cover.bottom() - 1, trim);
		graphics.fill(cover.right() - corner, cover.bottom() - 3, cover.right() - 1, cover.bottom() - 1, trim);
		graphics.fill(cover.right() - 3, cover.bottom() - corner, cover.right() - 1, cover.bottom() - 1, trim);

		// Stacked page edges on left & right
		graphics.fill(left.x() - 4, left.y() + 2, left.x(), left.bottom() - 1, paperSpec.edge2());
		graphics.fill(left.x() - 2, left.y() + 1, left.x(), left.bottom(), paperSpec.edge1());
		graphics.fill(right.right(), right.y() + 2, right.right() + 4, right.bottom() - 1, paperSpec.edge2());
		graphics.fill(right.right(), right.y() + 1, right.right() + 2, right.bottom(), paperSpec.edge1());

		// Left and right paper surfaces
		drawCard(graphics, left.x(), left.y(), left.width(), left.height(), paperBg, paperBorder);
		drawCard(graphics, right.x(), right.y(), right.width(), right.height(), paperBg, paperBorder);

		// Paper pattern (dots, grid, or ruled lines)
		int patternColor = (paperBorder & 0x00FFFFFF) | 0x55000000;
		drawPaperPattern(graphics, left, paperSpec.pattern(), patternColor);
		drawPaperPattern(graphics, right, paperSpec.pattern(), patternColor);

		// Center spine crease & binding stitches
		graphics.fill(spine.x(), spine.y(), spine.right(), spine.bottom(), paperBg);
		int midX = spine.x() + spine.width() / 2;
		graphics.fill(spine.x(), spine.y(), spine.right(), spine.bottom(), 0x22000000);
		graphics.fill(midX - 2, spine.y(), midX + 2, spine.bottom(), 0x38000000);
		graphics.fill(midX - 1, spine.y(), midX + 1, spine.bottom(), 0x55000000);
		for (int sy = spine.y() + 16; sy < spine.bottom() - 10; sy += 24) {
			graphics.fill(midX - 3, sy, midX + 3, sy + 1, paperBorder);
		}
	}

	private static void drawPaperPattern(
			GuiGraphicsExtractor graphics,
			BookLayoutCalculator.Rect page,
			PaperStyle.Pattern pattern,
			int patternColor) {
		switch (pattern) {
			case DOTS -> {
				int step = 12;
				for (int y = page.y() + 10; y < page.bottom() - 8; y += step) {
					for (int x = page.x() + 10; x < page.right() - 8; x += step) {
						graphics.fill(x, y, x + 1, y + 1, patternColor);
					}
				}
			}
			case GRID -> {
				int step = 14;
				for (int y = page.y() + 12; y < page.bottom() - 6; y += step) {
					graphics.fill(page.x() + 4, y, page.right() - 4, y + 1, patternColor);
				}
				for (int x = page.x() + 12; x < page.right() - 6; x += step) {
					graphics.fill(x, page.y() + 4, x + 1, page.bottom() - 4, patternColor);
				}
			}
			case RULED -> {
				int step = 16;
				for (int y = page.y() + 18; y < page.bottom() - 8; y += step) {
					graphics.fill(page.x() + 8, y, page.right() - 8, y + 1, patternColor);
				}
			}
			case PLAIN -> {
				// No pattern.
			}
		}
	}

	public static void drawLine(
			GuiGraphicsExtractor graphics,
			int x0,
			int y0,
			int x1,
			int y1,
			int thickness,
			int argb) {
		int dx = Math.abs(x1 - x0);
		int dy = Math.abs(y1 - y0);
		int sx = x0 < x1 ? 1 : -1;
		int sy = y0 < y1 ? 1 : -1;
		int err = dx - dy;
		int half = Math.max(0, thickness / 2);
		int size = Math.max(1, thickness);

		int cx = x0;
		int cy = y0;
		int guard = 0;
		while (guard++ < 4096) {
			graphics.fill(cx - half, cy - half, cx - half + size, cy - half + size, argb);
			if (cx == x1 && cy == y1) {
				break;
			}
			int e2 = 2 * err;
			if (e2 > -dy) {
				err -= dy;
				cx += sx;
			}
			if (e2 < dx) {
				err += dx;
				cy += sy;
			}
		}
	}

	public static String ellipsize(Font font, String text, int maxWidth) {
		if (text == null || maxWidth <= 0) {
			return "";
		}
		if (font.width(text) <= maxWidth) {
			return text;
		}
		String ellipsis = "...";
		int ellipsisW = font.width(ellipsis);
		if (maxWidth <= ellipsisW) {
			return "";
		}
		return font.plainSubstrByWidth(text, maxWidth - ellipsisW) + ellipsis;
	}

	public static String ellipsize(Font font, Component text, int maxWidth) {
		return ellipsize(font, text.getString(), maxWidth);
	}
}
