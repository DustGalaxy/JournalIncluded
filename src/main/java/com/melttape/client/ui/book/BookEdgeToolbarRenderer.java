package com.melttape.client.ui.book;

import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.ui.book.BookHitRegions.BookmarkHit;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.storage.StoryCollection;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * Renders the book's right-edge Quill/Watch/Tool tabs, hover tooltips, top Story bookmarks,
 * page corner curls, and editorial header rules.
 */
public final class BookEdgeToolbarRenderer {
	public static final class EdgeLayoutState {
		public Rect editBtnRect = new Rect(0, 0, 0, 0);
		public Rect watchBtnRect = new Rect(0, 0, 0, 0);
		public Rect toolSelRect = new Rect(0, 0, 0, 0);
		public Rect toolPenRect = new Rect(0, 0, 0, 0);
		public Rect toolArrowRect = new Rect(0, 0, 0, 0);
		public Rect toolEraserRect = new Rect(0, 0, 0, 0);
		public Rect toolUndoRect = new Rect(0, 0, 0, 0);
		public Rect toolColorRect = new Rect(0, 0, 0, 0);
		public Rect allStoriesTabRect = new Rect(0, 0, 0, 0);
		public Rect newStoryTabRect = new Rect(0, 0, 0, 0);
	}

	private BookEdgeToolbarRenderer() {}

	public static void renderRightEdgeQuillTabs(
			GuiDraw graphics,
			Rect bookCover,
			BookCoverStyle coverStyle,
			AlbumSessionController controller,
			boolean editMode,
			boolean hasWatchCallback,
			InkColorPicker inkColorPicker,
			EdgeLayoutState state,
			int mouseX,
			int mouseY) {
		int tx = bookCover.right() - 1;
		int ty = bookCover.y() + 14;
		int tabW = 19;
		int tabH = 19;

		state.editBtnRect = new Rect(tx, ty, tabW, tabH);
		boolean hoverEdit = state.editBtnRect.contains(mouseX, mouseY);
		int quillBg = editMode ? SlateTheme.ACCENT_FILL : coverStyle.coverBg();
		int quillBorder = editMode ? SlateTheme.ACCENT_CYAN
				: (hoverEdit ? 0xFFFFFFFF : coverStyle.trimColor());
		graphics.fill(tx + 1, ty + 2, tx + tabW + 2, ty + tabH + 2, 0x44000000);
		SlateTheme.drawCard(graphics, tx, ty, tabW, tabH, quillBg, quillBorder);
		BookToolbarIcons.drawIcon(graphics,
				editMode ? BookToolbarIcons.Icon.CHECK : BookToolbarIcons.Icon.QUILL,
				tx + 4, ty + 4,
				editMode ? SlateTheme.ACCENT_CYAN : coverStyle.trimColor(),
				0xFFFDE68A);

		if (editMode) {
			state.watchBtnRect = new Rect(0, 0, 0, 0);
			int toolW = 17;
			int toolH = 17;
			int gap = bookCover.height() < 170 ? 2 : 3;
			int cy = ty + tabH + 4;
			state.toolSelRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + gap;
			state.toolPenRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + gap;
			state.toolArrowRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + gap;
			state.toolEraserRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + gap;
			state.toolUndoRect = new Rect(tx, cy, toolW, toolH);
			cy += toolH + gap + 1;

			boolean isSel = controller.activeTool() == AlbumSessionController.Tool.SELECT;
			boolean isPen = controller.activeTool() == AlbumSessionController.Tool.PEN;
			boolean isArr = controller.activeTool() == AlbumSessionController.Tool.ARROW;
			boolean isEra = controller.activeTool() == AlbumSessionController.Tool.ERASER;
			int activeInk = inkColorPicker.activeColor();

			drawEdgeToolTab(graphics, state.toolSelRect, BookToolbarIcons.Icon.CURSOR, isSel,
					state.toolSelRect.contains(mouseX, mouseY),
					isSel ? SlateTheme.ACCENT_CYAN : 0xFFF8FAFC, 0xFF94A3B8, coverStyle);
			drawEdgeToolTab(graphics, state.toolPenRect, BookToolbarIcons.Icon.PEN, isPen,
					state.toolPenRect.contains(mouseX, mouseY),
					isPen ? SlateTheme.ACCENT_CYAN : activeInk, 0xFFF59E0B, coverStyle);
			drawEdgeToolTab(graphics, state.toolArrowRect, BookToolbarIcons.Icon.ARROW, isArr,
					state.toolArrowRect.contains(mouseX, mouseY),
					isArr ? SlateTheme.ACCENT_CYAN : 0xFFE2E8F0, 0xFF38BDF8, coverStyle);
			drawEdgeToolTab(graphics, state.toolEraserRect, BookToolbarIcons.Icon.ERASER, isEra,
					state.toolEraserRect.contains(mouseX, mouseY),
					0xFFF472B6, isEra ? SlateTheme.ACCENT_CYAN : 0xFF60A5FA, coverStyle);
			drawEdgeToolTab(graphics, state.toolUndoRect, BookToolbarIcons.Icon.UNDO, false,
					state.toolUndoRect.contains(mouseX, mouseY),
					controller.canUndo() ? 0xFFF8FAFC : 0x6694A3B8,
					controller.canUndo() ? 0xFF38BDF8 : 0x4494A3B8, coverStyle);

			if (isPen || isArr) {
				state.toolColorRect = new Rect(tx, cy, toolW, toolH);
				BookToolbarIcons.drawColorSwatchButton(graphics, state.toolColorRect, activeInk,
						inkColorPicker.isOpen(), state.toolColorRect.contains(mouseX, mouseY), coverStyle);
			} else {
				state.toolColorRect = new Rect(0, 0, 0, 0);
			}
		} else {
			state.toolSelRect = new Rect(0, 0, 0, 0);
			state.toolPenRect = new Rect(0, 0, 0, 0);
			state.toolArrowRect = new Rect(0, 0, 0, 0);
			state.toolEraserRect = new Rect(0, 0, 0, 0);
			state.toolUndoRect = new Rect(0, 0, 0, 0);
			state.toolColorRect = new Rect(0, 0, 0, 0);
			if (hasWatchCallback) {
				int wy = ty + tabH + 4;
				state.watchBtnRect = new Rect(tx, wy, tabW, tabH);
				boolean hoverWatch = state.watchBtnRect.contains(mouseX, mouseY);
				graphics.fill(tx + 1, wy + 2, tx + tabW + 2, wy + tabH + 2, 0x44000000);
				SlateTheme.drawCard(graphics, tx, wy, tabW, tabH,
						coverStyle.coverBg(),
						hoverWatch ? SlateTheme.ACCENT_CYAN : coverStyle.trimColor());
				BookToolbarIcons.drawIcon(graphics, BookToolbarIcons.Icon.PLAY,
						tx + 4, wy + 4,
						hoverWatch ? SlateTheme.ACCENT_CYAN : coverStyle.trimColor(),
						0xFF38BDF8);
			} else {
				state.watchBtnRect = new Rect(0, 0, 0, 0);
			}
		}
	}

	private static void drawEdgeToolTab(
			GuiDraw graphics,
			Rect rect,
			BookToolbarIcons.Icon icon,
			boolean active,
			boolean hovered,
			int mainColor,
			int secondaryColor,
			BookCoverStyle coverStyle) {
		graphics.fill(rect.x() + 1, rect.y() + 1, rect.right() + 2, rect.bottom() + 2, 0x38000000);
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(),
				active ? SlateTheme.ACCENT_FILL : coverStyle.coverBg(),
				active ? SlateTheme.ACCENT_CYAN : (hovered ? 0xFFFFFFFF : coverStyle.trimColor()));
		BookToolbarIcons.drawIcon(graphics, icon, rect.x() + 3, rect.y() + 3, mainColor, secondaryColor);
	}

	public static void renderRightEdgeTooltip(
			GuiDraw graphics,
			Font font,
			DraftCLayout layout,
			boolean editMode,
			EdgeLayoutState state,
			int mouseX,
			int mouseY) {
		String key = null;
		Rect target = null;
		if (state.editBtnRect.contains(mouseX, mouseY)) {
			key = editMode ? "melt_tape.tool.done" : "melt_tape.tool.edit";
			target = state.editBtnRect;
		} else if (!editMode && state.watchBtnRect.contains(mouseX, mouseY)) {
			key = "melt_tape.header.watch_story";
			target = state.watchBtnRect;
		} else if (editMode) {
			if (state.toolSelRect.contains(mouseX, mouseY)) {
				key = "melt_tape.tool.select";
				target = state.toolSelRect;
			} else if (state.toolPenRect.contains(mouseX, mouseY)) {
				key = "melt_tape.tool.pen";
				target = state.toolPenRect;
			} else if (state.toolArrowRect.contains(mouseX, mouseY)) {
				key = "melt_tape.tool.arrow";
				target = state.toolArrowRect;
			} else if (state.toolEraserRect.contains(mouseX, mouseY)) {
				key = "melt_tape.tool.eraser";
				target = state.toolEraserRect;
			} else if (state.toolUndoRect.contains(mouseX, mouseY)) {
				key = "melt_tape.tool.undo";
				target = state.toolUndoRect;
			} else if (state.toolColorRect.contains(mouseX, mouseY)) {
				key = "melt_tape.tool.color";
				target = state.toolColorRect;
			}
		}
		if (key == null || target == null) {
			return;
		}
		String label = Component.translatable(key).getString();
		int tw = font.width(label) + 8;
		int th = 13;
		int tx = Math.max(layout.outerPanel().x() + 4, target.x() - tw - 4);
		int ty = target.y() + (target.height() - th) / 2;
		graphics.fill(tx + 1, ty + 1, tx + tw + 1, ty + th + 1, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, tx, ty, tw, th, SlateTheme.SURFACE_BG, SlateTheme.ACCENT_CYAN);
		SlateTheme.drawText(graphics, font, label, tx + 4, ty + 3, SlateTheme.TEXT_PRIMARY);
	}

	public static void renderStoryBookmarks(
			GuiDraw graphics,
			Font font,
			Rect bookCover,
			AlbumSessionController controller,
			EdgeLayoutState state,
			List<BookmarkHit> storyBookmarkHits,
			int mouseX,
			int mouseY) {
		storyBookmarkHits.clear();
		state.allStoriesTabRect = new Rect(0, 0, 0, 0);
		int lx = bookCover.x() + 12;
		int maxX = bookCover.x() + bookCover.width() / 2 - 4;
		int baseY = bookCover.y() - 10;

		List<StoryCollection> stories = controller.stories();
		for (int i = 0; i < Math.min(4, stories.size()); i++) {
			StoryCollection story = stories.get(i);
			int pages = controller.storyPageCount(story.id);
			String fullLabel = story.title + " · " + pages + "p";
			String label = SlateTheme.ellipsize(font, fullLabel, 64);
			int tabW = font.width(label) + 9;
			if (lx + tabW + 16 > maxX) {
				break;
			}
			boolean active = controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK
					&& Objects.equals(controller.activeStoryBookId(), story.id);
			int ry = active ? baseY - 2 : baseY;
			int tabH = bookCover.y() - ry + 1;
			Rect tabRect = new Rect(lx, ry, tabW, tabH);
			storyBookmarkHits.add(new BookmarkHit(tabRect, story.id));

			boolean hovered = tabRect.contains(mouseX, mouseY);
			int color = story.accentHex | 0xFF000000;
			graphics.fill(lx + 1, ry + 1, lx + tabW + 1, bookCover.y() + 1, 0x33000000);
			graphics.fill(lx, ry, lx + tabW, bookCover.y() + 1, color);
			graphics.outline(lx, ry, tabW, tabH, active ? 0xFFFFFFFF : (hovered ? 0xCCFFFFFF : 0x66FFFFFF));
			graphics.text(font, label, lx + 4, ry + 2, 0xFFFFFFFF, true);
			lx += tabW + 3;
		}

		int addW = 13;
		if (lx + addW <= maxX + 14) {
			state.newStoryTabRect = new Rect(lx, baseY + 1, addW, bookCover.y() - baseY);
			boolean hoverAdd = state.newStoryTabRect.contains(mouseX, mouseY);
			graphics.fill(lx, baseY + 1, lx + addW, bookCover.y() + 1, hoverAdd ? 0xFF334155 : 0xCC1E293B);
			graphics.outline(lx, baseY + 1, addW, bookCover.y() - baseY, hoverAdd ? 0xFFFFFFFF : 0x88CBD5E1);
			graphics.text(font, "+", lx + 4, baseY + 2, 0xFFF8FAFC, true);
		} else {
			state.newStoryTabRect = new Rect(0, 0, 0, 0);
		}
	}

	public static void drawPageCornerCurl(
			GuiDraw graphics,
			Font font,
			Rect rect,
			boolean bottomLeft,
			String glyph,
			boolean hovered,
			PaperStyle paper) {
		int foldBg = hovered ? SlateTheme.ACCENT_FILL : paper.edge1();
		int foldShade = SlateTheme.withAlpha(paper.borderColor(), hovered ? 0xCC : 0x88);
		for (int step = 0; step < 14; step++) {
			int len = 14 - step;
			if (bottomLeft) {
				graphics.fill(rect.x(), rect.y() + 2 + step, rect.x() + len, rect.y() + 3 + step, foldBg);
			} else {
				graphics.fill(rect.right() - len, rect.y() + 2 + step, rect.right(), rect.y() + 3 + step, foldBg);
			}
		}
		graphics.outline(rect.x(), rect.y(), rect.width(), rect.height(), foldShade);
		int textColor = hovered ? SlateTheme.ACCENT_CYAN : paper.textMuted();
		SlateTheme.drawPaperText(graphics, font, glyph, rect.x() + 5, rect.y() + 4, textColor, paper);
	}

	public static void drawEditorialHeaderRule(GuiDraw graphics, Rect pageRect, PaperStyle paper) {
		int ruleY = pageRect.y() + 16;
		int ruleColor = SlateTheme.withAlpha(paper.borderColor(), 0x88);
		int leftX = pageRect.x() + 8;
		int rightX = pageRect.right() - 8;
		if (rightX - leftX > 20) {
			int midX = (leftX + rightX) / 2;
			graphics.fill(leftX, ruleY, midX - 4, ruleY + 1, ruleColor);
			graphics.fill(midX + 4, ruleY, rightX, ruleY + 1, ruleColor);
			graphics.fill(midX - 1, ruleY - 1, midX + 2, ruleY + 2, ruleColor);
		}
	}
}
