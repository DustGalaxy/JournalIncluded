package com.melttape.core.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ClipRingBufferTest {
	@Test
	void evictsOldestFramesByDurationCountAndMemoryBudget() {
		ClipRingBuffer buffer = new ClipRingBuffer(1_000L, 4, 25);

		buffer.pushFrame(frame(100L, 10));
		buffer.pushFrame(frame(500L, 10));
		buffer.pushFrame(frame(900L, 10)); // 30 bytes -> evicts 100L
		assertEquals(2, buffer.frameCount());
		assertEquals(20L, buffer.estimatedMemoryBytes());

		buffer.pushFrame(frame(2_000L, 5)); // 2000 - 500 > 1000 and 2000 - 900 > 1000 -> evicts both
		assertEquals(1, buffer.frameCount());
		assertEquals(5L, buffer.estimatedMemoryBytes());
	}

	@Test
	void capturesPreRollAndPostRollFramesThenFinalizes() {
		ClipRingBuffer buffer = new ClipRingBuffer(30_000L, 100, 1024 * 1024);
		buffer.pushFrame(frame(1_000L, 8));
		buffer.pushFrame(frame(2_000L, 8));

		buffer.startCapture(2_000L, 1_500L);
		assertTrue(buffer.isCapturingPostRoll());
		assertTrue(buffer.pollCompletedCapture().isEmpty());

		buffer.pushFrame(frame(2_500L, 8));
		assertTrue(buffer.isCapturingPostRoll());

		buffer.pushFrame(frame(3_600L, 8)); // 3600 - 2000 >= 1500 -> finalizes
		assertFalse(buffer.isCapturingPostRoll());

		Optional<List<VideoFrame>> completed = buffer.pollCompletedCapture();
		assertTrue(completed.isPresent());
		assertEquals(4, completed.get().size());
		assertEquals(1_000L, completed.get().get(0).timestampMs());
		assertEquals(3_600L, completed.get().get(3).timestampMs());
	}

	@Test
	void supportsZeroPostRollAndManualFinish() {
		ClipRingBuffer buffer = new ClipRingBuffer(10_000L, 50, 1024 * 1024);
		buffer.pushFrame(frame(100L, 4));
		buffer.pushFrame(frame(200L, 4));

		buffer.startCapture(200L, 0L);
		assertFalse(buffer.isCapturingPostRoll());
		assertEquals(2, buffer.pollCompletedCapture().orElseThrow().size());

		buffer.startCapture(200L, 5_000L);
		buffer.pushFrame(frame(400L, 4));
		buffer.finishCaptureNow();
		assertFalse(buffer.isCapturingPostRoll());
		assertEquals(3, buffer.pollCompletedCapture().orElseThrow().size());

		buffer.clear();
		assertEquals(0, buffer.frameCount());
		assertEquals(0L, buffer.estimatedMemoryBytes());

		ClipRingBuffer staleBuffer = new ClipRingBuffer(10_000L, 50, 64L * 1024L * 1024L);
		staleBuffer.pushFrame(frame(1_000L, 4));
		staleBuffer.startCapture(25_000L, 5_000L);
		staleBuffer.pushFrame(frame(26_000L, 4));
		staleBuffer.finishCaptureNow();
		var captured = staleBuffer.pollCompletedCapture().orElseThrow();
		assertEquals(1, captured.size());
		assertEquals(26_000L, captured.get(0).timestampMs());
	}

	private static VideoFrame frame(long ts, int byteSize) {
		byte[] bytes = new byte[byteSize];
		bytes[0] = (byte) (ts & 0xFF);
		return new VideoFrame(ts, 640, 360, bytes);
	}
}
