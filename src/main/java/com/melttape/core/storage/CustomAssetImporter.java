package com.melttape.core.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;

/**
 * Safe Drag-and-Drop importer copying dropped {@code .png}, {@code .zip}, or {@code .json}
 * files into {@code ~/MeltTape/assets/{stickers,frames,badges}/}.
 */
public final class CustomAssetImporter {
	public enum TargetKind {
		STICKER,
		FRAME,
		BADGE
	}

	public record ImportResult(int importedCount, TargetKind targetKind) {
	}

	private CustomAssetImporter() {
	}

	public static ImportResult importFiles(
			List<Path> droppedFiles,
			TargetKind targetKind,
			CrossInstanceLibrary library) throws IOException {
		if (droppedFiles == null || droppedFiles.isEmpty() || targetKind == null || library == null) {
			return new ImportResult(0, targetKind != null ? targetKind : TargetKind.STICKER);
		}
		library.ensureDirectories();
		Path destDir = switch (targetKind) {
			case STICKER -> library.stickersDir();
			case FRAME -> library.framesDir();
			case BADGE -> library.badgesDir();
		};
		Files.createDirectories(destDir);

		int imported = 0;
		for (Path src : droppedFiles) {
			if (src == null || !Files.isRegularFile(src)) {
				continue;
			}
			String rawName = src.getFileName().toString();
			String lower = rawName.toLowerCase(Locale.ROOT);
			boolean allowed = switch (targetKind) {
				case STICKER -> lower.endsWith(".png") || lower.endsWith(".zip");
				case FRAME -> lower.endsWith(".png");
				case BADGE -> lower.endsWith(".png") || lower.endsWith(".json");
			};
			if (!allowed) {
				continue;
			}
			String safeName = sanitizeFileName(rawName);
			Path dest = destDir.resolve(safeName).normalize();
			if (!dest.startsWith(destDir)) {
				continue;
			}
			Files.copy(src, dest, StandardCopyOption.REPLACE_EXISTING);
			imported++;
		}
		return new ImportResult(imported, targetKind);
	}

	private static String sanitizeFileName(String raw) {
		int dot = raw.lastIndexOf('.');
		String base = dot > 0 ? raw.substring(0, dot) : raw;
		String ext = dot > 0 ? raw.substring(dot).toLowerCase(Locale.ROOT) : "";
		String cleaned = base.trim().replaceAll("[^a-zA-Z0-9_-]", "_");
		if (cleaned.isEmpty()) {
			cleaned = "asset";
		}
		return cleaned + ext;
	}
}
