package com.melttape.core.timeline;

import com.melttape.core.storage.EntryKind;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Immutable filter and sort specification for querying the Melt Tape Timeline.
 */
public record TimelineFilter(
		String searchText,
		Set<String> includedWorlds,
		Set<String> excludedWorlds,
		Set<String> includedInstances,
		Set<String> excludedInstances,
		Set<String> includedPlayers,
		Set<EntryKind> kinds,
		String storyId,
		boolean favoritesOnly,
		Long fromEpochMs,
		Long toEpochMs,
		SortOrder sortOrder) {

	public enum SortOrder {
		NEWEST_FIRST,
		OLDEST_FIRST,
		TITLE_ASC
	}

	public TimelineFilter {
		searchText = searchText == null ? "" : searchText.trim();
		includedWorlds = copyImmutableSet(includedWorlds);
		excludedWorlds = copyImmutableSet(excludedWorlds);
		includedInstances = copyImmutableSet(includedInstances);
		excludedInstances = copyImmutableSet(excludedInstances);
		includedPlayers = copyImmutableSet(includedPlayers);
		kinds = kinds == null || kinds.isEmpty()
				? Collections.emptySet()
				: Collections.unmodifiableSet(EnumSet.copyOf(kinds));
		storyId = storyId == null ? "" : storyId.trim();
		sortOrder = sortOrder == null ? SortOrder.NEWEST_FIRST : sortOrder;
	}

	public TimelineFilter(
			String searchText,
			Set<String> includedWorlds,
			Set<String> excludedWorlds,
			Set<String> includedInstances,
			Set<String> excludedInstances,
			Set<EntryKind> kinds,
			String storyId,
			boolean favoritesOnly,
			Long fromEpochMs,
			Long toEpochMs,
			SortOrder sortOrder) {
		this(searchText, includedWorlds, excludedWorlds, includedInstances, excludedInstances,
				Collections.emptySet(), kinds, storyId, favoritesOnly, fromEpochMs, toEpochMs, sortOrder);
	}

	public TimelineFilter(
			String searchText,
			Set<String> includedWorlds,
			Set<String> excludedWorlds,
			Set<EntryKind> kinds,
			String storyId,
			boolean favoritesOnly,
			Long fromEpochMs,
			Long toEpochMs,
			SortOrder sortOrder) {
		this(searchText, includedWorlds, excludedWorlds, Collections.emptySet(), Collections.emptySet(),
				Collections.emptySet(), kinds, storyId, favoritesOnly, fromEpochMs, toEpochMs, sortOrder);
	}

	public static Builder builder() {
		return new Builder();
	}

	public static TimelineFilter all() {
		return builder().build();
	}

	private static Set<String> copyImmutableSet(Set<String> source) {
		if (source == null || source.isEmpty()) {
			return Collections.emptySet();
		}
		Set<String> copy = new LinkedHashSet<>();
		for (String item : source) {
			if (item != null && !item.isBlank()) {
				copy.add(item.trim());
			}
		}
		return Collections.unmodifiableSet(copy);
	}

	public static final class Builder {
		private String searchText = "";
		private final Set<String> includedWorlds = new LinkedHashSet<>();
		private final Set<String> excludedWorlds = new LinkedHashSet<>();
		private final Set<String> includedInstances = new LinkedHashSet<>();
		private final Set<String> excludedInstances = new LinkedHashSet<>();
		private final Set<String> includedPlayers = new LinkedHashSet<>();
		private final Set<EntryKind> kinds = EnumSet.noneOf(EntryKind.class);
		private String storyId = "";
		private boolean favoritesOnly = false;
		private Long fromEpochMs;
		private Long toEpochMs;
		private SortOrder sortOrder = SortOrder.NEWEST_FIRST;

		public Builder searchText(String searchText) {
			this.searchText = searchText;
			return this;
		}

		public Builder includeWorld(String worldId) {
			if (worldId != null && !worldId.isBlank()) {
				this.includedWorlds.add(worldId.trim());
			}
			return this;
		}

		public Builder includeWorlds(Set<String> worldIds) {
			this.includedWorlds.clear();
			if (worldIds != null) {
				worldIds.forEach(this::includeWorld);
			}
			return this;
		}

		public Builder excludeWorld(String worldId) {
			if (worldId != null && !worldId.isBlank()) {
				this.excludedWorlds.add(worldId.trim());
			}
			return this;
		}

		public Builder excludeWorlds(Set<String> worldIds) {
			this.excludedWorlds.clear();
			if (worldIds != null) {
				worldIds.forEach(this::excludeWorld);
			}
			return this;
		}

		public Builder includeInstance(String instanceId) {
			if (instanceId != null && !instanceId.isBlank()) {
				this.includedInstances.add(instanceId.trim());
			}
			return this;
		}

		public Builder includeInstances(Set<String> instanceIds) {
			this.includedInstances.clear();
			if (instanceIds != null) {
				instanceIds.forEach(this::includeInstance);
			}
			return this;
		}

		public Builder excludeInstance(String instanceId) {
			if (instanceId != null && !instanceId.isBlank()) {
				this.excludedInstances.add(instanceId.trim());
			}
			return this;
		}

		public Builder excludeInstances(Set<String> instanceIds) {
			this.excludedInstances.clear();
			if (instanceIds != null) {
				instanceIds.forEach(this::excludeInstance);
			}
			return this;
		}

		public Builder includePlayer(String playerKeyOrName) {
			if (playerKeyOrName != null && !playerKeyOrName.isBlank()) {
				this.includedPlayers.add(playerKeyOrName.trim());
			}
			return this;
		}

		public Builder includePlayers(Set<String> playerKeys) {
			this.includedPlayers.clear();
			if (playerKeys != null) {
				playerKeys.forEach(this::includePlayer);
			}
			return this;
		}

		public Builder kinds(Set<EntryKind> kinds) {
			this.kinds.clear();
			if (kinds != null) {
				this.kinds.addAll(kinds);
			}
			return this;
		}

		public Builder storyId(String storyId) {
			this.storyId = storyId;
			return this;
		}

		public Builder favoritesOnly(boolean favoritesOnly) {
			this.favoritesOnly = favoritesOnly;
			return this;
		}

		public Builder dateRange(Long fromEpochMs, Long toEpochMs) {
			this.fromEpochMs = fromEpochMs;
			this.toEpochMs = toEpochMs;
			return this;
		}

		public Builder sortOrder(SortOrder sortOrder) {
			this.sortOrder = sortOrder;
			return this;
		}

		public TimelineFilter build() {
			return new TimelineFilter(
					this.searchText,
					this.includedWorlds,
					this.excludedWorlds,
					this.includedInstances,
					this.excludedInstances,
					this.includedPlayers,
					this.kinds,
					this.storyId,
					this.favoritesOnly,
					this.fromEpochMs,
					this.toEpochMs,
					this.sortOrder);
		}
	}
}
