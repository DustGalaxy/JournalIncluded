package com.melttape.core.timeline;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.melttape.api.TimelineFilterContributor;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.NearbyPlayer;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.WorldSource;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TimelineQueryTest {
	@Test
	void filtersByWorldInclusionExclusionSearchStoryFavoritesAndSorts() {
		ScrapbookEntryMetadata e1 = entry("e1", EntryKind.PHOTO, 1_700_000_100_000L,
				"Замок на горе", "Построили башню", "world_a", "Выживание", true, "story_1", List.of("стройка"));
		ScrapbookEntryMetadata e2 = entry("e2", EntryKind.CLIP, 1_700_000_300_000L,
				"Nether Clutch", "Saved by pearl", "world_b", "SMP Server", false, "story_1", List.of("pvp"));
		ScrapbookEntryMetadata e3 = entry("e3", EntryKind.CLIP, 1_700_000_200_000L,
				"Alpha Base", "Old base", "world_c", "Creative", true, "story_2", List.of("redstone"));

		List<ScrapbookEntryMetadata> all = List.of(e1, e2, e3);

		// Exclusion overrides inclusion
		TimelineFilter worldFilter = TimelineFilter.builder()
				.includeWorlds(Set.of("world_a", "world_b"))
				.excludeWorld("world_b")
				.build();
		List<ScrapbookEntryMetadata> worldMatched = TimelineQuery.filterAndSort(all, worldFilter, List.of());
		assertEquals(List.of("e1"), worldMatched.stream().map(e -> e.id).toList());

		// Case-insensitive Cyrillic search
		TimelineFilter cyrillicFilter = TimelineFilter.builder()
				.searchText("БАШНЮ")
				.build();
		assertEquals(List.of("e1"),
				TimelineQuery.filterAndSort(all, cyrillicFilter, List.of()).stream().map(e -> e.id).toList());

		// Addon filter contributor match
		TimelineFilterContributor customDimensionFilter = new TimelineFilterContributor() {
			@Override
			public String filterId() {
				return "tag_prefix";
			}

			@Override
			public boolean matches(ScrapbookEntryMetadata entry, String queryToken) {
				return entry.tags.stream().anyMatch(t -> t.startsWith(queryToken));
			}
		};
		TimelineFilter addonQuery = TimelineFilter.builder().searchText("red").build();
		assertEquals(List.of("e3"),
				TimelineQuery.filterAndSort(all, addonQuery, List.of(customDimensionFilter))
						.stream().map(e -> e.id).toList());

		// Sort by title ascending
		TimelineFilter titleSort = TimelineFilter.builder()
				.sortOrder(TimelineFilter.SortOrder.TITLE_ASC)
				.build();
		List<String> sortedIds = TimelineQuery.filterAndSort(all, titleSort, List.of())
				.stream().map(e -> e.id).toList();
		assertEquals(List.of("e3", "e2", "e1"), sortedIds);

		// Distinct worlds & date grouping
		assertEquals(3, TimelineQuery.extractDistinctWorlds(all).size());
		LinkedHashMap<LocalDate, List<ScrapbookEntryMetadata>> grouped =
				TimelineQuery.groupByDate(all, ZoneOffset.UTC);
		LocalDate expectedDate = Instant.ofEpochMilli(1_700_000_100_000L).atZone(ZoneOffset.UTC).toLocalDate();
		assertEquals(3, grouped.get(expectedDate).size());

		// Instance filtering & distinct instances
		e1.instanceId = "hardcore_profile";
		e1.instanceName = "Hardcore Profile";
		e2.instanceId = "smp_modpack";
		e2.instanceName = "SMP Modpack";
		e3.instanceId = "hardcore_profile";
		e3.instanceName = "Hardcore Profile";

		assertEquals(2, TimelineQuery.extractDistinctInstances(all).size());
		TimelineFilter instFilter = TimelineFilter.builder().includeInstance("smp_modpack").build();
		assertEquals(List.of("e2"),
				TimelineQuery.filterAndSort(all, instFilter, List.of()).stream().map(e -> e.id).toList());
		TimelineFilter instSearch = TimelineFilter.builder().searchText("Hardcore Profile").build();
		assertEquals(List.of("e2".equals("x") ? "x" : "e2", "e3").size(),
				TimelineQuery.filterAndSort(all, instSearch, List.of()).size());

		// Nearby players deduplication, filtering, and search
		e1.nearbyPlayers = new java.util.ArrayList<>(List.of(
				new NearbyPlayer("uuid-alex", "Alex"),
				new NearbyPlayer("uuid-alex", "Alex"),
				new NearbyPlayer("", "   ")));
		e1.extraFields.put("  weather ", " rain ");
		e1.sanitize();
		assertEquals(1, e1.nearbyPlayers.size());
		assertEquals("rain", e1.extraFields.get("weather"));

		e2.nearbyPlayers = new java.util.ArrayList<>(List.of(
				new NearbyPlayer("uuid-steve", "Steve"),
				new NearbyPlayer("uuid-alex", "Alex")));
		e2.sanitize();

		List<NearbyPlayer> distinctPlayers = TimelineQuery.extractDistinctNearbyPlayers(all);
		assertEquals(List.of("Alex", "Steve"), distinctPlayers.stream().map(NearbyPlayer::name).toList());

		TimelineFilter steveFilter = TimelineFilter.builder().includePlayer("uuid-steve").build();
		assertEquals(List.of("e2"),
				TimelineQuery.filterAndSort(all, steveFilter, List.of()).stream().map(e -> e.id).toList());

		TimelineFilter alexSearch = TimelineFilter.builder().searchText("alex").build();
		assertEquals(List.of("e2", "e1"),
				TimelineQuery.filterAndSort(all, alexSearch, List.of()).stream().map(e -> e.id).toList());
	}

	private static ScrapbookEntryMetadata entry(
			String id,
			EntryKind kind,
			long createdEpochMs,
			String title,
			String caption,
			String worldId,
			String worldName,
			boolean favorite,
			String storyId,
			List<String> tags) {
		ScrapbookEntryMetadata m = new ScrapbookEntryMetadata();
		m.id = id;
		m.kind = kind;
		m.createdEpochMs = createdEpochMs;
		m.title = title;
		m.caption = caption;
		m.world = new WorldSource(worldId, worldName, false, "");
		m.favorite = favorite;
		m.storyIds = List.of(storyId);
		m.tags = tags;
		m.sanitize();
		return m;
	}
}
