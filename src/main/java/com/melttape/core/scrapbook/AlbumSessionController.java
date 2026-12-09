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
import com.melttape.core.timeline.TimelineQuery.InstanceSource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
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

	public static final double MIN_WIDGET_WIDTH = WidgetManipulationService.MIN_WIDGET_WIDTH;
	public static final double MIN_WIDGET_HEIGHT = WidgetManipulationService.MIN_WIDGET_HEIGHT;
	public static final double MIN_STICKER_WIDTH = WidgetManipulationService.MIN_STICKER_WIDTH;
	public static final double MIN_STICKER_HEIGHT = WidgetManipulationService.MIN_STICKER_HEIGHT;

	public static double minWidgetWidth(String typeId) {
		return WidgetManipulationService.minWidgetWidth(typeId);
	}

	public static double minWidgetHeight(String typeId) {
		return WidgetManipulationService.minWidgetHeight(typeId);
	}

	public static final String ITEM_MODE_BADGE = WidgetManipulationService.ITEM_MODE_BADGE;
	public static final String ITEM_MODE_ICON_ONLY = WidgetManipulationService.ITEM_MODE_ICON_ONLY;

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
	private final TimelineFilterService filterService;
	private final WidgetManipulationService widgetService = new WidgetManipulationService();

	private List<ScrapbookEntryMetadata> allEntries = List.of();
	private List<StoryCollection> stories = new ArrayList<>();
	private final Map<String, Integer> storyPageCounts = new LinkedHashMap<>();

	private ViewMode viewMode = ViewMode.MOMENTS;
	private String activeStoryBookId = "";
	private String selectedEntryId = "";
	private CanvasBook activeBook = new CanvasBook();
	private CanvasHistory<CanvasBook> history = new CanvasHistory<>(new CanvasBook());
	private int spreadIndex = 0;
	private String selectedWidgetId = "";
	private Tool activeTool = Tool.SELECT;

	private boolean settingsOpen = false;
	private boolean dirty = false;

	public AlbumSessionController(
			CrossInstanceLibrary library,
			ConfigManager configManager,
			Collection<TimelineFilterContributor> addonFilters) {
		this.library = Objects.requireNonNull(library, "library must not be null");
		this.configManager = Objects.requireNonNull(configManager, "configManager must not be null");
		this.filterService = new TimelineFilterService(addonFilters);
	}

	public CrossInstanceLibrary library() {
		return this.library;
	}

	public void setAddonFilters(Collection<TimelineFilterContributor> addonFilters) {
		this.filterService.setAddonFilters(addonFilters);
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
			this.filterService.refreshFacets(this.allEntries);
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
				List<ScrapbookEntryMetadata> filtered = this.filterService.filteredEntries();
				if (!filtered.isEmpty()) {
					selectEntry(filtered.get(filtered.size() - 1).id);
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
		return this.filterService.filteredEntries();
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
		return this.filterService.distinctWorlds();
	}

	public List<InstanceSource> distinctInstances() {
		return this.filterService.distinctInstances();
	}

	public List<NearbyPlayer> distinctNearbyPlayers() {
		return this.filterService.distinctNearbyPlayers();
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

	public float activeBookScaleW() {
		return this.activeBook != null ? this.activeBook.bookScaleW : 1.0f;
	}

	public float activeBookScaleH() {
		return this.activeBook != null ? this.activeBook.bookScaleH : 1.0f;
	}

	public void setActiveBookScale(float scaleW, float scaleH) {
		if (this.activeBook == null) {
			return;
		}
		this.activeBook.bookScaleW = scaleW;
		this.activeBook.bookScaleH = scaleH;
		this.activeBook.sanitize();
		saveActiveBook();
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
		return this.filterService.searchText();
	}

	public void setSearchText(String text) {
		this.filterService.setSearchText(text);
		recomputeFilteredEntries();
	}

	public boolean isFavoritesOnly() {
		return this.filterService.isFavoritesOnly();
	}

	public void toggleFavoritesOnly() {
		this.filterService.toggleFavoritesOnly();
		recomputeFilteredEntries();
	}

	public String activeInstanceFilterId() {
		return this.filterService.activeInstanceFilterId();
	}

	public void setActiveInstanceFilterId(String instanceId) {
		this.filterService.toggleInstanceFilterId(instanceId);
		recomputeFilteredEntries();
		ensureFilteredEntrySelection();
	}

	public String activeWorldFilterId() {
		return this.filterService.activeWorldFilterId();
	}

	public void setActiveWorldFilterId(String worldId) {
		this.filterService.toggleWorldFilterId(worldId);
		recomputeFilteredEntries();
		ensureFilteredEntrySelection();
	}

	public String activePlayerFilterKey() {
		return this.filterService.activePlayerFilterKey();
	}

	public void setActivePlayerFilter(String playerKey) {
		this.filterService.togglePlayerFilter(playerKey);
		recomputeFilteredEntries();
		ensureFilteredEntrySelection();
	}

	public EntryKind activeKindFilter() {
		return this.filterService.activeKindFilter();
	}

	public void cycleKindFilter() {
		this.filterService.cycleKindFilter();
		recomputeFilteredEntries();
		ensureFilteredEntrySelection();
	}

	public void clearKindFilter() {
		this.filterService.clearKindFilter();
		recomputeFilteredEntries();
		ensureFilteredEntrySelection();
	}

	public void clearTimelineFilters() {
		this.filterService.clearAll();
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
		List<ScrapbookEntryMetadata> filtered = this.filterService.filteredEntries();
		if (!filtered.isEmpty()
				&& filtered.stream().noneMatch(e -> Objects.equals(e.id, this.selectedEntryId))) {
			selectEntry(filtered.get(filtered.size() - 1).id);
		}
	}

	public int countEntriesInInstance(String instanceId) {
		return this.filterService.countEntriesInInstance(this.allEntries, instanceId);
	}

	public int countEntriesInWorld(String worldId) {
		return this.filterService.countEntriesInWorld(this.allEntries, worldId);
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
		return this.widgetService.nextWidgetId(this.activeBook, prefix);
	}

	public void addWidget(int pageIndex, CanvasWidget widget) {
		CanvasWidget added = this.widgetService.addWidget(this.activeBook, pageIndex, widget);
		this.selectedWidgetId = added.id;
		commitBookMutation();
	}

	public Optional<CanvasWidget> duplicateWidget(int pageIndex, String widgetId) {
		Optional<CanvasWidget> duplicated = this.widgetService.duplicateWidget(this.activeBook, pageIndex, widgetId);
		if (duplicated.isPresent()) {
			this.selectedWidgetId = duplicated.get().id;
			commitBookMutation();
		}
		return duplicated;
	}

	public static double clampWidgetX(double nx, double width) {
		return WidgetManipulationService.clampWidgetX(nx, width);
	}

	public static double clampWidgetY(double ny, double height) {
		return WidgetManipulationService.clampWidgetY(ny, height);
	}

	public void moveWidget(int pageIndex, String widgetId, double nx, double ny) {
		if (this.widgetService.moveWidget(this.activeBook, pageIndex, widgetId, nx, ny)) {
			this.dirty = true;
		}
	}

	public static NormalizedBounds calculateCornerResize(
			double origX, double origY, double origW, double origH,
			double dxNorm, double dyNorm,
			boolean dragLeft, boolean dragTop) {
		return calculateCornerResize(
				origX, origY, origW, origH, dxNorm, dyNorm, dragLeft, dragTop,
				MIN_WIDGET_WIDTH, MIN_WIDGET_HEIGHT);
	}

	public static NormalizedBounds calculateCornerResize(
			double origX, double origY, double origW, double origH,
			double dxNorm, double dyNorm,
			boolean dragLeft, boolean dragTop,
			double minW, double minH) {
		return WidgetManipulationService.calculateCornerResize(
				origX, origY, origW, origH, dxNorm, dyNorm, dragLeft, dragTop, minW, minH);
	}

	public void resizeWidget(int pageIndex, String widgetId, double nw, double nh) {
		if (this.widgetService.resizeWidget(this.activeBook, pageIndex, widgetId, nw, nh)) {
			this.dirty = true;
		}
	}

	public void resizeWidgetBounds(
			int pageIndex, String widgetId, double nx, double ny, double nw, double nh) {
		if (this.widgetService.resizeWidgetBounds(this.activeBook, pageIndex, widgetId, nx, ny, nw, nh)) {
			this.dirty = true;
		}
	}

	public void updateWidgetText(int pageIndex, String widgetId, String text) {
		updateWidgetProperty(pageIndex, widgetId, "text", text == null ? "" : text);
	}

	public void updateWidgetProperty(int pageIndex, String widgetId, String key, String value) {
		if (this.widgetService.updateWidgetProperty(this.activeBook, pageIndex, widgetId, key, value)) {
			commitBookMutation();
		}
	}

	public void updateWidgetProperties(int pageIndex, String widgetId, Map<String, String> updates) {
		if (this.widgetService.updateWidgetProperties(this.activeBook, pageIndex, widgetId, updates)) {
			commitBookMutation();
		}
	}

	public void updatePipNoteTitle(int pageIndex, String widgetId, String title) {
		updateWidgetProperty(pageIndex, widgetId, "title", title == null ? "" : title);
	}

	public void updateWidgetCaption(int pageIndex, String widgetId, String caption) {
		if (this.widgetService.updateWidgetCaption(this.activeBook, pageIndex, widgetId, caption)) {
			commitBookMutation();
		}
	}

	public void updateWidgetBackNote(int pageIndex, String widgetId, String note) {
		if (this.widgetService.updateWidgetBackNote(this.activeBook, pageIndex, widgetId, note)) {
			commitBookMutation();
		}
	}

	public void updateWidgetZoom(int pageIndex, String widgetId, MediaZoomCrop crop) {
		if (this.widgetService.updateWidgetZoom(this.activeBook, pageIndex, widgetId, crop)) {
			saveActiveBook();
		}
	}

	public boolean transferWidgetToPage(int fromPage, int toPage, String widgetId, double nx, double ny) {
		Optional<CanvasWidget> moved = this.widgetService.transferWidgetToPage(
				this.activeBook, fromPage, toPage, widgetId, nx, ny);
		if (moved.isPresent()) {
			this.selectedWidgetId = moved.get().id;
			this.dirty = true;
			return true;
		}
		return false;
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
			if (this.widgetService.rotateWidget(this.activeBook, p, this.selectedWidgetId, deltaDeg)) {
				commitBookMutation();
				return;
			}
		}
	}

	public void setWidgetRotation(int pageIndex, String widgetId, float rotationDeg) {
		if (this.widgetService.setWidgetRotation(this.activeBook, pageIndex, widgetId, rotationDeg)) {
			this.dirty = true;
		}
	}

	public static float snapRotation(float rawDeg) {
		return WidgetManipulationService.snapRotation(rawDeg);
	}

	public void setWidgetFrame(int pageIndex, String widgetId, String frameId) {
		if (this.widgetService.setWidgetFrame(this.activeBook, pageIndex, widgetId, frameId)) {
			commitBookMutation();
		}
	}

	public void togglePipKind(int pageIndex, String widgetId) {
		if (this.widgetService.togglePipKind(this.activeBook, pageIndex, widgetId)) {
			commitBookMutation();
		}
	}

	public void setItemChipStyle(int pageIndex, String widgetId, String styleId) {
		if (this.widgetService.setItemChipStyle(this.activeBook, pageIndex, widgetId, styleId)) {
			commitBookMutation();
		}
	}

	public void setItemChipDisplayMode(int pageIndex, String widgetId, String displayMode) {
		if (this.widgetService.setItemChipDisplayMode(this.activeBook, pageIndex, widgetId, displayMode)) {
			commitBookMutation();
		}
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
		if (this.widgetService.updateItemChipDescription(this.activeBook, pageIndex, widgetId, description)) {
			commitBookMutation();
		}
	}

	public void replaceItemChipData(int pageIndex, String widgetId, Map<String, String> itemProps) {
		if (this.widgetService.replaceItemChipData(this.activeBook, pageIndex, widgetId, itemProps)) {
			commitBookMutation();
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
		if (this.widgetService.togglePipNoteCollapsed(this.activeBook, pageIndex, widgetId)) {
			commitBookMutation();
		}
	}

	public void updatePipNoteData(int pageIndex, String widgetId, PipNoteData data) {
		if (this.widgetService.updatePipNoteData(this.activeBook, pageIndex, widgetId, data)) {
			commitBookMutation();
		}
	}

	public void setWidgetFrame(int pageIndex, String widgetId, String frameId, String embeddedHash) {
		if (this.widgetService.setWidgetFrameWithHash(this.activeBook, pageIndex, widgetId, frameId, embeddedHash)) {
			commitBookMutation();
		}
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

	public boolean trimSelectedClip(long startMs, long endMs) {
		Optional<ScrapbookEntryMetadata> entryOpt = selectedEntry();
		if (entryOpt.isEmpty()) {
			return false;
		}
		boolean ok = ClipEditService.trimClip(this.library, entryOpt.get(), startMs, endMs);
		if (ok) {
			recomputeFilteredEntries();
		}
		return ok;
	}

	public boolean setSelectedClipCoverFrame(long atMs) {
		Optional<ScrapbookEntryMetadata> entryOpt = selectedEntry();
		if (entryOpt.isEmpty()) {
			return false;
		}
		boolean ok = ClipEditService.setClipCoverFrame(this.library, entryOpt.get(), atMs);
		if (ok) {
			recomputeFilteredEntries();
		}
		return ok;
	}

	public Optional<ScrapbookEntryMetadata> createTimelapseFromPhotos(
			List<String> photoEntryIds, int fps, String title) {
		Optional<ScrapbookEntryMetadata> created = ClipEditService.createTimelapseFromPhotos(
				this.library, this.allEntries, photoEntryIds, fps, title);
		if (created.isPresent()) {
			refreshFromLibrary();
		}
		return created;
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
				-1.5f + ((this.widgetService.currentSequence() % 5) - 2) * 1.2f,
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
		return this.widgetService.findWidget(this.activeBook, pageIndex, widgetId);
	}

	private void recomputeFilteredEntries() {
		this.filterService.recompute(this.allEntries, this.configManager.config());
	}
}
