package com.melttape.core.scrapbook;

import com.melttape.core.media.SbClipTrimmer;
import com.melttape.core.media.SbClipTrimmer.TrimResult;
import com.melttape.core.media.TimelapseBuilder;
import com.melttape.core.media.TimelapseBuilder.TimelapseResult;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure-Java service for clip trimming, cover frame extraction, and photo-to-timelapse assembly.
 */
public final class ClipEditService {
	private static final Logger LOGGER = LoggerFactory.getLogger("melt_tape");

	private ClipEditService() {}

	public static boolean trimClip(
			CrossInstanceLibrary library,
			ScrapbookEntryMetadata meta,
			long startMs,
			long endMs) {
		if (meta == null || meta.kind != EntryKind.CLIP
				|| meta.mediaFileName == null || meta.mediaFileName.isBlank()) {
			return false;
		}
		Path entryDir = library.entryDirectory(meta.id);
		Path clipPath = entryDir.resolve(meta.mediaFileName);
		if (!Files.isRegularFile(clipPath)) {
			return false;
		}
		try {
			TrimResult result = SbClipTrimmer.trimInPlace(clipPath, startMs, endMs);
			meta.durationMs = result.totalDurationMs();
			String thumbName = meta.thumbnailFileName != null && !meta.thumbnailFileName.isBlank()
					? meta.thumbnailFileName
					: "thumb.png";
			meta.thumbnailFileName = thumbName;
			SbClipTrimmer.extractCoverThumbnail(clipPath, 0L, entryDir.resolve(thumbName));
			library.createEntry(meta);
			return true;
		} catch (IOException ex) {
			LOGGER.warn("Failed to trim clip {}", meta.id, ex);
			return false;
		}
	}

	public static boolean setClipCoverFrame(
			CrossInstanceLibrary library,
			ScrapbookEntryMetadata meta,
			long atMs) {
		if (meta == null || meta.kind != EntryKind.CLIP
				|| meta.mediaFileName == null || meta.mediaFileName.isBlank()) {
			return false;
		}
		Path entryDir = library.entryDirectory(meta.id);
		Path clipPath = entryDir.resolve(meta.mediaFileName);
		if (!Files.isRegularFile(clipPath)) {
			return false;
		}
		String thumbName = meta.thumbnailFileName != null && !meta.thumbnailFileName.isBlank()
				? meta.thumbnailFileName
				: "thumb.png";
		try {
			SbClipTrimmer.extractCoverThumbnail(clipPath, atMs, entryDir.resolve(thumbName));
			if (!thumbName.equals(meta.thumbnailFileName)) {
				meta.thumbnailFileName = thumbName;
				library.createEntry(meta);
			}
			return true;
		} catch (IOException ex) {
			LOGGER.warn("Failed to set cover frame for clip {}", meta.id, ex);
			return false;
		}
	}

	public static Optional<ScrapbookEntryMetadata> createTimelapseFromPhotos(
			CrossInstanceLibrary library,
			List<ScrapbookEntryMetadata> allEntries,
			List<String> photoEntryIds,
			int fps,
			String title) {
		if (photoEntryIds == null || photoEntryIds.size() < 2) {
			return Optional.empty();
		}
		List<ScrapbookEntryMetadata> matched = new ArrayList<>();
		Set<String> seenIds = new LinkedHashSet<>();
		for (String id : photoEntryIds) {
			if (id == null || id.isBlank() || !seenIds.add(id)) {
				continue;
			}
			for (ScrapbookEntryMetadata candidate : allEntries) {
				if (Objects.equals(candidate.id, id) && candidate.kind == EntryKind.PHOTO) {
					matched.add(candidate);
					break;
				}
			}
		}
		matched.sort(Comparator.comparingLong(e -> e.createdEpochMs));
		List<Path> photoPaths = new ArrayList<>();
		for (ScrapbookEntryMetadata entry : matched) {
			String mediaName = !entry.mediaFileName.isBlank() ? entry.mediaFileName : entry.thumbnailFileName;
			if (mediaName.isBlank()) {
				continue;
			}
			Path p = library.entryDirectory(entry.id).resolve(mediaName);
			if (Files.isRegularFile(p)) {
				photoPaths.add(p);
			}
		}
		if (photoPaths.size() < 2) {
			return Optional.empty();
		}
		ScrapbookEntryMetadata latest = matched.get(matched.size() - 1);
		long now = System.currentTimeMillis();
		ScrapbookEntryMetadata meta = new ScrapbookEntryMetadata();
		meta.id = "timelapse_" + now;
		meta.kind = EntryKind.CLIP;
		meta.createdEpochMs = now;
		meta.title = title != null && !title.isBlank() ? title.trim() : "Timelapse (" + photoPaths.size() + ")";
		meta.world = latest.world;
		meta.instanceId = latest.instanceId;
		meta.instanceName = latest.instanceName;
		meta.dimension = latest.dimension;
		meta.biome = latest.biome;
		meta.playerName = latest.playerName;
		meta.mediaFileName = "clip.sbclip";
		meta.thumbnailFileName = "thumb.png";
		meta.fps = Math.clamp(fps, 1, 30);

		Path entryDir = library.entryDirectory(meta.id);
		try {
			TimelapseResult res = TimelapseBuilder.buildFromPhotos(
					photoPaths, entryDir.resolve("clip.sbclip"), entryDir.resolve("thumb.png"), meta.fps);
			meta.width = res.width();
			meta.height = res.height();
			meta.fps = res.fps();
			meta.durationMs = res.totalDurationMs();
			meta.sanitize();
			library.createEntry(meta);
			return Optional.of(meta);
		} catch (IOException ex) {
			LOGGER.warn("Failed to create timelapse from {} photos", photoPaths.size(), ex);
			return Optional.empty();
		}
	}
}
