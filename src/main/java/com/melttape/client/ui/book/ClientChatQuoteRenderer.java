package com.melttape.client.ui.book;

import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.capture.ChatQuoteBuffer;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.InkStampCatalog;
import com.melttape.core.scrapbook.PaperStyle;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Renders a clipped-paper chat quote widget on a scrapbook page with a colored
 * quote bar, wrapped quote text, and optional sender attribution.
 */
public final class ClientChatQuoteRenderer {
	private ClientChatQuoteRenderer() {
	}

	public static void renderChatQuoteWidget(
			GuiDraw graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			PaperStyle paper) {
		if (graphics == null || font == null || box == null || widget == null) {
			return;
		}
		Map<String, String> props = widget.properties != null ? widget.properties : Map.of();
		String text = props.getOrDefault("text", "").trim();
		if (text.isEmpty()) {
			text = "...";
		}
		String sender = props.getOrDefault("sender", "").trim();
		int accent = InkStampCatalog.parseInkColor(props.get("accentColor"), ChatQuoteBuffer.DEFAULT_ACCENT_COLOR);

		int x = box.x();
		int y = box.y();
		int w = Math.max(36, box.width());
		int h = Math.max(20, box.height());

		boolean darkPaper = paper != null && !paper.isLight();
		int slipBg = darkPaper ? 0xFF202636 : 0xFFFAF3E0;
		int slipBorder = darkPaper ? 0xFF394258 : 0xFFD9C7A3;
		int quoteTextCol = darkPaper ? 0xFFF1F5F9 : 0xFF2E2218;
		int senderCol = darkPaper ? 0xFF94A3B8 : 0xFF7A634C;
		PaperStyle slipPaper = darkPaper ? paper : PaperStyle.PARCHMENT;

		// Soft drop shadow + paper slip + left accent bar
		graphics.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0x38000000);
		graphics.fill(x, y, x + w, y + h, slipBg);
		graphics.outline(x, y, w, h, slipBorder);
		graphics.fill(x, y, x + 3, y + h, accent);

		// Opening quote glyph
		SlateTheme.drawPaperText(graphics, font, "\u201C", x + 6, y + 3, accent, slipPaper);

		int textX = x + 13;
		int innerW = Math.max(12, w - 18);
		boolean showSender = !sender.isEmpty() && h >= 28;
		int availTextH = Math.max(10, h - (showSender ? 16 : 6));
		int maxLines = Math.max(1, availTextH / 9);

		List<FormattedCharSequence> lines = font.split(Component.literal(text), innerW);
		int ty = y + 4;
		int drawn = 0;
		for (FormattedCharSequence line : lines) {
			if (drawn >= maxLines) {
				break;
			}
			graphics.text(font, line, textX, ty, quoteTextCol, darkPaper);
			ty += 9;
			drawn++;
		}

		if (showSender) {
			String attr = "\u2014 " + sender;
			String clippedAttr = SlateTheme.ellipsize(font, attr, Math.max(12, w - 12));
			int ax = Math.max(x + 6, x + w - font.width(clippedAttr) - 5);
			int ay = y + h - 11;
			SlateTheme.drawPaperText(graphics, font, clippedAttr, ax, ay, senderCol, slipPaper);
		}
	}
}
