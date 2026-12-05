package com.melttape.core.scrapbook;

import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.storage.StoryCollection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java layout calculator for the multi-tier slide-out Bookshelf drawer.
 * Maps each Story Book's page count to a physical spine thickness tier and packs
 * books onto wooden shelf rows with deterministic bounds.
 */
public final class BookshelfLayoutCalculator {
	public static final int BOOK_GAP = 3;
	public static final int SHELF_PADDING_X = 6;
	public static final int SHELF_ROW_HEIGHT = 86;
	public static final int SHELF_BOOK_BASELINE_OFFSET = 78;
	public static final int SHELF_PLANK_HEIGHT = 6;

	public enum SpineTier {
		THIN(15, 62, 1),
		STANDARD(19, 68, 2),
		THICK(23, 72, 3),
		TOME(28, 76, 4);

		private final int width;
		private final int height;
		private final int bandCount;

		SpineTier(int width, int height, int bandCount) {
			this.width = width;
			this.height = height;
			this.bandCount = bandCount;
		}

		public int width() {
			return this.width;
		}

		public int height() {
			return this.height;
		}

		public int bandCount() {
			return this.bandCount;
		}

		public static SpineTier forPageCount(int pageCount) {
			if (pageCount <= 2) {
				return THIN;
			}
			if (pageCount <= 6) {
				return STANDARD;
			}
			if (pageCount <= 12) {
				return THICK;
			}
			return TOME;
		}
	}

	public record BookItem(String storyId, String title, int pageCount) {
	}

	public record BookSpineSlot(String storyId, int tierRow, Rect rect, SpineTier tier, int pageCount) {
	}

	public record ShelfLayout(List<BookSpineSlot> slots, int totalRows, int rowHeight, int contentHeight) {
	}

	private BookshelfLayoutCalculator() {
	}

	public static List<StoryCollection> filterStories(List<StoryCollection> stories, String query) {
		if (stories == null || stories.isEmpty()) {
			return List.of();
		}
		if (query == null || query.isBlank()) {
			return List.copyOf(stories);
		}
		String needle = query.trim().toLowerCase(Locale.ROOT);
		List<StoryCollection> out = new ArrayList<>();
		for (StoryCollection story : stories) {
			if (story == null) {
				continue;
			}
			String title = story.title != null ? story.title.toLowerCase(Locale.ROOT) : "";
			String id = story.id != null ? story.id.toLowerCase(Locale.ROOT) : "";
			if (title.contains(needle) || id.contains(needle)) {
				out.add(story);
			}
		}
		return out;
	}

	public static ShelfLayout layoutBooks(List<BookItem> books, int innerX, int topY, int innerWidth) {
		int usableW = Math.max(40, innerWidth - SHELF_PADDING_X * 2);
		List<BookSpineSlot> slots = new ArrayList<>();
		int row = 0;
		int cursorX = innerX + SHELF_PADDING_X;
		int maxRight = innerX + SHELF_PADDING_X + usableW;

		if (books != null) {
			for (BookItem item : books) {
				if (item == null || item.storyId() == null || item.storyId().isBlank()) {
					continue;
				}
				SpineTier tier = SpineTier.forPageCount(Math.max(1, item.pageCount()));
				int w = Math.min(tier.width(), usableW);
				int h = tier.height();
				if (cursorX > innerX + SHELF_PADDING_X && cursorX + w > maxRight) {
					row++;
					cursorX = innerX + SHELF_PADDING_X;
				}
				int rowTop = topY + row * SHELF_ROW_HEIGHT;
				int bookBottom = rowTop + SHELF_BOOK_BASELINE_OFFSET;
				int bookY = bookBottom - h;
				slots.add(new BookSpineSlot(
						item.storyId(),
						row,
						new Rect(cursorX, bookY, w, h),
						tier,
						Math.max(1, item.pageCount())));
				cursorX += w + BOOK_GAP;
			}
		}

		int totalRows = slots.isEmpty() ? 2 : Math.max(2, row + 1);
		int contentHeight = totalRows * SHELF_ROW_HEIGHT;
		return new ShelfLayout(slots, totalRows, SHELF_ROW_HEIGHT, contentHeight);
	}
}
