package com.melttape.client.ui.book;

import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.slate.InlineTextEditor;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.ColorMath;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Floating full HSV color picker, hex input, presets, recent colors, and brush thickness selector.
 */
public final class InkColorPicker {
	private static final int[] PRESET_COLORS = {
			0xFF1E293B, 0xFFDC2626, 0xFFD97706, 0xFF0284C7,
			0xFF16A34A, 0xFF7C3AED, 0xFFEC4899, 0xFFF8FAFC
	};
	private static final float[] THICKNESS_OPTIONS = {1.0f, 2.0f, 4.0f, 6.0f};

	private record SwatchHit(Rect rect, int color) {
	}

	private boolean open = false;
	private float hueDeg = 32.0f;
	private float sat = 0.95f;
	private float val = 0.85f;
	private int activeColor = 0xFFD97706;
	private float brushThickness = 2.0f;
	private final List<Integer> recentColors = new ArrayList<>();

	private boolean draggingSv = false;
	private boolean draggingHue = false;

	private Rect anchorRect = new Rect(0, 0, 0, 0);
	private Rect pickerRect = new Rect(0, 0, 158, 164);
	private Rect svSquareRect = new Rect(0, 0, 0, 0);
	private Rect hueBarRect = new Rect(0, 0, 0, 0);
	private Rect hexFieldRect = new Rect(0, 0, 0, 0);
	private final Rect[] thicknessRects = new Rect[THICKNESS_OPTIONS.length];
	private final List<SwatchHit> swatchHits = new ArrayList<>();

	public InkColorPicker() {
		setColor(0xFFD97706);
	}

	public boolean isOpen() {
		return this.open;
	}

	public void open(Rect anchor) {
		this.anchorRect = anchor != null ? anchor : new Rect(200, 120, 17, 17);
		this.open = true;
		this.draggingSv = false;
		this.draggingHue = false;
	}

	public void close() {
		if (this.open) {
			recordRecentColor(this.activeColor);
		}
		this.open = false;
		this.draggingSv = false;
		this.draggingHue = false;
	}

	public int activeColor() {
		return this.activeColor;
	}

	public float brushThickness() {
		return this.brushThickness;
	}

	public void setColor(int argb) {
		int opaque = argb | 0xFF000000;
		this.activeColor = opaque;
		float[] hsv = ColorMath.rgbToHsv(opaque);
		this.hueDeg = hsv[0];
		this.sat = hsv[1];
		this.val = hsv[2];
	}

	public Rect pickerRect() {
		return this.pickerRect;
	}

	public Rect svSquareRect() {
		return this.svSquareRect;
	}

	public Rect hueBarRect() {
		return this.hueBarRect;
	}

	public Rect hexFieldRect() {
		return this.hexFieldRect;
	}

	public Rect thicknessRect(int index) {
		if (index < 0 || index >= this.thicknessRects.length || this.thicknessRects[index] == null) {
			return new Rect(0, 0, 0, 0);
		}
		return this.thicknessRects[index];
	}

	public void render(
			GuiGraphicsExtractor graphics,
			Font font,
			DraftCLayout layout,
			int mouseX,
			int mouseY) {
		if (!this.open) {
			return;
		}
		this.swatchHits.clear();

		int pad = 6;
		int w = 158;
		int h = 164;
		int rawX = this.anchorRect.x() - w - 5;
		int rawY = this.anchorRect.y() - h / 2 + this.anchorRect.height() / 2;
		int sx = Math.max(8, Math.min(layout.outerPanel().right() - w - 8, rawX));
		int sy = Math.max(8, Math.min(layout.outerPanel().bottom() - h - 8, rawY));
		this.pickerRect = new Rect(sx, sy, w, h);

		graphics.fill(sx + 2, sy + 2, sx + w + 2, sy + h + 2, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, sx, sy, w, h, SlateTheme.SURFACE_BG, SlateTheme.ACCENT_CYAN);

		// Header: Title + Preview swatch + Hex pill
		String hex = ColorMath.formatHex(this.activeColor);
		int hexW = Math.max(46, font.width(hex) + 8);
		this.hexFieldRect = new Rect(sx + w - pad - hexW, sy + 4, hexW, 12);
		boolean hoverHex = this.hexFieldRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.hexFieldRect.x(), this.hexFieldRect.y(),
				this.hexFieldRect.width(), this.hexFieldRect.height(),
				SlateTheme.INPUT_BG, hoverHex ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font, hex,
				this.hexFieldRect.x() + this.hexFieldRect.width() / 2,
				this.hexFieldRect.y() + 2, SlateTheme.TEXT_PRIMARY);

		Rect previewPill = new Rect(this.hexFieldRect.x() - 16, sy + 4, 13, 12);
		graphics.fill(previewPill.x(), previewPill.y(), previewPill.right(), previewPill.bottom(), this.activeColor);
		graphics.outline(previewPill.x(), previewPill.y(), previewPill.width(), previewPill.height(), SlateTheme.BORDER_HOVER);

		int titleMaxW = Math.max(24, previewPill.x() - (sx + pad) - 4);
		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.color.picker_title"), titleMaxW),
				sx + pad, sy + 6, SlateTheme.TEXT_MUTED);

		// 2D SV square + vertical Hue bar
		int svW = 122;
		int svH = 80;
		int svX = sx + pad;
		int svY = sy + 20;
		this.svSquareRect = new Rect(svX, svY, svW, svH);
		for (int py = 0; py < svH; py += 2) {
			float v = 1.0f - (py / (float) Math.max(1, svH - 2));
			for (int px = 0; px < svW; px += 2) {
				float s = px / (float) Math.max(1, svW - 2);
				int cellColor = ColorMath.hsvToRgb(this.hueDeg, s, v);
				graphics.fill(svX + px, svY + py, Math.min(svX + svW, svX + px + 2), Math.min(svY + svH, svY + py + 2), cellColor);
			}
		}
		graphics.outline(svX - 1, svY - 1, svW + 2, svH + 2, SlateTheme.BORDER_HOVER);

		int curX = svX + Math.round(this.sat * (svW - 1));
		int curY = svY + Math.round((1.0f - this.val) * (svH - 1));
		graphics.outline(curX - 3, curY - 3, 7, 7, 0xFF000000);
		graphics.outline(curX - 2, curY - 2, 5, 5, 0xFFFFFFFF);

		int hueX = svX + svW + 6;
		int hueW = 18;
		this.hueBarRect = new Rect(hueX, svY, hueW, svH);
		for (int py = 0; py < svH; py += 2) {
			float hDeg = (py / (float) Math.max(1, svH - 1)) * 360.0f;
			int barColor = ColorMath.hsvToRgb(hDeg, 1.0f, 1.0f);
			graphics.fill(hueX, svY + py, hueX + hueW, Math.min(svY + svH, svY + py + 2), barColor);
		}
		graphics.outline(hueX - 1, svY - 1, hueW + 2, svH + 2, SlateTheme.BORDER_HOVER);

		int hueMarkerY = svY + Math.round((this.hueDeg / 360.0f) * (svH - 1));
		graphics.fill(hueX - 2, hueMarkerY - 1, hueX + hueW + 2, hueMarkerY + 2, 0xFFFFFFFF);
		graphics.outline(hueX - 2, hueMarkerY - 1, hueW + 4, 3, 0xFF000000);

		// Brush thickness selector row
		int rowY = svY + svH + 6;
		String sizeLbl = Component.translatable("melt_tape.color.size").getString();
		SlateTheme.drawText(graphics, font, SlateTheme.ellipsize(font, sizeLbl, 46), sx + pad, rowY + 3, SlateTheme.TEXT_SECONDARY);
		int btnStartX = sx + w - pad - (THICKNESS_OPTIONS.length * 18 + (THICKNESS_OPTIONS.length - 1) * 4);
		int dotColor = ColorMath.isLightColor(SlateTheme.INPUT_BG)
				? (ColorMath.isLightColor(this.activeColor) ? 0xFF334155 : this.activeColor)
				: (ColorMath.isLightColor(this.activeColor) ? this.activeColor : 0xFFF8FAFC);
		for (int i = 0; i < THICKNESS_OPTIONS.length; i++) {
			float thick = THICKNESS_OPTIONS[i];
			Rect btn = new Rect(btnStartX + i * 22, rowY, 18, 14);
			this.thicknessRects[i] = btn;
			boolean active = Math.abs(this.brushThickness - thick) < 0.25f;
			boolean hover = btn.contains(mouseX, mouseY);
			SlateTheme.drawCard(graphics, btn.x(), btn.y(), btn.width(), btn.height(),
					active ? SlateTheme.SURFACE_ACTIVE : SlateTheme.INPUT_BG,
					active || hover ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
			SlateTheme.drawDot(graphics, btn.x() + btn.width() / 2, btn.y() + btn.height() / 2,
					Math.round(thick), active ? this.activeColor : dotColor);
		}

		// Preset ink swatches row (8 colors)
		rowY += 18;
		int swW = 16;
		int swH = 13;
		int swGap = 2;
		for (int i = 0; i < PRESET_COLORS.length; i++) {
			int color = PRESET_COLORS[i];
			Rect sw = new Rect(sx + pad + i * (swW + swGap), rowY, swW, swH);
			this.swatchHits.add(new SwatchHit(sw, color));
			boolean active = (this.activeColor & 0x00FFFFFF) == (color & 0x00FFFFFF);
			graphics.fill(sw.x(), sw.y(), sw.right(), sw.bottom(), color);
			graphics.outline(sw.x(), sw.y(), sw.width(), sw.height(),
					active ? 0xFFFFFFFF : (sw.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE));
		}

		// Recent custom colors row (8 slots)
		rowY += 17;
		for (int i = 0; i < 8; i++) {
			Rect sw = new Rect(sx + pad + i * (swW + swGap), rowY, swW, swH);
			if (i < this.recentColors.size()) {
				int color = this.recentColors.get(i);
				this.swatchHits.add(new SwatchHit(sw, color));
				boolean active = (this.activeColor & 0x00FFFFFF) == (color & 0x00FFFFFF);
				graphics.fill(sw.x(), sw.y(), sw.right(), sw.bottom(), color);
				graphics.outline(sw.x(), sw.y(), sw.width(), sw.height(),
						active ? 0xFFFFFFFF : (sw.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE));
			} else {
				SlateTheme.drawCard(graphics, sw.x(), sw.y(), sw.width(), sw.height(),
						SlateTheme.INPUT_BG, SlateTheme.withAlpha(SlateTheme.BORDER_SUBTLE, 0x55));
			}
		}
	}

	public boolean mouseClicked(
			double mouseX,
			double mouseY,
			int button,
			Screen owner,
			InlineTextEditor inlineEditor) {
		if (!this.open) {
			return false;
		}
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			close();
			return true;
		}

		if (this.svSquareRect.contains(mouseX, mouseY)) {
			this.draggingSv = true;
			updateSvFromMouse(mouseX, mouseY);
			return true;
		}
		if (this.hueBarRect.contains(mouseX, mouseY)) {
			this.draggingHue = true;
			updateHueFromMouse(mouseY);
			return true;
		}
		if (this.hexFieldRect.contains(mouseX, mouseY) && inlineEditor != null) {
			inlineEditor.open(
					owner,
					Component.translatable("melt_tape.color.hex_title"),
					ColorMath.formatHex(this.activeColor),
					12,
					raw -> {
						OptionalInt parsed = ColorMath.parseHex(raw);
						if (parsed.isPresent()) {
							setColor(parsed.getAsInt());
							recordRecentColor(this.activeColor);
							JournalSounds.playClick();
						}
					});
			return true;
		}
		for (int i = 0; i < THICKNESS_OPTIONS.length; i++) {
			Rect r = this.thicknessRects[i];
			if (r != null && r.contains(mouseX, mouseY)) {
				this.brushThickness = THICKNESS_OPTIONS[i];
				JournalSounds.playClick();
				return true;
			}
		}
		for (SwatchHit sw : this.swatchHits) {
			if (sw.rect().contains(mouseX, mouseY)) {
				setColor(sw.color());
				recordRecentColor(this.activeColor);
				JournalSounds.playClick();
				return true;
			}
		}
		if (this.pickerRect.contains(mouseX, mouseY)) {
			return true;
		}
		close();
		return true;
	}

	public boolean mouseDragged(double mouseX, double mouseY) {
		if (!this.open) {
			return false;
		}
		if (this.draggingSv) {
			updateSvFromMouse(mouseX, mouseY);
			return true;
		}
		if (this.draggingHue) {
			updateHueFromMouse(mouseY);
			return true;
		}
		return false;
	}

	public boolean mouseReleased() {
		if (!this.open) {
			return false;
		}
		if (this.draggingSv || this.draggingHue) {
			this.draggingSv = false;
			this.draggingHue = false;
			recordRecentColor(this.activeColor);
			return true;
		}
		return false;
	}

	private void updateSvFromMouse(double mouseX, double mouseY) {
		double u = (mouseX - this.svSquareRect.x()) / Math.max(1.0, this.svSquareRect.width() - 1.0);
		double v = (mouseY - this.svSquareRect.y()) / Math.max(1.0, this.svSquareRect.height() - 1.0);
		this.sat = (float) Math.max(0.0, Math.min(1.0, u));
		this.val = (float) Math.max(0.0, Math.min(1.0, 1.0 - v));
		this.activeColor = ColorMath.hsvToRgb(this.hueDeg, this.sat, this.val);
	}

	private void updateHueFromMouse(double mouseY) {
		double t = (mouseY - this.hueBarRect.y()) / Math.max(1.0, this.hueBarRect.height() - 1.0);
		this.hueDeg = (float) Math.max(0.0, Math.min(359.0, t * 360.0));
		this.activeColor = ColorMath.hsvToRgb(this.hueDeg, this.sat, this.val);
	}

	private void recordRecentColor(int argb) {
		int opaque = argb | 0xFF000000;
		for (int preset : PRESET_COLORS) {
			if ((preset & 0x00FFFFFF) == (opaque & 0x00FFFFFF)) {
				return;
			}
		}
		this.recentColors.removeIf(c -> (c & 0x00FFFFFF) == (opaque & 0x00FFFFFF));
		this.recentColors.add(0, opaque);
		while (this.recentColors.size() > 8) {
			this.recentColors.remove(this.recentColors.size() - 1);
		}
	}
}
