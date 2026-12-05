package com.melttape.client.ui.slate;

import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.scrapbook.TextWrapHelper;
import com.melttape.core.scrapbook.TextWrapHelper.CursorPosition;
import com.melttape.core.scrapbook.TextWrapHelper.WrappedLine;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * Native in-place & modal text editor supporting MC 26.3 SDL3 text-input focus,
 * cursor navigation, multiline Shift+Enter, and Ctrl+V clipboard paste.
 */
public final class InlineTextEditor {
	private boolean active = false;
	private boolean inPlace = false;
	private boolean multiline = false;
	private boolean allSelected = false;
	private Screen ownerScreen;
	private Component title = Component.empty();
	private String buffer = "";
	private int cursorPos = 0;
	private int maxLength = 120;
	private Rect anchorRect = new Rect(0, 0, 0, 0);
	private PaperStyle paperStyle = PaperStyle.PARCHMENT;
	private Consumer<String> onCommit;

	private Rect cardRect = new Rect(0, 0, 0, 0);
	private Rect saveBtnRect = new Rect(0, 0, 0, 0);
	private Rect cancelBtnRect = new Rect(0, 0, 0, 0);

	public boolean isActive() {
		return this.active;
	}

	public void open(Component title, String initialValue, int maxLength, Consumer<String> onCommit) {
		open(null, title, initialValue, maxLength, onCommit);
	}

	public void open(Screen owner, Component title, String initialValue, int maxLength, Consumer<String> onCommit) {
		this.ownerScreen = owner;
		this.inPlace = false;
		this.multiline = false;
		this.allSelected = false;
		this.title = title != null ? title : Component.empty();
		String init = initialValue != null ? initialValue : "";
		this.maxLength = Math.max(1, maxLength);
		this.buffer = init.length() > this.maxLength ? init.substring(0, this.maxLength) : init;
		this.cursorPos = this.buffer.length();
		this.onCommit = onCommit;
		this.active = true;
		setSdlTextInputFocus(owner, true);
	}

	public void openInPlace(
			Screen owner,
			Rect anchorRect,
			PaperStyle paper,
			String initialValue,
			int maxLength,
			boolean multiline,
			Consumer<String> onCommit) {
		this.ownerScreen = owner;
		this.inPlace = true;
		this.multiline = multiline;
		this.allSelected = false;
		this.paperStyle = paper != null ? paper : PaperStyle.PARCHMENT;
		this.anchorRect = anchorRect != null ? anchorRect : new Rect(40, 40, 120, 20);
		String init = initialValue != null ? initialValue : "";
		this.maxLength = Math.max(1, maxLength);
		this.buffer = init.length() > this.maxLength ? init.substring(0, this.maxLength) : init;
		this.cursorPos = this.buffer.length();
		this.onCommit = onCommit;
		this.active = true;
		setSdlTextInputFocus(owner, true);
	}

	public void close() {
		Screen owner = this.ownerScreen;
		this.active = false;
		this.inPlace = false;
		this.allSelected = false;
		this.onCommit = null;
		this.buffer = "";
		this.cursorPos = 0;
		this.ownerScreen = null;
		setSdlTextInputFocus(owner, false);
	}

	private static void setSdlTextInputFocus(Screen owner, boolean focused) {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && owner != null) {
			mc.onTextInputFocusChange(owner, focused);
		}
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
		if (this.inPlace) {
			renderInPlace(graphics, font, screenW, screenH);
		} else {
			renderModal(graphics, font, screenW, screenH, mouseX, mouseY);
		}
	}

	private void renderInPlace(GuiGraphicsExtractor graphics, Font font, int screenW, int screenH) {
		int w = Math.max(76, Math.min(screenW - 12, this.anchorRect.width()));
		int h = Math.max(this.multiline ? 38 : 16, Math.min(screenH - 12, this.anchorRect.height()));
		int x = Math.max(6, Math.min(screenW - w - 6, this.anchorRect.x()));
		int y = Math.max(6, Math.min(screenH - h - 6, this.anchorRect.y()));
		this.cardRect = new Rect(x, y, w, h);

		graphics.fill(x + 1, y + 1, x + w + 2, y + h + 2, 0x44000000);
		SlateTheme.drawCard(graphics, x, y, w, h, this.paperStyle.cardBg(), SlateTheme.ACCENT_CYAN);

		boolean showCaret = ((System.currentTimeMillis() / 450L) % 2L) == 0L;
		String withCaret = buildCaretString(showCaret);
		boolean shadow = !this.paperStyle.isLight();
		int inkColor = this.paperStyle.textPrimary();

		if (this.multiline) {
			int maxLineW = Math.max(16, w - 8);
			List<WrappedLine> wrapped = TextWrapHelper.wrap(this.buffer, maxLineW, font::width);
			CursorPosition cursor = TextWrapHelper.locateCursor(wrapped, this.cursorPos);
			int lineStep = font.lineHeight + 2;
			int visibleLines = Math.max(1, (h - 6) / lineStep);
			int firstVisible = Math.max(0, Math.min(cursor.lineIndex() - visibleLines + 1,
					Math.max(0, wrapped.size() - visibleLines)));

			int ty = y + 4;
			for (int i = firstVisible; i < wrapped.size(); i++) {
				if (ty + font.lineHeight > y + h - 2) {
					break;
				}
				String lineText = wrapped.get(i).text();
				if (this.allSelected && !this.buffer.isEmpty()) {
					int selW = Math.max(4, font.width(lineText));
					graphics.fill(x + 3, ty, Math.min(x + w - 3, x + 5 + selW), ty + font.lineHeight, 0x4438BDF8);
				}
				graphics.text(font, lineText, x + 4, ty, inkColor, shadow);
				if (showCaret && i == cursor.lineIndex()) {
					int col = Math.max(0, Math.min(lineText.length(), cursor.column()));
					int caretX = Math.min(x + w - 4, x + 4 + font.width(lineText.substring(0, col)));
					graphics.fill(caretX, ty - 1, caretX + 1, ty + font.lineHeight, SlateTheme.ACCENT_CYAN);
				}
				ty += lineStep;
			}
		} else {
			String single = withCaret.replace('\n', ' ');
			while (single.length() > 1 && font.width(single) > w - 8) {
				single = single.substring(1);
			}
			int ty = y + Math.max(2, (h - font.lineHeight) / 2);
			if (this.allSelected && !this.buffer.isEmpty()) {
				graphics.fill(x + 3, ty, Math.min(x + w - 3, x + 5 + font.width(single)), ty + font.lineHeight, 0x4438BDF8);
			}
			graphics.text(font, single, x + 4, ty, inkColor, shadow);
		}
	}

	private void renderModal(GuiGraphicsExtractor graphics, Font font, int screenW, int screenH, int mouseX, int mouseY) {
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

		boolean showCaret = ((System.currentTimeMillis() / 450L) % 2L) == 0L;
		String displayText = buildCaretString(showCaret);
		if (font.width(displayText) > boxW - 8) {
			while (displayText.length() > 1 && font.width(displayText) > boxW - 8) {
				displayText = displayText.substring(1);
			}
		}
		if (this.allSelected && !this.buffer.isEmpty()) {
			graphics.fill(boxX + 3, boxY + 3, Math.min(boxX + boxW - 3, boxX + 5 + font.width(displayText)),
					boxY + 3 + font.lineHeight, 0x4438BDF8);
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

	private String buildCaretString(boolean showCaret) {
		int pos = Math.max(0, Math.min(this.buffer.length(), this.cursorPos));
		String caret = showCaret ? "|" : "";
		return this.buffer.substring(0, pos) + caret + this.buffer.substring(pos);
	}

	public boolean mouseClicked(double mx, double my, int button) {
		if (!this.active) {
			return false;
		}
		if (!this.inPlace && button == InputConstants.MOUSE_BUTTON_LEFT) {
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
			if (this.inPlace) {
				commit();
			} else {
				close();
			}
		}
		return true;
	}

	public boolean keyPressed(KeyEvent event) {
		if (!this.active) {
			return false;
		}
		int keyCode = event.key();
		boolean shift = (event.modifiers() & 1) != 0;
		boolean ctrl = (event.modifiers() & 2) != 0;

		if (keyCode == InputConstants.KEY_ESCAPE) {
			close();
			return true;
		}
		if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
			if (this.multiline && shift) {
				insertText("\n");
			} else {
				commit();
			}
			return true;
		}
		if (keyCode == InputConstants.KEY_LEFT) {
			this.allSelected = false;
			this.cursorPos = Math.max(0, this.cursorPos - 1);
			return true;
		}
		if (keyCode == InputConstants.KEY_RIGHT) {
			this.allSelected = false;
			this.cursorPos = Math.min(this.buffer.length(), this.cursorPos + 1);
			return true;
		}
		if (keyCode == InputConstants.KEY_HOME) {
			this.allSelected = false;
			this.cursorPos = 0;
			return true;
		}
		if (keyCode == InputConstants.KEY_END) {
			this.allSelected = false;
			this.cursorPos = this.buffer.length();
			return true;
		}
		if (keyCode == InputConstants.KEY_BACKSPACE) {
			if (this.allSelected) {
				this.buffer = "";
				this.cursorPos = 0;
				this.allSelected = false;
			} else if (this.cursorPos > 0) {
				this.buffer = this.buffer.substring(0, this.cursorPos - 1) + this.buffer.substring(this.cursorPos);
				this.cursorPos--;
			}
			return true;
		}
		if (keyCode == InputConstants.KEY_DELETE) {
			if (this.allSelected) {
				this.buffer = "";
				this.cursorPos = 0;
				this.allSelected = false;
			} else if (this.cursorPos < this.buffer.length()) {
				this.buffer = this.buffer.substring(0, this.cursorPos) + this.buffer.substring(this.cursorPos + 1);
			}
			return true;
		}
		if (ctrl && keyCode == InputConstants.KEY_A) {
			this.allSelected = true;
			this.cursorPos = this.buffer.length();
			return true;
		}
		if (ctrl && keyCode == InputConstants.KEY_V) {
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.keyboardHandler != null) {
				String clip = mc.keyboardHandler.getClipboard();
				if (clip != null && !clip.isEmpty()) {
					String clean = clip.replace("\r", "");
					if (!this.multiline) {
						clean = clean.replace('\n', ' ');
					}
					insertText(clean);
				}
			}
			return true;
		}
		return true;
	}

	public boolean charTyped(String ch) {
		if (!this.active) {
			return false;
		}
		if (ch != null && !ch.isEmpty()) {
			insertText(ch);
		}
		return true;
	}

	private void insertText(String text) {
		if (this.allSelected) {
			this.buffer = "";
			this.cursorPos = 0;
			this.allSelected = false;
		}
		int remaining = this.maxLength - this.buffer.length();
		if (remaining <= 0) {
			return;
		}
		String added = text.length() > remaining ? text.substring(0, remaining) : text;
		int pos = Math.max(0, Math.min(this.buffer.length(), this.cursorPos));
		this.buffer = this.buffer.substring(0, pos) + added + this.buffer.substring(pos);
		this.cursorPos = pos + added.length();
	}
}
