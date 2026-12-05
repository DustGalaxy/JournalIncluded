package com.melttape.client.ui.book;

import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.PipNoteData;
import com.melttape.core.storage.DeskNotesPile;
import com.melttape.core.storage.DeskNotesPile.DeskNote;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Diegetic "Desk Notes Pile" resting beside the right edge of the physical book.
 * Displays captured books and signs as a stack of loose paper slips; clicking opens a
 * compact popover for 1-click pasting onto the active Story Book page or removing.
 */
public final class DeskNotesPileWidget {
	private record NoteRowHit(Rect pasteRect, Rect deleteRect, DeskNote note) {
	}

	private static final int ROW_H = 22;

	private boolean open = false;
	private int scroll = 0;
	private Rect pileRect = new Rect(0, 0, 0, 0);
	private Rect popoverRect = new Rect(0, 0, 0, 0);
	private final List<NoteRowHit> rowHits = new ArrayList<>();

	public boolean isOpen() {
		return this.open;
	}

	public void open() {
		this.open = true;
		this.scroll = 0;
		JournalSounds.playPageTurn();
	}

	public void close() {
		this.open = false;
	}

	public Rect pileRect() {
		return this.pileRect;
	}

	public Optional<Rect> firstPasteRect() {
		return this.rowHits.isEmpty() ? Optional.empty() : Optional.of(this.rowHits.get(0).pasteRect());
	}

	public void render(
			GuiGraphicsExtractor graphics,
			Font font,
			DraftCLayout layout,
			int screenW,
			int screenH,
			int mouseX,
			int mouseY) {
		renderPileIcon(graphics, font, layout, screenW, screenH, true, mouseX, mouseY);
		renderPopoverOverlay(graphics, font, screenW, screenH, mouseX, mouseY);
	}

	public void renderPileIcon(
			GuiGraphicsExtractor graphics,
			Font font,
			DraftCLayout layout,
			int screenW,
			int screenH,
			boolean allowHover,
			int mouseX,
			int mouseY) {
		DeskNotesPile pile = activePile();
		int count = pile != null ? pile.size() : 0;

		Rect cover = layout.bookCover();
		int pw = 34;
		int ph = 42;
		int px = Math.min(screenW - pw - 6, cover.right() + 8);
		int py = Math.max(cover.y() + 18, cover.bottom() - ph - 18);
		this.pileRect = new Rect(px, py, pw, ph);

		boolean hover = (allowHover && this.pileRect.contains(mouseX, mouseY)) || this.open;

		// Back paper slip (slightly shifted)
		if (count >= 2) {
			graphics.fill(px + 5, py + 4, px + pw + 3, py + ph + 2, 0x44000000);
			SlateTheme.drawCard(graphics, px + 3, py + 3, pw - 2, ph - 2, 0xFFE8DCC2, 0xFF9C8460);
		}
		// Middle slip
		if (count >= 1) {
			graphics.fill(px + 3, py + 2, px + pw + 1, py + ph, 0x44000000);
			SlateTheme.drawCard(graphics, px + 1, py + 1, pw - 2, ph - 2, 0xFFF3E9D2, 0xFFA88F68);
		}
		// Top slip
		int topBg = count > 0 ? 0xFFFAF4E4 : 0x88242C3D;
		int topBorder = hover ? SlateTheme.ACCENT_CYAN : (count > 0 ? 0xFFB0956C : 0x6694A3B8);
		SlateTheme.drawCard(graphics, px, py, pw - 2, ph - 2, topBg, topBorder);

		// Decorative ruled lines on the top slip
		int lineCol = count > 0 ? 0x447C6342 : 0x3394A3B8;
		for (int i = 0; i < 4; i++) {
			int ly = py + 8 + i * 6;
			graphics.fill(px + 4, ly, px + pw - 7, ly + 1, lineCol);
		}
		// Little red bookmark tab on top of slip
		graphics.fill(px + pw - 11, py - 2, px + pw - 5, py + 5, count > 0 ? 0xFFC0392B : 0x6664748B);

		// Count badge
		String badge = count > 0 ? Integer.toString(count) : "+";
		int bw = Math.max(12, font.width(badge) + 6);
		int bx = px + (pw - 2 - bw) / 2;
		int by = py + ph - 13;
		SlateTheme.drawCard(graphics, bx, by, bw, 11,
				count > 0 ? SlateTheme.ACCENT_FILL : SlateTheme.SURFACE_BG,
				count > 0 ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font, badge, bx + bw / 2, by + 2,
				count > 0 ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_MUTED);
	}

	public void renderPopoverOverlay(
			GuiGraphicsExtractor graphics,
			Font font,
			int screenW,
			int screenH,
			int mouseX,
			int mouseY) {
		if (this.open) {
			renderPopover(graphics, font, activePile(), screenW, screenH, mouseX, mouseY);
		}
	}

	private void renderPopover(
			GuiGraphicsExtractor graphics,
			Font font,
			DeskNotesPile pile,
			int screenW,
			int screenH,
			int mouseX,
			int mouseY) {
		List<DeskNote> notes = pile != null ? pile.notes() : List.of();
		int popW = 178;
		int popH = Math.min(184, Math.max(66, 28 + notes.size() * ROW_H));
		int popX = Math.max(8, Math.min(this.pileRect.x() - popW - 6, screenW - popW - 8));
		int popY = Math.max(12, Math.min(this.pileRect.bottom() - popH, screenH - popH - 12));
		this.popoverRect = new Rect(popX, popY, popW, popH);

		graphics.fill(popX + 3, popY + 3, popX + popW + 3, popY + popH + 3, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, popX, popY, popW, popH, SlateTheme.PANEL_BG, SlateTheme.BORDER_SUBTLE);

		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.desk_pile.title"), popW - 14),
				popX + 7, popY + 6, SlateTheme.TEXT_PRIMARY);
		graphics.fill(popX + 6, popY + 17, popX + popW - 6, popY + 18, SlateTheme.BORDER_SUBTLE);

		this.rowHits.clear();
		if (notes.isEmpty()) {
			SlateTheme.drawCenteredText(graphics, font,
					SlateTheme.ellipsize(font, Component.translatable("melt_tape.desk_pile.empty").getString(), popW - 16),
					popX + popW / 2, popY + popH / 2 - 2, SlateTheme.TEXT_MUTED);
			return;
		}

		int listTop = popY + 21;
		int listH = popH - 25;
		int maxScroll = Math.max(0, notes.size() * ROW_H - listH);
		this.scroll = Math.max(0, Math.min(this.scroll, maxScroll));

		graphics.enableScissor(popX + 4, listTop, popX + popW - 4, popY + popH - 4);
		int y = listTop - this.scroll;
		for (DeskNote note : notes) {
			if (y + ROW_H >= listTop && y <= popY + popH - 4) {
				Rect delRect = new Rect(popX + popW - 19, y + 3, 13, 14);
				Rect pasteRect = new Rect(popX + 6, y + 1, popW - 28, ROW_H - 3);
				this.rowHits.add(new NoteRowHit(pasteRect, delRect, note));

				PipNoteData data = note.toPipNoteData();
				boolean hoverRow = pasteRect.contains(mouseX, mouseY);
				SlateTheme.drawCard(graphics, pasteRect.x(), pasteRect.y(), pasteRect.width(), pasteRect.height(),
						hoverRow ? SlateTheme.SURFACE_HOVER : SlateTheme.SURFACE_BG,
						hoverRow ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);

				// Kind color bar (brown/wood for sign, crimson spine for book)
				int accent = data.isSign() ? PipNoteData.paletteForWood(data.woodType()).bgColor() : 0xFF9E3B2E;
				graphics.fill(pasteRect.x() + 2, pasteRect.y() + 2, pasteRect.x() + 5, pasteRect.bottom() - 2, accent);

				String sub = data.isSign()
						? data.woodType()
						: (data.pageCount() + "p");
				int subW = font.width(sub);
				int titleW = Math.max(20, pasteRect.width() - 14 - subW - 4);
				SlateTheme.drawText(graphics, font,
						SlateTheme.ellipsize(font, data.displayTitle(), titleW),
						pasteRect.x() + 8, pasteRect.y() + 5, SlateTheme.TEXT_PRIMARY);
				SlateTheme.drawText(graphics, font, sub,
						pasteRect.right() - subW - 4, pasteRect.y() + 5, SlateTheme.TEXT_MUTED);

				boolean hoverDel = delRect.contains(mouseX, mouseY);
				SlateTheme.drawCard(graphics, delRect.x(), delRect.y(), delRect.width(), delRect.height(),
						hoverDel ? SlateTheme.SURFACE_HOVER : SlateTheme.SURFACE_BG,
						hoverDel ? SlateTheme.DANGER : SlateTheme.BORDER_SUBTLE);
				SlateTheme.drawCenteredText(graphics, font, "x",
						delRect.x() + delRect.width() / 2, delRect.y() + 3,
						hoverDel ? SlateTheme.DANGER : SlateTheme.TEXT_MUTED);
			}
			y += ROW_H;
		}
		graphics.disableScissor();
	}

	public boolean mouseClicked(double mouseX, double mouseY, int button, AlbumSessionController controller) {
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return false;
		}
		if (this.pileRect.contains(mouseX, mouseY)) {
			if (this.open) {
				close();
			} else {
				open();
			}
			return true;
		}
		if (!this.open) {
			return false;
		}
		if (!this.popoverRect.contains(mouseX, mouseY)) {
			close();
			return true;
		}
		DeskNotesPile pile = activePile();
		for (NoteRowHit hit : this.rowHits) {
			if (hit.deleteRect().contains(mouseX, mouseY)) {
				if (pile != null) {
					pile.removeNote(hit.note().id);
					JournalSounds.playClick();
				}
				return true;
			}
			if (hit.pasteRect().contains(mouseX, mouseY)) {
				PipNoteData data = hit.note().toPipNoteData();
				int targetPage = controller.rightPageIndex();
				controller.addWidget(targetPage, new CanvasWidget(
						controller.nextWidgetId("pip"), "pip_note",
						0.12, 0.18, 0.76, data.isSign() ? 0.28 : 0.42,
						0.0f, 4, "", data.toProperties()));
				JournalSounds.playPlaceWidget();
				close();
				return true;
			}
		}
		return true;
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
		if (!this.open || !this.popoverRect.contains(mouseX, mouseY)) {
			return false;
		}
		this.scroll = Math.max(0, this.scroll + (int) Math.round(-verticalAmount * 18.0));
		return true;
	}

	private static DeskNotesPile activePile() {
		ClientCaptureController capture = ClientCaptureController.instance();
		return capture != null ? capture.deskNotesPile() : null;
	}
}
