package com.melttape.client.ui.book;

import com.melttape.client.ui.context.ContextMenuOverlay;
import com.melttape.client.ui.context.ContextMenuOverlay.MenuItem;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.slate.ConfirmDialogOverlay;
import com.melttape.client.ui.slate.InlineTextEditor;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.BookshelfLayoutCalculator;
import com.melttape.core.scrapbook.BookshelfLayoutCalculator.BookItem;
import com.melttape.core.scrapbook.BookshelfLayoutCalculator.BookSpineSlot;
import com.melttape.core.scrapbook.BookshelfLayoutCalculator.ShelfLayout;
import com.melttape.core.scrapbook.BookshelfLayoutCalculator.SpineTier;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.storage.StoryCollection;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Multi-tier wooden slide-out Bookshelf docked on the left edge of the screen.
 * Stays partially tucked at the edge, smoothly slides out on hover or when dragging
 * a book toward it, and renders each Story Book with its cover style, paper edge,
 * page-count spine thickness tier, and vertical spine title.
 */
public final class BookshelfDrawer {
	public static final int PEEK_WIDTH = 16;
	private static final int HEADER_HEIGHT = 24;
	private static final int FOOTER_HEIGHT = 18;
	private static final double SLIDE_SPEED_PER_SEC = 5.8;

	private record SpineHit(Rect screenRect, StoryCollection story, int pageCount) {
	}

	private float slideProgress = 0.0f;
	private long lastNanos = 0L;
	private boolean pinned = false;
	private boolean searchFocused = false;
	private String searchQuery = "";
	private int scrollY = 0;
	private int maxScrollY = 0;

	private Rect drawerRect = new Rect(0, 0, 0, 0);
	private Rect peekHandleRect = new Rect(0, 0, 0, 0);
	private Rect searchBoxRect = new Rect(0, 0, 0, 0);
	private Rect searchClearRect = new Rect(0, 0, 0, 0);
	private Rect newBookBtnRect = new Rect(0, 0, 0, 0);
	private Rect shelfViewportRect = new Rect(0, 0, 0, 0);
	private final List<SpineHit> spineHits = new ArrayList<>();

	public boolean isExpanded() {
		return this.slideProgress > 0.15f;
	}

	public boolean isFullyOpen() {
		return this.slideProgress > 0.92f;
	}

	public boolean isSearchFocused() {
		return this.searchFocused;
	}

	public void unfocusSearch(Screen owner) {
		setSearchFocused(owner, false);
	}

	public void setPinned(boolean pinned) {
		this.pinned = pinned;
	}

	public void close(Screen owner) {
		this.pinned = false;
		setSearchFocused(owner, false);
	}

	public Rect drawerRect() {
		return this.drawerRect;
	}

	public Rect peekHandleRect() {
		return this.peekHandleRect;
	}

	public Rect newBookBtnRect() {
		return this.newBookBtnRect;
	}

	public Optional<Rect> bookSpineRect(String storyId) {
		for (SpineHit hit : this.spineHits) {
			if (Objects.equals(hit.story().id, storyId)) {
				return Optional.of(hit.screenRect());
			}
		}
		return Optional.empty();
	}

	public boolean contains(double mx, double my) {
		return this.drawerRect.contains(mx, my) || this.peekHandleRect.contains(mx, my);
	}

	public boolean isDropZone(double mx, double my) {
		return this.drawerRect.contains(mx, my) || (mx >= 0 && mx < Math.max(48, this.drawerRect.right()));
	}

	private void setSearchFocused(Screen owner, boolean focused) {
		if (this.searchFocused != focused) {
			this.searchFocused = focused;
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && owner != null) {
				mc.onTextInputFocusChange(owner, focused);
			}
		}
	}

	public void render(
			GuiGraphicsExtractor graphics,
			Font font,
			int screenW,
			int screenH,
			AlbumSessionController controller,
			boolean draggingBook,
			boolean contextMenuOpen,
			int mouseX,
			int mouseY) {
		int drawerW = Math.max(166, Math.min(208, (int) Math.round(screenW * 0.28)));
		int drawerTop = 20;
		int drawerBottom = Math.max(drawerTop + 120, screenH - 32);
		int drawerH = drawerBottom - drawerTop;

		// Decide target slide state (hover edge/drawer, dragging book near edge, search focused, pinned, or context menu open)
		int currentVisibleRight = Math.max(PEEK_WIDTH, (int) Math.round(PEEK_WIDTH + (drawerW - PEEK_WIDTH) * this.slideProgress));
		boolean mouseInVertical = mouseY >= drawerTop - 4 && mouseY <= drawerBottom + 4;
		boolean hoverTrigger = mouseInVertical && mouseX >= 0 && mouseX <= currentVisibleRight + (this.slideProgress > 0.1f ? 10 : 4);
		boolean dragTrigger = draggingBook && mouseX < Math.max(56, currentVisibleRight + 16);
		boolean wantOpen = this.pinned || this.searchFocused || hoverTrigger || dragTrigger
				|| (contextMenuOpen && this.slideProgress > 0.2f);

		long now = System.nanoTime();
		if (this.lastNanos == 0L) {
			this.lastNanos = now;
		}
		double dtSec = Math.min(0.05, Math.max(0.0, (now - this.lastNanos) / 1_000_000_000.0));
		this.lastNanos = now;

		float target = wantOpen ? 1.0f : 0.0f;
		if (this.slideProgress < target) {
			this.slideProgress = Math.min(1.0f, this.slideProgress + (float) (dtSec * SLIDE_SPEED_PER_SEC));
		} else if (this.slideProgress > target) {
			this.slideProgress = Math.max(0.0f, this.slideProgress - (float) (dtSec * SLIDE_SPEED_PER_SEC));
		}

		// Smooth cubic ease-out position
		float eased = 1.0f - (float) Math.pow(1.0f - this.slideProgress, 3.0);
		int drawerX = (int) Math.round((-drawerW + PEEK_WIDTH) * (1.0f - eased));
		this.drawerRect = new Rect(drawerX, drawerTop, drawerW, drawerH);
		this.peekHandleRect = new Rect(drawerX + drawerW - PEEK_WIDTH, drawerTop, PEEK_WIDTH, drawerH);
		this.spineHits.clear();

		// Outer drop shadow
		graphics.fill(drawerX + drawerW, drawerTop + 3, drawerX + drawerW + 5, drawerBottom + 3, 0x55000000);

		// Wooden cabinet exterior
		int woodOuter = 0xFF3A2316;
		int woodBevel = 0xFF5C3A24;
		int woodRecess = 0xFF1E120B;
		graphics.fill(drawerX, drawerTop, drawerX + drawerW, drawerBottom, woodOuter);
		graphics.outline(drawerX, drawerTop, drawerW, drawerH,
				dragTrigger ? SlateTheme.ACCENT_CYAN : woodBevel);

		// Right-edge peek handle strip (always visible even when tucked)
		int handleX = drawerX + drawerW - PEEK_WIDTH;
		graphics.fill(handleX, drawerTop + 1, drawerX + drawerW - 1, drawerBottom - 1, 0xFF472C1C);
		graphics.fill(handleX, drawerTop + 1, handleX + 1, drawerBottom - 1, 0xFF28170E);
		renderPeekEdgeHints(graphics, font, handleX, drawerTop, PEEK_WIDTH, drawerH, controller, eased);

		int bodyX = drawerX + 3;
		int bodyW = Math.max(40, drawerW - PEEK_WIDTH - 5);

		// Top bar: Search input + "+" New Book button
		int topY = drawerTop + 4;
		int addBtnW = 16;
		int searchW = Math.max(36, bodyW - addBtnW - 3);
		this.searchBoxRect = new Rect(bodyX, topY, searchW, 15);
		this.newBookBtnRect = new Rect(this.searchBoxRect.right() + 3, topY, addBtnW, 15);

		boolean hoverSearch = this.searchBoxRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.searchBoxRect.x(), this.searchBoxRect.y(),
				this.searchBoxRect.width(), this.searchBoxRect.height(),
				0xEE140C08,
				this.searchFocused ? SlateTheme.ACCENT_CYAN : (hoverSearch ? 0xFFB89778 : 0xFF5C3A24));

		int textMaxW = searchW - (!this.searchQuery.isEmpty() ? 18 : 8);
		if (this.searchFocused || !this.searchQuery.isEmpty()) {
			String shown = SlateTheme.ellipsize(font, this.searchQuery + (this.searchFocused ? "_" : ""), textMaxW);
			graphics.text(font, shown, this.searchBoxRect.x() + 4, topY + 4, 0xFFF8FAFC, false);
		} else {
			String hint = SlateTheme.ellipsize(font,
					Component.translatable("melt_tape.bookshelf.search").getString(), textMaxW);
			graphics.text(font, hint, this.searchBoxRect.x() + 4, topY + 4, 0x99CBD5E1, false);
		}

		if (!this.searchQuery.isEmpty()) {
			this.searchClearRect = new Rect(this.searchBoxRect.right() - 12, topY + 2, 10, 11);
			boolean hoverClear = this.searchClearRect.contains(mouseX, mouseY);
			graphics.text(font, "×", this.searchClearRect.x() + 2, this.searchClearRect.y() + 1,
					hoverClear ? 0xFFFFFFFF : 0xAA94A3B8, false);
		} else {
			this.searchClearRect = new Rect(0, 0, 0, 0);
		}

		boolean hoverAdd = this.newBookBtnRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.newBookBtnRect.x(), this.newBookBtnRect.y(),
				this.newBookBtnRect.width(), this.newBookBtnRect.height(),
				hoverAdd ? SlateTheme.ACCENT_FILL_HOVER : 0xEE2B1A10,
				hoverAdd ? SlateTheme.ACCENT_CYAN : 0xFFC69C53);
		SlateTheme.drawCenteredText(graphics, font, "+",
				this.newBookBtnRect.x() + this.newBookBtnRect.width() / 2,
				this.newBookBtnRect.y() + 4,
				hoverAdd ? SlateTheme.ACCENT_CYAN : 0xFFFDE68A);

		// Multi-tier shelf alcove viewport
		int vpY = drawerTop + HEADER_HEIGHT;
		int vpH = Math.max(40, drawerH - HEADER_HEIGHT - FOOTER_HEIGHT - 2);
		this.shelfViewportRect = new Rect(bodyX, vpY, bodyW, vpH);
		graphics.fill(bodyX, vpY, bodyX + bodyW, vpY + vpH, woodRecess);
		graphics.outline(bodyX, vpY, bodyW, vpH, 0xFF120B07);

		List<StoryCollection> filtered = BookshelfLayoutCalculator.filterStories(controller.stories(), this.searchQuery);
		Map<String, StoryCollection> storyById = new HashMap<>();
		List<BookItem> items = new ArrayList<>(filtered.size());
		for (StoryCollection story : filtered) {
			storyById.put(story.id, story);
			items.add(new BookItem(story.id, story.title, controller.storyPageCount(story.id)));
		}

		ShelfLayout shelfLayout = BookshelfLayoutCalculator.layoutBooks(items, bodyX, vpY + 2, bodyW);
		int minRowsToFill = Math.max(shelfLayout.totalRows(), (vpH / BookshelfLayoutCalculator.SHELF_ROW_HEIGHT) + 1);
		int totalContentH = Math.max(shelfLayout.contentHeight(), minRowsToFill * BookshelfLayoutCalculator.SHELF_ROW_HEIGHT);
		this.maxScrollY = Math.max(0, totalContentH - vpH);
		this.scrollY = Math.max(0, Math.min(this.scrollY, this.maxScrollY));

		String activeStoryId = controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK
				? controller.activeStoryBookId()
				: "";

		StoryCollection hoveredStory = null;
		int hoveredPages = 0;

		graphics.enableScissor(bodyX + 1, vpY + 1, bodyX + bodyW - 1, vpY + vpH - 1);
		try {
			// Draw recessed shelf rows and wooden planks
			for (int row = 0; row < minRowsToFill; row++) {
				int rowTop = vpY + 2 + row * BookshelfLayoutCalculator.SHELF_ROW_HEIGHT - this.scrollY;
				int plankY = rowTop + BookshelfLayoutCalculator.SHELF_BOOK_BASELINE_OFFSET;
				if (plankY + BookshelfLayoutCalculator.SHELF_PLANK_HEIGHT < vpY || rowTop > vpY + vpH) {
					continue;
				}
				// Subtle alcove back wall depth gradient
				graphics.fillGradient(bodyX + 1, rowTop, bodyX + bodyW - 1, plankY, 0xFF190F09, 0xFF281910);
				// Wooden shelf plank (top bevel + body + drop shadow below)
				graphics.fill(bodyX + 1, plankY, bodyX + bodyW - 1, plankY + 1, 0xFF8A5C3B);
				graphics.fill(bodyX + 1, plankY + 1, bodyX + bodyW - 1, plankY + BookshelfLayoutCalculator.SHELF_PLANK_HEIGHT - 1, 0xFF633E26);
				graphics.fill(bodyX + 1, plankY + BookshelfLayoutCalculator.SHELF_PLANK_HEIGHT - 1, bodyX + bodyW - 1,
						plankY + BookshelfLayoutCalculator.SHELF_PLANK_HEIGHT, 0xFF3E2415);
				graphics.fill(bodyX + 1, plankY + BookshelfLayoutCalculator.SHELF_PLANK_HEIGHT, bodyX + bodyW - 1,
						plankY + BookshelfLayoutCalculator.SHELF_PLANK_HEIGHT + 3, 0x55000000);
			}

			// Draw each book spine standing on its wooden shelf
			for (BookSpineSlot slot : shelfLayout.slots()) {
				StoryCollection story = storyById.get(slot.storyId());
				if (story == null) {
					continue;
				}
				Rect base = slot.rect();
				int sy = base.y() - this.scrollY;
				if (sy + base.height() < vpY || sy > vpY + vpH) {
					continue;
				}
				Rect screenRect = new Rect(base.x(), sy, base.width(), base.height());
				boolean isActive = Objects.equals(story.id, activeStoryId);
				boolean isHovered = this.shelfViewportRect.contains(mouseX, mouseY) && screenRect.contains(mouseX, mouseY);
				if (isHovered) {
					hoveredStory = story;
					hoveredPages = slot.pageCount();
				}
				this.spineHits.add(new SpineHit(screenRect, story, slot.pageCount()));

				BookCoverStyle cover = controller.coverStyleForStory(story);
				PaperStyle paper = controller.paperStyleForStory(story);
				drawBookSpine(graphics, font, screenRect, story, cover, paper, slot.tier(), isActive, isHovered);
			}

			if (filtered.isEmpty()) {
				String empty = SlateTheme.ellipsize(font,
						Component.translatable("melt_tape.bookshelf.empty").getString(), bodyW - 12);
				SlateTheme.drawCenteredText(graphics, font, empty, bodyX + bodyW / 2, vpY + 26, 0xAA94A3B8);
			}

			// Drop-to-shelve highlight overlay when dragging the open book over the shelf
			if (dragTrigger) {
				graphics.fill(bodyX + 1, vpY + 1, bodyX + bodyW - 1, vpY + vpH - 1, 0x550EA5E9);
				graphics.outline(bodyX + 2, vpY + 2, bodyW - 4, vpH - 4, SlateTheme.ACCENT_CYAN);
				String dropHint = SlateTheme.ellipsize(font,
						Component.translatable("melt_tape.bookshelf.drop_hint").getString(), bodyW - 12);
				int pillW = Math.min(bodyW - 8, font.width(dropHint) + 10);
				int pillX = bodyX + (bodyW - pillW) / 2;
				int pillY = vpY + vpH / 2 - 8;
				SlateTheme.drawCard(graphics, pillX, pillY, pillW, 16, 0xEE0F172A, SlateTheme.ACCENT_CYAN);
				SlateTheme.drawCenteredText(graphics, font, dropHint, pillX + pillW / 2, pillY + 4, SlateTheme.ACCENT_CYAN);
			}
		} finally {
			graphics.disableScissor();
		}

		// Slim scrollbar if content overflows
		if (this.maxScrollY > 0) {
			int sbX = bodyX + bodyW - 3;
			int thumbH = Math.max(14, (int) Math.round((double) vpH * vpH / totalContentH));
			int thumbY = vpY + 2 + (int) Math.round((double) this.scrollY / this.maxScrollY * (vpH - thumbH - 4));
			graphics.fill(sbX, thumbY, sbX + 2, thumbY + thumbH, 0xAA94A3B8);
		}

		// Footer strip: hovered book info or shelf title + count
		int footY = drawerBottom - FOOTER_HEIGHT;
		graphics.fill(bodyX, footY, bodyX + bodyW, drawerBottom - 2, 0xFF2B1A10);
		if (hoveredStory != null) {
			String pages = Component.translatable("melt_tape.bookshelf.pages", hoveredPages).getString();
			int pagesW = font.width(pages) + 4;
			String title = SlateTheme.ellipsize(font, hoveredStory.title, Math.max(24, bodyW - pagesW - 6));
			graphics.text(font, title, bodyX + 3, footY + 4, 0xFFFDE68A, false);
			graphics.text(font, pages, bodyX + bodyW - pagesW, footY + 4, 0xFFCBD5E1, false);
		} else {
			String footer = Component.translatable("melt_tape.bookshelf.title").getString()
					+ " (" + controller.stories().size() + ")";
			graphics.text(font, SlateTheme.ellipsize(font, footer, bodyW - 6),
					bodyX + 3, footY + 4, 0xFFCDB89D, false);
		}
	}

	private static void renderPeekEdgeHints(
			GuiGraphicsExtractor graphics,
			Font font,
			int x,
			int y,
			int w,
			int h,
			AlbumSessionController controller,
			float eased) {
		// Chevron arrow indicating slide direction
		String arrow = eased > 0.5f ? "‹" : "›";
		graphics.text(font, arrow, x + (w - font.width(arrow)) / 2, y + 7, 0xFFE2C08D, false);

		// Miniature stacked book-spine color pips along the tucked edge
		List<StoryCollection> stories = controller.stories();
		int maxPips = Math.min(stories.size(), Math.max(1, (h - 46) / 14));
		int py = y + 24;
		for (int i = 0; i < maxPips; i++) {
			StoryCollection st = stories.get(i);
			BookCoverStyle cover = controller.coverStyleForStory(st);
			graphics.fill(x + 3, py, x + w - 3, py + 10, cover.coverBg());
			graphics.fill(x + 3, py + 2, x + w - 3, py + 3, cover.trimColor());
			graphics.outline(x + 3, py, w - 6, 10, 0x66000000);
			py += 13;
		}

		// Compact count at bottom of edge strip
		String countStr = String.valueOf(stories.size());
		graphics.text(font, countStr, x + (w - font.width(countStr)) / 2, y + h - 13, 0xFFCDB89D, false);
	}

	private static void drawBookSpine(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect base,
			StoryCollection story,
			BookCoverStyle cover,
			PaperStyle paper,
			SpineTier tier,
			boolean active,
			boolean hovered) {
		int lift = active ? 3 : (hovered ? 2 : 0);
		int x = base.x();
		int y = base.y() - lift;
		int w = base.width();
		int h = base.height();

		// Subtle shadow cast onto the shelf behind/right
		graphics.fill(x + w, y + 3, x + w + 2, y + h, 0x55000000);

		// Top paper block edge peeking at the top of the spine (reflects chosen PaperStyle!)
		int pageCapH = 3;
		graphics.fill(x + 1, y, x + w - 1, y + pageCapH, paper.paperBg());
		graphics.fill(x + 2, y + 1, x + w - 2, y + 2, paper.edge1());

		// Hardcover spine body (reflects chosen BookCoverStyle!)
		int bodyY = y + pageCapH;
		int bodyH = h - pageCapH;
		int coverBg = cover.coverBg();
		int trim = cover.trimColor();
		graphics.fill(x, bodyY, x + w, y + h, coverBg);

		// 3D cylindrical spine highlight (left) & shadow (right)
		graphics.fill(x + 1, bodyY + 1, x + 2, y + h - 1, 0x33FFFFFF);
		graphics.fill(x + w - 2, bodyY + 1, x + w - 1, y + h - 1, 0x44000000);

		// Thickness-tier embossed bands & ornament details
		int bands = tier.bandCount();
		if (bands >= 1) {
			graphics.fill(x + 1, bodyY + 4, x + w - 1, bodyY + 5, trim);
			graphics.fill(x + 1, y + h - 6, x + w - 1, y + h - 5, trim);
		}
		if (bands >= 2) {
			graphics.fill(x + 1, bodyY + 7, x + w - 1, bodyY + 8, (trim & 0x00FFFFFF) | 0xAA000000);
			graphics.fill(x + 1, y + h - 9, x + w - 1, y + h - 8, (trim & 0x00FFFFFF) | 0xAA000000);
		}
		if (bands >= 3) {
			// Corner brass/silver rivets on THICK & TOME books
			graphics.fill(x + 2, bodyY + 2, x + 3, bodyY + 3, trim);
			graphics.fill(x + w - 3, bodyY + 2, x + w - 2, bodyY + 3, trim);
			graphics.fill(x + 2, y + h - 3, x + 3, y + h - 2, trim);
			graphics.fill(x + w - 3, y + h - 3, x + w - 2, y + h - 2, trim);
		}
		if (bands >= 4) {
			// Ornate diamond emblem near bottom of TOME spine
			int cx = x + w / 2;
			int ey = y + h - 13;
			graphics.fill(cx - 2, ey, cx + 2, ey + 1, trim);
			graphics.fill(cx - 1, ey - 1, cx + 1, ey + 2, trim);
		}

		// Vertical spine title rotated -90 degrees
		String rawTitle = (story.title == null || story.title.isBlank()) ? story.id : story.title;
		int maxTitlePx = Math.max(16, bodyH - 22);
		String spineTitle = SlateTheme.ellipsize(font, rawTitle, maxTitlePx);
		int textW = font.width(spineTitle);
		float cx = x + w / 2.0f;
		float cy = bodyY + bodyH / 2.0f;
		graphics.pose().pushMatrix();
		try {
			graphics.pose().rotateAbout((float) (-Math.PI / 2.0), cx, cy);
			int tx = Math.round(cx - textW / 2.0f);
			int ty = Math.round(cy - 3.5f);
			graphics.text(font, spineTitle, tx, ty, active ? 0xFFFFFFFF : trim, true);
		} finally {
			graphics.pose().popMatrix();
		}

		// Outer border / active & hover highlight
		int border = active ? SlateTheme.ACCENT_CYAN : (hovered ? 0xFFFDE68A : 0xAA0A0604);
		graphics.outline(x, y, w, h, border);
	}

	public boolean mouseClicked(
			double mx,
			double my,
			int button,
			Screen owner,
			AlbumSessionController controller,
			PageFlipAnimator flipAnimator,
			InlineTextEditor inlineEditor,
			ContextMenuOverlay contextMenu,
			ConfirmDialogOverlay confirmDialog,
			Font font,
			int screenW,
			int screenH) {
		if (!contains(mx, my)) {
			setSearchFocused(owner, false);
			return false;
		}

		if (button == InputConstants.MOUSE_BUTTON_LEFT && this.peekHandleRect.contains(mx, my)) {
			this.pinned = !this.pinned;
			JournalSounds.playClick();
			return true;
		}

		if (!isExpanded()) {
			return false;
		}

		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			if (this.searchClearRect.contains(mx, my)) {
				this.searchQuery = "";
				this.scrollY = 0;
				JournalSounds.playClick();
				return true;
			}
			if (this.searchBoxRect.contains(mx, my)) {
				setSearchFocused(owner, true);
				JournalSounds.playClick();
				return true;
			}
			setSearchFocused(owner, false);

			if (this.newBookBtnRect.contains(mx, my)) {
				openCreateBookEditor(owner, controller, flipAnimator, inlineEditor);
				return true;
			}

			for (SpineHit hit : this.spineHits) {
				if (hit.screenRect().contains(mx, my)) {
					controller.openStoryBook(hit.story().id);
					if (flipAnimator != null) {
						flipAnimator.trigger(1);
					}
					JournalSounds.playPageTurn();
					return true;
				}
			}
			return true;
		}

		if (button == InputConstants.MOUSE_BUTTON_RIGHT && contextMenu != null) {
			setSearchFocused(owner, false);
			for (SpineHit hit : this.spineHits) {
				if (hit.screenRect().contains(mx, my)) {
					StoryCollection story = hit.story();
					List<MenuItem> items = List.of(
							MenuItem.header(Component.literal(story.title)),
							MenuItem.item(Component.translatable("melt_tape.menu.rename_story"), () -> {
								if (inlineEditor != null) {
									inlineEditor.open(owner, Component.translatable("melt_tape.menu.rename_story"),
											story.title, 48, newTitle -> {
												if (!newTitle.isBlank()) {
													controller.renameStory(story.id, newTitle);
												}
											});
								}
							}),
							MenuItem.colored(Component.translatable("melt_tape.menu.delete_story"), SlateTheme.DANGER, () -> {
								if (confirmDialog != null) {
									confirmDialog.open(
											Component.translatable("melt_tape.menu.delete_story"),
											Component.literal(story.title),
											Component.translatable("melt_tape.confirm.delete"),
											Component.translatable("melt_tape.confirm.cancel"),
											true,
											() -> {
												controller.deleteStory(story.id);
												JournalSounds.playClick();
											});
								} else {
									controller.deleteStory(story.id);
								}
							}));
					contextMenu.open((int) mx, (int) my, items, font, screenW, screenH);
					JournalSounds.playClick();
					return true;
				}
			}
			return true;
		}

		return true;
	}

	private void openCreateBookEditor(
			Screen owner,
			AlbumSessionController controller,
			PageFlipAnimator flipAnimator,
			InlineTextEditor inlineEditor) {
		String def = "Story " + (controller.stories().size() + 1);
		if (inlineEditor != null) {
			inlineEditor.open(owner, Component.translatable("melt_tape.editor.new_story"), def, 48, name -> {
				if (!name.isBlank()) {
					StoryCollection created = controller.createStory(name);
					controller.openStoryBook(created.id);
					if (flipAnimator != null) {
						flipAnimator.trigger(1);
					}
					JournalSounds.playPlaceWidget();
				}
			});
		} else {
			StoryCollection created = controller.createStory(def);
			controller.openStoryBook(created.id);
		}
	}

	public boolean mouseScrolled(double mx, double my, double verticalDelta) {
		if (!isExpanded() || !this.drawerRect.contains(mx, my)) {
			return false;
		}
		if (this.maxScrollY <= 0) {
			return true;
		}
		int step = 22;
		if (verticalDelta < 0) {
			this.scrollY = Math.min(this.maxScrollY, this.scrollY + step);
		} else if (verticalDelta > 0) {
			this.scrollY = Math.max(0, this.scrollY - step);
		}
		return true;
	}

	public boolean handleKeyPressed(int keyCode, Screen owner) {
		if (!this.searchFocused) {
			return false;
		}
		if (keyCode == InputConstants.KEY_BACKSPACE) {
			if (!this.searchQuery.isEmpty()) {
				this.searchQuery = this.searchQuery.substring(0, this.searchQuery.length() - 1);
				this.scrollY = 0;
			}
			return true;
		}
		if (keyCode == InputConstants.KEY_ESCAPE || keyCode == InputConstants.KEY_RETURN) {
			setSearchFocused(owner, false);
			return true;
		}
		return true;
	}

	public boolean handleCharTyped(String ch) {
		if (!this.searchFocused || ch == null || ch.isEmpty()) {
			return false;
		}
		if (this.searchQuery.length() < 40) {
			this.searchQuery += ch;
			this.scrollY = 0;
		}
		return true;
	}
}
