package com.melttape.core.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SamplePackAndImporterTest {
	@TempDir
	Path tempDir;

	@Test
	void generatesSamplePackAndImportsDroppedAssets() throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(this.tempDir.resolve("lib"));
		SamplePackGenerator.SampleResult sample = SamplePackGenerator.generateSamples(library);

		assertEquals(5, sample.createdCount());
		assertTrue(Files.isRegularFile(library.stickersDir().resolve("sample_pack/pack.json")));
		assertTrue(Files.isRegularFile(library.framesDir().resolve("sample_gilded_border.png")));
		assertTrue(Files.isRegularFile(library.badgesDir().resolve("sample_emerald_relic.json")));

		// Re-running does not overwrite existing files
		assertEquals(0, SamplePackGenerator.generateSamples(library).createdCount());

		// Drag-and-drop PNG import into frames
		Path droppedPng = this.tempDir.resolve("my cool frame.png");
		ImageIO.write(new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB), "png", droppedPng.toFile());
		CustomAssetImporter.ImportResult res = CustomAssetImporter.importFiles(
				List.of(droppedPng), CustomAssetImporter.TargetKind.FRAME, library);
		assertEquals(1, res.importedCount());
		assertTrue(Files.isRegularFile(library.framesDir().resolve("my_cool_frame.png")));
	}
}
