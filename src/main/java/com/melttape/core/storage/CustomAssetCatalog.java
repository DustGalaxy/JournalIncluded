package com.melttape.core.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Pure-Java discovery utility for user-supplied PNG stickers and photo frames
 * inside {@code ~/MeltTape/assets/stickers/} and {@code ~/MeltTape/assets/frames/}.
 */
public final class CustomAssetCatalog {
	public record CustomAsset(String id, String displayName, Path filePath) {
	}

	private CustomAssetCatalog() {
	}

	public static List<CustomAsset> listStickers(Path libraryRoot) {
		if (libraryRoot == null) {
			return List.of();
		}
		return listPngDirectory(libraryRoot.resolve("assets").resolve("stickers"));
	}

	public static List<CustomAsset> listFrames(Path libraryRoot) {
		if (libraryRoot == null) {
			return List.of();
		}
		return listPngDirectory(libraryRoot.resolve("assets").resolve("frames"));
	}

	public static Optional<CustomAsset> findById(List<CustomAsset> assets, String id) {
		if (assets == null || id == null || id.isBlank()) {
			return Optional.empty();
		}
		String needle = id.trim();
		for (CustomAsset asset : assets) {
			if (asset.id().equals(needle)) {
				return Optional.of(asset);
			}
		}
		return Optional.empty();
	}

	public static boolean isSafeAssetId(String id) {
		return id != null
				&& !id.isBlank()
				&& !id.contains("..")
				&& !id.contains("/")
				&& !id.contains("\\");
	}

	private static List<CustomAsset> listPngDirectory(Path dir) {
		if (dir == null || !Files.isDirectory(dir)) {
			return List.of();
		}
		try (Stream<Path> stream = Files.list(dir)) {
			return stream
					.filter(Files::isRegularFile)
					.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png"))
					.sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
					.map(p -> {
						String fileName = p.getFileName().toString();
						String id = fileName.substring(0, fileName.length() - 4);
						String displayName = id.replace('_', ' ').replace('-', ' ').trim();
						return new CustomAsset(id, displayName.isEmpty() ? id : displayName, p.toAbsolutePath().normalize());
					})
					.toList();
		} catch (IOException ex) {
			return List.of();
		}
	}
}
