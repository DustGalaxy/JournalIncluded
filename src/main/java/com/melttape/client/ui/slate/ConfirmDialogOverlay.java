package com.melttape.client.ui.slate;

import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Modal confirmation dialog overlay matching {@link SlateTheme} without replacing the parent Screen.
 */
public final class ConfirmDialogOverlay {
	private boolean open = false;
	private Component title = Component.empty();
	private Component message = Component.empty();
	private Component confirmLabel = Component.empty();
	private Component cancelLabel = Component.empty();
	private boolean dangerConfirm = true;
	private Runnable onConfirm;

	private Rect cardRect = new Rect(0, 0, 0, 0);
	private Rect confirmBtnRect = new Rect(0, 0, 0, 0);
	private Rect cancelBtnRect = new Rect(0, 0, 0, 0);

	public boolean isOpen() {
		return this.open;
	}

	public Rect confirmBtnRect() {
		return this.confirmBtnRect;
	}

	public Rect cancelBtnRect() {
		return this.cancelBtnRect;
	}

	public void open(
			Component title,
			Component message,
			Component confirmLabel,
			Component cancelLabel,
			boolean dangerConfirm,
			Runnable onConfirm) {
		this.title = title != null ? title : Component.empty();
		this.message = message != null ? message : Component.empty();
		this.confirmLabel = confirmLabel != null ? confirmLabel : Component.translatable("melt_tape.confirm.delete");
		this.cancelLabel = cancelLabel != null ? cancelLabel : Component.translatable("melt_tape.confirm.cancel");
		this.dangerConfirm = dangerConfirm;
		this.onConfirm = onConfirm;
		this.open = true;
	}

	public void close() {
		this.open = false;
		this.onConfirm = null;
	}

	public void render(GuiGraphicsExtractor graphics, Font font, int screenW, int screenH, int mouseX, int mouseY) {
		if (!this.open) {
			return;
		}
		graphics.fill(0, 0, screenW, screenH, 0x88000000);

		int pad = 9;
		int cardW = Math.min(264, Math.max(180, screenW - 24));
		List<FormattedCharSequence> msgLines = font.split(this.message, Math.max(80, cardW - pad * 2));
		int lineSpacing = font.lineHeight + 2;
		int headerH = 16;
		int msgH = Math.max(1, msgLines.size()) * lineSpacing;
		int btnH = 16;
		int cardH = pad + headerH + 4 + msgH + 10 + btnH + pad;

		int cx = (screenW - cardW) / 2;
		int cy = (screenH - cardH) / 2;
		this.cardRect = new Rect(cx, cy, cardW, cardH);

		graphics.fill(cx + 2, cy + 3, cx + cardW + 2, cy + cardH + 3, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, cx, cy, cardW, cardH, SlateTheme.SURFACE_BG,
				this.dangerConfirm ? SlateTheme.DANGER : SlateTheme.ACCENT_CYAN);

		int titleColor = this.dangerConfirm ? SlateTheme.DANGER : SlateTheme.ACCENT_CYAN;
		graphics.fill(cx + 1, cy + 1, cx + cardW - 1, cy + 3, titleColor);

		SlateTheme.drawText(
				graphics, font,
				SlateTheme.ellipsize(font, this.title, cardW - pad * 2),
				cx + pad, cy + pad, SlateTheme.TEXT_PRIMARY);

		int ty = cy + pad + headerH;
		for (FormattedCharSequence line : msgLines) {
			graphics.text(font, line, cx + pad, ty, SlateTheme.TEXT_SECONDARY, SlateTheme.TEXT_SHADOW);
			ty += lineSpacing;
		}

		int btnY = cy + cardH - btnH - pad;
		int confirmW = Math.max(54, Math.min(96, font.width(this.confirmLabel) + 14));
		int cancelW = Math.max(54, Math.min(96, font.width(this.cancelLabel) + 14));
		this.confirmBtnRect = new Rect(cx + cardW - pad - confirmW, btnY, confirmW, btnH);
		this.cancelBtnRect = new Rect(this.confirmBtnRect.x() - 6 - cancelW, btnY, cancelW, btnH);

		boolean hoverCancel = this.cancelBtnRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.cancelBtnRect.x(), this.cancelBtnRect.y(), cancelW, btnH,
				hoverCancel ? SlateTheme.SURFACE_HOVER : SlateTheme.INPUT_BG,
				hoverCancel ? SlateTheme.BORDER_HOVER : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(
				graphics, font,
				SlateTheme.ellipsize(font, this.cancelLabel, cancelW - 6),
				this.cancelBtnRect.x() + cancelW / 2, btnY + 4, SlateTheme.TEXT_PRIMARY);

		boolean hoverConfirm = this.confirmBtnRect.contains(mouseX, mouseY);
		int confirmBg;
		int confirmBorder;
		int confirmText;
		if (this.dangerConfirm) {
			confirmBg = hoverConfirm ? 0xFFB91C1C : 0xFF991B1B;
			confirmBorder = hoverConfirm ? 0xFFFCA5A5 : SlateTheme.DANGER;
			confirmText = 0xFFFFFFFF;
		} else {
			confirmBg = hoverConfirm ? SlateTheme.ACCENT_FILL_HOVER : SlateTheme.ACCENT_FILL;
			confirmBorder = SlateTheme.ACCENT_CYAN;
			confirmText = SlateTheme.TEXT_PRIMARY;
		}
		SlateTheme.drawCard(graphics, this.confirmBtnRect.x(), this.confirmBtnRect.y(), confirmW, btnH,
				confirmBg, confirmBorder);
		String confirmEll = SlateTheme.ellipsize(font, this.confirmLabel, confirmW - 6);
		graphics.text(font, confirmEll,
				this.confirmBtnRect.x() + (confirmW - font.width(confirmEll)) / 2,
				btnY + 4, confirmText, true);
	}

	public boolean mouseClicked(double mx, double my, int button) {
		if (!this.open) {
			return false;
		}
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			if (this.confirmBtnRect.contains(mx, my)) {
				Runnable cb = this.onConfirm;
				close();
				if (cb != null) {
					cb.run();
				}
				return true;
			}
			if (this.cancelBtnRect.contains(mx, my)) {
				close();
				return true;
			}
		}
		if (!this.cardRect.contains(mx, my)) {
			close();
		}
		return true;
	}

	public boolean keyPressed(KeyEvent event) {
		if (!this.open) {
			return false;
		}
		int key = event.key();
		if (key == InputConstants.KEY_ESCAPE) {
			close();
			return true;
		}
		if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
			Runnable cb = this.onConfirm;
			close();
			if (cb != null) {
				cb.run();
			}
			return true;
		}
		return true;
	}
}
