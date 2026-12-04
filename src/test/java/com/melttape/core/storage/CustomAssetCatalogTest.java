package com.melttape.core.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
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

	@Test
	void discoversFolderAndZipStickerPacksAndReadsBytesSafely() throws Exception {
		Path stickersDir = this.tempDir.resolve("assets").resolve("stickers");
		Files.createDirectories(stickersDir);

		// Loose PNG -> "custom" pack
		Files.write(stickersDir.resolve("star.png"), new byte[] {10, 20});

		// Subfolder pack with pack.json
		Path folderPack = stickersDir.resolve("cute_mobs");
		Files.createDirectories(folderPack);
		Files.writeString(folderPack.resolve("pack.json"), "{\"name\":\"Cute Mobs\",\"author\":\"Mid\"}");
		Files.write(folderPack.resolve("axolotl_pink.png"), new byte[] {30, 40});

		// Empty folder should be ignored
		Files.createDirectories(stickersDir.resolve("empty_dir"));

		// ZIP pack with nested directory + traversal attempt
		Path zipPath = stickersDir.resolve("pixel_pack.zip");
		try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
			zos.putNextEntry(new ZipEntry("pixel_pack/pack.json"));
			zos.write("{\"name\":\"Pixel Pack\",\"author\":\"Artist\"}".getBytes());
			zos.closeEntry();

			zos.putNextEntry(new ZipEntry("pixel_pack/heart_pixel.png"));
			zos.write(new byte[] {50, 60, 70});
			zos.closeEntry();

			zos.putNextEntry(new ZipEntry("../escape.png"));
			zos.write(new byte[] {99});
			zos.closeEntry();
		}

		List<CustomAssetCatalog.StickerPack> packs = CustomAssetCatalog.listLocalStickerPacks(this.tempDir);
		assertEquals(3, packs.size());

		CustomAssetCatalog.StickerPack customPack = packs.get(0);
		assertEquals("custom", customPack.id());
		assertEquals("star", customPack.stickers().get(0).assetId());

		CustomAssetCatalog.StickerPack folderResult = packs.get(1);
		assertEquals("pack:cute_mobs", folderResult.id());
		assertEquals("Cute Mobs", folderResult.displayName());
		assertEquals("Mid", folderResult.author());
		assertEquals("pack:cute_mobs/axolotl_pink", folderResult.stickers().get(0).assetId());

		CustomAssetCatalog.StickerPack zipResult = packs.get(2);
		assertEquals("zip:pixel_pack.zip", zipResult.id());
		assertEquals("Pixel Pack", zipResult.displayName());
		assertEquals("Artist", zipResult.author());
		assertEquals(1, zipResult.stickers().size());
		assertEquals("zip:pixel_pack.zip/pixel_pack/heart_pixel.png", zipResult.stickers().get(0).assetId());

		// Resolution + byte reading for all 3 formats + path traversal guard
		var looseResolved = CustomAssetCatalog.resolveLocalSticker(this.tempDir, "star").orElseThrow();
		assertEquals(2, CustomAssetCatalog.readStickerBytes(looseResolved).length);

		var folderResolved = CustomAssetCatalog.resolveLocalSticker(this.tempDir, "pack:cute_mobs/axolotl_pink").orElseThrow();
		assertEquals(2, CustomAssetCatalog.readStickerBytes(folderResolved).length);

		var zipResolved = CustomAssetCatalog.resolveLocalSticker(this.tempDir, "zip:pixel_pack.zip/pixel_pack/heart_pixel.png").orElseThrow();
		byte[] zipBytes = CustomAssetCatalog.readStickerBytes(zipResolved);
		assertEquals(3, zipBytes.length);
		assertEquals(50, zipBytes[0]);

		assertTrue(CustomAssetCatalog.resolveLocalSticker(this.tempDir, "zip:pixel_pack.zip/../escape.png").isEmpty());
		assertTrue(CustomAssetCatalog.resolveLocalSticker(this.tempDir, "pack:../evil/x").isEmpty());

		assertEquals("Gold Seal", CustomAssetCatalog.resolveStickerLabel("badge_round_gold", java.util.Map.of("badge_round_gold", "Gold Seal")));
		assertEquals("badge round gold", CustomAssetCatalog.resolveStickerLabel("badge_round_gold", null));
	}
}
