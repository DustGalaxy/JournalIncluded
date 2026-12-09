package com.melttape.client.ui.book;

import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.ColorMath;
import com.melttape.client.compat.McCompat.GuiDraw;

/**
 * Multi-tone 11x11 pixel-art toolbar icons and ink-swatch toggle buttons for the scrapbook edges.
 */
public final class BookToolbarIcons {
	public enum Icon {
		QUILL,
		CHECK,
		CURSOR,
		PEN,
		ARROW,
		ERASER,
		UNDO,
		COVER_BOOK,
		PAPER_SHEET,
		PLAY
	}

	private BookToolbarIcons() {
	}

	private static final String[] FLIP_CARD_GLYPH = {
		"     M  ",
		" MMMMMM ",
		"M    M  ",
		"        ",
		"  M    M",
		" MMMMMM ",
		"  M     "
	};

	public static void drawFlipCard(GuiDraw graphics, int x, int y, int color) {
		for (int r = 0; r < FLIP_CARD_GLYPH.length; r++) {
			String row = FLIP_CARD_GLYPH[r];
			for (int c = 0; c < row.length(); c++) {
				if (row.charAt(c) == 'M') {
					graphics.fill(x + c, y + r, x + c + 1, y + r + 1, color);
				}
			}
		}
	}

	public static void drawIcon(
			GuiDraw graphics,
			Icon icon,
			int x,
			int y,
			int mainColor,
			int secondaryColor,
			int highlightColor,
			int outlineColor) {
		String[] rows = rowsFor(icon);
		for (int r = 0; r < rows.length; r++) {
			String row = rows[r];
			for (int c = 0; c < row.length(); c++) {
				char ch = row.charAt(c);
				int pixelColor = switch (ch) {
					case 'O' -> outlineColor;
					case 'M' -> mainColor;
					case 'H' -> highlightColor;
					case 'S' -> secondaryColor;
					default -> 0;
				};
				if (pixelColor != 0) {
					graphics.fill(x + c, y + r, x + c + 1, y + r + 1, pixelColor);
				}
			}
		}
	}

	public static void drawIcon(
			GuiDraw graphics,
			Icon icon,
			int x,
			int y,
			int mainColor,
			int secondaryColor) {
		int highlight = ColorMath.isLightColor(mainColor) ? 0xFFFFFFFF : lighten(mainColor, 0.45f);
		int alpha = (mainColor >>> 24) & 0xFF;
		int outline = alpha < 0x80 ? 0x550B111C : 0xCC0B111C;
		drawIcon(graphics, icon, x, y, mainColor, secondaryColor, highlight, outline);
	}

	public static void drawColorSwatchButton(
			GuiDraw graphics,
			Rect rect,
			int activeColor,
			boolean open,
			boolean hovered,
			BookCoverStyle coverStyle) {
		graphics.fill(rect.x() + 1, rect.y() + 1, rect.right() + 2, rect.bottom() + 2, 0x38000000);
		int bg = open ? SlateTheme.ACCENT_FILL : coverStyle.coverBg();
		int border = open ? SlateTheme.ACCENT_CYAN : (hovered ? 0xFFFFFFFF : coverStyle.trimColor());
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(), bg, border);

		int ix = rect.x() + 3;
		int iy = rect.y() + 3;
		int iw = Math.max(4, rect.width() - 6);
		int ih = Math.max(4, rect.height() - 8);
		graphics.fill(ix, iy, ix + iw, iy + ih, activeColor | 0xFF000000);
		graphics.outline(ix, iy, iw, ih, ColorMath.isLightColor(activeColor) ? 0xCC0F172A : 0xCCFFFFFF);

		// Rainbow indicator strip along the bottom so players immediately spot the full color picker
		int barY = rect.bottom() - 4;
		int segW = Math.max(1, iw / 5);
		int[] spectrum = {0xFFEF4444, 0xFFF59E0B, 0xFF22C55E, 0xFF38BDF8, 0xFFA855F7};
		for (int i = 0; i < spectrum.length; i++) {
			int sx0 = ix + i * segW;
			int sx1 = i == spectrum.length - 1 ? ix + iw : Math.min(ix + iw, sx0 + segW);
			if (sx1 > sx0) {
				graphics.fill(sx0, barY, sx1, barY + 2, spectrum[i]);
			}
		}
	}

	private static int lighten(int argb, float amount) {
		int a = (argb >>> 24) & 0xFF;
		int r = (argb >> 16) & 0xFF;
		int g = (argb >> 8) & 0xFF;
		int b = argb & 0xFF;
		r = Math.min(255, Math.round(r + (255 - r) * amount));
		g = Math.min(255, Math.round(g + (255 - g) * amount));
		b = Math.min(255, Math.round(b + (255 - b) * amount));
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static String[] rowsFor(Icon icon) {
		return switch (icon) {
			case QUILL -> new String[] {
					".......OOO.",
					"......OHHMO",
					".....OHMMMO",
					"....OHMMMO.",
					"...OMMMMO..",
					"..OMMMMO...",
					"..OOMSO....",
					".OMSSO.....",
					".OSSO......",
					"OSSO.......",
					"OOO........"
			};
			case CHECK -> new String[] {
					"...........",
					"........OO.",
					".......OHMO",
					"......OHMMO",
					".OO..OHMMO.",
					"OHMOOHMMO..",
					"OHMMHMMO...",
					".OHMMMO....",
					"..OHMO.....",
					"...OO......",
					"..........."
			};
			case CURSOR -> new String[] {
					".OO........",
					".OHO.......",
					".OHMO......",
					".OHMMO.....",
					".OHMMMO....",
					".OHMMMMO...",
					".OHMMMMMO..",
					".OHMMOOOO..",
					".OHOHO.....",
					".OO.OHO....",
					"....OOO...."
			};
			case PEN -> new String[] {
					".......OOO.",
					"......OHSMO",
					".....OHSSMO",
					"....OHMMMO.",
					"...OHMMMO..",
					"..OHMMMO...",
					".OHMMMO....",
					".OSSSO.....",
					"OSSO.......",
					"OMO........",
					"OO........."
			};
			case ARROW -> new String[] {
					"....OOOOOOO",
					"....OHHHHMO",
					".....OOHMMO",
					"......OHMMO",
					".....OHMMMO",
					"....OHMMOMO",
					"...OHMMO.OO",
					"..OHMMO....",
					".OHMMO.....",
					".OOMO......",
					"..OO......."
			};
			case ERASER -> new String[] {
					".....OOOO..",
					"....OHMMMO.",
					"...OHMMMMMO",
					"..OHMMMMMO.",
					"..OMSSSSO..",
					".OMSSSSO...",
					".OSSSSO....",
					".OSSO......",
					"..OO.......",
					".MMMM.MM...",
					"..........."
			};
			case UNDO -> new String[] {
					"...OO......",
					"..OHO......",
					".OHMOOOOO..",
					"OHMMMMMMMO.",
					"OHHO...OHMO",
					".OO.....OMO",
					"........OMO",
					".......OHMO",
					".....OOHMO.",
					".....OOOO..",
					"..........."
			};
			case COVER_BOOK -> new String[] {
					".OOOOOOOOO.",
					"OSHMMMMMMSO",
					"OSMMMMMMMSO",
					"OSMMMMMMMSO",
					"OSMMHHHMMMO",
					"OSMMMMMMMSO",
					"OSMMMMMMMSO",
					"OSMMMMMMMSO",
					"OSHMMMMMMSO",
					".OOOOOOOOO.",
					"..........."
			};
			case PAPER_SHEET -> new String[] {
					".OOOOOOO...",
					"OMMMMMHOO..",
					"OMSSMMHMO..",
					"OMMMMMMMMO.",
					"OMSSSSSSMO.",
					"OMMMMMMMMO.",
					"OMSSSSSSMO.",
					"OMMMMMMMMO.",
					"OMSSSSSSMO.",
					".OOOOOOOOO.",
					"..........."
			};
			case PLAY -> new String[] {
					"..OO.......",
					"..OHO......",
					"..OHMO.....",
					"..OHMMO....",
					"..OHMMMO...",
					"..OMMMMMO..",
					"..OMMMMO...",
					"..OMMMO....",
					"..OMMO.....",
					"..OMO......",
					"..OO......."
			};
		};
	}
}
