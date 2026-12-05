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

	public record ShelfLayout(
			List<BookSpineSlot> slots,
			int totalRows,
			int rowHeight,
			int plankOffsetY,
			int contentHeight) {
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
		return layoutBooksToFit(books, innerX, topY, innerWidth, SHELF_ROW_HEIGHT * 2);
	}

	/**
	 * Packs all books onto wooden shelf tiers that fit cleanly inside {@code viewportHeight}
	 * without vertical scrolling or cut-off rows. When many books are present, adds shelf tiers
	 * and gently scales spine dimensions so every book remains visible at once.
	 */
	public static ShelfLayout layoutBooksToFit(
			List<BookItem> books,
			int innerX,
			int topY,
			int innerWidth,
			int viewportHeight) {
		int usableW = Math.max(40, innerWidth - SHELF_PADDING_X * 2);
		int safeVpH = Math.max(72, viewportHeight);

		List<BookItem> valid = new ArrayList<>();
		if (books != null) {
			for (BookItem item : books) {
				if (item != null && item.storyId() != null && !item.storyId().isBlank()) {
					valid.add(item);
				}
			}
		}

		// Default number of evenly spaced wooden tiers that fill the cabinet cleanly
		int baseRows = Math.max(2, Math.min(4, safeVpH / 76));

		// Find the largest width scale (1.0 down to 0.55) and minimal rows >= baseRows where every book fits
		int chosenRows = baseRows;
		double widthScale = 1.0;
		int maxRowsAllowed = Math.max(baseRows, safeVpH / 34);

		boolean fitted = false;
		double[] scales = {1.0, 0.88, 0.78, 0.68, 0.58};
		for (double scale : scales) {
			int neededRows = countRequiredRows(valid, usableW, scale);
			if (neededRows <= maxRowsAllowed) {
				chosenRows = Math.max(baseRows, neededRows);
				widthScale = scale;
				fitted = true;
				break;
			}
		}
		if (!fitted) {
			widthScale = 0.52;
			chosenRows = Math.max(baseRows, Math.min(maxRowsAllowed, countRequiredRows(valid, usableW, widthScale)));
		}

		int rowHeight = Math.max(32, safeVpH / chosenRows);
		int plankOffsetY = Math.max(24, rowHeight - SHELF_PLANK_HEIGHT - 2);
		int maxBookH = Math.max(20, plankOffsetY - 4);

		List<BookSpineSlot> slots = new ArrayList<>(valid.size());
		int row = 0;
		int cursorX = innerX + SHELF_PADDING_X;
		int maxRight = innerX + SHELF_PADDING_X + usableW;
		int gap = widthScale < 0.8 ? 2 : BOOK_GAP;

		for (BookItem item : valid) {
			SpineTier tier = SpineTier.forPageCount(Math.max(1, item.pageCount()));
			int w = Math.max(9, Math.min(usableW, (int) Math.round(tier.width() * widthScale)));
			double heightRatio = (double) tier.height() / SpineTier.TOME.height();
			int h = Math.max(18, Math.min(maxBookH, (int) Math.round(maxBookH * (0.80 + 0.20 * heightRatio))));

			if (cursorX > innerX + SHELF_PADDING_X && cursorX + w > maxRight) {
				row++;
				cursorX = innerX + SHELF_PADDING_X;
			}
			int clampedRow = Math.min(row, chosenRows - 1);
			int rowTop = topY + clampedRow * rowHeight;
			int bookBottom = rowTop + plankOffsetY;
			int bookY = bookBottom - h;
			slots.add(new BookSpineSlot(
					item.storyId(),
					clampedRow,
					new Rect(cursorX, bookY, w, h),
					tier,
					Math.max(1, item.pageCount())));
			cursorX += w + gap;
		}

		return new ShelfLayout(slots, chosenRows, rowHeight, plankOffsetY, chosenRows * rowHeight);
	}

	private static int countRequiredRows(List<BookItem> valid, int usableW, double widthScale) {
		if (valid.isEmpty()) {
			return 1;
		}
		int gap = widthScale < 0.8 ? 2 : BOOK_GAP;
		int rows = 1;
		int cursor = 0;
		for (BookItem item : valid) {
			SpineTier tier = SpineTier.forPageCount(Math.max(1, item.pageCount()));
			int w = Math.max(9, Math.min(usableW, (int) Math.round(tier.width() * widthScale)));
			if (cursor > 0 && cursor + w > usableW) {
				rows++;
				cursor = w + gap;
			} else {
				cursor += w + gap;
			}
		}
		return rows;
	}
}
