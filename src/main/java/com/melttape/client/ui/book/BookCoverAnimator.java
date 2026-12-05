package com.melttape.client.ui.book;

import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.PaperStyle;
import net.minecraft.client.gui.Font;

/**
 * High-refresh-rate (nanoTime) 3D book cover open/close animator.
 * Plays when picking a book off the Bookshelf, opening the journal, shelving a book back
 * onto the Bookshelf, or closing the journal screen.
 */
public final class BookCoverAnimator {
	public enum Mode {
		IDLE,
		OPENING,
		CLOSING
	}

	private static final double OPEN_DURATION_NANOS = 360_000_000.0;
	private static final double CLOSE_DURATION_NANOS = 300_000_000.0;

	private Mode mode = Mode.IDLE;
	private boolean shelfOrigin = false;
	private long startNanos = 0L;
	private float progress = 1.0f; // 0.0 = closed, 1.0 = fully open
	private Runnable onCloseComplete;

	public boolean isAnimating() {
		return this.mode != Mode.IDLE;
	}

	public boolean isClosing() {
		return this.mode == Mode.CLOSING;
	}

	public float progress() {
		return this.progress;
	}

	public void triggerOpen(boolean fromShelf) {
		this.mode = Mode.OPENING;
		this.shelfOrigin = fromShelf;
		this.startNanos = System.nanoTime();
		this.progress = 0.0f;
		this.onCloseComplete = null;
		JournalSounds.playPageTurn();
	}

	public void triggerClose(boolean toShelf, Runnable onComplete) {
		if (this.mode == Mode.CLOSING) {
			finishImmediately();
			return;
		}
		this.mode = Mode.CLOSING;
		this.shelfOrigin = toShelf;
		this.startNanos = System.nanoTime();
		this.progress = 1.0f;
		this.onCloseComplete = onComplete;
		JournalSounds.playBookClose();
	}

	public void finishImmediately() {
		Runnable cb = this.onCloseComplete;
		this.onCloseComplete = null;
		this.mode = Mode.IDLE;
		this.progress = 1.0f;
		if (cb != null) {
			cb.run();
		}
	}

	public void tick() {
		if (this.mode == Mode.IDLE) {
			return;
		}
		long now = System.nanoTime();
		if (this.mode == Mode.OPENING) {
			double t = (now - this.startNanos) / OPEN_DURATION_NANOS;
			if (t >= 1.0) {
				this.progress = 1.0f;
				this.mode = Mode.IDLE;
			} else {
				this.progress = (float) Math.max(0.0, t);
			}
		} else if (this.mode == Mode.CLOSING) {
			double t = (now - this.startNanos) / CLOSE_DURATION_NANOS;
			if (t >= 1.0) {
				this.progress = 0.0f;
				Runnable cb = this.onCloseComplete;
				this.onCloseComplete = null;
				this.mode = Mode.IDLE;
				if (cb != null) {
					cb.run();
				}
			} else {
				this.progress = (float) Math.max(0.0, 1.0 - t);
			}
		}
	}

	/**
	 * Renders the book through its 3D cover-unfold / cover-fold transition.
	 * {@code renderOpenBook} draws the normal open 2-page book inside the current transform/scissor.
	 */
	public void renderAnimatedBook(
			GuiDraw graphics,
			Font font,
			DraftCLayout layout,
			BookCoverStyle coverStyle,
			PaperStyle paperStyle,
			String bookTitle,
			Runnable renderOpenBook) {
		if (layout == null) {
			return;
		}
		if (this.mode == Mode.IDLE || this.progress >= 0.995f) {
			renderOpenBook.run();
			return;
		}

		Rect bc = layout.bookCover();
		int spineX = layout.spine().x() + layout.spine().width() / 2;
		int halfW = Math.max(24, bc.right() - spineX);
		int coverH = bc.height();

		// Smoothly ease open/close progress (0 = closed, 1 = fully open)
		float eased = easeInOutCubic(this.progress);

		// Slide & subtle scale as the closed book leaves/returns to the shelf or desk
		float travel = 1.0f - eased;
		float slideX = this.shelfOrigin
				? -travel * Math.min(180.0f, Math.max(70.0f, bc.x() + halfW * 0.45f))
				: 0.0f;
		float slideY = this.shelfOrigin ? travel * 10.0f : travel * 16.0f;
		float scale = 0.86f + 0.14f * eased;
		// When closed (eased -> 0), center the single-half closed cover horizontally at bc center
		float closedCenterShift = -halfW * 0.5f * (1.0f - Math.min(1.0f, eased / 0.35f));

		float pivotX = spineX;
		float pivotY = bc.y() + coverH / 2.0f;

		graphics.pushPose();
		try {
			graphics.translate(pivotX + slideX + closedCenterShift, pivotY + slideY);
			if (Math.abs(scale - 1.0f) > 0.0005f) {
				graphics.scale(scale, scale);
			}
			graphics.translate(-pivotX, -pivotY);

			// Phase 1: Book is closed (eased <= 0.14) — render solid closed front cover
			if (eased <= 0.14f) {
				drawClosedCover(graphics, font, spineX, bc.y(), halfW, coverH, coverStyle, bookTitle, 1.0f);
				return;
			}

			// Phase 2: 3D front cover swings around the spine from right (0 rad) to left (PI rad)
			float foldU = Math.max(0.0f, Math.min(1.0f, (eased - 0.14f) / 0.86f));
			double theta = foldU * Math.PI;
			double cosT = Math.cos(theta);
			double sinT = Math.sin(theta);
			int flapW = Math.max(3, (int) Math.round(halfW * Math.abs(cosT)));

			// 1. Always render the right half of the open spread underneath the lifting cover
			//    and reveal the left half progressively as the cover swings past 90° (cosT < 0)
			int revealLeft = cosT >= 0.0 ? spineX : Math.max(bc.x() - 6, spineX - flapW);
			// Note: scissor operates in screen space, so when scaled/translated we only use
			// scissor when near-identity; otherwise draw the open book and cover the closed side cleanly.
			boolean canScissor = Math.abs(slideX) < 1.0f && Math.abs(slideY) < 1.0f && Math.abs(scale - 1.0f) < 0.01f;
			if (canScissor) {
				graphics.enableScissor(revealLeft, bc.y() - 6, bc.right() + 6, bc.bottom() + 6);
				try {
					renderOpenBook.run();
				} finally {
					graphics.disableScissor();
				}
			} else {
				// Render the full open book once past 45% open, or draw the right-half cover base while closed
				if (foldU > 0.45f) {
					renderOpenBook.run();
				} else {
					drawRightHalfOpenBase(graphics, spineX, bc.y(), halfW, coverH, coverStyle, paperStyle);
				}
			}

			// 2. Soft cast shadow from the raised cover onto the underlying page
			int shadowW = Math.max(4, (int) Math.round(halfW * 0.22 * sinT));
			int shadowAlpha = (int) Math.round(96.0 * sinT);
			if (cosT >= 0.0) {
				// Flap on right side casting shadow leftward/rightward onto right page
				int sx0 = spineX + flapW;
				int sx1 = Math.min(bc.right(), sx0 + shadowW);
				if (sx1 > sx0) {
					drawHorizontalFadeShadow(graphics, sx0, bc.y() + 4, sx1 - sx0, coverH - 8, shadowAlpha, true);
				}
			} else {
				// Flap on left side casting shadow onto left page
				int sx1 = spineX - flapW;
				int sx0 = Math.max(bc.x(), sx1 - shadowW);
				if (sx1 > sx0) {
					drawHorizontalFadeShadow(graphics, sx0, bc.y() + 4, sx1 - sx0, coverH - 8, shadowAlpha, false);
				}
			}

			// 3. Draw the foreshortened 3D swinging cover flap
			if (cosT >= 0.0) {
				// Outer front cover facing viewer (right side of spine)
				drawClosedCover(graphics, font, spineX, bc.y(), flapW, coverH, coverStyle,
						flapW > 52 ? bookTitle : "", (float) cosT);
			} else {
				// Inner cover / first page facing viewer (left side of spine)
				int fx = spineX - flapW;
				int bg = paperStyle != null ? paperStyle.paperBg() : SlateTheme.PAGE_PAPER_BG;
				int border = coverStyle != null ? coverStyle.coverBg() : SlateTheme.BOOK_COVER_BG;
				int trim = coverStyle != null ? coverStyle.trimColor() : SlateTheme.BOOK_COVER_TRIM;
				// Subtle shading darker near 90° upright, brightening as it lies flat
				int shadeAlpha = (int) Math.round(70.0 * sinT);
				graphics.fill(fx, bc.y(), spineX, bc.bottom(), border);
				graphics.outline(fx, bc.y(), flapW, coverH, trim);
				if (flapW > 8) {
					graphics.fill(fx + 4, bc.y() + 4, spineX - 2, bc.bottom() - 4, bg);
				}
				if (shadeAlpha > 2) {
					graphics.fill(fx, bc.y(), spineX, bc.bottom(), (shadeAlpha << 24));
				}
			}

			// 4. Crisp spine crease highlight along the hinge
			int hingeAlpha = (int) Math.round(110.0 * sinT);
			graphics.fill(spineX - 2, bc.y() + 2, spineX + 2, bc.bottom() - 2, (hingeAlpha << 24));
		} finally {
			graphics.popPose();
		}
	}

	private static void drawRightHalfOpenBase(
			GuiDraw graphics,
			int spineX,
			int y,
			int halfW,
			int h,
			BookCoverStyle coverStyle,
			PaperStyle paperStyle) {
		int coverBg = coverStyle != null ? coverStyle.coverBg() : SlateTheme.BOOK_COVER_BG;
		int trim = coverStyle != null ? coverStyle.trimColor() : SlateTheme.BOOK_COVER_TRIM;
		int paperBg = paperStyle != null ? paperStyle.paperBg() : SlateTheme.PAGE_PAPER_BG;
		int edge = paperStyle != null ? paperStyle.edge1() : SlateTheme.PAGE_EDGE_1;
		graphics.fill(spineX + 4, y + 5, spineX + halfW + 4, y + h + 5, 0x44000000);
		graphics.fill(spineX, y, spineX + halfW, y + h, coverBg);
		graphics.outline(spineX, y, halfW, h, trim);
		if (halfW > 12) {
			graphics.fill(spineX + 3, y + 6, spineX + halfW - 6, y + h - 6, edge);
			graphics.fill(spineX + 3, y + 5, spineX + halfW - 8, y + h - 7, paperBg);
		}
	}

	private static void drawClosedCover(
			GuiDraw graphics,
			Font font,
			int x,
			int y,
			int w,
			int h,
			BookCoverStyle coverStyle,
			String title,
			float foreshorten) {
		int bg = coverStyle != null ? coverStyle.coverBg() : SlateTheme.BOOK_COVER_BG;
		int trim = coverStyle != null ? coverStyle.trimColor() : SlateTheme.BOOK_COVER_TRIM;
		int spineBand = darken(bg, 0.75f);

		// Drop shadow
		graphics.fill(x + 4, y + 5, x + w + 4, y + h + 5, 0x55000000);
		// Cover body
		graphics.fill(x, y, x + w, y + h, bg);
		graphics.outline(x, y, w, h, trim);
		// Spine binding strip on left edge
		int bandW = Math.max(3, Math.min(12, w / 8));
		graphics.fill(x + 1, y + 1, x + 1 + bandW, y + h - 1, spineBand);
		// Gold inner frame & decorative corner brackets when wide enough
		if (w > 24 && h > 28) {
			int pad = Math.min(10, w / 8);
			graphics.outline(x + bandW + pad / 2, y + 8, Math.max(4, w - bandW - pad), h - 16,
					SlateTheme.withAlpha(trim, 0x99));
		}
		// Slight darkening as cover tilts upright
		int tiltDark = (int) Math.round(64.0 * (1.0f - Math.max(0.0f, Math.min(1.0f, foreshorten))));
		if (tiltDark > 2) {
			graphics.fill(x, y, x + w, y + h, (tiltDark << 24));
		}
		// Title plaque on front cover
		if (font != null && title != null && !title.isBlank() && w > 54) {
			int plaqueX = x + bandW + 8;
			int plaqueW = w - bandW - 16;
			int plaqueY = y + h / 3;
			int plaqueH = 22;
			graphics.fill(plaqueX, plaqueY, plaqueX + plaqueW, plaqueY + plaqueH, 0x55000000);
			graphics.outline(plaqueX, plaqueY, plaqueW, plaqueH, SlateTheme.withAlpha(trim, 0xCC));
			String shown = SlateTheme.ellipsize(font, title, plaqueW - 8);
			graphics.text(font, shown, plaqueX + (plaqueW - font.width(shown)) / 2, plaqueY + 7, 0xFFFEF3C7, true);
		}
	}

	private static void drawHorizontalFadeShadow(
			GuiDraw graphics,
			int x,
			int y,
			int w,
			int h,
			int maxAlpha,
			boolean fadeRight) {
		int bands = Math.min(6, Math.max(1, w));
		for (int i = 0; i < bands; i++) {
			int bx0 = x + (w * i) / bands;
			int bx1 = x + (w * (i + 1)) / bands;
			if (bx1 <= bx0) {
				continue;
			}
			float frac = (i + 0.5f) / bands;
			float strength = fadeRight ? (1.0f - frac) : frac;
			int a = Math.max(0, Math.min(255, Math.round(maxAlpha * strength * strength)));
			if (a > 2) {
				graphics.fill(bx0, y, bx1, y + h, a << 24);
			}
		}
	}

	private static int darken(int argb, float factor) {
		int a = (argb >>> 24) & 0xFF;
		int r = Math.max(0, Math.min(255, Math.round(((argb >>> 16) & 0xFF) * factor)));
		int g = Math.max(0, Math.min(255, Math.round(((argb >>> 8) & 0xFF) * factor)));
		int b = Math.max(0, Math.min(255, Math.round((argb & 0xFF) * factor)));
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static float easeInOutCubic(float t) {
		float c = Math.max(0.0f, Math.min(1.0f, t));
		return c < 0.5f ? 4.0f * c * c * c : 1.0f - (float) Math.pow(-2.0 * c + 2.0, 3.0) / 2.0f;
	}
}
