package com.melttape.core.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.ScrapbookPage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Self-contained {@code .melttape} Story Book bundle exporter and importer.
 * Packages {@code story.json}, {@code book.json}, only referenced {@code embedded/<sha256>.png}
 * snapshots, and referenced {@code entries/<id>/} folders into a single shareable ZIP archive,
 * with strict zip-slip protection and ID-conflict avoidance on import.
 */
public final class StoryBundleArchive {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final long MAX_UNCOMPRESSED_BYTES = 256L * 1024L * 1024L;

	public record ExportResult(Path archiveFile, int entryCount, int embeddedCount) {
	}

	public record ImportResult(StoryCollection importedStory, int importedEntries, int importedEmbedded) {
	}

	private StoryBundleArchive() {
	}

	public static ExportResult exportStory(
			CrossInstanceLibrary library,
			StoryCollection story,
			Path outFile) throws IOException {
		if (library == null || story == null || story.id == null || story.id.isBlank()) {
			throw new IOException("Story is required for .melttape export");
		}
		CanvasBook book = library.loadStoryBook(story);
		Set<String> entryIds = new LinkedHashSet<>();
		if (story.entryIds != null) {
			entryIds.addAll(story.entryIds);
		}
		Set<String> embeddedHashes = new LinkedHashSet<>();
		if (book != null && book.pages != null) {
			for (ScrapbookPage page : book.pages) {
				if (page == null || page.widgets == null) {
					continue;
				}
				for (CanvasWidget w : page.widgets) {
					if (w == null || w.properties == null) {
						continue;
					}
					String eid = w.properties.get("entryId");
					if (eid != null && !eid.isBlank()) {
						entryIds.add(eid.trim());
					}
					addHashIfValid(w.properties.get("embeddedHash"), embeddedHashes);
					addHashIfValid(w.properties.get("frameEmbeddedHash"), embeddedHashes);
					addHashIfValid(w.properties.get("badgeEmbeddedHash"), embeddedHashes);
				}
			}
		}

		Path parent = outFile.toAbsolutePath().normalize().getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}

		int writtenEntries = 0;
		int writtenEmbedded = 0;
		Path tmp = Files.createTempFile(parent, "melttape_export.", ".tmp");
		try {
			try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(tmp))) {
				writeUtf8Entry(zos, "story.json", GSON.toJson(story));
				writeUtf8Entry(zos, "book.json", GSON.toJson(book != null ? book : new CanvasBook()));

				EmbeddedAssetPool pool = library.embeddedPool();
				for (String hash : embeddedHashes) {
					Path embFile = pool.pathForHash(hash);
					if (Files.isRegularFile(embFile)) {
						writeFileEntry(zos, "embedded/" + hash + ".png", embFile);
						writtenEmbedded++;
					}
				}

				for (String entryId : entryIds) {
					Path entryDir = library.entryDirectory(entryId);
					if (!Files.isDirectory(entryDir)) {
						continue;
					}
					boolean anyFile = false;
					try (Stream<Path> walk = Files.walk(entryDir)) {
						for (Path f : walk.filter(Files::isRegularFile).toList()) {
							String rel = entryDir.relativize(f).toString().replace('\\', '/');
							writeFileEntry(zos, "entries/" + entryId + "/" + rel, f);
							anyFile = true;
						}
					}
					if (anyFile) {
						writtenEntries++;
					}
				}
			}
			Files.move(tmp, outFile, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(tmp);
		}
		return new ExportResult(outFile, writtenEntries, writtenEmbedded);
	}

	public static ImportResult importStory(
			CrossInstanceLibrary library,
			Path bundleFile) throws IOException {
		if (library == null || bundleFile == null || !Files.isRegularFile(bundleFile)) {
			throw new IOException("Bundle file does not exist");
		}
		library.ensureDirectories();

		StoryCollection parsedStory = null;
		CanvasBook parsedBook = null;
		int importedEmbedded = 0;
		Set<String> importedEntryIds = new LinkedHashSet<>();
		long totalBytesRead = 0L;

		Path embeddedRoot = library.embeddedDir().toAbsolutePath().normalize();
		Path entriesRoot = library.entriesDir().toAbsolutePath().normalize();

		try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(bundleFile))) {
			ZipEntry entry;
			while ((entry = zis.getNextEntry()) != null) {
				if (entry.isDirectory()) {
					continue;
				}
				String name = normalizeZipPath(entry.getName());
				if (name == null) {
					throw new IOException("Unsafe path in .melttape archive: " + entry.getName());
				}
				byte[] data = readBounded(zis, MAX_UNCOMPRESSED_BYTES - totalBytesRead);
				totalBytesRead += data.length;

				if ("story.json".equals(name)) {
					parsedStory = GSON.fromJson(new String(data, StandardCharsets.UTF_8), StoryCollection.class);
				} else if ("book.json".equals(name)) {
					parsedBook = GSON.fromJson(new String(data, StandardCharsets.UTF_8), CanvasBook.class);
				} else if (name.startsWith("embedded/") && name.endsWith(".png")) {
					String fileName = name.substring("embedded/".length());
					String hash = fileName.substring(0, fileName.length() - 4);
					if (EmbeddedAssetPool.isValidHash(hash)) {
						Path target = embeddedRoot.resolve(hash + ".png").normalize();
						if (target.startsWith(embeddedRoot) && !Files.exists(target)) {
							Files.createDirectories(embeddedRoot);
							Files.write(target, data);
							importedEmbedded++;
						}
					}
				} else if (name.startsWith("entries/")) {
					String rel = name.substring("entries/".length());
					int slash = rel.indexOf('/');
					if (slash > 0 && slash < rel.length() - 1) {
						String entryId = rel.substring(0, slash);
						Path target = entriesRoot.resolve(rel).normalize();
						if (!target.startsWith(entriesRoot)) {
							throw new IOException("Zip-slip attempt detected: " + name);
						}
						if (!Files.exists(target)) {
							Files.createDirectories(target.getParent());
							Files.write(target, data);
							importedEntryIds.add(entryId);
						}
					}
				}
			}
		}

		if (parsedStory == null) {
			throw new IOException("Missing story.json in .melttape bundle");
		}
		if (parsedBook == null) {
			parsedBook = new CanvasBook();
		}

		List<StoryCollection> existing = new ArrayList<>(library.loadStories());
		Set<String> existingIds = new LinkedHashSet<>();
		for (StoryCollection sc : existing) {
			if (sc != null && sc.id != null) {
				existingIds.add(sc.id);
			}
		}

		String finalStoryId = (parsedStory.id == null || parsedStory.id.isBlank() || existingIds.contains(parsedStory.id))
				? "story_" + UUID.randomUUID().toString().substring(0, 8)
				: parsedStory.id.trim();
		String finalName = (parsedStory.title == null || parsedStory.title.isBlank())
				? "Imported Story"
				: (existingIds.contains(parsedStory.id) ? parsedStory.title + " (Imported)" : parsedStory.title);

		StoryCollection imported = new StoryCollection(
				finalStoryId,
				finalName,
				parsedStory.coverEntryId,
				parsedStory.accentHex != 0 ? parsedStory.accentHex : 0xFF38BDF8,
				System.currentTimeMillis(),
				parsedStory.entryIds != null ? new ArrayList<>(parsedStory.entryIds) : new ArrayList<>());

		library.saveStoryBook(finalStoryId, parsedBook);
		existing.add(0, imported);
		library.saveStories(existing);

		return new ImportResult(imported, importedEntryIds.size(), importedEmbedded);
	}

	private static String normalizeZipPath(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String norm = raw.replace('\\', '/').trim();
		while (norm.startsWith("/")) {
			return null;
		}
		if (norm.contains("..") || norm.contains(":")) {
			return null;
		}
		return norm;
	}

	private static byte[] readBounded(InputStream in, long maxBytes) throws IOException {
		if (maxBytes <= 0L) {
			throw new IOException("Archive exceeds maximum allowed uncompressed size");
		}
		java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
		byte[] buf = new byte[8192];
		long total = 0L;
		int read;
		while ((read = in.read(buf)) >= 0) {
			total += read;
			if (total > maxBytes) {
				throw new IOException("Archive exceeds maximum allowed uncompressed size");
			}
			baos.write(buf, 0, read);
		}
		return baos.toByteArray();
	}

	private static void writeUtf8Entry(ZipOutputStream zos, String name, String content) throws IOException {
		zos.putNextEntry(new ZipEntry(name));
		zos.write(content.getBytes(StandardCharsets.UTF_8));
		zos.closeEntry();
	}

	private static void writeFileEntry(ZipOutputStream zos, String name, Path file) throws IOException {
		zos.putNextEntry(new ZipEntry(name));
		Files.copy(file, zos);
		zos.closeEntry();
	}

	private static void addHashIfValid(String candidate, Set<String> out) {
		if (EmbeddedAssetPool.isValidHash(candidate)) {
			out.add(candidate);
		}
	}
}
