package com.melttape.client.ui.panels;

import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.StoryCollection;
import com.melttape.core.storage.WorldSource;
import com.mojang.blaze3d.platform.InputConstants;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Left persistent vertical dot-and-line timeline of all events, with search,
 * world include/exclude chips, and compact Story compilation filter chips.
 */
public final class TimelineRailPanel {
	private static final int ROW_HEIGHT = 27;
	private static final int CHIP_HEIGHT = 13;
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM");
	private static final DateTimeFormatter TIME_FORMAT =
			DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

	private record ChipHit(Rect rect, String id) {
	}

	private boolean searchFocused = false;
	private int scrollOffset = 0;

	private Rect searchBoxRect = new Rect(0, 0, 0, 0);
	private Rect favBtnRect = new Rect(0, 0, 0, 0);
	private Rect newStoryBtnRect = new Rect(0, 0, 0, 0);
	private Rect listViewport = new Rect(0, 0, 0, 0);
	private final List<ChipHit> worldChipHits = new ArrayList<>();
	private final List<ChipHit> storyChipHits = new ArrayList<>();

	public boolean isSearchFocused() {
		return this.searchFocused;
	}

	public void unfocusSearch() {
		this.searchFocused = false;
	}

	public void render(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect rail,
			AlbumSessionController controller,
			int mouseX,
			int mouseY) {
		SlateTheme.drawCard(graphics, rail.x(), rail.y(), rail.width(), rail.height(),
				SlateTheme.HEADER_BG, SlateTheme.BORDER_SUBTLE);

		int pad = 5;
		int x = rail.x() + pad;
		int w = rail.width() - pad * 2;
		int y = rail.y() + pad;

		// Search box + Favorites toggle
		int favW = 16;
		this.searchBoxRect = new Rect(x, y, Math.max(40, w - favW - 3), 15);
		this.favBtnRect = new Rect(this.searchBoxRect.right() + 3, y, favW, 15);
		SlateTheme.drawCard(
				graphics,
				this.searchBoxRect.x(), this.searchBoxRect.y(),
				this.searchBoxRect.width(), this.searchBoxRect.height(),
				SlateTheme.INPUT_BG,
				this.searchFocused ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);

		String searchVal = controller.searchText();
		if (searchVal.isEmpty()) {
			String placeholder = SlateTheme.ellipsize(
					font, Component.translatable("melt_tape.screen.timeline.search"), this.searchBoxRect.width() - 8);
			SlateTheme.drawText(graphics, font, placeholder, this.searchBoxRect.x() + 4, y + 4, SlateTheme.TEXT_MUTED);
		} else {
			String shown = SlateTheme.ellipsize(
					font, searchVal + (this.searchFocused ? "_" : ""), this.searchBoxRect.width() - 8);
			SlateTheme.drawText(graphics, font, shown, this.searchBoxRect.x() + 4, y + 4, SlateTheme.TEXT_PRIMARY);
		}

		boolean fav = controller.isFavoritesOnly();
		SlateTheme.drawCard(
				graphics,
				this.favBtnRect.x(), this.favBtnRect.y(),
				this.favBtnRect.width(), this.favBtnRect.height(),
				fav ? SlateTheme.SURFACE_ACTIVE : SlateTheme.SURFACE_BG,
				fav ? SlateTheme.WARNING : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(
				graphics, font, "★",
				this.favBtnRect.x() + this.favBtnRect.width() / 2, y + 4,
				fav ? SlateTheme.WARNING : SlateTheme.TEXT_MUTED);
		y += 18;

		// World include/exclude chips
		y = renderWorldChips(graphics, font, x, y, w, controller);

		// Compact Story compilation chips (secondary filter strip)
		y = renderStoryChips(graphics, font, x, y, w, controller, mouseX, mouseY);

		// Primary vertical dot-and-line Timeline of all matching events
		int listH = Math.max(30, rail.bottom() - 4 - y);
		this.listViewport = new Rect(x, y, w, listH);

		graphics.enableScissor(
				this.listViewport.x(), this.listViewport.y(),
				this.listViewport.right(), this.listViewport.bottom());
		renderDotTimeline(graphics, font, controller, mouseX, mouseY);
		graphics.disableScissor();
	}

	private int renderWorldChips(
			GuiGraphicsExtractor graphics,
			Font font,
			int startX,
			int startY,
			int maxW,
			AlbumSessionController controller) {
		this.worldChipHits.clear();
		List<WorldSource> worlds = controller.distinctWorlds();
		if (worlds.isEmpty()) {
			return startY;
		}
		int cx = startX;
		int cy = startY;
		for (WorldSource world : worlds) {
			boolean excluded = controller.isWorldExcluded(world.worldId());
			String prefix = excluded ? "✕ " : "✓ ";
			String label = SlateTheme.ellipsize(font, prefix + world.displayName(), Math.min(maxW, 82));
			int chipW = Math.min(maxW, font.width(label) + 8);
			if (cx + chipW > startX + maxW && cx > startX) {
				cx = startX;
				cy += CHIP_HEIGHT + 2;
			}
			Rect chipRect = new Rect(cx, cy, chipW, CHIP_HEIGHT);
			this.worldChipHits.add(new ChipHit(chipRect, world.worldId()));
			SlateTheme.drawCard(
					graphics, cx, cy, chipW, CHIP_HEIGHT,
					excluded ? SlateTheme.INPUT_BG : SlateTheme.SURFACE_BG,
					excluded ? SlateTheme.BORDER_SUBTLE : SlateTheme.ACCENT_CYAN);
			SlateTheme.drawText(
					graphics, font, label, cx + 4, cy + 3,
					excluded ? SlateTheme.TEXT_MUTED : SlateTheme.TEXT_PRIMARY);
			cx += chipW + 3;
		}
		return cy + CHIP_HEIGHT + 3;
	}

	private int renderStoryChips(
			GuiGraphicsExtractor graphics,
			Font font,
			int startX,
			int startY,
			int maxW,
			AlbumSessionController controller,
			int mouseX,
			int mouseY) {
		this.storyChipHits.clear();
		List<StoryCollection> stories = controller.stories();
		int cx = startX;
		int cy = startY;

		for (StoryCollection story : stories) {
			boolean active = Objects.equals(controller.activeStoryFilterId(), story.id);
			int accent = story.accentHex | 0xFF000000;
			String label = SlateTheme.ellipsize(font, story.title, Math.min(maxW - 18, 66));
			int chipW = Math.min(maxW - 16, font.width(label) + 10);
			if (cx + chipW > startX + maxW - 16 && cx > startX) {
				cx = startX;
				cy += CHIP_HEIGHT + 2;
			}
			Rect chipRect = new Rect(cx, cy, chipW, CHIP_HEIGHT);
			this.storyChipHits.add(new ChipHit(chipRect, story.id));
			SlateTheme.drawCard(
					graphics, cx, cy, chipW, CHIP_HEIGHT,
					active ? SlateTheme.SURFACE_ACTIVE : SlateTheme.INPUT_BG,
					active ? accent : SlateTheme.BORDER_SUBTLE);
			graphics.fill(cx + 1, cy + 1, cx + 3, cy + CHIP_HEIGHT - 1, accent);
			SlateTheme.drawText(
					graphics, font, label, cx + 5, cy + 3,
					active ? SlateTheme.TEXT_PRIMARY : SlateTheme.TEXT_SECONDARY);
			cx += chipW + 3;
		}

		// Tiny '+' button to pin a new Story compilation from the active event
		if (cx + 14 > startX + maxW && cx > startX) {
			cx = startX;
			cy += CHIP_HEIGHT + 2;
		}
		this.newStoryBtnRect = new Rect(cx, cy, 14, CHIP_HEIGHT);
		boolean hoverNew = this.newStoryBtnRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(
				graphics, cx, cy, 14, CHIP_HEIGHT,
				hoverNew ? SlateTheme.ACCENT_FILL_HOVER : SlateTheme.INPUT_BG,
				SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font, "+", cx + 7, cy + 3, SlateTheme.ACCENT_CYAN);

		return cy + CHIP_HEIGHT + 4;
	}

	private void renderDotTimeline(
			GuiGraphicsExtractor graphics,
			Font font,
			AlbumSessionController controller,
			int mouseX,
			int mouseY) {
		List<ScrapbookEntryMetadata> entries = controller.filteredEntries();
		if (entries.isEmpty()) {
			String empty = SlateTheme.ellipsize(
					font, Component.translatable("melt_tape.screen.timeline.empty"), this.listViewport.width() - 8);
			SlateTheme.drawCenteredText(
					graphics, font, empty,
					this.listViewport.x() + this.listViewport.width() / 2,
					this.listViewport.y() + 18,
					SlateTheme.TEXT_MUTED);
			return;
		}

		int visibleRows = Math.max(1, this.listViewport.height() / ROW_HEIGHT);
		int maxScroll = Math.max(0, entries.size() - visibleRows);
		this.scrollOffset = Math.max(0, Math.min(this.scrollOffset, maxScroll));

		// Continuous vertical timeline axis line
		int axisX = this.listViewport.x() + 9;
		graphics.fill(axisX, this.listViewport.y() + 6, axisX + 2, this.listViewport.bottom() - 6, SlateTheme.BORDER_HOVER);

		String selectedId = controller.selectedEntry().map(e -> e.id).orElse("");
		int textLeft = axisX + 10;
		int textW = Math.max(30, this.listViewport.width() - (textLeft - this.listViewport.x()) - 6);

		int drawCount = Math.min(entries.size() - this.scrollOffset, visibleRows + 1);
		for (int i = 0; i < drawCount; i++) {
			ScrapbookEntryMetadata entry = entries.get(this.scrollOffset + i);
			int rowY = this.listViewport.y() + i * ROW_HEIGHT;
			boolean selected = Objects.equals(entry.id, selectedId);
			boolean hovered = mouseX >= this.listViewport.x() && mouseX < this.listViewport.right()
					&& mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;

			if (selected || hovered) {
				int rowBg = selected ? SlateTheme.SURFACE_ACTIVE : SlateTheme.SURFACE_HOVER;
				int rowBorder = selected ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE;
				SlateTheme.drawCard(graphics, textLeft - 2, rowY + 1, textW + 1, ROW_HEIGHT - 2, rowBg, rowBorder);
			}

			// Event dot on vertical line
			boolean isAuto = entry.tags.contains("auto");
			int dotColor = entry.kind == EntryKind.CLIP ? SlateTheme.ACCENT_CYAN : SlateTheme.SUCCESS;
			int dotY = rowY + ROW_HEIGHT / 2;
			if (selected) {
				graphics.fill(axisX - 3, dotY - 4, axisX + 5, dotY + 4, (dotColor & 0x00FFFFFF) | 0x55000000);
			}
			graphics.fill(axisX - 2, dotY - 3, axisX + 4, dotY + 3, selected ? dotColor : SlateTheme.SURFACE_BG);
			graphics.outline(axisX - 2, dotY - 3, 6, 6, dotColor);
			if (isAuto) {
				graphics.fill(axisX, dotY - 1, axisX + 2, dotY + 1, SlateTheme.WARNING);
			}

			String badge = entry.kind == EntryKind.CLIP
					? formatDuration(entry.durationMs)
					: DATE_FORMAT.format(LocalDate.ofInstant(Instant.ofEpochMilli(entry.createdEpochMs), ZoneId.systemDefault()));
			int badgeW = font.width(badge);
			String title = SlateTheme.ellipsize(
					font, entry.title.isEmpty() ? entry.id : entry.title, Math.max(12, textW - badgeW - 8));
			SlateTheme.drawText(graphics, font, title, textLeft + 2, rowY + 4, SlateTheme.TEXT_PRIMARY);
			SlateTheme.drawText(graphics, font, badge, textLeft + textW - badgeW - 3, rowY + 4,
					entry.kind == EntryKind.CLIP ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_MUTED);

			String sub = (isAuto ? "✦ " : "") + entry.world.displayName() + " · "
					+ TIME_FORMAT.format(Instant.ofEpochMilli(entry.createdEpochMs));
			SlateTheme.drawText(graphics, font, SlateTheme.ellipsize(font, sub, textW - 4),
					textLeft + 2, rowY + 15, SlateTheme.TEXT_MUTED);
		}

		SlateTheme.drawScrollbar(
				graphics,
				this.listViewport.right() - 4,
				this.listViewport.y(),
				this.listViewport.height(),
				entries.size(),
				visibleRows,
				this.scrollOffset);
	}

	public boolean mouseClicked(double mouseX, double mouseY, int button, Rect rail, AlbumSessionController controller) {
		if (!rail.contains(mouseX, mouseY)) {
			this.searchFocused = false;
			return false;
		}
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}

		if (this.searchBoxRect.contains(mouseX, mouseY)) {
			this.searchFocused = true;
			return true;
		}
		this.searchFocused = false;

		if (this.favBtnRect.contains(mouseX, mouseY)) {
			controller.toggleFavoritesOnly();
			this.scrollOffset = 0;
			return true;
		}
		if (this.newStoryBtnRect.contains(mouseX, mouseY)) {
			controller.createStory("Story " + (controller.stories().size() + 1));
			return true;
		}
		for (ChipHit hit : this.worldChipHits) {
			if (hit.rect().contains(mouseX, mouseY)) {
				controller.toggleWorldExcluded(hit.id());
				this.scrollOffset = 0;
				return true;
			}
		}
		for (ChipHit hit : this.storyChipHits) {
			if (hit.rect().contains(mouseX, mouseY)) {
				controller.setActiveStoryFilterId(hit.id());
				this.scrollOffset = 0;
				return true;
			}
		}

		if (this.listViewport.contains(mouseX, mouseY)) {
			int relY = (int) (mouseY - this.listViewport.y());
			int idx = this.scrollOffset + relY / ROW_HEIGHT;
			List<ScrapbookEntryMetadata> entries = controller.filteredEntries();
			if (idx >= 0 && idx < entries.size()) {
				controller.selectEntry(entries.get(idx).id);
				return true;
			}
		}
		return true;
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double verticalDelta, AlbumSessionController controller) {
		if (!this.listViewport.contains(mouseX, mouseY)) {
			return false;
		}
		int total = controller.filteredEntries().size();
		int visibleRows = Math.max(1, this.listViewport.height() / ROW_HEIGHT);
		int maxScroll = Math.max(0, total - visibleRows);
		if (verticalDelta < 0) {
			this.scrollOffset = Math.min(maxScroll, this.scrollOffset + 1);
		} else if (verticalDelta > 0) {
			this.scrollOffset = Math.max(0, this.scrollOffset - 1);
		}
		return true;
	}

	public boolean handleKeyPressed(int keyCode, AlbumSessionController controller) {
		if (!this.searchFocused) {
			return false;
		}
		if (keyCode == InputConstants.KEY_BACKSPACE) {
			String cur = controller.searchText();
			if (!cur.isEmpty()) {
				controller.setSearchText(cur.substring(0, cur.length() - 1));
			}
			return true;
		}
		if (keyCode == InputConstants.KEY_ESCAPE || keyCode == InputConstants.KEY_RETURN) {
			this.searchFocused = false;
			return true;
		}
		return true;
	}

	public boolean handleCharTyped(String ch, AlbumSessionController controller) {
		if (!this.searchFocused || ch == null || ch.isEmpty()) {
			return false;
		}
		controller.setSearchText(controller.searchText() + ch);
		return true;
	}

	private static String formatDuration(long durationMs) {
		long totalSec = Math.max(0L, durationMs / 1000L);
		long mins = totalSec / 60L;
		long secs = totalSec % 60L;
		return mins + ":" + String.format("%02d", secs);
	}
}
