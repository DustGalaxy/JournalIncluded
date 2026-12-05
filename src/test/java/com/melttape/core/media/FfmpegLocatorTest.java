package com.melttape.core.media;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class FfmpegLocatorTest {

	@Test
	void installsFfmpegFromNestedReleaseZipAndIgnoresStickerZip(@TempDir Path tempDir) throws Exception {
		Path libraryRoot = tempDir.resolve("lib");
		String exeName = FfmpegLocator.executableName();
		byte[] fakeBinary = "MZ-FAKE-FFMPEG-BINARY-BYTES".getBytes(StandardCharsets.UTF_8);

		Path ffmpegZip = tempDir.resolve("ffmpeg-release-essentials.zip");
		try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(ffmpegZip))) {
			zos.putNextEntry(new ZipEntry("ffmpeg-7.1-essentials_build/README.txt"));
			zos.write("readme".getBytes(StandardCharsets.UTF_8));
			zos.closeEntry();

			zos.putNextEntry(new ZipEntry("ffmpeg-7.1-essentials_build/bin/" + exeName));
			zos.write(fakeBinary);
			zos.closeEntry();
		}

		Path stickerZip = tempDir.resolve("cute_stickers.zip");
		try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(stickerZip))) {
			zos.putNextEntry(new ZipEntry("star.png"));
			zos.write(new byte[] {1, 2, 3, 4});
			zos.closeEntry();
		}

		assertTrue(FfmpegLocator.isFfmpegDropCandidate(ffmpegZip));
		assertFalse(FfmpegLocator.isFfmpegDropCandidate(stickerZip));

		Path installed = FfmpegLocator.installFromDrop(ffmpegZip, libraryRoot);
		assertEquals(FfmpegLocator.managedBinaryPath(libraryRoot), installed);
		assertArrayEquals(fakeBinary, Files.readAllBytes(installed));

		Optional<Path> resolved = FfmpegLocator.resolve("", libraryRoot);
		assertTrue(resolved.isPresent());
		assertEquals(installed, resolved.get());
	}

	@Test
	void installsDirectlyDroppedExecutable(@TempDir Path tempDir) throws Exception {
		Path libraryRoot = tempDir.resolve("lib");
		Path directBin = tempDir.resolve(FfmpegLocator.executableName());
		byte[] fakeBinary = "DIRECT-FFMPEG-BINARY".getBytes(StandardCharsets.UTF_8);
		Files.write(directBin, fakeBinary);

		assertTrue(FfmpegLocator.isFfmpegDropCandidate(directBin));

		Path installed = FfmpegLocator.installFromDrop(directBin, libraryRoot);
		assertEquals(FfmpegLocator.managedBinaryPath(libraryRoot), installed);
		assertArrayEquals(fakeBinary, Files.readAllBytes(installed));
	}
}
