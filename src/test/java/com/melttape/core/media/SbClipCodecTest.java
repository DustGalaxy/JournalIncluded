package com.melttape.core.media;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SbClipCodecTest {
	@TempDir
	Path tempDir;

	@Test
	void writesReadsAndSeeksFramesWithRelativeTimestamps() throws Exception {
		Path clipPath = this.tempDir.resolve("sample.sbclip");
		List<VideoFrame> input = List.of(
				new VideoFrame(10_000L, 1920, 1080, new byte[] {1, 2, 3, 4}),
				new VideoFrame(10_033L, 1920, 1080, new byte[] {5, 6, 7}),
				new VideoFrame(10_066L, 1920, 1080, new byte[] {8, 9, 10, 11, 12}));

		SbClipCodec.write(clipPath, 1920, 1080, 30, input);

		SbClipCodec.SbClipHeader header = SbClipCodec.readHeader(clipPath);
		assertEquals(SbClipCodec.VERSION, header.version());
		assertEquals(1920, header.width());
		assertEquals(1080, header.height());
		assertEquals(30, header.fps());
		assertEquals(3, header.frameCount());
		assertEquals(66, header.totalDurationMs());

		List<VideoFrame> readAll = SbClipCodec.readAllFrames(clipPath);
		assertEquals(3, readAll.size());
		assertEquals(0L, readAll.get(0).timestampMs());
		assertEquals(33L, readAll.get(1).timestampMs());
		assertEquals(66L, readAll.get(2).timestampMs());
		assertArrayEquals(new byte[] {8, 9, 10, 11, 12}, readAll.get(2).jpegBytes());

		try (SbClipCodec.SbClipReader reader = new SbClipCodec.SbClipReader(clipPath)) {
			assertEquals(0, reader.findFrameIndexAtTime(0L));
			assertEquals(1, reader.findFrameIndexAtTime(50L));
			assertEquals(2, reader.findFrameIndexAtTime(500L));
			assertArrayEquals(new byte[] {5, 6, 7}, reader.readFrame(1).jpegBytes());
		}
	}

	@Test
	void handlesEmptyClipAndRejectsCorruptFiles() throws Exception {
		Path emptyClip = this.tempDir.resolve("empty.sbclip");
		SbClipCodec.write(emptyClip, 1280, 720, 30, List.of());
		try (SbClipCodec.SbClipReader reader = new SbClipCodec.SbClipReader(emptyClip)) {
			assertEquals(0, reader.frameCount());
			assertEquals(-1, reader.findFrameIndexAtTime(100L));
			assertThrows(IndexOutOfBoundsException.class, () -> reader.readFrame(0));
		}

		Path corrupt = this.tempDir.resolve("corrupt.sbclip");
		Files.write(corrupt, new byte[] {0x00, 0x01, 0x02, 0x03});
		assertThrows(IOException.class, () -> SbClipCodec.readHeader(corrupt));

		Path badMagic = this.tempDir.resolve("bad_magic.sbclip");
		Files.write(badMagic, new byte[SbClipCodec.HEADER_BYTES]);
		assertThrows(IOException.class, () -> new SbClipCodec.SbClipReader(badMagic));
	}
}
