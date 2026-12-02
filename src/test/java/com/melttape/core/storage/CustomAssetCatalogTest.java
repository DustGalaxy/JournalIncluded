package com.melttape.core.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CustomAssetCatalogTest {
	@TempDir
	Path tempDir;

	@Test
	void discoversSortedPngStickersAndFramesSafely() throws Exception {
		Path missingRoot = this.tempDir.resolve("missing");
		assertTrue(CustomAssetCatalog.listStickers(missingRoot).isEmpty());
		assertTrue(CustomAssetCatalog.listFrames(missingRoot).isEmpty());

		Path stickersDir = this.tempDir.resolve("assets").resolve("stickers");
		Path framesDir = this.tempDir.resolve("assets").resolve("frames");
		Files.createDirectories(stickersDir);
		Files.createDirectories(framesDir);

		Files.write(stickersDir.resolve("creeper_face.png"), new byte[] {1});
		Files.write(stickersDir.resolve("arrow-gold.PNG"), new byte[] {2});
		Files.writeString(stickersDir.resolve("notes.txt"), "ignored");
		Files.write(framesDir.resolve("gilded_oak.png"), new byte[] {3});

		List<CustomAssetCatalog.CustomAsset> stickers = CustomAssetCatalog.listStickers(this.tempDir);
		assertEquals(2, stickers.size());
		assertEquals("arrow-gold", stickers.get(0).id());
		assertEquals("arrow gold", stickers.get(0).displayName());
		assertEquals("creeper_face", stickers.get(1).id());
		assertEquals("creeper face", stickers.get(1).displayName());

		List<CustomAssetCatalog.CustomAsset> frames = CustomAssetCatalog.listFrames(this.tempDir);
		assertEquals(1, frames.size());
		assertEquals("gilded_oak", frames.get(0).id());
		assertTrue(CustomAssetCatalog.findById(frames, "gilded_oak").isPresent());
		assertFalse(CustomAssetCatalog.findById(frames, "nope").isPresent());

		assertTrue(CustomAssetCatalog.isSafeAssetId("creeper_face"));
		assertFalse(CustomAssetCatalog.isSafeAssetId("../evil"));
	}
}
