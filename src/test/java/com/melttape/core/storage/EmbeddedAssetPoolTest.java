package com.melttape.core.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EmbeddedAssetPoolTest {
	@TempDir
	Path tempDir;

	@Test
	void deduplicatesCapsResolutionAndAutoHealsMissingEmbeddedFile() throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(this.tempDir);
		library.ensureDirectories();
		EmbeddedAssetPool pool = library.embeddedPool();

		// Create an oversized 512x512 pixel-art sticker (4 colors -> 8-bit indexed PNG + capped to 256x256)
		BufferedImage bigSticker = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 512; y++) {
			for (int x = 0; x < 512; x++) {
				bigSticker.setRGB(x, y, (x + y) % 2 == 0 ? 0xFF34D399 : 0xFF065F46);
			}
		}
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		ImageIO.write(bigSticker, "png", baos);
		byte[] rawBytes = baos.toByteArray();

		String hash1 = pool.storeImageBytes(rawBytes, EmbeddedAssetPool.MAX_STICKER_DIM);
		String hash2 = pool.storeImageBytes(rawBytes, EmbeddedAssetPool.MAX_STICKER_DIM);
		assertEquals(hash1, hash2);
		assertTrue(EmbeddedAssetPool.isValidHash(hash1));

		Path stored = pool.pathForHash(hash1);
		assertTrue(Files.isRegularFile(stored));
		BufferedImage storedImg = ImageIO.read(stored.toFile());
		assertEquals(256, storedImg.getWidth());
		assertEquals(256, storedImg.getHeight());

		// Delete embedded copy -> tier 2 auto-heals from source bytes
		Files.delete(stored);
		assertFalse(Files.exists(stored));
		Optional<Path> healed = pool.resolveOrHeal(hash1, () -> rawBytes, EmbeddedAssetPool.MAX_STICKER_DIM);
		assertTrue(healed.isPresent());
		assertTrue(Files.isRegularFile(healed.get()));

		// Delete again with NO fallback -> tier 3 returns empty (safe placeholder, no crash)
		Files.delete(stored);
		Optional<Path> missing = pool.resolveOrHeal(hash1, () -> null, EmbeddedAssetPool.MAX_STICKER_DIM);
		assertTrue(missing.isEmpty());
	}

	@Test
	void garbageCollectsUnreferencedHashesWhenStoryIsDeleted() throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(this.tempDir);
		library.ensureDirectories();
		EmbeddedAssetPool pool = library.embeddedPool();

		BufferedImage imgA = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		imgA.setRGB(0, 0, 0xFFF59E0B);
		BufferedImage imgB = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		imgB.setRGB(0, 0, 0xFF38BDF8);

		String hashA = pool.storeBufferedImage(imgA, EmbeddedAssetPool.MAX_STICKER_DIM);
		String hashB = pool.storeBufferedImage(imgB, EmbeddedAssetPool.MAX_STICKER_DIM);

		CanvasBook bookA = new CanvasBook();
		bookA.addWidget(0, new CanvasWidget("w1", "sticker", 0.1, 0.1, 0.2, 0.2, 0f, 1, "",
				Map.of("assetId", "local:a", "embeddedHash", hashA)));
		library.saveStoryBook("story_a", bookA);

		CanvasBook bookB = new CanvasBook();
		bookB.addWidget(0, new CanvasWidget("w2", "sticker", 0.1, 0.1, 0.2, 0.2, 0f, 1, "",
				Map.of("assetId", "local:b", "embeddedHash", hashB)));
		library.saveStoryBook("story_b", bookB);

		library.saveStories(List.of(
				new StoryCollection("story_a", "A", "", 0xFFFFFFFF, 1L, List.of()),
				new StoryCollection("story_b", "B", "", 0xFFFFFFFF, 2L, List.of())));

		// Remove story_b from registry & delete its directory -> GC deletes hashB, keeps hashA
		library.saveStories(List.of(new StoryCollection("story_a", "A", "", 0xFFFFFFFF, 1L, List.of())));
		assertTrue(library.deleteStoryDirectory("story_b"));

		assertTrue(Files.isRegularFile(pool.pathForHash(hashA)));
		assertFalse(Files.exists(pool.pathForHash(hashB)));
	}
}
