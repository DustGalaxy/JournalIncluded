package com.melttape.client.ui.book;

import com.melttape.client.capture.VanillaNoteBridge;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.scrapbook.PipNoteData;
import com.melttape.core.scrapbook.PipNoteData.SignWoodPalette;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import com.melttape.client.compat.McCompat.GuiDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Renders collapsible multi-page vanilla Book and double-sided Sign {@code pip_note} widgets
 * and tracks interactive button hitboxes (page turn, add page, flip side, collapse, export).
 */
public final class ClientPipNoteRenderer {
	public record HitRegions(
			int pageIndex,
			String widgetId,
			Rect collapseBtn,
			Rect prevPageBtn,
			Rect nextPageBtn,
			Rect addPageBtn,
			Rect flipSideBtn,
			Rect exportBtn) {
	}

	private final Map<String, HitRegions> regionsByWidget = new HashMap<>();

	public void clearHitRegions() {
		this.regionsByWidget.clear();
	}

	public void render(
			GuiDraw graphics,
			Font font,
			int pageIndex,
			Rect box,
			CanvasWidget widget,
			PaperStyle paper,
			boolean editMode,
			int mouseX,
			int mouseY) {
		PipNoteData data = PipNoteData.fromProperties(widget.properties);
		if (data.collapsed()) {
			renderCollapsedChip(graphics, font, pageIndex, box, widget, data, paper, mouseX, mouseY);
			return;
		}
		if (data.isSign()) {
			renderExpandedSign(graphics, font, pageIndex, box, widget, data, editMode, mouseX, mouseY);
		} else {
			renderExpandedBook(graphics, font, pageIndex, box, widget, data, editMode, mouseX, mouseY);
		}
	}

	private void renderCollapsedChip(
			GuiDraw graphics,
			Font font,
			int pageIndex,
			Rect box,
			CanvasWidget widget,
			PipNoteData data,
			PaperStyle paper,
			int mouseX,
			int mouseY) {
		int chipH = Math.min(18, Math.max(15, box.height()));
		Rect chip = new Rect(box.x(), box.y(), box.width(), chipH);
		boolean hover = chip.contains(mouseX, mouseY);

		if (data.isSign()) {
			SignWoodPalette pal = PipNoteData.paletteForWood(data.woodType());
			int border = hover ? SlateTheme.ACCENT_CYAN : pal.borderColor();
			SlateTheme.drawCard(graphics, chip.x(), chip.y(), chip.width(), chip.height(), pal.bgColor(), border);
			graphics.fill(chip.x() + 3, chip.y() + 4, chip.x() + 8, chip.y() + chipH - 4, pal.borderColor());
			String tag = data.displayTitle() + " >";
			graphics.text(font, SlateTheme.ellipsize(font, tag, chip.width() - 15),
					chip.x() + 11, chip.y() + 4, pal.textColor(), false);
		} else {
			int bg = paper.isLight() ? 0xFFFBF5E6 : 0xFF2B241D;
			int border = hover ? SlateTheme.ACCENT_CYAN : (paper.isLight() ? 0xFFB89B6A : 0xFF8C7352);
			int textCol = paper.isLight() ? 0xFF2E2216 : 0xFFF2E6D0;
			SlateTheme.drawCard(graphics, chip.x(), chip.y(), chip.width(), chip.height(), bg, border);
			// Mini book spine stripe
			graphics.fill(chip.x() + 2, chip.y() + 2, chip.x() + 5, chip.bottom() - 2, 0xFF8B3A2B);
			String suffix = data.pageCount() > 1 ? (" · " + data.pageCount() + "p >") : " >";
			String label = SlateTheme.ellipsize(font, data.displayTitle(), Math.max(18, chip.width() - font.width(suffix) - 12)) + suffix;
			graphics.text(font, label, chip.x() + 8, chip.y() + 4, textCol, false);
		}

		this.regionsByWidget.put(widget.id, new HitRegions(
				pageIndex, widget.id, chip,
				new Rect(0, 0, 0, 0), new Rect(0, 0, 0, 0), new Rect(0, 0, 0, 0),
				new Rect(0, 0, 0, 0), new Rect(0, 0, 0, 0)));
	}

	private void renderExpandedBook(
			GuiDraw graphics,
			Font font,
			int pageIndex,
			Rect box,
			CanvasWidget widget,
			PipNoteData data,
			boolean editMode,
			int mouseX,
			int mouseY) {
		int bg = 0xFFFAF3E0;
		int border = 0xFF9C7E4E;
		int ink = 0xFF2B1F14;
		int muted = 0xFF7A6345;
		int headerBg = 0xFFF0E4C8;

		SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), bg, border);
		// Binding stripe on left edge
		graphics.fill(box.x() + 1, box.y() + 1, box.x() + 4, box.bottom() - 1, 0xFF7C3224);

		// Header strip
		int headerH = 15;
		graphics.fill(box.x() + 4, box.y() + 1, box.right() - 1, box.y() + headerH, headerBg);
		graphics.fill(box.x() + 4, box.y() + headerH, box.right() - 1, box.y() + headerH + 1, 0x669C7E4E);

		Rect collapseBtn = new Rect(box.right() - 14, box.y() + 2, 12, 11);
		Rect exportBtn = new Rect(collapseBtn.x() - 14, box.y() + 2, 12, 11);
		drawMiniBtn(graphics, font, collapseBtn, "-", false, mouseX, mouseY);
		drawMiniBtn(graphics, font, exportBtn, "^", false, mouseX, mouseY);

		int titleMaxW = Math.max(16, exportBtn.x() - (box.x() + 7) - 3);
		String titleStr = SlateTheme.ellipsize(font, data.displayTitle(), titleMaxW);
		graphics.text(font, titleStr, box.x() + 7, box.y() + 4, ink, false);

		// Footer pagination bar
		int footerH = 14;
		int footerY = box.bottom() - footerH;
		graphics.fill(box.x() + 4, footerY - 1, box.right() - 1, footerY, 0x449C7E4E);

		Rect prevBtn = new Rect(box.x() + 6, footerY + 1, 13, 11);
		Rect nextBtn = new Rect(box.right() - 15, footerY + 1, 13, 11);
		Rect addBtn = editMode ? new Rect(nextBtn.x() - 14, footerY + 1, 12, 11) : new Rect(0, 0, 0, 0);

		boolean canPrev = data.currentPage() > 0;
		boolean canNext = data.currentPage() < data.pageCount() - 1;
		drawMiniBtn(graphics, font, prevBtn, "<", !canPrev, mouseX, mouseY);
		drawMiniBtn(graphics, font, nextBtn, ">", !canNext, mouseX, mouseY);
		if (editMode) {
			drawMiniBtn(graphics, font, addBtn, "+", false, mouseX, mouseY);
		}

		String pageCounter = (data.currentPage() + 1) + "/" + data.pageCount();
		int counterCenterX = box.x() + box.width() / 2;
		graphics.text(font, pageCounter, counterCenterX - font.width(pageCounter) / 2, footerY + 3, muted, false);

		// Page body (clipped when unrotated; MC scissor is axis-aligned and clips rotated text)
		boolean useScissor = Math.abs(widget.rotationDeg) <= 0.1f;
		int bodyTop = box.y() + headerH + 3;
		int bodyBottom = footerY - 2;
		int bodyLeft = box.x() + 7;
		int bodyW = Math.max(16, box.width() - 12);
		if (bodyBottom > bodyTop + 6) {
			if (useScissor) {
				graphics.enableScissor(box.x() + 4, bodyTop, box.right() - 2, bodyBottom);
			}
			int y = bodyTop;
			if (!data.author().isEmpty() && data.currentPage() == 0) {
				String byline = SlateTheme.ellipsize(font, "by " + data.author(), bodyW);
				graphics.text(font, byline, bodyLeft, y, muted, false);
				y += 10;
			}
			String pageText = data.currentPageText();
			if (pageText.isBlank()) {
				graphics.text(font,
						SlateTheme.ellipsize(font, Component.translatable("melt_tape.pip.empty_page").getString(), bodyW),
						bodyLeft, y, muted, false);
			} else {
				List<FormattedCharSequence> wrapped = font.split(Component.literal(pageText), bodyW);
				for (FormattedCharSequence line : wrapped) {
					if (y + 9 > bodyBottom) {
						break;
					}
					graphics.text(font, line, bodyLeft, y, ink, false);
					y += 10;
				}
			}
			if (useScissor) {
				graphics.disableScissor();
			}
		}

		this.regionsByWidget.put(widget.id, new HitRegions(
				pageIndex, widget.id, collapseBtn, prevBtn, nextBtn, addBtn,
				new Rect(0, 0, 0, 0), exportBtn));
	}

	private void renderExpandedSign(
			GuiDraw graphics,
			Font font,
			int pageIndex,
			Rect box,
			CanvasWidget widget,
			PipNoteData data,
			boolean editMode,
			int mouseX,
			int mouseY) {
		SignWoodPalette pal = PipNoteData.paletteForWood(data.woodType());
		SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), pal.bgColor(), pal.borderColor());

		// Subtle horizontal plank grooves
		int plankH = Math.max(8, box.height() / 4);
		for (int i = 1; i < 4; i++) {
			int py = box.y() + i * plankH;
			if (py < box.bottom() - 2) {
				graphics.fill(box.x() + 2, py, box.right() - 2, py + 1, SlateTheme.withAlpha(pal.borderColor(), 0x55));
			}
		}

		Rect collapseBtn = new Rect(box.right() - 14, box.y() + 2, 12, 11);
		drawMiniBtn(graphics, font, collapseBtn, "-", false, mouseX, mouseY);

		Rect flipBtn = new Rect(0, 0, 0, 0);
		if (data.hasBackSideText() || editMode) {
			String sideLbl = Component.translatable(data.isBackSideActive()
					? "melt_tape.pip.sign_back" : "melt_tape.pip.sign_front").getString();
			int fw = Math.min(44, font.width(sideLbl) + 8);
			flipBtn = new Rect(box.x() + 3, box.y() + 2, fw, 11);
			drawMiniBtn(graphics, font, flipBtn, SlateTheme.ellipsize(font, sideLbl, fw - 4), false, mouseX, mouseY);
		}

		// 4 centered sign lines
		List<String> lines = data.activeSignLines();
		int textAreaTop = box.y() + 15;
		int textAreaH = Math.max(20, box.bottom() - textAreaTop - 3);
		int lineStep = Math.max(9, Math.min(12, textAreaH / 4));
		int startY = textAreaTop + Math.max(0, (textAreaH - lineStep * 4) / 2);

		boolean useScissor = Math.abs(widget.rotationDeg) <= 0.1f;
		if (useScissor) {
			graphics.enableScissor(box.x() + 2, textAreaTop, box.right() - 2, box.bottom() - 2);
		}
		for (int i = 0; i < 4; i++) {
			int ly = startY + i * lineStep;
			if (ly + 8 > box.bottom() - 2) {
				break;
			}
			String line = SlateTheme.ellipsize(font, lines.get(i), Math.max(14, box.width() - 10));
			int tx = box.x() + (box.width() - font.width(line)) / 2;
			graphics.text(font, line, tx, ly, pal.textColor(), false);
		}
		if (useScissor) {
			graphics.disableScissor();
		}

		this.regionsByWidget.put(widget.id, new HitRegions(
				pageIndex, widget.id, collapseBtn,
				new Rect(0, 0, 0, 0), new Rect(0, 0, 0, 0), new Rect(0, 0, 0, 0),
				flipBtn, new Rect(0, 0, 0, 0)));
	}

	/**
	 * Handles direct clicks on interactive buttons inside any rendered {@code pip_note} widget.
	 * Returns {@code true} if a button handled the click.
	 */
	public boolean handleControlClick(double mouseX, double mouseY, AlbumSessionController controller) {
		for (HitRegions reg : this.regionsByWidget.values()) {
			var found = controller.activeBook().page(reg.pageIndex()).widgets.stream()
					.filter(w -> reg.widgetId().equals(w.id))
					.findFirst();
			if (found.isEmpty()) {
				continue;
			}
			PipNoteData data = PipNoteData.fromProperties(found.get().properties);

			if (reg.collapseBtn().contains(mouseX, mouseY)) {
				controller.updatePipNoteData(reg.pageIndex(), reg.widgetId(), data.withCollapsed(!data.collapsed()));
				JournalSounds.playPageTurn();
				return true;
			}
			if (reg.prevPageBtn().contains(mouseX, mouseY) && data.currentPage() > 0) {
				controller.updatePipNoteData(reg.pageIndex(), reg.widgetId(), data.withCurrentPage(data.currentPage() - 1));
				JournalSounds.playPageTurn();
				return true;
			}
			if (reg.nextPageBtn().contains(mouseX, mouseY) && data.currentPage() < data.pageCount() - 1) {
				controller.updatePipNoteData(reg.pageIndex(), reg.widgetId(), data.withCurrentPage(data.currentPage() + 1));
				JournalSounds.playPageTurn();
				return true;
			}
			if (reg.addPageBtn().contains(mouseX, mouseY)) {
				controller.updatePipNoteData(reg.pageIndex(), reg.widgetId(), data.withAddedPage());
				JournalSounds.playPageTurn();
				return true;
			}
			if (reg.flipSideBtn().contains(mouseX, mouseY)) {
				controller.updatePipNoteData(reg.pageIndex(), reg.widgetId(), data.withToggledSignSide());
				JournalSounds.playClick();
				return true;
			}
			if (reg.exportBtn().contains(mouseX, mouseY)) {
				VanillaNoteBridge.exportBookToHand(Minecraft.getInstance(), data, false);
				return true;
			}
		}
		return false;
	}

	private static void drawMiniBtn(
			GuiDraw graphics,
			Font font,
			Rect rect,
			String label,
			boolean disabled,
			int mouseX,
			int mouseY) {
		if (rect.width() <= 0 || rect.height() <= 0) {
			return;
		}
		boolean hover = !disabled && rect.contains(mouseX, mouseY);
		int bg = hover ? 0xCC0284C7 : 0xAA2B2118;
		int border = hover ? 0xFF38BDF8 : 0x8864523E;
		int fg = disabled ? 0x8894A3B8 : 0xFFF8FAFC;
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(), bg, border);
		int tx = rect.x() + Math.max(1, (rect.width() - font.width(label)) / 2);
		graphics.text(font, label, tx, rect.y() + 2, fg, false);
	}
}
