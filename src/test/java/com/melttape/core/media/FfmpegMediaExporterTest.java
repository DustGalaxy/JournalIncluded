package com.melttape.core.media;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FfmpegMediaExporterTest {
	@TempDir
	Path tempDir;

	@Test
	void resolvesConfiguredAndManagedFfmpegPaths() throws Exception {
		Path libraryRoot = this.tempDir.resolve("lib");
		Path managed = FfmpegLocator.managedBinaryPath(libraryRoot);
		Files.createDirectories(managed.getParent());
		Files.writeString(managed, "stub");
		managed.toFile().setExecutable(true);

		Optional<Path> resolvedManaged = FfmpegLocator.resolve("", libraryRoot);
		assertTrue(resolvedManaged.isPresent());
		assertEquals(managed, resolvedManaged.get());

		Path custom = this.tempDir.resolve(FfmpegLocator.executableName());
		Files.writeString(custom, "custom");
		custom.toFile().setExecutable(true);

		Optional<Path> resolvedCustom = FfmpegLocator.resolve(custom.toString(), libraryRoot);
		assertTrue(resolvedCustom.isPresent());
		assertEquals(custom, resolvedCustom.get());
	}

	@Test
	void streamsSbClipFramesIntoFfmpegProcessForMp4AndGif() throws Exception {
		Path clipFile = this.tempDir.resolve("test.sbclip");
		byte[] f1 = new byte[] {10, 20, 30};
		byte[] f2 = new byte[] {40, 50, 60, 70};
		SbClipCodec.write(clipFile, 640, 360, 30, List.of(
				new VideoFrame(1_000L, 640, 360, f1),
				new VideoFrame(1_033L, 640, 360, f2)));

		List<String> capturedCmd = new ArrayList<>();
		ByteArrayOutputStream pipedBytes = new ByteArrayOutputStream();
		Path fakeFfmpeg = Path.of("ffmpeg");

		FfmpegMediaExporter mp4Exporter = new FfmpegMediaExporter(
				FfmpegMediaExporter.Format.MP4,
				() -> Optional.of(fakeFfmpeg),
				(cmd, writer) -> {
					capturedCmd.addAll(cmd);
					writer.writeTo(pipedBytes);
					return 0;
				});

		assertTrue(mp4Exporter.isAvailable());
		Path outMp4 = this.tempDir.resolve("out/video.mp4");
		mp4Exporter.export(clipFile, outMp4);

		assertTrue(capturedCmd.contains("libx264"));
		assertTrue(capturedCmd.contains("yuv420p"));
		assertArrayEquals(new byte[] {10, 20, 30, 40, 50, 60, 70}, pipedBytes.toByteArray());

		List<String> gifCmd = FfmpegMediaExporter.buildCommand(
				fakeFfmpeg, FfmpegMediaExporter.Format.GIF, 30, this.tempDir.resolve("out.gif"));
		assertTrue(gifCmd.stream().anyMatch(arg -> arg.contains("palettegen")));

		FfmpegMediaExporter failingExporter = new FfmpegMediaExporter(
				FfmpegMediaExporter.Format.MP4,
				() -> Optional.of(fakeFfmpeg),
				(cmd, writer) -> 1);
		assertThrows(IOException.class, () -> failingExporter.export(clipFile, outMp4));

		FfmpegMediaExporter missingExporter = new FfmpegMediaExporter(
				FfmpegMediaExporter.Format.MP4,
				Optional::empty,
				(cmd, writer) -> 0);
		assertFalse(missingExporter.isAvailable());
		assertThrows(IOException.class, () -> missingExporter.export(clipFile, outMp4));
	}
}
