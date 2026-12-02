package com.melttape.api;

import java.nio.file.Path;
import java.util.List;

/**
 * Immutable descriptor for a sticker pack contributed by a {@link MeltTapeAddon}.
 */
public record StickerPackDescriptor(
		String packId,
		String displayName,
		String author,
		List<StickerEntry> stickers) {

	public StickerPackDescriptor {
		if (packId == null || packId.isBlank()) {
			throw new IllegalArgumentException("packId must not be blank");
		}
		if (displayName == null || displayName.isBlank()) {
			throw new IllegalArgumentException("displayName must not be blank");
		}
		packId = packId.trim();
		displayName = displayName.trim();
		author = author == null ? "" : author.trim();
		stickers = stickers == null ? List.of() : List.copyOf(stickers);
	}

	/**
	 * Single sticker asset contributed inside a {@link StickerPackDescriptor}.
	 */
	public record StickerEntry(
			String id,
			String displayName,
			String textureResourceId,
			Path filePath) {

		public StickerEntry {
			if (id == null || id.isBlank()) {
				throw new IllegalArgumentException("sticker id must not be blank");
			}
			if (displayName == null || displayName.isBlank()) {
				throw new IllegalArgumentException("sticker displayName must not be blank");
			}
			id = id.trim();
			displayName = displayName.trim();
			textureResourceId = textureResourceId == null ? "" : textureResourceId.trim();
			if (textureResourceId.isEmpty() && filePath == null) {
				throw new IllegalArgumentException("sticker must specify either textureResourceId or filePath");
			}
		}
	}
}
