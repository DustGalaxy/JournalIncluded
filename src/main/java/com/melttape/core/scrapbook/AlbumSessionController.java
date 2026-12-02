package com.melttape.core.scrapbook;

import com.melttape.api.TimelineFilterContributor;
import com.melttape.config.ConfigManager;
import com.melttape.config.MeltTapeConfig;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.StoryCollection;
import com.melttape.core.storage.WorldSource;
import com.melttape.core.timeline.TimelineFilter;
import com.melttape.core.timeline.TimelineQuery;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Headless UI controller coordinating timeline filtering, Story collections,
 * 2-page scrapbook editing, and undo/redo history without Minecraft client dependencies.
 */
public final class AlbumSessionController {
	private static final Logger LOGGER = LoggerFactory.getLogger("melt_tape");

	public record NormalizedBounds(double x, double y, double width, double height) {
	}

	public static final double MIN_WIDGET_WIDTH = 0.08;
	public static final double MIN_WIDGET_HEIGHT = 0.06;

	public enum Tool {
		SELECT,
		PEN,
		ARROW
	}

	private final CrossInstanceLibrary library;
	private final ConfigManager configManager;
	private final Collection<TimelineFilterContributor> addonFilters;
	private final AtomicInteger widgetSeq = new AtomicInteger(0);

	private List<ScrapbookEntryMetadata> allEntries = List.of();
	private List<ScrapbookEntryMetadata> filteredEntries = List.of();
	private List<StoryCollection> stories = new ArrayList<>();
	private List<WorldSource> distinctWorlds = List.of();

	private String selectedEntryId = "";
	private CanvasBook activeBook = new CanvasBook();
	private CanvasHistory<CanvasBook> history = new CanvasHistory<>(new CanvasBook());
	private int spreadIndex = 0;
	private String selectedWidgetId = "";
	private Tool activeTool = Tool.SELECT;

	private String searchText = "";
	private boolean favoritesOnly = false;
	private String activeStoryFilterId = "";
	private boolean settingsOpen = false;
	private boolean dirty = false;

	public AlbumSessionController(
			CrossInstanceLibrary library,
			ConfigManager configManager,
			Collection<TimelineFilterContributor> addonFilters) {
		this.library = Objects.requireNonNull(library, "library must not be null");
		this.configManager = Objects.requireNonNull(configManager, "configManager must not be null");
		this.addonFilters = addonFilters != null ? addonFilters : List.of();
	}

	public CrossInstanceLibrary library() {
		return this.library;
	}

	public MeltTapeConfig config() {
		return this.configManager.config();
	}

	public void refreshFromLibrary() {
		try {
			this.allEntries = this.library.listAllEntries();
			this.stories = new ArrayList<>(this.library.loadStories());
			this.distinctWorlds = TimelineQuery.extractDistinctWorlds(this.allEntries);
			recomputeFilteredEntries();

			if (this.selectedEntryId.isEmpty() || findEntry(this.selectedEntryId).isEmpty()) {
				if (!this.filteredEntries.isEmpty()) {
					selectEntry(this.filteredEntries.get(this.filteredEntries.size() - 1).id);
				} else if (!this.allEntries.isEmpty()) {
					selectEntry(this.allEntries.get(0).id);
				} else {
					this.selectedEntryId = "";
					this.activeBook = new CanvasBook();
					this.history = new CanvasHistory<>(this.activeBook.copy());
					this.spreadIndex = 0;
					this.selectedWidgetId = "";
					this.dirty = false;
				}
			}
		} catch (IOException ex) {
			LOGGER.warn("Failed to refresh Melt Tape library", ex);
		}
	}

	public boolean selectEntry(String entryId) {
		if (entryId == null || entryId.isBlank()) {
			return false;
		}
		if (this.dirty && !this.selectedEntryId.isEmpty()) {
			saveActiveBook();
		}
		Optional<ScrapbookEntryMetadata> found = findEntry(entryId);
		if (found.isEmpty()) {
			return false;
		}
		this.selectedEntryId = entryId;
		this.spreadIndex = 0;
		this.selectedWidgetId = "";
		try {
			this.activeBook = this.library.loadBook(entryId);
		} catch (IOException ex) {
			LOGGER.warn("Failed to load book for {}", entryId, ex);
			this.activeBook = new CanvasBook();
		}
		this.history = new CanvasHistory<>(this.activeBook.copy());
		this.dirty = false;
		return true;
	}

	public void saveActiveBook() {
		if (this.selectedEntryId.isEmpty()) {
			return;
		}
		try {
			this.library.saveBook(this.selectedEntryId, this.activeBook);
			this.dirty = false;
		} catch (IOException ex) {
			LOGGER.warn("Failed to save book for {}", this.selectedEntryId, ex);
		}
	}

	public Optional<ScrapbookEntryMetadata> selectedEntry() {
		return findEntry(this.selectedEntryId);
	}

	public List<ScrapbookEntryMetadata> filteredEntries() {
		return this.filteredEntries;
	}

	public List<ScrapbookEntryMetadata> allEntries() {
		return this.allEntries;
	}

	public List<StoryCollection> stories() {
		return List.copyOf(this.stories);
	}

	public List<WorldSource> distinctWorlds() {
		return this.distinctWorlds;
	}

	public CanvasBook activeBook() {
		return this.activeBook;
	}

	public int spreadIndex() {
		return this.spreadIndex;
	}

	public int leftPageIndex() {
		return this.spreadIndex * 2;
	}

	public int rightPageIndex() {
		return this.spreadIndex * 2 + 1;
	}

	public String selectedWidgetId() {
		return this.selectedWidgetId;
	}

	public void setSelectedWidgetId(String widgetId) {
		this.selectedWidgetId = widgetId == null ? "" : widgetId;
	}

	public Tool activeTool() {
		return this.activeTool;
	}

	public void setActiveTool(Tool tool) {
		this.activeTool = tool != null ? tool : Tool.SELECT;
	}

	public boolean isSettingsOpen() {
		return this.settingsOpen;
	}

	public void setSettingsOpen(boolean open) {
		this.settingsOpen = open;
	}

	public String searchText() {
		return this.searchText;
	}

	public void setSearchText(String text) {
		this.searchText = text == null ? "" : text;
		recomputeFilteredEntries();
	}

	public boolean isFavoritesOnly() {
		return this.favoritesOnly;
	}

	public void toggleFavoritesOnly() {
		this.favoritesOnly = !this.favoritesOnly;
		recomputeFilteredEntries();
	}

	public String activeStoryFilterId() {
		return this.activeStoryFilterId;
	}

	public void setActiveStoryFilterId(String storyId) {
		String next = storyId == null ? "" : storyId.trim();
		this.activeStoryFilterId = this.activeStoryFilterId.equals(next) ? "" : next;
		recomputeFilteredEntries();
		if (!this.filteredEntries.isEmpty()
				&& this.filteredEntries.stream().noneMatch(e -> Objects.equals(e.id, this.selectedEntryId))) {
			selectEntry(this.filteredEntries.get(this.filteredEntries.size() - 1).id);
		}
	}

	public void toggleWorldExcluded(String worldId) {
		if (worldId == null || worldId.isBlank()) {
			return;
		}
		Set<String> excluded = new LinkedHashSet<>(this.configManager.config().excludedWorlds);
		if (!excluded.remove(worldId)) {
			excluded.add(worldId);
		}
		this.configManager.config().excludedWorlds = excluded;
		this.configManager.save();
		recomputeFilteredEntries();
	}

	public boolean isWorldExcluded(String worldId) {
		return this.configManager.config().excludedWorlds.contains(worldId);
	}

	public void addSpread() {
		this.spreadIndex = this.activeBook.addSpread();
		commitBookMutation();
	}

	public void prevSpread() {
		if (this.spreadIndex > 0) {
			this.spreadIndex--;
		}
	}

	public void nextSpread() {
		if (this.spreadIndex + 1 < this.activeBook.spreadCount()) {
			this.spreadIndex++;
		}
	}

	public String nextWidgetId(String prefix) {
		return (prefix == null ? "w" : prefix) + "_" + this.widgetSeq.incrementAndGet();
	}

	public void addWidget(int pageIndex, CanvasWidget widget) {
		this.activeBook.addWidget(pageIndex, widget);
		this.selectedWidgetId = widget.id;
		commitBookMutation();
	}

	public void moveWidget(int pageIndex, String widgetId, double nx, double ny) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		copy.x = Math.max(0.0, Math.min(1.0 - copy.width, nx));
		copy.y = Math.max(0.0, Math.min(1.0 - copy.height, ny));
		this.activeBook.updateWidget(pageIndex, copy);
		this.dirty = true;
	}

	public static NormalizedBounds calculateCornerResize(
			double origX,
			double origY,
			double origW,
			double origH,
			double dxNorm,
			double dyNorm,
			boolean dragLeft,
			boolean dragTop) {
		double newX;
		double newW;
		if (dragLeft) {
			double right = Math.min(1.0, origX + origW);
			newX = Math.max(0.0, Math.min(right - MIN_WIDGET_WIDTH, origX + dxNorm));
			newW = Math.max(MIN_WIDGET_WIDTH, right - newX);
		} else {
			newX = Math.max(0.0, origX);
			newW = Math.max(MIN_WIDGET_WIDTH, Math.min(1.0 - newX, origW + dxNorm));
		}

		double newY;
		double newH;
		if (dragTop) {
			double bottom = Math.min(1.0, origY + origH);
			newY = Math.max(0.0, Math.min(bottom - MIN_WIDGET_HEIGHT, origY + dyNorm));
			newH = Math.max(MIN_WIDGET_HEIGHT, bottom - newY);
		} else {
			newY = Math.max(0.0, origY);
			newH = Math.max(MIN_WIDGET_HEIGHT, Math.min(1.0 - newY, origH + dyNorm));
		}
		return new NormalizedBounds(newX, newY, newW, newH);
	}

	public void resizeWidget(int pageIndex, String widgetId, double nw, double nh) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		copy.width = Math.max(MIN_WIDGET_WIDTH, Math.min(1.0 - copy.x, nw));
		copy.height = Math.max(MIN_WIDGET_HEIGHT, Math.min(1.0 - copy.y, nh));
		this.activeBook.updateWidget(pageIndex, copy);
		this.dirty = true;
	}

	public void resizeWidgetBounds(
			int pageIndex,
			String widgetId,
			double nx,
			double ny,
			double nw,
			double nh) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		double clampedX = Math.max(0.0, Math.min(1.0 - MIN_WIDGET_WIDTH, nx));
		double clampedY = Math.max(0.0, Math.min(1.0 - MIN_WIDGET_HEIGHT, ny));
		copy.x = clampedX;
		copy.y = clampedY;
		copy.width = Math.max(MIN_WIDGET_WIDTH, Math.min(1.0 - clampedX, nw));
		copy.height = Math.max(MIN_WIDGET_HEIGHT, Math.min(1.0 - clampedY, nh));
		this.activeBook.updateWidget(pageIndex, copy);
		this.dirty = true;
	}

	public void updateWidgetText(int pageIndex, String widgetId, String text) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		copy.properties.put("text", text == null ? "" : text);
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	public void updatePipNoteTitle(int pageIndex, String widgetId, String title) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		copy.properties.put("title", title == null ? "" : title);
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	public void updateWidgetCaption(int pageIndex, String widgetId, String caption) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		if (caption == null) {
			copy.properties.remove("caption");
		} else {
			copy.properties.put("caption", caption.trim());
		}
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	public boolean transferWidgetToPage(int fromPage, int toPage, String widgetId, double nx, double ny) {
		if (fromPage == toPage || toPage < 0 || toPage >= this.activeBook.pageCount()) {
			return false;
		}
		Optional<CanvasWidget> found = findWidget(fromPage, widgetId);
		if (found.isEmpty()) {
			return false;
		}
		CanvasWidget moved = found.get().copy();
		moved.x = Math.max(0.0, Math.min(1.0 - moved.width, nx));
		moved.y = Math.max(0.0, Math.min(1.0 - moved.height, ny));
		this.activeBook.removeWidget(fromPage, widgetId);
		this.activeBook.addWidget(toPage, moved);
		this.selectedWidgetId = moved.id;
		this.dirty = true;
		return true;
	}

	public void bringWidgetToFront(int pageIndex, String widgetId) {
		if (this.activeBook.bringToFront(pageIndex, widgetId)) {
			commitBookMutation();
		}
	}

	public void sendWidgetToBack(int pageIndex, String widgetId) {
		if (this.activeBook.sendToBack(pageIndex, widgetId)) {
			commitBookMutation();
		}
	}

	public void commitCurrentGesture() {
		commitBookMutation();
	}

	public void rotateSelectedWidget(float deltaDeg) {
		if (this.selectedWidgetId.isEmpty()) {
			return;
		}
		for (int p : new int[] {leftPageIndex(), rightPageIndex()}) {
			Optional<CanvasWidget> found = findWidget(p, this.selectedWidgetId);
			if (found.isPresent()) {
				CanvasWidget copy = found.get().copy();
				copy.rotationDeg += deltaDeg;
				copy.sanitize();
				this.activeBook.updateWidget(p, copy);
				commitBookMutation();
				return;
			}
		}
	}

	public void setWidgetRotation(int pageIndex, String widgetId, float rotationDeg) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		copy.rotationDeg = rotationDeg;
		copy.sanitize();
		this.activeBook.updateWidget(pageIndex, copy);
		this.dirty = true;
	}

	public void setWidgetFrame(int pageIndex, String widgetId, String frameId) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		copy.frameId = frameId == null ? "" : frameId.trim();
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	public void togglePipKind(int pageIndex, String widgetId) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		String current = copy.properties.getOrDefault("kind", "book");
		copy.properties.put("kind", "sign".equals(current) ? "book" : "sign");
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	public BookCoverStyle activeCoverStyle() {
		if (this.activeBook.coverStyleId != null && !this.activeBook.coverStyleId.isBlank()) {
			return BookCoverStyle.fromId(this.activeBook.coverStyleId);
		}
		return this.configManager.config().defaultBookCover;
	}

	public PaperStyle activePaperStyle() {
		if (this.activeBook.paperStyleId != null && !this.activeBook.paperStyleId.isBlank()) {
			return PaperStyle.fromId(this.activeBook.paperStyleId);
		}
		return this.configManager.config().defaultPaperStyle;
	}

	public void setActiveCoverStyle(BookCoverStyle style) {
		BookCoverStyle next = style != null ? style : BookCoverStyle.LEATHER;
		this.activeBook.coverStyleId = next.id();
		this.configManager.config().defaultBookCover = next;
		this.configManager.save();
		commitBookMutation();
	}

	public void setActivePaperStyle(PaperStyle style) {
		PaperStyle next = style != null ? style : PaperStyle.PARCHMENT;
		this.activeBook.paperStyleId = next.id();
		this.configManager.config().defaultPaperStyle = next;
		this.configManager.save();
		commitBookMutation();
	}

	public void undoLastStroke(int pageIndex) {
		if (this.activeBook.undoLastStroke(pageIndex)) {
			commitBookMutation();
		}
	}

	public void deleteSelectedWidget() {
		if (this.selectedWidgetId.isEmpty()) {
			return;
		}
		for (int p : new int[] {leftPageIndex(), rightPageIndex()}) {
			if (this.activeBook.removeWidget(p, this.selectedWidgetId)) {
				this.selectedWidgetId = "";
				commitBookMutation();
				return;
			}
		}
	}

	public void togglePipNoteCollapsed(int pageIndex, String widgetId) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		boolean collapsed = "true".equalsIgnoreCase(copy.properties.get("collapsed"));
		copy.properties.put("collapsed", Boolean.toString(!collapsed));
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	public void addStroke(int pageIndex, DrawStroke stroke) {
		this.activeBook.addStroke(pageIndex, stroke);
		commitBookMutation();
	}

	public boolean undo() {
		Optional<CanvasBook> prev = this.history.undo();
		if (prev.isEmpty()) {
			return false;
		}
		this.activeBook = prev.get().copy();
		this.spreadIndex = Math.min(this.spreadIndex, Math.max(0, this.activeBook.spreadCount() - 1));
		this.selectedWidgetId = "";
		this.dirty = true;
		return true;
	}

	public boolean redo() {
		Optional<CanvasBook> next = this.history.redo();
		if (next.isEmpty()) {
			return false;
		}
		this.activeBook = next.get().copy();
		this.spreadIndex = Math.min(this.spreadIndex, Math.max(0, this.activeBook.spreadCount() - 1));
		this.selectedWidgetId = "";
		this.dirty = true;
		return true;
	}

	public boolean canUndo() {
		return this.history.canUndo();
	}

	public boolean canRedo() {
		return this.history.canRedo();
	}

	public void toggleSelectedFavorite() {
		Optional<ScrapbookEntryMetadata> entryOpt = selectedEntry();
		if (entryOpt.isEmpty()) {
			return;
		}
		ScrapbookEntryMetadata meta = entryOpt.get();
		meta.favorite = !meta.favorite;
		persistEntryMetadata(meta);
	}

	public void setSelectedMusicTrack(String trackId) {
		Optional<ScrapbookEntryMetadata> entryOpt = selectedEntry();
		if (entryOpt.isEmpty()) {
			return;
		}
		ScrapbookEntryMetadata meta = entryOpt.get();
		meta.musicTrackId = trackId == null ? "" : trackId.trim();
		persistEntryMetadata(meta);
	}

	public void renameSelectedEntry(String newTitle) {
		if (newTitle == null || newTitle.isBlank()) {
			return;
		}
		Optional<ScrapbookEntryMetadata> entryOpt = selectedEntry();
		if (entryOpt.isEmpty()) {
			return;
		}
		ScrapbookEntryMetadata meta = entryOpt.get();
		meta.title = newTitle.trim();
		persistEntryMetadata(meta);
	}

	public StoryCollection createStory(String title) {
		String clean = title == null || title.isBlank() ? "Story " + (this.stories.size() + 1) : title.trim();
		String id = "story_" + System.currentTimeMillis() + "_" + (this.stories.size() + 1);
		List<String> initialEntries = this.selectedEntryId.isEmpty() ? List.of() : List.of(this.selectedEntryId);
		StoryCollection story = new StoryCollection(
				id, clean, this.selectedEntryId, 0xFF8B5CF6, System.currentTimeMillis(), initialEntries);
		this.stories.add(story);
		if (!this.selectedEntryId.isEmpty()) {
			selectedEntry().ifPresent(meta -> {
				if (!meta.storyIds.contains(id)) {
					meta.storyIds.add(id);
					persistEntryMetadata(meta);
				}
			});
		}
		try {
			this.library.saveStories(this.stories);
		} catch (IOException ex) {
			LOGGER.warn("Failed to save stories", ex);
		}
		return story;
	}

	public void renameStory(String storyId, String newTitle) {
		if (storyId == null || storyId.isBlank() || newTitle == null || newTitle.isBlank()) {
			return;
		}
		String clean = newTitle.trim();
		for (StoryCollection story : this.stories) {
			if (Objects.equals(story.id, storyId)) {
				story.title = clean;
				saveStoriesSafe();
				return;
			}
		}
	}

	public void toggleEntryInStory(String entryId, String storyId) {
		if (entryId == null || entryId.isBlank() || storyId == null || storyId.isBlank()) {
			return;
		}
		Optional<ScrapbookEntryMetadata> entryOpt = findEntry(entryId);
		if (entryOpt.isEmpty()) {
			return;
		}
		ScrapbookEntryMetadata meta = entryOpt.get();
		StoryCollection targetStory = null;
		for (StoryCollection s : this.stories) {
			if (Objects.equals(s.id, storyId)) {
				targetStory = s;
				break;
			}
		}
		if (targetStory == null) {
			return;
		}

		List<String> metaStories = new ArrayList<>(meta.storyIds);
		List<String> storyEntries = new ArrayList<>(targetStory.entryIds);
		if (metaStories.contains(storyId)) {
			metaStories.remove(storyId);
			storyEntries.remove(entryId);
		} else {
			metaStories.add(storyId);
			if (!storyEntries.contains(entryId)) {
				storyEntries.add(entryId);
			}
		}
		meta.storyIds = metaStories;
		targetStory.entryIds = storyEntries;
		saveStoriesSafe();
		persistEntryMetadata(meta);
	}

	public void deleteStory(String storyId) {
		if (storyId == null || storyId.isBlank()) {
			return;
		}
		boolean removed = this.stories.removeIf(s -> Objects.equals(s.id, storyId));
		if (!removed) {
			return;
		}
		if (Objects.equals(this.activeStoryFilterId, storyId)) {
			this.activeStoryFilterId = "";
		}
		for (ScrapbookEntryMetadata meta : this.allEntries) {
			if (meta.storyIds.contains(storyId)) {
				List<String> updated = new ArrayList<>(meta.storyIds);
				updated.remove(storyId);
				meta.storyIds = updated;
				persistEntryMetadata(meta);
			}
		}
		saveStoriesSafe();
		recomputeFilteredEntries();
	}

	public boolean deleteSelectedEntry() {
		if (this.selectedEntryId.isEmpty()) {
			return false;
		}
		String idToDelete = this.selectedEntryId;
		try {
			if (!this.library.deleteEntry(idToDelete)) {
				return false;
			}
			boolean storiesChanged = false;
			for (StoryCollection story : this.stories) {
				if (story.entryIds.contains(idToDelete)) {
					List<String> updated = new ArrayList<>(story.entryIds);
					updated.remove(idToDelete);
					story.entryIds = updated;
					storiesChanged = true;
				}
			}
			if (storiesChanged) {
				saveStoriesSafe();
			}
			this.selectedEntryId = "";
			this.dirty = false;
			refreshFromLibrary();
			return true;
		} catch (IOException ex) {
			LOGGER.warn("Failed to delete entry {}", idToDelete, ex);
			return false;
		}
	}

	public int storyEntryCount(String storyId) {
		int count = 0;
		for (ScrapbookEntryMetadata meta : this.allEntries) {
			if (meta.storyIds.contains(storyId)) {
				count++;
			}
		}
		return count;
	}

	private void saveStoriesSafe() {
		try {
			this.library.saveStories(this.stories);
		} catch (IOException ex) {
			LOGGER.warn("Failed to save stories", ex);
		}
	}

	private void persistEntryMetadata(ScrapbookEntryMetadata meta) {
		try {
			this.library.createEntry(meta);
			recomputeFilteredEntries();
		} catch (IOException ex) {
			LOGGER.warn("Failed to update entry metadata {}", meta.id, ex);
		}
	}

	private void commitBookMutation() {
		this.history.record(this.activeBook.copy());
		this.dirty = true;
		saveActiveBook();
	}

	private Optional<ScrapbookEntryMetadata> findEntry(String entryId) {
		for (ScrapbookEntryMetadata meta : this.allEntries) {
			if (Objects.equals(meta.id, entryId)) {
				return Optional.of(meta);
			}
		}
		return Optional.empty();
	}

	private Optional<CanvasWidget> findWidget(int pageIndex, String widgetId) {
		if (pageIndex < 0 || pageIndex >= this.activeBook.pageCount()) {
			return Optional.empty();
		}
		for (CanvasWidget widget : this.activeBook.page(pageIndex).widgets) {
			if (Objects.equals(widget.id, widgetId)) {
				return Optional.of(widget);
			}
		}
		return Optional.empty();
	}

	private void recomputeFilteredEntries() {
		TimelineFilter filter = TimelineFilter.builder()
				.searchText(this.searchText)
				.includeWorlds(this.configManager.config().includedWorlds)
				.excludeWorlds(this.configManager.config().excludedWorlds)
				.storyId(this.activeStoryFilterId)
				.favoritesOnly(this.favoritesOnly)
				.sortOrder(TimelineFilter.SortOrder.OLDEST_FIRST)
				.build();
		this.filteredEntries = TimelineQuery.filterAndSort(this.allEntries, filter, this.addonFilters);
	}
}
