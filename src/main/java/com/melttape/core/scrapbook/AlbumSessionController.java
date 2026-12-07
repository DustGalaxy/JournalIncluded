package com.melttape.core.scrapbook;

import com.melttape.api.TimelineFilterContributor;
import com.melttape.config.ConfigManager;
import com.melttape.config.MeltTapeConfig;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.NearbyPlayer;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.StoryCollection;
import com.melttape.core.storage.WorldSource;
import com.melttape.core.timeline.TimelineFilter;
import com.melttape.core.timeline.TimelineQuery;
import com.melttape.core.timeline.TimelineQuery.InstanceSource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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
	public static final double MIN_STICKER_WIDTH = 0.025;
	public static final double MIN_STICKER_HEIGHT = 0.025;

	public static double minWidgetWidth(String typeId) {
		return "sticker".equals(typeId) ? MIN_STICKER_WIDTH : MIN_WIDGET_WIDTH;
	}

	public static double minWidgetHeight(String typeId) {
		return "sticker".equals(typeId) ? MIN_STICKER_HEIGHT : MIN_WIDGET_HEIGHT;
	}

	public static final String ITEM_MODE_BADGE = "badge";
	public static final String ITEM_MODE_ICON_ONLY = "icon_only";
	private static final double DEFAULT_BADGE_W = 0.48;
	private static final double DEFAULT_BADGE_H = 0.12;
	private static final double DEFAULT_ICON_ONLY_W = 0.11;
	private static final double DEFAULT_ICON_ONLY_H = 0.09;

	public enum ViewMode {
		MOMENTS,
		STORY_BOOK
	}

	public enum Tool {
		SELECT,
		PEN,
		ARROW,
		ERASER
	}

	private final CrossInstanceLibrary library;
	private final ConfigManager configManager;
	private Collection<TimelineFilterContributor> addonFilters;
	private final AtomicInteger widgetSeq = new AtomicInteger(0);

	private List<ScrapbookEntryMetadata> allEntries = List.of();
	private List<ScrapbookEntryMetadata> filteredEntries = List.of();
	private List<StoryCollection> stories = new ArrayList<>();
	private final Map<String, Integer> storyPageCounts = new LinkedHashMap<>();
	private List<WorldSource> distinctWorlds = List.of();
	private List<InstanceSource> distinctInstances = List.of();
	private List<NearbyPlayer> distinctNearbyPlayers = List.of();

	private ViewMode viewMode = ViewMode.MOMENTS;
	private String activeStoryBookId = "";
	private String selectedEntryId = "";
	private CanvasBook activeBook = new CanvasBook();
	private CanvasHistory<CanvasBook> history = new CanvasHistory<>(new CanvasBook());
	private int spreadIndex = 0;
	private String selectedWidgetId = "";
	private Tool activeTool = Tool.SELECT;

	private String searchText = "";
	private boolean favoritesOnly = false;
	private String activeInstanceFilterId = "";
	private String activeWorldFilterId = "";
	private String activePlayerFilterKey = "";
	private EntryKind activeKindFilter = null;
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

	public void setAddonFilters(Collection<TimelineFilterContributor> addonFilters) {
		this.addonFilters = addonFilters != null ? addonFilters : List.of();
		recomputeFilteredEntries();
		ensureFilteredEntrySelection();
	}

	public MeltTapeConfig config() {
		return this.configManager.config();
	}

	public void refreshFromLibrary() {
		try {
			this.allEntries = this.library.listAllEntries();
			this.stories = new ArrayList<>(this.library.loadStories());
			refreshStoryPageCounts();
			this.distinctWorlds = TimelineQuery.extractDistinctWorlds(this.allEntries);
			this.distinctInstances = TimelineQuery.extractDistinctInstances(this.allEntries);
			this.distinctNearbyPlayers = TimelineQuery.extractDistinctNearbyPlayers(this.allEntries);
			recomputeFilteredEntries();

			if (this.viewMode == ViewMode.STORY_BOOK) {
				Optional<StoryCollection> activeStory = findStory(this.activeStoryBookId);
				if (activeStory.isPresent()) {
					loadStoryBookIntoActive(activeStory.get());
				} else {
					this.viewMode = ViewMode.MOMENTS;
					this.activeStoryBookId = "";
				}
			}

			if (this.selectedEntryId.isEmpty() || findEntry(this.selectedEntryId).isEmpty()) {
				if (!this.filteredEntries.isEmpty()) {
					selectEntry(this.filteredEntries.get(this.filteredEntries.size() - 1).id);
				} else if (!this.allEntries.isEmpty()) {
					selectEntry(this.allEntries.get(0).id);
				} else {
					this.selectedEntryId = "";
					if (this.viewMode == ViewMode.MOMENTS) {
						this.activeBook = new CanvasBook();
						this.history = new CanvasHistory<>(this.activeBook.copy());
						this.spreadIndex = 0;
						this.selectedWidgetId = "";
						this.dirty = false;
					}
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
		Optional<ScrapbookEntryMetadata> found = findEntry(entryId);
		if (found.isEmpty()) {
			return false;
		}
		if (this.viewMode == ViewMode.STORY_BOOK) {
			// In Story Book mode, clicking a moment previews/focuses it on the timeline without closing the open book
			this.selectedEntryId = entryId;
			return true;
		}
		if (this.dirty && !this.selectedEntryId.isEmpty()) {
			saveActiveBook();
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

	public void openMomentsView() {
		if (this.dirty) {
			saveActiveBook();
		}
		this.viewMode = ViewMode.MOMENTS;
		this.activeStoryBookId = "";
		this.spreadIndex = 0;
		this.selectedWidgetId = "";
		if (!this.selectedEntryId.isEmpty() && findEntry(this.selectedEntryId).isPresent()) {
			try {
				this.activeBook = this.library.loadBook(this.selectedEntryId);
			} catch (IOException ex) {
				this.activeBook = new CanvasBook();
			}
		} else {
			this.activeBook = new CanvasBook();
		}
		this.history = new CanvasHistory<>(this.activeBook.copy());
		this.dirty = false;
	}

	public boolean openMomentsViewForEntry(String entryId) {
		if (entryId != null && !entryId.isBlank() && findEntry(entryId).isPresent()) {
			this.selectedEntryId = entryId;
		}
		openMomentsView();
		return !this.selectedEntryId.isEmpty();
	}

	public boolean openStoryBook(String storyId) {
		if (storyId == null || storyId.isBlank()) {
			openMomentsView();
			return false;
		}
		Optional<StoryCollection> found = findStory(storyId.trim());
		if (found.isEmpty()) {
			return false;
		}
		if (this.dirty) {
			saveActiveBook();
		}
		this.viewMode = ViewMode.STORY_BOOK;
		this.activeStoryBookId = found.get().id;
		loadStoryBookIntoActive(found.get());
		return true;
	}

	/**
	 * Restores the last opened story and spread index if still present, otherwise falls back to the first story.
	 */
	public boolean restoreLastOpenedStory(String storyId, int savedSpreadIndex) {
		if (storyId != null && !storyId.isBlank() && openStoryBook(storyId)) {
			setSpreadIndex(savedSpreadIndex);
			return true;
		}
		if (!this.stories.isEmpty()) {
			return openStoryBook(this.stories.get(0).id);
		}
		return false;
	}

	public void setSpreadIndex(int index) {
		int maxSpread = Math.max(0, this.activeBook.spreadCount() - 1);
		this.spreadIndex = Math.max(0, Math.min(index, maxSpread));
		this.selectedWidgetId = "";
	}

	private void loadStoryBookIntoActive(StoryCollection story) {
		this.spreadIndex = 0;
		this.selectedWidgetId = "";
		try {
			this.activeBook = this.library.loadStoryBook(story);
		} catch (IOException ex) {
			LOGGER.warn("Failed to load story book {}", story.id, ex);
			this.activeBook = new CanvasBook();
		}
		this.history = new CanvasHistory<>(this.activeBook.copy());
		this.dirty = false;
	}

	public void saveActiveBook() {
		if (this.viewMode == ViewMode.STORY_BOOK) {
			if (this.activeStoryBookId.isEmpty()) {
				return;
			}
			try {
				this.library.saveStoryBook(this.activeStoryBookId, this.activeBook);
				this.storyPageCounts.put(this.activeStoryBookId, this.activeBook.pageCount());
				this.dirty = false;
			} catch (IOException ex) {
				LOGGER.warn("Failed to save story book {}", this.activeStoryBookId, ex);
			}
			return;
		}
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

	public int storyPageCount(String storyId) {
		if (storyId == null || storyId.isBlank()) {
			return 2;
		}
		if (this.viewMode == ViewMode.STORY_BOOK && Objects.equals(this.activeStoryBookId, storyId)) {
			return Math.max(1, this.activeBook.pageCount());
		}
		return this.storyPageCounts.getOrDefault(storyId, 2);
	}

	public BookCoverStyle coverStyleForStory(StoryCollection story) {
		if (story != null && story.coverStyle != null && !story.coverStyle.isBlank()) {
			return BookCoverStyle.fromId(story.coverStyle);
		}
		return config().defaultBookCover;
	}

	public PaperStyle paperStyleForStory(StoryCollection story) {
		if (story != null && story.paperStyle != null && !story.paperStyle.isBlank()) {
			return PaperStyle.fromId(story.paperStyle);
		}
		return config().defaultPaperStyle;
	}

	private void refreshStoryPageCounts() {
		this.storyPageCounts.clear();
		for (StoryCollection story : this.stories) {
			if (story == null || story.id == null || story.id.isBlank()) {
				continue;
			}
			try {
				CanvasBook book = this.library.loadStoryBook(story);
				this.storyPageCounts.put(story.id, Math.max(1, book.pageCount()));
			} catch (IOException ex) {
				this.storyPageCounts.put(story.id, 2);
			}
		}
	}

	public List<WorldSource> distinctWorlds() {
		return this.distinctWorlds;
	}

	public List<InstanceSource> distinctInstances() {
		return this.distinctInstances;
	}

	public List<NearbyPlayer> distinctNearbyPlayers() {
		return this.distinctNearbyPlayers;
	}

	public ViewMode viewMode() {
		return this.viewMode;
	}

	public String activeStoryBookId() {
		return this.activeStoryBookId;
	}

	public Optional<StoryCollection> activeStory() {
		return findStory(this.activeStoryBookId);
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

	public String activeInstanceFilterId() {
		return this.activeInstanceFilterId;
	}

	public void setActiveInstanceFilterId(String instanceId) {
		String next = instanceId == null ? "" : instanceId.trim();
		this.activeInstanceFilterId = this.activeInstanceFilterId.equals(next) ? "" : next;
		recomputeFilteredEntries();
		ensureFilteredEntrySelection();
	}

	public String activeWorldFilterId() {
		return this.activeWorldFilterId;
	}

	public void setActiveWorldFilterId(String worldId) {
		String next = worldId == null ? "" : worldId.trim();
		this.activeWorldFilterId = this.activeWorldFilterId.equals(next) ? "" : next;
		recomputeFilteredEntries();
		ensureFilteredEntrySelection();
	}

	public String activePlayerFilterKey() {
		return this.activePlayerFilterKey;
	}

	public void setActivePlayerFilter(String playerKey) {
		String next = playerKey == null ? "" : playerKey.trim();
		this.activePlayerFilterKey = this.activePlayerFilterKey.equals(next) ? "" : next;
		recomputeFilteredEntries();
		ensureFilteredEntrySelection();
	}

	public EntryKind activeKindFilter() {
		return this.activeKindFilter;
	}

	public void cycleKindFilter() {
		if (this.activeKindFilter == null) {
			this.activeKindFilter = EntryKind.CLIP;
		} else if (this.activeKindFilter == EntryKind.CLIP) {
			this.activeKindFilter = EntryKind.PHOTO;
		} else {
			this.activeKindFilter = null;
		}
		recomputeFilteredEntries();
		ensureFilteredEntrySelection();
	}

	public void clearKindFilter() {
		this.activeKindFilter = null;
		recomputeFilteredEntries();
		ensureFilteredEntrySelection();
	}

	public void clearTimelineFilters() {
		this.searchText = "";
		this.favoritesOnly = false;
		this.activeInstanceFilterId = "";
		this.activeWorldFilterId = "";
		this.activePlayerFilterKey = "";
		this.activeKindFilter = null;
		recomputeFilteredEntries();
		ensureFilteredEntrySelection();
	}

	public String activeStoryFilterId() {
		return this.activeStoryBookId;
	}

	public void setActiveStoryFilterId(String storyId) {
		String next = storyId == null ? "" : storyId.trim();
		if (next.isEmpty() || Objects.equals(this.activeStoryBookId, next)) {
			openMomentsView();
		} else {
			openStoryBook(next);
		}
	}

	private void ensureFilteredEntrySelection() {
		if (!this.filteredEntries.isEmpty()
				&& this.filteredEntries.stream().noneMatch(e -> Objects.equals(e.id, this.selectedEntryId))) {
			selectEntry(this.filteredEntries.get(this.filteredEntries.size() - 1).id);
		}
	}

	public int countEntriesInInstance(String instanceId) {
		int count = 0;
		for (ScrapbookEntryMetadata meta : this.allEntries) {
			String inst = meta.instanceId == null || meta.instanceId.isBlank() ? "default" : meta.instanceId.trim();
			if (Objects.equals(inst, instanceId)) {
				count++;
			}
		}
		return count;
	}

	public int countEntriesInWorld(String worldId) {
		int count = 0;
		for (ScrapbookEntryMetadata meta : this.allEntries) {
			String w = meta.world != null ? meta.world.worldId() : "unknown";
			if (Objects.equals(w, worldId)) {
				count++;
			}
		}
		return count;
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

	public boolean removeCurrentSpread() {
		if (!this.activeBook.removeSpread(this.spreadIndex)) {
			return false;
		}
		this.spreadIndex = Math.max(0, Math.min(this.spreadIndex, this.activeBook.spreadCount() - 1));
		this.selectedWidgetId = "";
		commitBookMutation();
		return true;
	}

	public boolean isCurrentSpreadEmpty() {
		return this.activeBook.isSpreadEmpty(this.spreadIndex);
	}

	public int currentSpreadWidgetCount() {
		return this.activeBook.spreadWidgetCount(this.spreadIndex);
	}

	public int currentSpreadStrokeCount() {
		return this.activeBook.spreadStrokeCount(this.spreadIndex);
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
		String safePrefix = (prefix == null || prefix.isBlank()) ? "w" : prefix.trim();
		String candidate;
		do {
			candidate = safePrefix + "_" + this.widgetSeq.incrementAndGet();
		} while (this.activeBook != null && this.activeBook.containsWidgetOrStrokeId(candidate));
		return candidate;
	}

	public void addWidget(int pageIndex, CanvasWidget widget) {
		CanvasWidget toAdd = widget.copy();
		if (toAdd.id == null || toAdd.id.isBlank()
				|| (this.activeBook != null && this.activeBook.containsWidgetOrStrokeId(toAdd.id))) {
			toAdd.id = nextWidgetId(toAdd.typeId == null || toAdd.typeId.isBlank() ? "w" : toAdd.typeId);
		}
		this.activeBook.addWidget(pageIndex, toAdd);
		this.selectedWidgetId = toAdd.id;
		commitBookMutation();
	}

	public static double clampWidgetX(double nx, double width) {
		double w = Math.max(CanvasWidget.MIN_SIZE, Math.min(CanvasWidget.MAX_SIZE, width));
		double keep = Math.min(0.10, w * 0.45);
		return Math.max(Math.max(-0.95, -(w - keep)), Math.min(1.0 - keep, nx));
	}

	public static double clampWidgetY(double ny, double height) {
		double h = Math.max(CanvasWidget.MIN_SIZE, Math.min(CanvasWidget.MAX_SIZE, height));
		double keep = Math.min(0.10, h * 0.45);
		return Math.max(Math.max(-0.95, -(h - keep)), Math.min(1.0 - keep, ny));
	}

	public void moveWidget(int pageIndex, String widgetId, double nx, double ny) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		copy.x = clampWidgetX(nx, copy.width);
		copy.y = clampWidgetY(ny, copy.height);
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
		return calculateCornerResize(
				origX, origY, origW, origH, dxNorm, dyNorm, dragLeft, dragTop,
				MIN_WIDGET_WIDTH, MIN_WIDGET_HEIGHT);
	}

	public static NormalizedBounds calculateCornerResize(
			double origX,
			double origY,
			double origW,
			double origH,
			double dxNorm,
			double dyNorm,
			boolean dragLeft,
			boolean dragTop,
			double minW,
			double minH) {
		double newX;
		double newW;
		if (dragLeft) {
			double right = origX + origW;
			newX = Math.max(-0.95, Math.min(right - minW, origX + dxNorm));
			newW = Math.max(minW, Math.min(CanvasWidget.MAX_SIZE, right - newX));
			if (right - newX > CanvasWidget.MAX_SIZE) {
				newX = right - CanvasWidget.MAX_SIZE;
			}
		} else {
			newX = origX;
			newW = Math.max(minW, Math.min(CanvasWidget.MAX_SIZE, origW + dxNorm));
		}
		newX = clampWidgetX(newX, newW);

		double newY;
		double newH;
		if (dragTop) {
			double bottom = origY + origH;
			newY = Math.max(-0.95, Math.min(bottom - minH, origY + dyNorm));
			newH = Math.max(minH, Math.min(CanvasWidget.MAX_SIZE, bottom - newY));
			if (bottom - newY > CanvasWidget.MAX_SIZE) {
				newY = bottom - CanvasWidget.MAX_SIZE;
			}
		} else {
			newY = origY;
			newH = Math.max(minH, Math.min(CanvasWidget.MAX_SIZE, origH + dyNorm));
		}
		newY = clampWidgetY(newY, newH);
		return new NormalizedBounds(newX, newY, newW, newH);
	}

	public void resizeWidget(int pageIndex, String widgetId, double nw, double nh) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		copy.width = Math.max(minWidgetWidth(copy.typeId), Math.min(CanvasWidget.MAX_SIZE, nw));
		copy.height = Math.max(minWidgetHeight(copy.typeId), Math.min(CanvasWidget.MAX_SIZE, nh));
		copy.x = clampWidgetX(copy.x, copy.width);
		copy.y = clampWidgetY(copy.y, copy.height);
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
		double clampedW = Math.max(minWidgetWidth(copy.typeId), Math.min(CanvasWidget.MAX_SIZE, nw));
		double clampedH = Math.max(minWidgetHeight(copy.typeId), Math.min(CanvasWidget.MAX_SIZE, nh));
		copy.width = clampedW;
		copy.height = clampedH;
		copy.x = clampWidgetX(nx, clampedW);
		copy.y = clampWidgetY(ny, clampedH);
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

	public void updateWidgetBackNote(int pageIndex, String widgetId, String note) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		if (note == null || note.isBlank()) {
			copy.properties.remove("backNote");
		} else {
			copy.properties.put("backNote", note.trim());
		}
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	public void updateWidgetZoom(int pageIndex, String widgetId, MediaZoomCrop crop) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty() || crop == null) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		crop.writeToProperties(copy.properties);
		this.activeBook.updateWidget(pageIndex, copy);
		saveActiveBook();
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
		moved.x = clampWidgetX(nx, moved.width);
		moved.y = clampWidgetY(ny, moved.height);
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

	public static float snapRotation(float rawDeg) {
		if (Float.isNaN(rawDeg) || Float.isInfinite(rawDeg)) {
			return 0.0f;
		}
		float normalized = ((rawDeg % 360.0f) + 540.0f) % 360.0f - 180.0f;
		float[] targets = {-180.0f, -135.0f, -90.0f, -45.0f, 0.0f, 45.0f, 90.0f, 135.0f, 180.0f};
		for (float target : targets) {
			if (Math.abs(normalized - target) <= 4.0f) {
				return target == -180.0f ? 180.0f : target;
			}
		}
		return normalized;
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

	public void setItemChipStyle(int pageIndex, String widgetId, String styleId) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		copy.frameId = styleId == null || styleId.isBlank() ? "classic" : styleId.trim();
		if (ITEM_MODE_ICON_ONLY.equalsIgnoreCase(copy.properties.get("displayMode"))) {
			applyItemChipDisplayMode(copy, ITEM_MODE_BADGE);
		}
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	public void setItemChipDisplayMode(int pageIndex, String widgetId, String displayMode) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		applyItemChipDisplayMode(copy, displayMode);
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	public void toggleItemChipDisplayMode(int pageIndex, String widgetId) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		String current = found.get().properties.getOrDefault("displayMode", ITEM_MODE_BADGE);
		String next = ITEM_MODE_ICON_ONLY.equalsIgnoreCase(current) ? ITEM_MODE_BADGE : ITEM_MODE_ICON_ONLY;
		setItemChipDisplayMode(pageIndex, widgetId, next);
	}

	public void updateItemChipDescription(int pageIndex, String widgetId, String description) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		String trimmed = description == null ? "" : description.trim();
		if (trimmed.isEmpty()) {
			copy.properties.remove("description");
		} else {
			copy.properties.put("description", trimmed);
		}
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	public void replaceItemChipData(int pageIndex, String widgetId, java.util.Map<String, String> itemProps) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty() || itemProps == null) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		copy.properties.remove("itemStackJson");
		copy.properties.remove("tooltipLines");
		copy.properties.remove("itemCount");
		for (java.util.Map.Entry<String, String> entry : itemProps.entrySet()) {
			if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
				copy.properties.put(entry.getKey().trim(), entry.getValue());
			}
		}
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	private static void applyItemChipDisplayMode(CanvasWidget copy, String displayMode) {
		String target = ITEM_MODE_ICON_ONLY.equalsIgnoreCase(displayMode) ? ITEM_MODE_ICON_ONLY : ITEM_MODE_BADGE;
		String current = ITEM_MODE_ICON_ONLY.equalsIgnoreCase(copy.properties.get("displayMode"))
				? ITEM_MODE_ICON_ONLY : ITEM_MODE_BADGE;
		copy.properties.put("displayMode", target);
		if (target.equals(current)) {
			return;
		}
		if (ITEM_MODE_ICON_ONLY.equals(target)) {
			copy.properties.put("savedBadgeW", Double.toString(copy.width));
			copy.properties.put("savedBadgeH", Double.toString(copy.height));
			copy.width = DEFAULT_ICON_ONLY_W;
			copy.height = DEFAULT_ICON_ONLY_H;
		} else {
			double w = parseDoubleOr(copy.properties.get("savedBadgeW"), DEFAULT_BADGE_W);
			double h = parseDoubleOr(copy.properties.get("savedBadgeH"), DEFAULT_BADGE_H);
			copy.width = Math.max(MIN_WIDGET_WIDTH, Math.min(1.0, w));
			copy.height = Math.max(MIN_WIDGET_HEIGHT, Math.min(1.0, h));
		}
		copy.x = clampWidgetX(copy.x, copy.width);
		copy.y = clampWidgetY(copy.y, copy.height);
	}

	private static double parseDoubleOr(String raw, double fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		try {
			double val = Double.parseDouble(raw.trim());
			return Double.isFinite(val) ? val : fallback;
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}

	public BookCoverStyle activeCoverStyle() {
		if (this.viewMode == ViewMode.STORY_BOOK) {
			if (this.activeBook.coverStyleId != null && !this.activeBook.coverStyleId.isBlank()) {
				return BookCoverStyle.fromId(this.activeBook.coverStyleId);
			}
			Optional<StoryCollection> story = activeStory();
			if (story.isPresent() && !story.get().coverStyle.isBlank()) {
				return BookCoverStyle.fromId(story.get().coverStyle);
			}
		} else if (this.activeBook.coverStyleId != null && !this.activeBook.coverStyleId.isBlank()) {
			return BookCoverStyle.fromId(this.activeBook.coverStyleId);
		}
		return this.configManager.config().defaultBookCover;
	}

	public PaperStyle activePaperStyle() {
		if (this.viewMode == ViewMode.STORY_BOOK) {
			if (this.activeBook.paperStyleId != null && !this.activeBook.paperStyleId.isBlank()) {
				return PaperStyle.fromId(this.activeBook.paperStyleId);
			}
			Optional<StoryCollection> story = activeStory();
			if (story.isPresent() && !story.get().paperStyle.isBlank()) {
				return PaperStyle.fromId(story.get().paperStyle);
			}
		} else if (this.activeBook.paperStyleId != null && !this.activeBook.paperStyleId.isBlank()) {
			return PaperStyle.fromId(this.activeBook.paperStyleId);
		}
		return this.configManager.config().defaultPaperStyle;
	}

	public void setActiveCoverStyle(BookCoverStyle style) {
		BookCoverStyle next = style != null ? style : BookCoverStyle.LEATHER;
		this.activeBook.coverStyleId = next.id();
		if (this.viewMode == ViewMode.STORY_BOOK) {
			activeStory().ifPresent(s -> {
				s.coverStyle = next.id();
				saveStoriesSafe();
			});
		} else {
			this.configManager.config().defaultBookCover = next;
			this.configManager.save();
		}
		commitBookMutation();
	}

	public void setActivePaperStyle(PaperStyle style) {
		PaperStyle next = style != null ? style : PaperStyle.PARCHMENT;
		this.activeBook.paperStyleId = next.id();
		if (this.viewMode == ViewMode.STORY_BOOK) {
			activeStory().ifPresent(s -> {
				s.paperStyle = next.id();
				saveStoriesSafe();
			});
		} else {
			this.configManager.config().defaultPaperStyle = next;
			this.configManager.save();
		}
		commitBookMutation();
	}

	public void undoLastStroke(int pageIndex) {
		if (this.activeBook.undoLastStroke(pageIndex)) {
			commitBookMutation();
		}
	}

	public boolean eraseStrokesByIds(int pageIndex, Collection<String> strokeIds, boolean commit) {
		if (!this.activeBook.removeStrokesByIds(pageIndex, strokeIds)) {
			return false;
		}
		this.dirty = true;
		if (commit) {
			commitBookMutation();
		}
		return true;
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
		PipNoteData updated = PipNoteData.fromProperties(copy.properties)
				.withCollapsed(!"true".equalsIgnoreCase(copy.properties.get("collapsed")));
		copy.properties.clear();
		copy.properties.putAll(updated.toProperties());
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	public void updatePipNoteData(int pageIndex, String widgetId, PipNoteData data) {
		if (data == null) {
			return;
		}
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		copy.properties.clear();
		copy.properties.putAll(data.toProperties());
		this.activeBook.updateWidget(pageIndex, copy);
		commitBookMutation();
	}

	public void setWidgetFrame(int pageIndex, String widgetId, String frameId, String embeddedHash) {
		Optional<CanvasWidget> found = findWidget(pageIndex, widgetId);
		if (found.isEmpty()) {
			return;
		}
		CanvasWidget copy = found.get().copy();
		copy.frameId = (frameId == null || frameId.isBlank()) ? "polaroid" : frameId.trim();
		if (embeddedHash != null && !embeddedHash.isBlank()) {
			copy.properties.put("frameEmbeddedHash", embeddedHash.trim());
		} else {
			copy.properties.remove("frameEmbeddedHash");
		}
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

	public String activeMusicTrackId() {
		if (this.viewMode == ViewMode.STORY_BOOK) {
			return activeStory().map(s -> s.musicTrackId).orElse("");
		}
		return selectedEntry().map(e -> e.musicTrackId).orElse("");
	}

	public void setSelectedMusicTrack(String trackId) {
		String clean = trackId == null ? "" : trackId.trim();
		if (this.viewMode == ViewMode.STORY_BOOK) {
			activeStory().ifPresent(story -> {
				story.musicTrackId = clean;
				saveStoriesSafe();
			});
			return;
		}
		Optional<ScrapbookEntryMetadata> entryOpt = selectedEntry();
		if (entryOpt.isEmpty()) {
			return;
		}
		ScrapbookEntryMetadata meta = entryOpt.get();
		meta.musicTrackId = clean;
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

	public void updateSelectedEntryCaption(String caption) {
		Optional<ScrapbookEntryMetadata> entryOpt = selectedEntry();
		if (entryOpt.isEmpty()) {
			return;
		}
		ScrapbookEntryMetadata meta = entryOpt.get();
		meta.caption = caption == null ? "" : caption.trim();
		persistEntryMetadata(meta);
	}

	public void updateSelectedEntryTags(String commaSeparatedTags) {
		Optional<ScrapbookEntryMetadata> entryOpt = selectedEntry();
		if (entryOpt.isEmpty()) {
			return;
		}
		ScrapbookEntryMetadata meta = entryOpt.get();
		List<String> parsed = new ArrayList<>();
		if (commaSeparatedTags != null && !commaSeparatedTags.isBlank()) {
			for (String token : commaSeparatedTags.split("[,;]")) {
				String clean = token.trim();
				if (clean.startsWith("#")) {
					clean = clean.substring(1).trim();
				}
				if (!clean.isEmpty()) {
					parsed.add(clean);
				}
			}
		}
		meta.tags = parsed;
		meta.sanitize();
		persistEntryMetadata(meta);
	}

	public List<StoryCollection> storiesContainingEntry(String entryId) {
		if (entryId == null || entryId.isBlank()) {
			return List.of();
		}
		List<StoryCollection> matched = new ArrayList<>();
		for (StoryCollection story : this.stories) {
			if (story.entryIds != null && story.entryIds.contains(entryId)) {
				matched.add(story);
			}
		}
		return List.copyOf(matched);
	}

	public StoryCollection createStory(String title) {
		String clean = title == null || title.isBlank() ? "Story " + (this.stories.size() + 1) : title.trim();
		String id = "story_" + System.currentTimeMillis() + "_" + (this.stories.size() + 1);
		StoryCollection story = new StoryCollection(
				id, clean, "", 0xFF8B5CF6, System.currentTimeMillis(), List.of());
		this.stories.add(story);
		saveStoriesSafe();
		try {
			this.library.saveStoryBook(id, new CanvasBook());
		} catch (IOException ex) {
			LOGGER.warn("Failed to create story book {}", id, ex);
		}
		openStoryBook(id);
		return story;
	}

	public boolean pasteMomentIntoActiveStory(String entryId, int pageIndex, double nx, double ny) {
		if (this.viewMode != ViewMode.STORY_BOOK || this.activeStoryBookId.isEmpty()) {
			return false;
		}
		Optional<ScrapbookEntryMetadata> entryOpt = findEntry(entryId);
		if (entryOpt.isEmpty()) {
			return false;
		}
		ScrapbookEntryMetadata entry = entryOpt.get();
		int safePage = Math.max(0, Math.min(this.activeBook.pageCount() - 1, pageIndex));
		CanvasWidget widget = buildMomentWidget(entry, nx, ny);
		this.activeBook.addWidget(safePage, widget);
		this.selectedWidgetId = widget.id;
		linkEntryAndStory(entry, this.activeStoryBookId);
		commitBookMutation();
		return true;
	}

	public boolean pasteMomentIntoStory(String entryId, String storyId) {
		if (entryId == null || entryId.isBlank() || storyId == null || storyId.isBlank()) {
			return false;
		}
		Optional<ScrapbookEntryMetadata> entryOpt = findEntry(entryId);
		Optional<StoryCollection> storyOpt = findStory(storyId);
		if (entryOpt.isEmpty() || storyOpt.isEmpty()) {
			return false;
		}
		ScrapbookEntryMetadata entry = entryOpt.get();
		StoryCollection story = storyOpt.get();

		if (this.viewMode == ViewMode.STORY_BOOK && Objects.equals(this.activeStoryBookId, story.id)) {
			int targetPage = this.activeBook.page(leftPageIndex()).widgets.size() <= this.activeBook.page(rightPageIndex()).widgets.size()
					? leftPageIndex() : rightPageIndex();
			int slot = this.activeBook.page(targetPage).widgets.size();
			double nx = 0.08 + (slot % 2) * 0.14;
			double ny = 0.14 + (slot % 3) * 0.12;
			return pasteMomentIntoActiveStory(entry.id, targetPage, nx, ny);
		}

		try {
			CanvasBook storyBook = this.library.loadStoryBook(story);
			int targetPage = storyBook.pageCount() - 1;
			if (storyBook.page(targetPage).widgets.size() >= 2) {
				targetPage = storyBook.addSpread() * 2;
			}
			int slot = storyBook.page(targetPage).widgets.size();
			CanvasWidget widget = buildMomentWidget(entry, 0.08 + (slot % 2) * 0.14, 0.14 + (slot % 2) * 0.12);
			storyBook.addWidget(targetPage, widget);
			this.library.saveStoryBook(story.id, storyBook);
			linkEntryAndStory(entry, story.id);
			return true;
		} catch (IOException ex) {
			LOGGER.warn("Failed to paste moment {} into story {}", entryId, storyId, ex);
			return false;
		}
	}

	private CanvasWidget buildMomentWidget(ScrapbookEntryMetadata entry, double nx, double ny) {
		String typeId = entry.kind == EntryKind.CLIP ? "clip" : "photo";
		String media = !entry.mediaFileName.isBlank() ? entry.mediaFileName : entry.thumbnailFileName;
		double w = 0.48;
		double h = 0.32;
		double clampedX = Math.max(0.03, Math.min(1.0 - w - 0.03, nx - w * 0.5));
		double clampedY = Math.max(0.10, Math.min(1.0 - h - 0.06, ny - h * 0.5));
		return new CanvasWidget(
				nextWidgetId("moment"),
				typeId,
				clampedX, clampedY, w, h,
				-1.5f + ((this.widgetSeq.get() % 5) - 2) * 1.2f,
				5,
				"polaroid",
				java.util.Map.of(
						"entryId", entry.id,
						"media", media,
						"caption", entry.title != null ? entry.title : ""));
	}

	private void linkEntryAndStory(ScrapbookEntryMetadata entry, String storyId) {
		if (!entry.storyIds.contains(storyId)) {
			List<String> next = new ArrayList<>(entry.storyIds);
			next.add(storyId);
			entry.storyIds = next;
			persistEntryMetadata(entry);
		}
		findStory(storyId).ifPresent(story -> {
			if (!story.entryIds.contains(entry.id)) {
				List<String> next = new ArrayList<>(story.entryIds);
				next.add(entry.id);
				story.entryIds = next;
				saveStoriesSafe();
			}
		});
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
		for (ScrapbookEntryMetadata meta : this.allEntries) {
			if (meta.storyIds.contains(storyId)) {
				List<String> updated = new ArrayList<>(meta.storyIds);
				updated.remove(storyId);
				meta.storyIds = updated;
				persistEntryMetadata(meta);
			}
		}
		try {
			this.library.deleteStoryDirectory(storyId);
		} catch (IOException ex) {
			LOGGER.warn("Failed to delete story directory {}", storyId, ex);
		}
		saveStoriesSafe();
		if (Objects.equals(this.activeStoryBookId, storyId)) {
			this.dirty = false;
			openMomentsView();
		}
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

	private Optional<StoryCollection> findStory(String storyId) {
		if (storyId == null || storyId.isBlank()) {
			return Optional.empty();
		}
		for (StoryCollection s : this.stories) {
			if (Objects.equals(s.id, storyId)) {
				return Optional.of(s);
			}
		}
		return Optional.empty();
	}

	private Optional<ScrapbookEntryMetadata> findEntry(String entryId) {
		for (ScrapbookEntryMetadata meta : this.allEntries) {
			if (Objects.equals(meta.id, entryId)) {
				return Optional.of(meta);
			}
		}
		return Optional.empty();
	}

	public Optional<CanvasWidget> findWidget(int pageIndex, String widgetId) {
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
		TimelineFilter.Builder builder = TimelineFilter.builder()
				.searchText(this.searchText)
				.excludeWorlds(this.configManager.config().excludedWorlds)
				.favoritesOnly(this.favoritesOnly)
				.sortOrder(TimelineFilter.SortOrder.OLDEST_FIRST);
		if (!this.activeWorldFilterId.isEmpty()) {
			builder.includeWorld(this.activeWorldFilterId);
		} else if (!this.configManager.config().includedWorlds.isEmpty()) {
			builder.includeWorlds(this.configManager.config().includedWorlds);
		}
		if (!this.activeInstanceFilterId.isEmpty()) {
			builder.includeInstance(this.activeInstanceFilterId);
		}
		if (!this.activePlayerFilterKey.isEmpty()) {
			builder.includePlayer(this.activePlayerFilterKey);
		}
		if (this.activeKindFilter != null) {
			builder.kinds(EnumSet.of(this.activeKindFilter));
		}
		this.filteredEntries = TimelineQuery.filterAndSort(this.allEntries, builder.build(), this.addonFilters);
	}
}
