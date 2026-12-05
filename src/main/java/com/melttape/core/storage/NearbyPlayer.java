package com.melttape.core.storage;

import java.util.Locale;

/**
 * Snapshot of a nearby player present when a photo or clip was captured.
 */
public record NearbyPlayer(String uuid, String name) {
	public NearbyPlayer {
		uuid = uuid == null ? "" : uuid.trim();
		name = name == null ? "" : name.trim();
	}

	public boolean isValid() {
		return !this.name.isEmpty();
	}

	public String filterKey() {
		return !this.uuid.isEmpty() ? this.uuid : this.name.toLowerCase(Locale.ROOT);
	}
}
