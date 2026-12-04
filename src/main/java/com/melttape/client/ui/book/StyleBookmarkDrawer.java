package com.melttape.client.ui.book;

import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.PaperStyle;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Left-edge physical bookmark tabs and visual style selector drawer for Cover and Paper styles.
 */
public final class StyleBookmarkDrawer {
	public enum Mode {
		NONE,
		COVER,
		PAPER
	}

	private record OptionHit(Rect rect, String styleId) {
	}

	private Mode mode = Mode.NONE;
	private Rect coverTabRect = new Rect(0, 0, 0, 0);
	private Rect paperTabRect = new Rect(0, 0, 0, 0);
	private Rect drawerRect = new Rect(0, 0, 0, 0);
	private final List<OptionHit> optionHits = new ArrayList<>();

	public boolean isOpen() {
		return this.mode != Mode.NONE;
	}

	public Mode mode() {
		return this.mode;
	}

	public void close() {
		this.mode = Mode.NONE;
	}

	public Rect coverTabRect() {
		return this.coverTabRect;
	}

	public Rect paperTabRect() {
		return this.paperTabRect;
	}

	public Rect drawerRect() {
		return this.drawerRect;
	}

	public Optional<Rect> optionRect(String styleId) {
		for (OptionHit hit : this.optionHits) {
			if (Objects.equals(hit.styleId(), styleId)) {
				return Optional.of(hit.rect());
			}
		}
		return Optional.empty();
	}

	public void renderTabs(
			GuiGraphicsExtractor graphics,
			Rect bookCover,
			BookCoverStyle coverStyle,
			PaperStyle paperStyle,
			int mouseX,
			int mouseY) {
		int tabW = 18;
		int tabH = 20;
		int baseTx = bookCover.x() - tabW + 2;

		int coverTy = bookCover.y() + 18;
		boolean coverOpen = this.mode == Mode.COVER;
		Rect coverProbe = new Rect(baseTx - 2, coverTy, tabW + 2, tabH);
		boolean coverHover = coverProbe.contains(mouseX, mouseY);
		int coverTx = (coverOpen || coverHover) ? baseTx - 2 : baseTx;
		this.coverTabRect = new Rect(coverTx, coverTy, tabW + 2, tabH);

		graphics.fill(coverTx - 1, coverTy + 2, coverTx + tabW, coverTy + tabH + 2, 0x38000000);
		SlateTheme.drawCard(graphics, coverTx, coverTy, tabW + 2, tabH,
				coverStyle.coverBg(),
				coverOpen ? SlateTheme.ACCENT_CYAN : (coverHover ? 0xFFFFFFFF : coverStyle.trimColor()));
		BookToolbarIcons.drawIcon(graphics, BookToolbarIcons.Icon.COVER_BOOK,
				coverTx + 3, coverTy + 4,
				coverStyle.coverBg(), coverStyle.trimColor(), 0xFFFFFFFF, 0xCC0B111C);

		int paperTy = coverTy + tabH + 5;
		boolean paperOpen = this.mode == Mode.PAPER;
		Rect paperProbe = new Rect(baseTx - 2, paperTy, tabW + 2, tabH);
		boolean paperHover = paperProbe.contains(mouseX, mouseY);
		int paperTx = (paperOpen || paperHover) ? baseTx - 2 : baseTx;
		this.paperTabRect = new Rect(paperTx, paperTy, tabW + 2, tabH);

		graphics.fill(paperTx - 1, paperTy + 2, paperTx + tabW, paperTy + tabH + 2, 0x38000000);
		SlateTheme.drawCard(graphics, paperTx, paperTy, tabW + 2, tabH,
				paperStyle.paperBg(),
				paperOpen ? SlateTheme.ACCENT_CYAN : (paperHover ? 0xFFFFFFFF : paperStyle.borderColor()));
		BookToolbarIcons.drawIcon(graphics, BookToolbarIcons.Icon.PAPER_SHEET,
				paperTx + 3, paperTy + 4,
				paperStyle.cardBg(), paperStyle.borderColor(), 0xFFFFFFFF, 0xCC0B111C);
	}

	public void renderDrawer(
			GuiGraphicsExtractor graphics,
			Font font,
			DraftCLayout layout,
			AlbumSessionController controller,
			boolean allowTooltips,
			int mouseX,
			int mouseY) {
		this.optionHits.clear();
		if (this.mode == Mode.NONE) {
			this.drawerRect = new Rect(0, 0, 0, 0);
			if (allowTooltips) {
				if (this.coverTabRect.contains(mouseX, mouseY)) {
					drawHoverTooltip(graphics, font, Component.translatable("melt_tape.bookmark.cover_style").getString(),
							this.coverTabRect.right() + 4, this.coverTabRect.y() + 3);
				} else if (this.paperTabRect.contains(mouseX, mouseY)) {
					drawHoverTooltip(graphics, font, Component.translatable("melt_tape.bookmark.paper_style").getString(),
							this.paperTabRect.right() + 4, this.paperTabRect.y() + 3);
				}
			}
			return;
		}

		int pad = 6;
		int rowH = 19;
		int rowGap = 3;
		int count = this.mode == Mode.COVER ? BookCoverStyle.values().length : PaperStyle.values().length;
		int w = 138;
		int h = 22 + count * rowH + Math.max(0, count - 1) * rowGap + pad;
		Rect anchor = this.mode == Mode.COVER ? this.coverTabRect : this.paperTabRect;
		int rawX = layout.bookCover().x() + 6;
		int rawY = anchor.y();
		int dx = Math.max(8, Math.min(layout.outerPanel().right() - w - 8, rawX));
		int dy = Math.max(8, Math.min(layout.outerPanel().bottom() - h - 8, rawY));
		this.drawerRect = new Rect(dx, dy, w, h);

		graphics.fill(dx + 2, dy + 2, dx + w + 2, dy + h + 2, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, dx, dy, w, h, SlateTheme.SURFACE_BG, SlateTheme.ACCENT_CYAN);

		String titleKey = this.mode == Mode.COVER
				? "melt_tape.bookmark.cover_style"
				: "melt_tape.bookmark.paper_style";
		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable(titleKey), w - pad * 2),
				dx + pad, dy + 6, SlateTheme.TEXT_MUTED);

		int ry = dy + 20;
		int rowW = w - pad * 2;
		if (this.mode == Mode.COVER) {
			BookCoverStyle active = controller.activeCoverStyle();
			for (BookCoverStyle style : BookCoverStyle.values()) {
				Rect row = new Rect(dx + pad, ry, rowW, rowH);
				this.optionHits.add(new OptionHit(row, style.id()));
				boolean isActive = style == active;
				boolean hover = row.contains(mouseX, mouseY);
				SlateTheme.drawCard(graphics, row.x(), row.y(), row.width(), row.height(),
						isActive ? SlateTheme.SURFACE_ACTIVE : (hover ? SlateTheme.SURFACE_HOVER : SlateTheme.INPUT_BG),
						isActive || hover ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);

				// Mini hardcover swatch
				int sx = row.x() + 3;
				int sy = row.y() + 3;
				SlateTheme.drawCard(graphics, sx, sy, 13, 13, style.coverBg(), style.trimColor());
				graphics.fill(sx + 1, sy + 1, sx + 4, sy + 2, style.trimColor());
				graphics.fill(sx + 1, sy + 1, sx + 2, sy + 4, style.trimColor());
				graphics.fill(sx + 9, sy + 11, sx + 12, sy + 12, style.trimColor());

				String lbl = (isActive ? "✓ " : "") + Component.translatable(style.translationKey()).getString();
				SlateTheme.drawText(graphics, font, SlateTheme.ellipsize(font, lbl, rowW - 22),
						sx + 17, row.y() + 5, isActive ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY);
				ry += rowH + rowGap;
			}
		} else {
			PaperStyle active = controller.activePaperStyle();
			for (PaperStyle style : PaperStyle.values()) {
				Rect row = new Rect(dx + pad, ry, rowW, rowH);
				this.optionHits.add(new OptionHit(row, style.id()));
				boolean isActive = style == active;
				boolean hover = row.contains(mouseX, mouseY);
				SlateTheme.drawCard(graphics, row.x(), row.y(), row.width(), row.height(),
						isActive ? SlateTheme.SURFACE_ACTIVE : (hover ? SlateTheme.SURFACE_HOVER : SlateTheme.INPUT_BG),
						isActive || hover ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);

				// Mini paper pattern swatch
				int sx = row.x() + 3;
				int sy = row.y() + 3;
				SlateTheme.drawCard(graphics, sx, sy, 13, 13, style.paperBg(), style.borderColor());
				int markColor = SlateTheme.withAlpha(style.borderColor(), 0xAA);
				switch (style.pattern()) {
					case DOTS -> {
						for (int py = sy + 3; py <= sy + 9; py += 3) {
							for (int px = sx + 3; px <= sx + 9; px += 3) {
								graphics.fill(px, py, px + 1, py + 1, markColor);
							}
						}
					}
					case GRID -> {
						for (int k = 4; k <= 8; k += 4) {
							graphics.fill(sx + 2, sy + k, sx + 11, sy + k + 1, markColor);
							graphics.fill(sx + k, sy + 2, sx + k + 1, sy + 11, markColor);
						}
					}
					case RULED -> {
						for (int py = sy + 3; py <= sy + 9; py += 3) {
							graphics.fill(sx + 2, py, sx + 11, py + 1, markColor);
						}
					}
					case PLAIN -> {
					}
				}

				String lbl = (isActive ? "✓ " : "") + Component.translatable(style.translationKey()).getString();
				SlateTheme.drawText(graphics, font, SlateTheme.ellipsize(font, lbl, rowW - 22),
						sx + 17, row.y() + 5, isActive ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY);
				ry += rowH + rowGap;
			}
		}
	}

	private static void drawHoverTooltip(GuiGraphicsExtractor graphics, Font font, String label, int x, int y) {
		int w = font.width(label) + 8;
		int h = 13;
		graphics.fill(x + 1, y + 1, x + w + 1, y + h + 1, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, x, y, w, h, SlateTheme.SURFACE_BG, SlateTheme.ACCENT_CYAN);
		SlateTheme.drawText(graphics, font, label, x + 4, y + 3, SlateTheme.TEXT_PRIMARY);
	}

	public boolean mouseClicked(double mouseX, double mouseY, int button, AlbumSessionController controller) {
		if (this.coverTabRect.contains(mouseX, mouseY)) {
			if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
				controller.setActiveCoverStyle(controller.activeCoverStyle().next());
				JournalSounds.playClick();
				return true;
			}
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				this.mode = this.mode == Mode.COVER ? Mode.NONE : Mode.COVER;
				JournalSounds.playClick();
				return true;
			}
		}
		if (this.paperTabRect.contains(mouseX, mouseY)) {
			if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
				controller.setActivePaperStyle(controller.activePaperStyle().next());
				JournalSounds.playClick();
				return true;
			}
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				this.mode = this.mode == Mode.PAPER ? Mode.NONE : Mode.PAPER;
				JournalSounds.playClick();
				return true;
			}
		}

		if (this.mode == Mode.NONE) {
			return false;
		}
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			for (OptionHit hit : this.optionHits) {
				if (hit.rect().contains(mouseX, mouseY)) {
					if (this.mode == Mode.COVER) {
						controller.setActiveCoverStyle(BookCoverStyle.fromId(hit.styleId()));
					} else {
						controller.setActivePaperStyle(PaperStyle.fromId(hit.styleId()));
					}
					JournalSounds.playClick();
					return true;
				}
			}
			if (this.drawerRect.contains(mouseX, mouseY)) {
				return true;
			}
		}
		this.mode = Mode.NONE;
		return true;
	}
}
