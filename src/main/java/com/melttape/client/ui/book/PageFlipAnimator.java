package com.melttape.client.ui.book;

import com.melttape.client.ui.media.JournalSounds;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.PaperStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * High-refresh-rate (nanoTime) 3D-projected page-turn animation across the open 2-page spread.
 * Uses cubic ease-in-out timing and cosine foreshortening around the book spine with multi-band
 * soft shading and cast shadows so page flips feel fluid and tactile at 60–240+ FPS.
 */
public final class PageFlipAnimator {
	private static final double DURATION_NANOS = 360_000_000.0; // 360ms smooth turn
	private static final int GRADIENT_BANDS = 14;

	private boolean active = false;
	private long startNanos = 0L;
	private int direction = 1;

	public boolean isActive() {
		return this.active;
	}

	public void trigger(int direction) {
		this.direction = direction >= 0 ? 1 : -1;
		this.startNanos = System.nanoTime();
		this.active = true;
		JournalSounds.playPageTurn();
	}

	public void tick(long dtMs) {
		if (!this.active) {
			return;
		}
		if (System.nanoTime() - this.startNanos >= DURATION_NANOS) {
			this.active = false;
		}
	}

	public void render(GuiGraphicsExtractor graphics, DraftCLayout layout, PaperStyle paper) {
		if (!this.active || layout == null) {
			return;
		}
		double raw = (System.nanoTime() - this.startNanos) / DURATION_NANOS;
		if (raw >= 1.0) {
			this.active = false;
			return;
		}
		raw = Math.max(0.0, raw);

		// Smooth cubic ease-in-out (gentle lift -> fluid sweep across spine -> soft settle)
		double t = raw < 0.5
				? 4.0 * raw * raw * raw
				: 1.0 - Math.pow(-2.0 * raw + 2.0, 3.0) / 2.0;

		Rect left = layout.leftPage();
		Rect right = layout.rightPage();
		int spreadLeft = left.x();
		int spreadRight = right.right();
		int topY = left.y();
		int botY = left.bottom();
		int totalW = spreadRight - spreadLeft;
		if (totalW <= 16 || botY <= topY) {
			return;
		}

		double spineX = (left.right() + right.x()) * 0.5;
		double halfW = totalW * 0.5;

		// Angle sweeps 0 -> PI for forward (+1, right-to-left) and PI -> 0 for backward (-1, left-to-right)
		double angle = this.direction > 0 ? Math.PI * t : Math.PI * (1.0 - t);
		double cosA = Math.cos(angle); // +1 at right edge, 0 at spine, -1 at left edge
		double sinA = Math.sin(angle); // 0 at rest, 1 upright at spine

		int edgeX = (int) Math.round(spineX + cosA * halfW);
		edgeX = Math.max(spreadLeft, Math.min(spreadRight, edgeX));
		int spineXi = (int) Math.round(spineX);

		// Smooth fade-in/fade-out envelope so start & end never pop abruptly
		double fadeEnv = Math.sin(Math.PI * raw);
		double softEnv = Math.pow(fadeEnv, 0.72);

		int basePaperRgb = paper != null ? (paper.paperBg() & 0x00FFFFFF) : 0xF5EFE0;
		boolean isLight = paper == null || paper.isLight();

		graphics.enableScissor(spreadLeft, topY, spreadRight, botY);

		// 1. Soft cast shadow falling onto the page underneath the turning leaf
		int castShadowLen = Math.max(10, (int) Math.round(halfW * (0.28 * sinA + 0.08)));
		int maxCastAlpha = (int) Math.round((isLight ? 0x42 : 0x58) * softEnv * (0.45 + 0.55 * sinA));
		if (cosA >= 0.0) {
			// Leaf is on the right half -> shadow casts to the right of edgeX
			drawHorizontalGradient(graphics, edgeX, Math.min(spreadRight, edgeX + castShadowLen),
					topY, botY, 0x000000, maxCastAlpha, 0);
		} else {
			// Leaf is on the left half -> shadow casts to the left of edgeX
			drawHorizontalGradient(graphics, Math.max(spreadLeft, edgeX - castShadowLen), edgeX,
					topY, botY, 0x000000, 0, maxCastAlpha);
		}

		// 2. Turning paper leaf between spineX and edgeX with subtle curved shading
		int leafLeft = Math.min(spineXi, edgeX);
		int leafRight = Math.max(spineXi, edgeX);
		int leafW = leafRight - leafLeft;
		if (leafW >= 2) {
			// Leaf opacity peaks in the middle of the turn and softly dissolves as it lands
			double leafOpacity = Math.min(0.88, (0.25 + 0.65 * sinA) * Math.pow(fadeEnv, 0.45));
			int leafAlpha = (int) Math.round(255.0 * leafOpacity);

			// Slight warm/cool paper tint with curved cylinder lighting (brighter near outer curl, shaded near spine)
			int spineShadeAlpha = (int) Math.round((isLight ? 0x3A : 0x52) * softEnv);
			int curlHighlightAlpha = (int) Math.round((isLight ? 0x44 : 0x2A) * sinA * softEnv);

			graphics.fill(leafLeft, topY, leafRight, botY, (leafAlpha << 24) | basePaperRgb);

			// Curved paper shading from spine toward outer edge
			int shadeW = Math.max(4, leafW / 2);
			int highlightW = Math.max(3, Math.min(16, leafW / 4));
			if (cosA >= 0.0) {
				drawHorizontalGradient(graphics, leafLeft, Math.min(leafRight, leafLeft + shadeW),
						topY, botY, 0x000000, spineShadeAlpha, 0);
				drawHorizontalGradient(graphics, Math.max(leafLeft, leafRight - highlightW), leafRight,
						topY, botY, 0xFFFFFF, 0, curlHighlightAlpha);
			} else {
				drawHorizontalGradient(graphics, Math.max(leafLeft, leafRight - shadeW), leafRight,
						topY, botY, 0x000000, 0, spineShadeAlpha);
				drawHorizontalGradient(graphics, leafLeft, Math.min(leafRight, leafLeft + highlightW),
						topY, botY, 0xFFFFFF, curlHighlightAlpha, 0);
			}

			// Crisp 1px paper edge rim
			int rimAlpha = (int) Math.round((isLight ? 0x55 : 0x44) * softEnv);
			int rimColor = (rimAlpha << 24) | (isLight ? 0x8B7355 : 0x94A3B8);
			graphics.fill(edgeX, topY, Math.min(spreadRight, edgeX + 1), botY, rimColor);
		}

		// 3. Subtle spine crease darkening as the leaf stands upright over the binding
		int spineCreaseAlpha = (int) Math.round((isLight ? 0x28 : 0x36) * sinA * softEnv);
		if (spineCreaseAlpha > 2) {
			drawHorizontalGradient(graphics, Math.max(spreadLeft, spineXi - 8), spineXi,
					topY, botY, 0x000000, 0, spineCreaseAlpha);
			drawHorizontalGradient(graphics, spineXi, Math.min(spreadRight, spineXi + 8),
					topY, botY, 0x000000, spineCreaseAlpha, 0);
		}

		graphics.disableScissor();
	}

	private static void drawHorizontalGradient(
			GuiGraphicsExtractor graphics,
			int x0,
			int x1,
			int y0,
			int y1,
			int rgb,
			int alphaStart,
			int alphaEnd) {
		int width = x1 - x0;
		if (width <= 0 || (alphaStart <= 0 && alphaEnd <= 0)) {
			return;
		}
		int bands = Math.min(GRADIENT_BANDS, width);
		for (int i = 0; i < bands; i++) {
			int bx0 = x0 + (width * i) / bands;
			int bx1 = x0 + (width * (i + 1)) / bands;
			if (bx1 <= bx0) {
				continue;
			}
			double frac = (i + 0.5) / bands;
			// Quadratic falloff makes shadows look noticeably softer than linear ramps
			double eased = alphaStart > alphaEnd
					? (1.0 - frac) * (1.0 - frac)
					: frac * frac;
			int a = alphaStart > alphaEnd
					? alphaEnd + (int) Math.round((alphaStart - alphaEnd) * eased)
					: alphaStart + (int) Math.round((alphaEnd - alphaStart) * eased);
			a = Math.max(0, Math.min(255, a));
			if (a > 0) {
				graphics.fill(bx0, y0, bx1, y1, (a << 24) | (rgb & 0x00FFFFFF));
			}
		}
	}
}
