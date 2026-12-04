package com.melttape.core.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StoryBundleArchiveTest {
	@TempDir
	Path tempDir;

	@Test
	void exportsAndImportsSelfContainedStoryBundleWithDeduplication() throws Exception {
		CrossInstanceLibrary sourceLib = new CrossInstanceLibrary(this.tempDir.resolve("src"));
		sourceLib.ensureDirectories();

		// Create an entry and an embedded sticker
		ScrapbookEntryMetadata meta = new ScrapbookEntryMetadata();
		meta.id = "entry_1";
		meta.title = "Boss Victory";
		meta.kind = EntryKind.PHOTO;
		meta.mediaFileName = "photo.png";
		sourceLib.createEntry(meta);
		Files.write(sourceLib.entryDirectory("entry_1").resolve("photo.png"), new byte[] {1, 2, 3, 4});

		BufferedImage stickerImg = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		stickerImg.setRGB(4, 4, 0xFF34D399);
		String hash = sourceLib.embeddedPool().storeBufferedImage(stickerImg, EmbeddedAssetPool.MAX_STICKER_DIM);

		CanvasBook book = new CanvasBook();
		book.addWidget(0, new CanvasWidget("w_photo", "photo", 0.1, 0.1, 0.7, 0.5, 0f, 1, "polaroid",
				Map.of("entryId", "entry_1", "media", "photo.png")));
		book.addWidget(0, new CanvasWidget("w_st", "sticker", 0.6, 0.6, 0.2, 0.2, 0f, 2, "",
				Map.of("assetId", "local:s", "embeddedHash", hash)));
		sourceLib.saveStoryBook("story_alpha", book);

		StoryCollection story = new StoryCollection("story_alpha", "Alpha Trip", "entry_1", 0xFF38BDF8, 1000L, List.of("entry_1"));
		sourceLib.saveStories(List.of(story));

		Path bundlePath = this.tempDir.resolve("alpha.melttape");
		StoryBundleArchive.ExportResult exported = StoryBundleArchive.exportStory(sourceLib, story, bundlePath);
		assertEquals(1, exported.entryCount());
		assertEquals(1, exported.embeddedCount());
		assertTrue(Files.isRegularFile(bundlePath));

		// Import into a brand new library
		CrossInstanceLibrary destLib = new CrossInstanceLibrary(this.tempDir.resolve("dest"));
		StoryBundleArchive.ImportResult imported1 = StoryBundleArchive.importStory(destLib, bundlePath);
		assertEquals("story_alpha", imported1.importedStory().id);
		assertEquals(1, imported1.importedEntries());
		assertEquals(1, imported1.importedEmbedded());
		assertTrue(Files.isRegularFile(destLib.embeddedPool().pathForHash(hash)));
		assertTrue(Files.isRegularFile(destLib.entryDirectory("entry_1").resolve("photo.png")));

		// Re-importing avoids ID collision (generates a fresh story ID) and deduplicates embedded file
		StoryBundleArchive.ImportResult imported2 = StoryBundleArchive.importStory(destLib, bundlePath);
		assertNotEquals("story_alpha", imported2.importedStory().id);
		assertEquals(0, imported2.importedEmbedded());
	}

	@Test
	void rejectsZipSlipMaliciousArchive() throws Exception {
		CrossInstanceLibrary destLib = new CrossInstanceLibrary(this.tempDir.resolve("dest_safe"));
		Path malicious = this.tempDir.resolve("evil.melttape");
		try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(malicious))) {
			zos.putNextEntry(new ZipEntry("../escape.txt"));
			zos.write("boom".getBytes(StandardCharsets.UTF_8));
			zos.closeEntry();
		}
		assertThrows(IOException.class, () -> StoryBundleArchive.importStory(destLib, malicious));
	}
}
