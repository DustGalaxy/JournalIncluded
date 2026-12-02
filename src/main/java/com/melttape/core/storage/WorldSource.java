package com.melttape.core.storage;

/**
 * Identifies the singleplayer world or multiplayer server where a memory was captured.
 */
public record WorldSource(
		String worldId,
		String displayName,
		boolean multiplayer,
		String serverAddress) {

	public WorldSource {
		worldId = normalizeId(worldId);
		displayName = displayName == null || displayName.isBlank() ? worldId : displayName.trim();
		serverAddress = serverAddress == null ? "" : serverAddress.trim();
	}

	private static String normalizeId(String raw) {
		if (raw == null || raw.isBlank()) {
			return "unknown";
		}
		return raw.trim();
	}
}
