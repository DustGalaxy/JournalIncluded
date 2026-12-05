package com.melttape.core.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cross-instance file-system library storing Melt Tape entries, scrapbook books, stories, and custom assets.
 */
public final class CrossInstanceLibrary {
	private static final Logger LOGGER = LoggerFactory.getLogger("journal_included");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Type STORY_LIST_TYPE = new TypeToken<List<StoryCollection>>() {}.getType();
	private static final Pattern SAFE_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{1,64}$");

	private final Path rootDir;
	private final Path entriesDir;
	private final Path storiesDir;
	private final Path assetsDir;
	private final Path framesDir;
	private final Path stickersDir;
	private final Path badgesDir;
	private final Path storiesFile;

	public CrossInstanceLibrary(Path rootDir) {
		this.rootDir = Objects.requireNonNull(rootDir, "rootDir must not be null").toAbsolutePath().normalize();
		this.entriesDir = this.rootDir.resolve("entries");
		this.storiesDir = this.rootDir.resolve("stories");
		this.assetsDir = this.rootDir.resolve("assets");
		this.framesDir = this.assetsDir.resolve("frames");
		this.stickersDir = this.assetsDir.resolve("stickers");
		this.badgesDir = this.assetsDir.resolve("badges");
		this.storiesFile = this.rootDir.resolve("stories.json");
	}

	public static Path defaultRootDir() {
		return Path.of(System.getProperty("user.home"), "JournalIncluded");
	}

	public Path rootDir() {
		return this.rootDir;
	}

	public Path entriesDir() {
		return this.entriesDir;
	}

	public Path framesDir() {
		return this.framesDir;
	}

	public Path stickersDir() {
		return this.stickersDir;
	}

	public Path badgesDir() {
		return this.badgesDir;
	}

	public Path embeddedDir() {
		return this.rootDir.resolve("embedded");
	}

	public Path exportsDir() {
		return this.rootDir.resolve("exports");
	}

	public EmbeddedAssetPool embeddedPool() {
		return new EmbeddedAssetPool(embeddedDir());
	}

	public Path deskNotesFile() {
		return this.rootDir.resolve("desk_notes.json");
	}

	public void ensureDirectories() throws IOException {
		Files.createDirectories(this.entriesDir);
		Files.createDirectories(this.storiesDir);
		Files.createDirectories(this.framesDir);
		Files.createDirectories(this.stickersDir);
		Files.createDirectories(this.badgesDir);
		Files.createDirectories(embeddedDir());
	}

	/**
	 * Validates an entry ID against path traversal and resolves its directory.
	 */
	public Path entryDirectory(String entryId) {
		if (entryId == null || !SAFE_ID_PATTERN.matcher(entryId).matches()) {
			throw new IllegalArgumentException("Invalid entryId (must match [a-zA-Z0-9_-]{1,64}): " + entryId);
		}
		Path resolved = this.entriesDir.resolve(entryId).normalize();
		if (!resolved.startsWith(this.entriesDir)) {
			throw new IllegalArgumentException("Entry path escapes library root: " + entryId);
		}
		return resolved;
	}

	public void createEntry(ScrapbookEntryMetadata metadata) throws IOException {
		Objects.requireNonNull(metadata, "metadata must not be null");
		metadata.sanitize();
		Path dir = entryDirectory(metadata.id);
		ensureDirectories();
		Files.createDirectories(dir);
		writeJsonAtomically(dir.resolve("entry.json"), metadata);
	}

	public Optional<ScrapbookEntryMetadata> loadEntry(String entryId) throws IOException {
		Path entryFile = entryDirectory(entryId).resolve("entry.json");
		if (!Files.isRegularFile(entryFile)) {
			return Optional.empty();
		}
		try (Reader reader = Files.newBufferedReader(entryFile, StandardCharsets.UTF_8)) {
			ScrapbookEntryMetadata loaded = GSON.fromJson(reader, ScrapbookEntryMetadata.class);
			if (loaded == null) {
				return Optional.empty();
			}
			loaded.sanitize();
			return Optional.of(loaded);
		} catch (JsonParseException ex) {
			throw new IOException("Corrupt entry.json at " + entryFile, ex);
		}
	}

	public List<ScrapbookEntryMetadata> listAllEntries() throws IOException {
		if (!Files.isDirectory(this.entriesDir)) {
			return List.of();
		}
		List<ScrapbookEntryMetadata> result = new ArrayList<>();
		try (Stream<Path> dirs = Files.list(this.entriesDir)) {
			List<Path> children = dirs.filter(Files::isDirectory).toList();
			for (Path dir : children) {
				Path entryFile = dir.resolve("entry.json");
				if (!Files.isRegularFile(entryFile)) {
					continue;
				}
				try (Reader reader = Files.newBufferedReader(entryFile, StandardCharsets.UTF_8)) {
					ScrapbookEntryMetadata metadata = GSON.fromJson(reader, ScrapbookEntryMetadata.class);
					if (metadata == null) {
						LOGGER.warn("Empty entry.json skipped at {}", entryFile);
						continue;
					}
					metadata.sanitize();
					if (metadata.id.isEmpty()) {
						metadata.id = dir.getFileName().toString();
					}
					result.add(metadata);
				} catch (IOException | JsonParseException ex) {
					LOGGER.warn("Skipping corrupt entry.json at {}", entryFile, ex);
				}
			}
		}
		result.sort(Comparator.comparingLong((ScrapbookEntryMetadata e) -> e.createdEpochMs).reversed());
		return result;
	}

	public boolean deleteEntry(String entryId) throws IOException {
		Path dir = entryDirectory(entryId);
		if (!Files.exists(dir)) {
			return false;
		}
		List<Path> pathsToDelete;
		try (Stream<Path> walk = Files.walk(dir)) {
			pathsToDelete = walk.sorted(Comparator.reverseOrder()).toList();
		}
		for (Path path : pathsToDelete) {
			Files.deleteIfExists(path);
		}
		try {
			embeddedPool().garbageCollect(this);
		} catch (IOException ignored) {
			// Best-effort GC of unreferenced embedded snapshots
		}
		return true;
	}

	public void saveBook(String entryId, CanvasBook book) throws IOException {
		Objects.requireNonNull(book, "book must not be null");
		book.sanitize();
		Path dir = entryDirectory(entryId);
		ensureDirectories();
		Files.createDirectories(dir);
		writeJsonAtomically(dir.resolve("book.json"), book);
	}

	public CanvasBook loadBook(String entryId) throws IOException {
		Path bookFile = entryDirectory(entryId).resolve("book.json");
		if (!Files.isRegularFile(bookFile)) {
			return new CanvasBook();
		}
		try (Reader reader = Files.newBufferedReader(bookFile, StandardCharsets.UTF_8)) {
			CanvasBook loaded = GSON.fromJson(reader, CanvasBook.class);
			if (loaded == null) {
				return new CanvasBook();
			}
			loaded.sanitize();
			return loaded;
		} catch (JsonParseException ex) {
			LOGGER.warn("Corrupt book.json at {}, returning default 2-page book", bookFile, ex);
			return new CanvasBook();
		}
	}

	public Path storyDirectory(String storyId) {
		if (storyId == null || !SAFE_ID_PATTERN.matcher(storyId).matches()) {
			throw new IllegalArgumentException("Invalid storyId (must match [a-zA-Z0-9_-]{1,64}): " + storyId);
		}
		Path resolved = this.storiesDir.resolve(storyId).normalize();
		if (!resolved.startsWith(this.storiesDir)) {
			throw new IllegalArgumentException("Story path escapes library root: " + storyId);
		}
		return resolved;
	}

	public void saveStoryBook(String storyId, CanvasBook book) throws IOException {
		Objects.requireNonNull(book, "book must not be null");
		book.sanitize();
		Path dir = storyDirectory(storyId);
		ensureDirectories();
		Files.createDirectories(dir);
		writeJsonAtomically(dir.resolve("book.json"), book);
	}

	public CanvasBook loadStoryBook(StoryCollection story) throws IOException {
		if (story == null || story.id.isEmpty()) {
			return new CanvasBook();
		}
		Path bookFile = storyDirectory(story.id).resolve("book.json");
		if (Files.isRegularFile(bookFile)) {
			try (Reader reader = Files.newBufferedReader(bookFile, StandardCharsets.UTF_8)) {
				CanvasBook loaded = GSON.fromJson(reader, CanvasBook.class);
				if (loaded != null) {
					loaded.sanitize();
					return loaded;
				}
			} catch (JsonParseException ex) {
				LOGGER.warn("Corrupt story book.json at {}, returning default 2-page book", bookFile, ex);
			}
			return new CanvasBook();
		}

		// Migrate legacy stories that only stored entryIds
		CanvasBook migrated = new CanvasBook();
		int slotIdx = 0;
		for (String entryId : story.entryIds) {
			Optional<ScrapbookEntryMetadata> entryOpt;
			try {
				entryOpt = loadEntry(entryId);
			} catch (IllegalArgumentException | IOException ex) {
				continue;
			}
			if (entryOpt.isEmpty()) {
				continue;
			}
			ScrapbookEntryMetadata entry = entryOpt.get();
			int targetPage = slotIdx;
			while (targetPage >= migrated.pageCount()) {
				migrated.addSpread();
			}
			String typeId = entry.kind == EntryKind.CLIP ? "clip" : "photo";
			String media = !entry.mediaFileName.isBlank() ? entry.mediaFileName : entry.thumbnailFileName;
			float tilt = (slotIdx % 2 == 0) ? -2.0f : 2.0f;
			migrated.addWidget(targetPage, new CanvasWidget(
					"w_story_" + (slotIdx + 1),
					typeId,
					0.10, 0.16, 0.80, 0.62,
					tilt,
					slotIdx + 1,
					"polaroid",
					Map.of(
							"entryId", entry.id,
							"media", media,
							"caption", entry.title != null ? entry.title : "")));
			slotIdx++;
		}
		saveStoryBook(story.id, migrated);
		return migrated;
	}

	public boolean deleteStoryDirectory(String storyId) throws IOException {
		Path dir = storyDirectory(storyId);
		if (!Files.exists(dir)) {
			return false;
		}
		List<Path> pathsToDelete;
		try (Stream<Path> walk = Files.walk(dir)) {
			pathsToDelete = walk.sorted(Comparator.reverseOrder()).toList();
		}
		for (Path path : pathsToDelete) {
			Files.deleteIfExists(path);
		}
		try {
			embeddedPool().garbageCollect(this);
		} catch (IOException ignored) {
			// Best-effort GC of unreferenced embedded snapshots
		}
		return true;
	}

	public void saveStories(List<StoryCollection> stories) throws IOException {
		Objects.requireNonNull(stories, "stories must not be null");
		ensureDirectories();
		List<StoryCollection> sanitized = new ArrayList<>();
		for (StoryCollection story : stories) {
			if (story != null) {
				story.sanitize();
				sanitized.add(story);
			}
		}
		writeJsonAtomically(this.storiesFile, sanitized);
	}

	public List<StoryCollection> loadStories() throws IOException {
		if (!Files.isRegularFile(this.storiesFile)) {
			return List.of();
		}
		try (Reader reader = Files.newBufferedReader(this.storiesFile, StandardCharsets.UTF_8)) {
			List<StoryCollection> loaded = GSON.fromJson(reader, STORY_LIST_TYPE);
			if (loaded == null) {
				return List.of();
			}
			List<StoryCollection> cleaned = new ArrayList<>();
			for (StoryCollection story : loaded) {
				if (story != null) {
					story.sanitize();
					cleaned.add(story);
				}
			}
			return cleaned;
		} catch (JsonParseException ex) {
			LOGGER.warn("Corrupt stories.json at {}, returning empty list", this.storiesFile, ex);
			return List.of();
		}
	}

	private static void writeJsonAtomically(Path target, Object value) throws IOException {
		Path parent = target.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		Path tmp = Files.createTempFile(parent, target.getFileName().toString() + ".", ".tmp");
		try {
			try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(value, writer);
			}
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(tmp);
		}
	}
}
