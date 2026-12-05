package com.melttape.core.timeline;

import com.melttape.api.TimelineFilterContributor;
import com.melttape.core.storage.NearbyPlayer;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.WorldSource;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Pure-Java filtering, sorting, and date-grouping engine for the Melt Tape Timeline.
 */
public final class TimelineQuery {
	public record InstanceSource(String instanceId, String displayName) {
	}

	private TimelineQuery() {
	}

	public static List<ScrapbookEntryMetadata> filterAndSort(
			List<ScrapbookEntryMetadata> entries,
			TimelineFilter filter,
			Collection<TimelineFilterContributor> addonFilters) {
		if (entries == null || entries.isEmpty()) {
			return List.of();
		}
		TimelineFilter effective = filter != null ? filter : TimelineFilter.all();
		String queryLower = effective.searchText().toLowerCase(Locale.ROOT);

		List<ScrapbookEntryMetadata> matched = new ArrayList<>();
		for (ScrapbookEntryMetadata entry : entries) {
			if (entry != null && matchesFilter(entry, effective, queryLower, addonFilters)) {
				matched.add(entry);
			}
		}

		matched.sort(comparatorFor(effective.sortOrder()));
		return matched;
	}

	public static LinkedHashMap<LocalDate, List<ScrapbookEntryMetadata>> groupByDate(
			List<ScrapbookEntryMetadata> entries,
			ZoneId zoneId) {
		Objects.requireNonNull(zoneId, "zoneId must not be null");
		LinkedHashMap<LocalDate, List<ScrapbookEntryMetadata>> grouped = new LinkedHashMap<>();
		if (entries == null || entries.isEmpty()) {
			return grouped;
		}
		for (ScrapbookEntryMetadata entry : entries) {
			if (entry == null) {
				continue;
			}
			LocalDate date = Instant.ofEpochMilli(entry.createdEpochMs).atZone(zoneId).toLocalDate();
			grouped.computeIfAbsent(date, ignored -> new ArrayList<>()).add(entry);
		}
		return grouped;
	}

	public static List<WorldSource> extractDistinctWorlds(List<ScrapbookEntryMetadata> entries) {
		if (entries == null || entries.isEmpty()) {
			return List.of();
		}
		Map<String, WorldSource> byId = new LinkedHashMap<>();
		for (ScrapbookEntryMetadata entry : entries) {
			if (entry != null && entry.world != null) {
				byId.putIfAbsent(entry.world.worldId(), entry.world);
			}
		}
		List<WorldSource> worlds = new ArrayList<>(byId.values());
		worlds.sort(Comparator.comparing(WorldSource::displayName, String.CASE_INSENSITIVE_ORDER));
		return worlds;
	}

	public static List<InstanceSource> extractDistinctInstances(List<ScrapbookEntryMetadata> entries) {
		if (entries == null || entries.isEmpty()) {
			return List.of();
		}
		Map<String, InstanceSource> byId = new LinkedHashMap<>();
		for (ScrapbookEntryMetadata entry : entries) {
			if (entry == null) {
				continue;
			}
			String id = entry.instanceId == null || entry.instanceId.isBlank() ? "default" : entry.instanceId.trim();
			String name = entry.instanceName == null || entry.instanceName.isBlank() ? "Default" : entry.instanceName.trim();
			byId.putIfAbsent(id, new InstanceSource(id, name));
		}
		List<InstanceSource> instances = new ArrayList<>(byId.values());
		instances.sort(Comparator.comparing(InstanceSource::displayName, String.CASE_INSENSITIVE_ORDER));
		return instances;
	}

	public static List<NearbyPlayer> extractDistinctNearbyPlayers(List<ScrapbookEntryMetadata> entries) {
		if (entries == null || entries.isEmpty()) {
			return List.of();
		}
		Map<String, NearbyPlayer> byKey = new LinkedHashMap<>();
		for (ScrapbookEntryMetadata entry : entries) {
			if (entry == null || entry.nearbyPlayers == null) {
				continue;
			}
			for (NearbyPlayer p : entry.nearbyPlayers) {
				if (p != null && p.isValid()) {
					byKey.putIfAbsent(p.filterKey(), p);
				}
			}
		}
		List<NearbyPlayer> players = new ArrayList<>(byKey.values());
		players.sort(Comparator.comparing(NearbyPlayer::name, String.CASE_INSENSITIVE_ORDER));
		return players;
	}

	private static boolean matchesFilter(
			ScrapbookEntryMetadata entry,
			TimelineFilter filter,
			String queryLower,
			Collection<TimelineFilterContributor> addonFilters) {
		String worldId = entry.world != null ? entry.world.worldId() : "unknown";
		if (filter.excludedWorlds().contains(worldId)) {
			return false;
		}
		if (!filter.includedWorlds().isEmpty() && !filter.includedWorlds().contains(worldId)) {
			return false;
		}
		String instanceId = entry.instanceId == null || entry.instanceId.isBlank() ? "default" : entry.instanceId.trim();
		if (filter.excludedInstances().contains(instanceId)) {
			return false;
		}
		if (!filter.includedInstances().isEmpty() && !filter.includedInstances().contains(instanceId)) {
			return false;
		}
		if (!filter.includedPlayers().isEmpty() && !matchesAnyIncludedPlayer(entry, filter.includedPlayers())) {
			return false;
		}
		if (!filter.kinds().isEmpty() && !filter.kinds().contains(entry.kind)) {
			return false;
		}
		if (!filter.storyId().isEmpty() && !entry.storyIds.contains(filter.storyId())) {
			return false;
		}
		if (filter.favoritesOnly() && !entry.favorite) {
			return false;
		}
		if (filter.fromEpochMs() != null && entry.createdEpochMs < filter.fromEpochMs()) {
			return false;
		}
		if (filter.toEpochMs() != null && entry.createdEpochMs > filter.toEpochMs()) {
			return false;
		}
		if (!queryLower.isEmpty()) {
			return matchesQuery(entry, filter.searchText(), queryLower, addonFilters);
		}
		return true;
	}

	private static boolean matchesQuery(
			ScrapbookEntryMetadata entry,
			String rawQuery,
			String queryLower,
			Collection<TimelineFilterContributor> addonFilters) {
		if (containsIgnoreCase(entry.title, queryLower)
				|| containsIgnoreCase(entry.caption, queryLower)
				|| containsIgnoreCase(entry.biome, queryLower)
				|| containsIgnoreCase(entry.instanceName, queryLower)
				|| (entry.world != null && containsIgnoreCase(entry.world.displayName(), queryLower))) {
			return true;
		}
		for (String tag : entry.tags) {
			if (containsIgnoreCase(tag, queryLower)) {
				return true;
			}
		}
		if (entry.nearbyPlayers != null) {
			for (NearbyPlayer np : entry.nearbyPlayers) {
				if (np != null && containsIgnoreCase(np.name(), queryLower)) {
					return true;
				}
			}
		}
		if (addonFilters != null) {
			for (TimelineFilterContributor contributor : addonFilters) {
				if (contributor != null && contributor.matches(entry, rawQuery)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean matchesAnyIncludedPlayer(
			ScrapbookEntryMetadata entry,
			java.util.Set<String> includedPlayers) {
		if (entry.nearbyPlayers == null || entry.nearbyPlayers.isEmpty()) {
			return false;
		}
		for (NearbyPlayer np : entry.nearbyPlayers) {
			if (np == null || !np.isValid()) {
				continue;
			}
			for (String target : includedPlayers) {
				if (np.filterKey().equalsIgnoreCase(target)
						|| np.uuid().equalsIgnoreCase(target)
						|| np.name().equalsIgnoreCase(target)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean containsIgnoreCase(String field, String queryLower) {
		return field != null && field.toLowerCase(Locale.ROOT).contains(queryLower);
	}

	private static Comparator<ScrapbookEntryMetadata> comparatorFor(TimelineFilter.SortOrder sortOrder) {
		return switch (sortOrder) {
			case OLDEST_FIRST -> Comparator
					.comparingLong((ScrapbookEntryMetadata e) -> e.createdEpochMs)
					.thenComparing(e -> e.id);
			case TITLE_ASC -> Comparator
					.comparing((ScrapbookEntryMetadata e) -> e.title == null ? "" : e.title,
							String.CASE_INSENSITIVE_ORDER)
					.thenComparing(Comparator.comparingLong((ScrapbookEntryMetadata e) -> e.createdEpochMs).reversed());
			case NEWEST_FIRST -> Comparator
					.comparingLong((ScrapbookEntryMetadata e) -> e.createdEpochMs)
					.reversed()
					.thenComparing(e -> e.id);
		};
	}
}
