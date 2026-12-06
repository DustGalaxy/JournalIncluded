package com.melttape.client.ui.slate;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.compat.McCompat.TexId;
import com.melttape.config.UiTheme;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator;
import com.melttape.core.scrapbook.PaperStyle;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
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

	private record BookCacheKey(
			int coverW,
			int coverH,
			int leftX,
			int leftY,
			int leftW,
			int leftH,
			int rightX,
			int rightY,
			int rightW,
			int rightH,
			int spineX,
			int spineY,
			int spineW,
			int spineH,
			BookCoverStyle coverStyle,
			PaperStyle paperStyle,
			int ribbonColor) {
	}

	private interface RectSink {
		void fill(int x0, int y0, int x1, int y1, int argb);

		default void outline(int x, int y, int width, int height, int argb) {
			if (width <= 0 || height <= 0) {
				return;
			}
			fill(x, y, x + width, y + 1, argb);
			if (height > 1) {
				fill(x, y + height - 1, x + width, y + height, argb);
			}
			if (height > 2) {
				fill(x, y + 1, x + 1, y + height - 1, argb);
				if (width > 1) {
					fill(x + width - 1, y + 1, x + width, y + height - 1, argb);
				}
			}
		}
	}

	private static final class ArgbSoftwareCanvas implements RectSink {
		final int width;
		final int height;
		final int[] pixels;

		ArgbSoftwareCanvas(int width, int height) {
			this.width = width;
			this.height = height;
			this.pixels = new int[width * height];
		}

		@Override
		public void fill(int x0, int y0, int x1, int y1, int argb) {
			int sa = (argb >>> 24) & 0xFF;
			if (sa == 0) {
				return;
			}
			int rx0 = Math.max(0, Math.min(x0, x1));
			int ry0 = Math.max(0, Math.min(y0, y1));
			int rx1 = Math.min(this.width, Math.max(x0, x1));
			int ry1 = Math.min(this.height, Math.max(y0, y1));
			if (rx0 >= rx1 || ry0 >= ry1) {
				return;
			}
			if (sa == 255) {
				for (int y = ry0; y < ry1; y++) {
					int row = y * this.width;
					for (int x = rx0; x < rx1; x++) {
						this.pixels[row + x] = argb;
					}
				}
				return;
			}
			int sr = (argb >>> 16) & 0xFF;
			int sg = (argb >>> 8) & 0xFF;
			int sb = argb & 0xFF;
			int invA = 255 - sa;
			for (int y = ry0; y < ry1; y++) {
				int row = y * this.width;
				for (int x = rx0; x < rx1; x++) {
					int dst = this.pixels[row + x];
					int da = (dst >>> 24) & 0xFF;
					if (da == 0) {
						this.pixels[row + x] = argb;
					} else {
						int dr = (dst >>> 16) & 0xFF;
						int dg = (dst >>> 8) & 0xFF;
						int db = dst & 0xFF;
						int oa = sa + ((da * invA + 127) / 255);
						int or = ((sr * sa) + (dr * invA) + 127) / 255;
						int og = ((sg * sa) + (dg * invA) + 127) / 255;
						int ob = ((sb * sa) + (db * invA) + 127) / 255;
						this.pixels[row + x] = (Math.min(255, oa) << 24)
								| (Math.min(255, or) << 16)
								| (Math.min(255, og) << 8)
								| Math.min(255, ob);
					}
				}
			}
		}

		NativeImage toNativeImage() {
			NativeImage img = new NativeImage(this.width, this.height, true);
			for (int y = 0; y < this.height; y++) {
				int row = y * this.width;
				for (int x = 0; x < this.width; x++) {
					McCompat.setPixelArgb(img, x, y, this.pixels[row + x]);
				}
			}
			return img;
		}
	}

	private static BookCacheKey cachedBookKey;
	private static DynamicTexture cachedBookTexture;
	private static TexId cachedBookTexId;
	private static int cachedBookW;
	private static int cachedBookH;

	public static void releaseBookCache() {
		if (cachedBookTexture != null) {
			Minecraft mc = Minecraft.getInstance();
			TextureManager tm = mc != null ? mc.getTextureManager() : null;
			if (tm != null && cachedBookTexId != null) {
				McCompat.releaseTexture(tm, cachedBookTexId);
			}
			cachedBookTexture.close();
			cachedBookTexture = null;
			cachedBookTexId = null;
			cachedBookKey = null;
		}
	}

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

	public static void drawText(GuiDraw graphics, Font font, String text, int x, int y, int color) {
		graphics.text(font, text, x, y, color, TEXT_SHADOW);
	}

	public static void drawText(GuiDraw graphics, Font font, Component text, int x, int y, int color) {
		graphics.text(font, text, x, y, color, TEXT_SHADOW);
	}

	public static void drawCenteredText(GuiDraw graphics, Font font, String text, int centerX, int y, int color) {
		graphics.text(font, text, centerX - font.width(text) / 2, y, color, TEXT_SHADOW);
	}

	public static void drawCenteredText(GuiDraw graphics, Font font, Component text, int centerX, int y, int color) {
		graphics.text(font, text, centerX - font.width(text) / 2, y, color, TEXT_SHADOW);
	}

	/**
	 * Draws text inside a physical book page using the {@link PaperStyle}'s own light/dark polarity
	 * rather than the outer UI chrome theme.
	 */
	public static void drawPaperText(
			GuiDraw graphics,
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
			GuiDraw graphics,
			Font font,
			Component text,
			int x,
			int y,
			int color,
			PaperStyle paper) {
		boolean shadow = paper != null && !paper.isLight();
		graphics.text(font, text, x, y, color, shadow);
	}

	public static int withAlpha(int rgbOrArgb, int alpha) {
		int clamped = Math.max(0, Math.min(255, alpha));
		return (rgbOrArgb & 0x00FFFFFF) | (clamped << 24);
	}

	public static void drawCard(GuiDraw graphics, int x, int y, int width, int height, int bgColor, int borderColor) {
		graphics.fill(x, y, x + width, y + height, bgColor);
		graphics.outline(x, y, width, height, borderColor);
	}

	public static void drawGlassCard(
			GuiDraw graphics,
			int x,
			int y,
			int width,
			int height,
			int baseColor,
			int alpha,
			int borderColor) {
		drawCard(graphics, x, y, width, height, withAlpha(baseColor, alpha), borderColor);
	}

	public static void drawPanel(GuiDraw graphics, int x, int y, int width, int height) {
		drawCard(graphics, x, y, width, height, PANEL_BG, BORDER_SUBTLE);
		if (width > 4 && height > 4) {
			graphics.fill(x + 1, y + 1, x + width - 1, y + 2, (ACCENT_CYAN & 0x00FFFFFF) | 0x88000000);
		}
	}

	public static void drawThemeSwatch(GuiDraw graphics, int x, int y, int size, UiTheme theme) {
		int half = Math.max(1, size / 2);
		graphics.fill(x, y, x + half, y + size, theme.panelBg() | 0xFF000000);
		graphics.fill(x + half, y, x + size, y + size, theme.accentPrimary() | 0xFF000000);
		graphics.outline(x, y, size, size, BORDER_HOVER);
	}

	public static void drawScrollbar(
			GuiDraw graphics,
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
			GuiDraw graphics,
			BookLayoutCalculator.DraftCLayout layout,
			BookCoverStyle coverStyle,
			PaperStyle paperStyle) {
		drawPhysicalBook(graphics, layout, coverStyle, paperStyle, 0xFFC0392B);
	}

	/**
	 * Renders the physical hardcover 2-page book with 3-layer ambient shadow, stitched leather,
	 * striated page edges, 3D curved spine gutter shading, subtle paper grain, and a silk ribbon bookmark.
	 */
	public static void drawPhysicalBook(
			GuiDraw graphics,
			BookLayoutCalculator.DraftCLayout layout,
			BookCoverStyle coverStyle,
			PaperStyle paperStyle,
			int ribbonColor) {
		BookCoverStyle coverSpec = coverStyle != null ? coverStyle : BookCoverStyle.LEATHER;
		PaperStyle paperSpec = paperStyle != null ? paperStyle : PaperStyle.PARCHMENT;

		BookLayoutCalculator.Rect cover = layout.bookCover();
		BookLayoutCalculator.Rect left = layout.leftPage();
		BookLayoutCalculator.Rect right = layout.rightPage();
		BookLayoutCalculator.Rect spine = layout.spine();

		Minecraft mc = Minecraft.getInstance();
		TextureManager tm = mc != null ? mc.getTextureManager() : null;
		if (tm != null && cover.width() > 0 && cover.height() > 0) {
			BookCacheKey key = new BookCacheKey(
					cover.width(), cover.height(),
					left.x() - cover.x(), left.y() - cover.y(), left.width(), left.height(),
					right.x() - cover.x(), right.y() - cover.y(), right.width(), right.height(),
					spine.x() - cover.x(), spine.y() - cover.y(), spine.width(), spine.height(),
					coverSpec, paperSpec, ribbonColor);
			if (cachedBookTexture == null || !key.equals(cachedBookKey)) {
				releaseBookCache();
				int texW = cover.width() + 12;
				int texH = cover.height() + 14;
				ArgbSoftwareCanvas canvas = new ArgbSoftwareCanvas(texW, texH);
				renderPhysicalBookToSink(canvas, -cover.x(), -cover.y(), layout, coverSpec, paperSpec, ribbonColor);
				NativeImage img = canvas.toNativeImage();
				cachedBookTexId = McCompat.texId(MeltTapeClientMod.MOD_ID, "cached_physical_book");
				cachedBookTexture = McCompat.createDynamicTexture("melttape_physical_book", img);
				McCompat.registerTexture(tm, cachedBookTexId, cachedBookTexture);
				cachedBookW = texW;
				cachedBookH = texH;
				cachedBookKey = key;
			}
			if (cachedBookTexId != null) {
				graphics.blit(cachedBookTexId, cover.x(), cover.y(), cachedBookW, cachedBookH);
				return;
			}
		}

		renderPhysicalBookToSink(new RectSink() {
			@Override
			public void fill(int x0, int y0, int x1, int y1, int argb) {
				graphics.fill(x0, y0, x1, y1, argb);
			}

			@Override
			public void outline(int x, int y, int width, int height, int argb) {
				graphics.outline(x, y, width, height, argb);
			}
		}, 0, 0, layout, coverSpec, paperSpec, ribbonColor);
	}

	private static void renderPhysicalBookToSink(
			RectSink sink,
			int ox,
			int oy,
			BookLayoutCalculator.DraftCLayout layout,
			BookCoverStyle coverSpec,
			PaperStyle paperSpec,
			int ribbonColor) {
		BookLayoutCalculator.Rect cover = shiftRect(layout.bookCover(), ox, oy);
		BookLayoutCalculator.Rect left = shiftRect(layout.leftPage(), ox, oy);
		BookLayoutCalculator.Rect right = shiftRect(layout.rightPage(), ox, oy);
		BookLayoutCalculator.Rect spine = shiftRect(layout.spine(), ox, oy);

		int coverBg = coverSpec.coverBg();
		int trim = coverSpec.trimColor();
		int paperBg = paperSpec.paperBg();
		int paperBorder = paperSpec.borderColor();

		// 3-layer ambient drop shadow beneath the floating physical book
		sink.fill(cover.x() + 9, cover.y() + 10, cover.right() + 9, cover.bottom() + 10, 0x14000000);
		sink.fill(cover.x() + 6, cover.y() + 7, cover.right() + 6, cover.bottom() + 7, 0x28000000);
		sink.fill(cover.x() + 3, cover.y() + 4, cover.right() + 3, cover.bottom() + 4, 0x44000000);

		// Outer leather/cloth hardcover + top-left bevel / bottom-right shade
		sink.fill(cover.x(), cover.y(), cover.right(), cover.bottom(), coverBg);
		sink.outline(cover.x(), cover.y(), cover.width(), cover.height(), trim);
		sink.fill(cover.x() + 1, cover.y() + 1, cover.right() - 1, cover.y() + 2, 0x22FFFFFF);
		sink.fill(cover.x() + 1, cover.y() + 1, cover.x() + 2, cover.bottom() - 1, 0x22FFFFFF);
		sink.fill(cover.x() + 1, cover.bottom() - 2, cover.right() - 1, cover.bottom() - 1, 0x33000000);
		sink.fill(cover.right() - 2, cover.y() + 1, cover.right() - 1, cover.bottom() - 1, 0x33000000);

		// Dashed trim stitching 3px inside the hardcover
		int stitchColor = withAlpha(trim, 0x66);
		for (int sx = cover.x() + 10; sx < cover.right() - 10; sx += 6) {
			sink.fill(sx, cover.y() + 3, Math.min(cover.right() - 10, sx + 3), cover.y() + 4, stitchColor);
			sink.fill(sx, cover.bottom() - 4, Math.min(cover.right() - 10, sx + 3), cover.bottom() - 3, stitchColor);
		}
		for (int sy = cover.y() + 10; sy < cover.bottom() - 10; sy += 6) {
			sink.fill(cover.x() + 3, sy, cover.x() + 4, Math.min(cover.bottom() - 10, sy + 3), stitchColor);
			sink.fill(cover.right() - 4, sy, cover.right() - 3, Math.min(cover.bottom() - 10, sy + 3), stitchColor);
		}

		// Metallic corner brackets + 1px inner rivets
		int corner = 9;
		sink.fill(cover.x() + 1, cover.y() + 1, cover.x() + corner, cover.y() + 3, trim);
		sink.fill(cover.x() + 1, cover.y() + 1, cover.x() + 3, cover.y() + corner, trim);
		sink.fill(cover.x() + 3, cover.y() + 3, cover.x() + 4, cover.y() + 4, 0x99FFFFFF);

		sink.fill(cover.right() - corner, cover.y() + 1, cover.right() - 1, cover.y() + 3, trim);
		sink.fill(cover.right() - 3, cover.y() + 1, cover.right() - 1, cover.y() + corner, trim);
		sink.fill(cover.right() - 4, cover.y() + 3, cover.right() - 3, cover.y() + 4, 0x99FFFFFF);

		sink.fill(cover.x() + 1, cover.bottom() - 3, cover.x() + corner, cover.bottom() - 1, trim);
		sink.fill(cover.x() + 1, cover.bottom() - corner, cover.x() + 3, cover.bottom() - 1, trim);
		sink.fill(cover.x() + 3, cover.bottom() - 4, cover.x() + 4, cover.bottom() - 3, 0x99FFFFFF);

		sink.fill(cover.right() - corner, cover.bottom() - 3, cover.right() - 1, cover.bottom() - 1, trim);
		sink.fill(cover.right() - 3, cover.bottom() - corner, cover.right() - 1, cover.bottom() - 1, trim);
		sink.fill(cover.right() - 4, cover.bottom() - 4, cover.right() - 3, cover.bottom() - 3, 0x99FFFFFF);

		// Embossed spine end-caps at top and bottom
		sink.fill(spine.x() - 1, cover.y() + 1, spine.right() + 1, cover.y() + 5, trim);
		sink.fill(spine.x() - 1, cover.bottom() - 5, spine.right() + 1, cover.bottom() - 1, trim);

		// Striated 3D stacked page edges on left & right (alternating vertical leaf lines)
		for (int i = 0; i < 4; i++) {
			int leafColor = (i % 2 == 0) ? paperSpec.edge1() : paperSpec.edge2();
			int insetY = 3 - i;
			sink.fill(left.x() - 4 + i, left.y() + insetY, left.x() - 3 + i, left.bottom() - insetY, leafColor);
			sink.fill(right.right() + 3 - i, right.y() + insetY, right.right() + 4 - i, right.bottom() - insetY, leafColor);
		}

		// Left and right paper surfaces
		sink.fill(left.x(), left.y(), left.right(), left.bottom(), paperBg);
		sink.outline(left.x(), left.y(), left.width(), left.height(), paperBorder);
		sink.fill(right.x(), right.y(), right.right(), right.bottom(), paperBg);
		sink.outline(right.x(), right.y(), right.width(), right.height(), paperBorder);

		// Soft organic paper edge vignette
		int edgeShade = withAlpha(paperBorder, 0x35);
		sink.outline(left.x() + 1, left.y() + 1, left.width() - 2, left.height() - 2, edgeShade);
		sink.outline(right.x() + 1, right.y() + 1, right.width() - 2, right.height() - 2, edgeShade);

		// Paper pattern (dots, grid, or ruled lines) + deterministic subtle grain
		int patternColor = withAlpha(paperBorder, 0x55);
		drawPaperPattern(sink, left, paperSpec.pattern(), patternColor);
		drawPaperPattern(sink, right, paperSpec.pattern(), patternColor);
		drawPaperGrain(sink, left, paperBorder);
		drawPaperGrain(sink, right, paperBorder);

		// Curved 3D page gutter shading + specular crest near center spine
		drawCurvedPageGutter(sink, left, right, paperSpec.isLight());

		// Center spine crease & binding stitches
		sink.fill(spine.x(), spine.y(), spine.right(), spine.bottom(), paperBg);
		int midX = spine.x() + spine.width() / 2;
		sink.fill(spine.x(), spine.y(), spine.right(), spine.bottom(), 0x26000000);
		sink.fill(midX - 2, spine.y(), midX + 2, spine.bottom(), 0x3C000000);
		sink.fill(midX - 1, spine.y(), midX + 1, spine.bottom(), 0x5A000000);
		for (int sy = spine.y() + 16; sy < spine.bottom() - 10; sy += 24) {
			sink.fill(midX - 3, sy, midX + 3, sy + 1, paperBorder);
		}

		// Hanging silk bookmark ribbon emerging from bottom of center spine
		drawSilkBookmarkRibbon(sink, midX, cover.bottom() - 2, ribbonColor);
	}

	private static BookLayoutCalculator.Rect shiftRect(BookLayoutCalculator.Rect rect, int ox, int oy) {
		return (ox == 0 && oy == 0) ? rect : new BookLayoutCalculator.Rect(rect.x() + ox, rect.y() + oy, rect.width(), rect.height());
	}

	private static void drawCurvedPageGutter(
			RectSink sink,
			BookLayoutCalculator.Rect left,
			BookLayoutCalculator.Rect right,
			boolean isLightPaper) {
		int crestAlpha = isLightPaper ? 0x18 : 0x10;
		int crestColor = crestAlpha << 24 | 0x00FFFFFF;
		int crestStartL = Math.max(left.x() + 2, left.right() - 18);
		int crestEndL = Math.max(left.x() + 2, left.right() - 14);
		if (crestEndL > crestStartL) {
			sink.fill(crestStartL, left.y() + 1, crestEndL, left.bottom() - 1, crestColor);
		}
		int crestStartR = Math.min(right.right() - 2, right.x() + 14);
		int crestEndR = Math.min(right.right() - 2, right.x() + 18);
		if (crestEndR > crestStartR) {
			sink.fill(crestStartR, right.y() + 1, crestEndR, right.bottom() - 1, crestColor);
		}

		int[] alphas = {0x34, 0x28, 0x1E, 0x14, 0x0C, 0x06};
		int bandW = 2;
		for (int i = 0; i < alphas.length; i++) {
			int color = alphas[i] << 24;
			int lx1 = left.right() - i * bandW;
			int lx0 = Math.max(left.x() + 1, lx1 - bandW);
			if (lx1 > lx0) {
				sink.fill(lx0, left.y() + 1, lx1, left.bottom() - 1, color);
			}
			int rx0 = right.x() + i * bandW;
			int rx1 = Math.min(right.right() - 1, rx0 + bandW);
			if (rx1 > rx0) {
				sink.fill(rx0, right.y() + 1, rx1, right.bottom() - 1, color);
			}
		}
	}

	private static void drawPaperGrain(RectSink sink, BookLayoutCalculator.Rect page, int borderColor) {
		int speckDark = withAlpha(borderColor, 0x12);
		int speckLight = 0x0EFFFFFF;
		for (int py = page.y() + 7; py < page.bottom() - 6; py += 11) {
			for (int px = page.x() + 7; px < page.right() - 6; px += 13) {
				int hash = (px * 73856093) ^ (py * 19349663);
				if ((hash & 7) == 0) {
					sink.fill(px, py, px + 1, py + 1, speckDark);
				} else if ((hash & 15) == 5) {
					sink.fill(px, py, px + 1, py + 1, speckLight);
				}
			}
		}
	}

	private static void drawSilkBookmarkRibbon(
			RectSink sink,
			int centerX,
			int topY,
			int ribbonColor) {
		int bodyColor = ribbonColor | 0xFF000000;
		int halfW = 4;
		int len = 10;
		// Soft drop shadow behind ribbon
		sink.fill(centerX - halfW + 1, topY + 1, centerX + halfW + 2, topY + len - 2, 0x44000000);
		// Main silk ribbon body
		sink.fill(centerX - halfW, topY, centerX + halfW, topY + len - 3, bodyColor);
		// Swallowtail V-notch tips
		sink.fill(centerX - halfW, topY + len - 3, centerX - 1, topY + len, bodyColor);
		sink.fill(centerX + 1, topY + len - 3, centerX + halfW, topY + len, bodyColor);
		// Subtle center sheen
		sink.fill(centerX - 1, topY, centerX, topY + len - 3, 0x33FFFFFF);
	}

	private static void drawPaperPattern(
			RectSink sink,
			BookLayoutCalculator.Rect page,
			PaperStyle.Pattern pattern,
			int patternColor) {
		switch (pattern) {
			case DOTS -> {
				int step = 12;
				for (int y = page.y() + 10; y < page.bottom() - 8; y += step) {
					for (int x = page.x() + 10; x < page.right() - 8; x += step) {
						sink.fill(x, y, x + 1, y + 1, patternColor);
					}
				}
			}
			case GRID -> {
				int step = 14;
				for (int y = page.y() + 12; y < page.bottom() - 6; y += step) {
					sink.fill(page.x() + 4, y, page.right() - 4, y + 1, patternColor);
				}
				for (int x = page.x() + 12; x < page.right() - 6; x += step) {
					sink.fill(x, page.y() + 4, x + 1, page.bottom() - 4, patternColor);
				}
			}
			case RULED -> {
				int step = 16;
				for (int y = page.y() + 18; y < page.bottom() - 8; y += step) {
					sink.fill(page.x() + 8, y, page.right() - 8, y + 1, patternColor);
				}
			}
			case PLAIN -> {
				// No pattern.
			}
		}
	}

	public static void drawDot(
			GuiDraw graphics,
			int cx,
			int cy,
			int diameter,
			int argb) {
		int size = Math.max(1, diameter);
		int half = size / 2;
		int x0 = cx - half;
		int y0 = cy - half;
		if (size <= 2) {
			graphics.fill(x0, y0, x0 + size, y0 + size, argb);
			return;
		}
		int x1 = x0 + size;
		int y1 = y0 + size;
		graphics.fill(x0 + 1, y0, x1 - 1, y1, argb);
		graphics.fill(x0, y0 + 1, x1, y1 - 1, argb);
	}

	public static void drawLine(
			GuiDraw graphics,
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
		int size = Math.max(1, thickness);

		int cx = x0;
		int cy = y0;
		int step = Math.max(1, size / 2);
		int guard = 0;
		while (guard < 4096) {
			if (guard % step == 0 || (cx == x1 && cy == y1)) {
				drawDot(graphics, cx, cy, size, argb);
			}
			guard++;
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
