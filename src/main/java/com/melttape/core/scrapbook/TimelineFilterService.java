package com.melttape.core.scrapbook;

import com.melttape.api.TimelineFilterContributor;
import com.melttape.config.MeltTapeConfig;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.NearbyPlayer;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.WorldSource;
import com.melttape.core.timeline.TimelineFilter;
import com.melttape.core.timeline.TimelineQuery;
import com.melttape.core.timeline.TimelineQuery.InstanceSource;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

/**
 * Pure-Java service managing timeline filter state, distinct facet extraction,
 * and filtered entry list computation.
 */
public final class TimelineFilterService {
	private Collection<TimelineFilterContributor> addonFilters;
	private List<ScrapbookEntryMetadata> filteredEntries = List.of();
	private List<WorldSource> distinctWorlds = List.of();
	private List<InstanceSource> distinctInstances = List.of();
	private List<NearbyPlayer> distinctNearbyPlayers = List.of();

	private String searchText = "";
	private boolean favoritesOnly = false;
	private String activeInstanceFilterId = "";
	private String activeWorldFilterId = "";
	private String activePlayerFilterKey = "";
	private EntryKind activeKindFilter = null;

	public TimelineFilterService(Collection<TimelineFilterContributor> addonFilters) {
		this.addonFilters = addonFilters != null ? addonFilters : List.of();
	}

	public void setAddonFilters(Collection<TimelineFilterContributor> addonFilters) {
		this.addonFilters = addonFilters != null ? addonFilters : List.of();
	}

	public void refreshFacets(List<ScrapbookEntryMetadata> allEntries) {
		this.distinctWorlds = TimelineQuery.extractDistinctWorlds(allEntries);
		this.distinctInstances = TimelineQuery.extractDistinctInstances(allEntries);
		this.distinctNearbyPlayers = TimelineQuery.extractDistinctNearbyPlayers(allEntries);
	}

	public void recompute(List<ScrapbookEntryMetadata> allEntries, MeltTapeConfig config) {
		TimelineFilter.Builder builder = TimelineFilter.builder()
				.searchText(this.searchText)
				.excludeWorlds(config.excludedWorlds)
				.favoritesOnly(this.favoritesOnly)
				.sortOrder(TimelineFilter.SortOrder.OLDEST_FIRST);
		if (!this.activeWorldFilterId.isEmpty()) {
			builder.includeWorld(this.activeWorldFilterId);
		} else if (!config.includedWorlds.isEmpty()) {
			builder.includeWorlds(config.includedWorlds);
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
		this.filteredEntries = TimelineQuery.filterAndSort(allEntries, builder.build(), this.addonFilters);
	}

	public List<ScrapbookEntryMetadata> filteredEntries() {
		return this.filteredEntries;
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

	public String searchText() {
		return this.searchText;
	}

	public void setSearchText(String text) {
		this.searchText = text == null ? "" : text;
	}

	public boolean isFavoritesOnly() {
		return this.favoritesOnly;
	}

	public void toggleFavoritesOnly() {
		this.favoritesOnly = !this.favoritesOnly;
	}

	public String activeInstanceFilterId() {
		return this.activeInstanceFilterId;
	}

	public void toggleInstanceFilterId(String instanceId) {
		String next = instanceId == null ? "" : instanceId.trim();
		this.activeInstanceFilterId = this.activeInstanceFilterId.equals(next) ? "" : next;
	}

	public String activeWorldFilterId() {
		return this.activeWorldFilterId;
	}

	public void toggleWorldFilterId(String worldId) {
		String next = worldId == null ? "" : worldId.trim();
		this.activeWorldFilterId = this.activeWorldFilterId.equals(next) ? "" : next;
	}

	public String activePlayerFilterKey() {
		return this.activePlayerFilterKey;
	}

	public void togglePlayerFilter(String playerKey) {
		String next = playerKey == null ? "" : playerKey.trim();
		this.activePlayerFilterKey = this.activePlayerFilterKey.equals(next) ? "" : next;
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
	}

	public void clearKindFilter() {
		this.activeKindFilter = null;
	}

	public void clearAll() {
		this.searchText = "";
		this.favoritesOnly = false;
		this.activeInstanceFilterId = "";
		this.activeWorldFilterId = "";
		this.activePlayerFilterKey = "";
		this.activeKindFilter = null;
	}

	public int countEntriesInInstance(List<ScrapbookEntryMetadata> allEntries, String instanceId) {
		int count = 0;
		for (ScrapbookEntryMetadata meta : allEntries) {
			String inst = meta.instanceId == null || meta.instanceId.isBlank() ? "default" : meta.instanceId.trim();
			if (Objects.equals(inst, instanceId)) {
				count++;
			}
		}
		return count;
	}

	public int countEntriesInWorld(List<ScrapbookEntryMetadata> allEntries, String worldId) {
		int count = 0;
		for (ScrapbookEntryMetadata meta : allEntries) {
			String w = meta.world != null ? meta.world.worldId() : "unknown";
			if (Objects.equals(w, worldId)) {
				count++;
			}
		}
		return count;
	}
}
