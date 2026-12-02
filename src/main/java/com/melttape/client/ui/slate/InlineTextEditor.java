package com.melttape.client.ui.slate;

import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Lightweight Slate-themed modal input overlay for renaming entries, stories,
 * and editing scrapbook widget text/titles inline.
 */
public final class InlineTextEditor {
	private boolean active = false;
	private Component title = Component.empty();
	private String buffer = "";
	private int maxLength = 120;
	private Consumer<String> onCommit;

	private Rect cardRect = new Rect(0, 0, 0, 0);
	private Rect saveBtnRect = new Rect(0, 0, 0, 0);
	private Rect cancelBtnRect = new Rect(0, 0, 0, 0);

	public boolean isActive() {
		return this.active;
	}

	public void open(Component title, String initialValue, int maxLength, Consumer<String> onCommit) {
		this.title = title != null ? title : Component.empty();
		String init = initialValue != null ? initialValue : "";
		this.maxLength = Math.max(1, maxLength);
		this.buffer = init.length() > this.maxLength ? init.substring(0, this.maxLength) : init;
		this.onCommit = onCommit;
		this.active = true;
	}

	public void close() {
		this.active = false;
		this.onCommit = null;
		this.buffer = "";
	}

	private void commit() {
		Consumer<String> cb = this.onCommit;
		String val = this.buffer;
		close();
		if (cb != null) {
			cb.accept(val);
		}
	}

	public void render(GuiGraphicsExtractor graphics, Font font, int screenW, int screenH, int mouseX, int mouseY) {
		if (!this.active) {
			return;
		}
		graphics.fill(0, 0, screenW, screenH, 0x88000000);

		int cardW = Math.min(260, Math.max(160, screenW - 24));
		int cardH = 68;
		int cx = (screenW - cardW) / 2;
		int cy = (screenH - cardH) / 2;
		this.cardRect = new Rect(cx, cy, cardW, cardH);

		graphics.fill(cx + 2, cy + 3, cx + cardW + 2, cy + cardH + 3, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, cx, cy, cardW, cardH, SlateTheme.SURFACE_BG, SlateTheme.ACCENT_CYAN);

		SlateTheme.drawText(
				graphics, font,
				SlateTheme.ellipsize(font, this.title, cardW - 14),
				cx + 7, cy + 6, SlateTheme.TEXT_PRIMARY);

		int boxX = cx + 7;
		int boxY = cy + 19;
		int boxW = cardW - 14;
		int boxH = 16;
		SlateTheme.drawCard(graphics, boxX, boxY, boxW, boxH, SlateTheme.INPUT_BG, SlateTheme.ACCENT_CYAN);

		String displayText = this.buffer + "_";
		if (font.width(displayText) > boxW - 8) {
			int len = displayText.length();
			while (len > 1 && font.width(displayText) > boxW - 8) {
				displayText = displayText.substring(1);
				len = displayText.length();
			}
		}
		SlateTheme.drawText(graphics, font, displayText, boxX + 4, boxY + 4, SlateTheme.TEXT_PRIMARY);

		SlateTheme.drawText(
				graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.editor.hint"), cardW - 110),
				cx + 7, cy + 46, SlateTheme.TEXT_MUTED);

		int btnH = 15;
		int btnY = cy + cardH - btnH - 6;
		int btnW = 46;
		this.saveBtnRect = new Rect(cx + cardW - btnW - 7, btnY, btnW, btnH);
		this.cancelBtnRect = new Rect(this.saveBtnRect.x() - btnW - 4, btnY, btnW, btnH);

		boolean hoverCancel = this.cancelBtnRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.cancelBtnRect.x(), this.cancelBtnRect.y(), btnW, btnH,
				hoverCancel ? SlateTheme.SURFACE_HOVER : SlateTheme.INPUT_BG, SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(
				graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.editor.cancel"), btnW - 6),
				this.cancelBtnRect.x() + btnW / 2, btnY + 4, SlateTheme.TEXT_SECONDARY);

		boolean hoverSave = this.saveBtnRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.saveBtnRect.x(), this.saveBtnRect.y(), btnW, btnH,
				hoverSave ? SlateTheme.ACCENT_FILL_HOVER : SlateTheme.ACCENT_FILL, SlateTheme.ACCENT_CYAN);
		SlateTheme.drawCenteredText(
				graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.editor.save"), btnW - 6),
				this.saveBtnRect.x() + btnW / 2, btnY + 4, SlateTheme.ACCENT_CYAN);
	}

	public boolean mouseClicked(double mx, double my, int button) {
		if (!this.active) {
			return false;
		}
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			if (this.saveBtnRect.contains(mx, my)) {
				commit();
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

	public boolean keyPressed(int keyCode) {
		if (!this.active) {
			return false;
		}
		if (keyCode == InputConstants.KEY_ESCAPE) {
			close();
			return true;
		}
		if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
			commit();
			return true;
		}
		if (keyCode == InputConstants.KEY_BACKSPACE && !this.buffer.isEmpty()) {
			this.buffer = this.buffer.substring(0, this.buffer.length() - 1);
			return true;
		}
		return true;
	}

	public boolean charTyped(String ch) {
		if (!this.active) {
			return false;
		}
		if (ch != null && !ch.isEmpty() && this.buffer.length() < this.maxLength) {
			int remaining = this.maxLength - this.buffer.length();
			this.buffer += ch.length() > remaining ? ch.substring(0, remaining) : ch;
		}
		return true;
	}
}
