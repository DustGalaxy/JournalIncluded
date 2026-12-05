package com.melttape.core.storage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Persistent metadata for a single photo, clip, or scrapbook page bundle.
 */
public final class ScrapbookEntryMetadata {
	public String id = "";
	public EntryKind kind = EntryKind.PHOTO;
	public long createdEpochMs = 0L;
	public String title = "";
	public String caption = "";
	public WorldSource world = new WorldSource("unknown", "Unknown World", false, "");
	public String instanceId = "default";
	public String instanceName = "Default";
	public String dimension = "minecraft:overworld";
	public String biome = "minecraft:plains";
	public String musicTrackId = "";
	public List<String> tags = new ArrayList<>();
	public List<String> storyIds = new ArrayList<>();
	public boolean favorite = false;
	public String mediaFileName = "";
	public String thumbnailFileName = "";
	public long durationMs = 0L;
	public int width = 0;
	public int height = 0;
	public int fps = 0;
	public String playerName = "";
	public Map<String, String> armorSnapshot = new LinkedHashMap<>();
	public List<NearbyPlayer> nearbyPlayers = new ArrayList<>();
	public Map<String, String> extraFields = new LinkedHashMap<>();

	public ScrapbookEntryMetadata() {
	}

	/**
	 * Normalizes nulls, negative dimensions, and duplicate tags or story references.
	 */
	public void sanitize() {
		this.id = this.id == null ? "" : this.id.trim();
		if (this.kind == null) {
			this.kind = EntryKind.PHOTO;
		}
		if (this.createdEpochMs < 0L) {
			this.createdEpochMs = 0L;
		}
		this.title = this.title == null ? "" : this.title.trim();
		this.caption = this.caption == null ? "" : this.caption.trim();
		if (this.world == null) {
			this.world = new WorldSource("unknown", "Unknown World", false, "");
		} else {
			this.world = new WorldSource(
					this.world.worldId(),
					this.world.displayName(),
					this.world.multiplayer(),
					this.world.serverAddress());
		}
		this.instanceId = this.instanceId == null || this.instanceId.isBlank() ? "default" : this.instanceId.trim();
		this.instanceName = this.instanceName == null || this.instanceName.isBlank() ? "Default" : this.instanceName.trim();
		this.dimension = this.dimension == null || this.dimension.isBlank()
				? "minecraft:overworld"
				: this.dimension.trim();
		this.biome = this.biome == null ? "" : this.biome.trim();
		this.musicTrackId = this.musicTrackId == null ? "" : this.musicTrackId.trim();
		this.tags = sanitizeStringList(this.tags);
		this.storyIds = sanitizeStringList(this.storyIds);
		this.mediaFileName = this.mediaFileName == null ? "" : this.mediaFileName.trim();
		this.thumbnailFileName = this.thumbnailFileName == null ? "" : this.thumbnailFileName.trim();
		this.durationMs = Math.max(0L, this.durationMs);
		this.width = Math.max(0, this.width);
		this.height = Math.max(0, this.height);
		this.fps = Math.max(0, this.fps);
		this.playerName = this.playerName == null ? "" : this.playerName.trim();
		this.armorSnapshot = sanitizeStringMap(this.armorSnapshot);
		this.nearbyPlayers = sanitizeNearbyPlayers(this.nearbyPlayers);
		this.extraFields = sanitizeStringMap(this.extraFields);
	}

	private static List<NearbyPlayer> sanitizeNearbyPlayers(List<NearbyPlayer> raw) {
		List<NearbyPlayer> cleaned = new ArrayList<>();
		if (raw == null) {
			return cleaned;
		}
		Map<String, NearbyPlayer> byKey = new LinkedHashMap<>();
		for (NearbyPlayer p : raw) {
			if (p == null) {
				continue;
			}
			NearbyPlayer normalized = new NearbyPlayer(p.uuid(), p.name());
			if (normalized.isValid()) {
				byKey.putIfAbsent(normalized.filterKey(), normalized);
			}
		}
		cleaned.addAll(byKey.values());
		return cleaned;
	}

	private static Map<String, String> sanitizeStringMap(Map<String, String> raw) {
		Map<String, String> cleaned = new LinkedHashMap<>();
		if (raw == null) {
			return cleaned;
		}
		for (Map.Entry<String, String> e : raw.entrySet()) {
			if (e.getKey() != null && e.getValue() != null) {
				String k = e.getKey().trim();
				String v = e.getValue().trim();
				if (!k.isEmpty() && !v.isEmpty()) {
					cleaned.put(k, v);
				}
			}
		}
		return cleaned;
	}

	private static List<String> sanitizeStringList(List<String> source) {
		Set<String> unique = new LinkedHashSet<>();
		if (source != null) {
			for (String item : source) {
				if (item != null) {
					String trimmed = item.trim();
					if (!trimmed.isEmpty()) {
						unique.add(trimmed);
					}
				}
			}
		}
		return new ArrayList<>(unique);
	}
}
