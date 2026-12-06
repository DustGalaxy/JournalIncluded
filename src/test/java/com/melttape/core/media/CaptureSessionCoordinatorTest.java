package com.melttape.core.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.config.MeltTapeConfig;
import com.melttape.core.storage.CrossInstanceLibrary;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.WorldSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CaptureSessionCoordinatorTest {
	@TempDir
	Path tempDir;

	@Test
	void enforcesFpsPacingAndPersistsPhotoAndClipEntries() throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(this.tempDir.resolve("MeltTape"));
		MeltTapeConfig cfg = new MeltTapeConfig();
		cfg.clipBufferEnabled = true;
		cfg.preSeconds = 10;
		cfg.maxWidth = 64;
		cfg.maxHeight = 64;
		cfg.targetFps = 20; // 50ms interval
		cfg.postSeconds = 1;

		CaptureSessionCoordinator.CaptureContext context = new CaptureSessionCoordinator.CaptureContext(
				new WorldSource("sp_test", "Тест Мир", false, ""),
				"minecraft:overworld",
				"minecraft:meadow",
				"Тест Мир");

		int[] abgr = new int[32 * 24];
		Arrays.fill(abgr, 0xFF2266AA);

		try (CaptureSessionCoordinator coordinator = new CaptureSessionCoordinator(library, cfg)) {
			assertTrue(coordinator.shouldCaptureFrame(1_000L, 20));
			assertFalse(coordinator.shouldCaptureFrame(1_010L, 20));
			assertTrue(coordinator.shouldCaptureFrame(1_055L, 20));

			CompletableFuture<CaptureSessionCoordinator.SavedMediaResult> photoFuture = new CompletableFuture<>();
			assertTrue(coordinator.submitPhotoCapture(
					abgr, 32, 24, 1_100L, cfg, context, photoFuture::complete));

			CaptureSessionCoordinator.SavedMediaResult photoResult = photoFuture.get(5, TimeUnit.SECONDS);
			assertEquals(EntryKind.PHOTO, photoResult.kind());
			assertTrue(Files.isRegularFile(photoResult.mediaPath()));
			assertTrue(Files.isRegularFile(photoResult.mediaPath().getParent().resolve("thumb.png")));
			assertTrue(Files.isRegularFile(photoResult.mediaPath().getParent().resolve("book.json")));

			// Push pre-roll frame, trigger clip, then push post-roll frames until completion
			CompletableFuture<CaptureSessionCoordinator.SavedMediaResult> clipFuture = new CompletableFuture<>();
			assertTrue(coordinator.submitRawFrameForBuffer(
					abgr, 32, 24, 2_000L, cfg, context, null));
			coordinator.triggerInstantClip(2_000L, 1, cfg.targetFps, context, clipFuture::complete);
			assertTrue(coordinator.submitRawFrameForBuffer(
					abgr, 32, 24, 2_500L, cfg, context, null));
			assertTrue(coordinator.submitRawFrameForBuffer(
					abgr, 32, 24, 3_100L, cfg, context, null));

			CaptureSessionCoordinator.SavedMediaResult clipResult = clipFuture.get(5, TimeUnit.SECONDS);
			assertEquals(EntryKind.CLIP, clipResult.kind());
			assertTrue(clipResult.frameCount() >= 3);
			assertTrue(Files.isRegularFile(clipResult.mediaPath()));
			assertEquals(clipResult.frameCount(), SbClipCodec.readHeader(clipResult.mediaPath()).frameCount());

			List<ScrapbookEntryMetadata> all = library.listAllEntries();
			assertEquals(2, all.size());

			// Auto-moment tags persist on saved clips and clearBuffer() resets ring buffer
			CaptureSessionCoordinator.CaptureContext autoCtx = new CaptureSessionCoordinator.CaptureContext(
					new WorldSource("sp_test", "Тест Мир", false, ""),
					"minecraft:overworld",
					"minecraft:meadow",
					"Тест Мир",
					List.of("auto", "clutch"));
			assertTrue(coordinator.submitRawFrameForBuffer(
					abgr, 32, 24, 4_000L, cfg, autoCtx, null));
			CompletableFuture<CaptureSessionCoordinator.SavedMediaResult> autoFuture = new CompletableFuture<>();
			coordinator.triggerInstantClip(4_000L, 0, cfg.targetFps, autoCtx, autoFuture::complete);
			CaptureSessionCoordinator.SavedMediaResult autoResult = autoFuture.get(5, TimeUnit.SECONDS);
			ScrapbookEntryMetadata autoMeta = library.listAllEntries().stream()
					.filter(m -> autoResult.entryId().equals(m.id))
					.findFirst()
					.orElseThrow();
			assertTrue(autoMeta.tags.contains("auto"));
			assertTrue(autoMeta.tags.contains("clutch"));

			assertTrue(coordinator.bufferedFrameCount() > 0);
			coordinator.clearBuffer();
			assertEquals(0, coordinator.bufferedFrameCount());

			CompletableFuture<CaptureSessionCoordinator.SavedMediaResult> deadlineFuture = new CompletableFuture<>();
			assertTrue(coordinator.submitRawFrameForBuffer(
					abgr, 32, 24, 5_000L, cfg, context, null));
			long waitUntil = System.currentTimeMillis() + 2_000L;
			while (coordinator.bufferedFrameCount() == 0 && System.currentTimeMillis() < waitUntil) {
				Thread.sleep(10L);
			}
			assertTrue(coordinator.bufferedFrameCount() > 0);
			coordinator.triggerInstantClip(5_000L, 1, cfg.targetFps, context, deadlineFuture::complete);
			assertTrue(coordinator.remainingPostRollMs(5_200L) > 0L);
			coordinator.tickPostRollDeadline(10_000L);
			assertEquals(0L, coordinator.remainingPostRollMs(10_000L));
			CaptureSessionCoordinator.SavedMediaResult deadlineResult = deadlineFuture.get(5, TimeUnit.SECONDS);
			assertEquals(EntryKind.CLIP, deadlineResult.kind());
			assertEquals(4, library.listAllEntries().size());
		}
	}

	@Test
	void supportsSixtyFpsNanosPacingWithJitterAndPreservesOrder() throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(this.tempDir.resolve("MeltTape60"));
		MeltTapeConfig cfg = new MeltTapeConfig();
		cfg.clipBufferEnabled = true;
		cfg.preSeconds = 10;
		cfg.maxWidth = 64;
		cfg.maxHeight = 64;
		cfg.targetFps = 60;
		cfg.postSeconds = 0;

		CaptureSessionCoordinator.CaptureContext context = new CaptureSessionCoordinator.CaptureContext(
				new WorldSource("sp_60", "60FPS World", false, ""),
				"minecraft:overworld",
				"minecraft:plains",
				"60FPS World");

		int[] abgr = new int[32 * 24];
		Arrays.fill(abgr, 0xFF3399CC);

		try (CaptureSessionCoordinator coordinator = new CaptureSessionCoordinator(library, cfg)) {
			long t0 = 1_000_000_000L;
			assertTrue(coordinator.shouldCaptureFrameNanos(t0, 60));
			// 8 ms is too soon for 60 FPS -> skipped
			assertFalse(coordinator.shouldCaptureFrameNanos(t0 + 8_000_000L, 60));
			// 15.8 ms (slightly under 16.67 ms due to VSync jitter) -> accepted!
			assertTrue(coordinator.shouldCaptureFrameNanos(t0 + 15_800_000L, 60));
			// Next frame at ~33.33 ms from t0 -> accepted!
			assertTrue(coordinator.shouldCaptureFrameNanos(t0 + 33_300_000L, 60));

			for (int i = 0; i < 6; i++) {
				assertTrue(coordinator.submitRawFrameForBuffer(
						abgr, 32, 24, 1_000L + i * 17L, cfg, context, null));
			}
			long deadline = System.currentTimeMillis() + 3_000L;
			while (coordinator.bufferedFrameCount() < 6 && System.currentTimeMillis() < deadline) {
				Thread.sleep(10L);
			}
			assertEquals(6, coordinator.bufferedFrameCount());

			CompletableFuture<CaptureSessionCoordinator.SavedMediaResult> future = new CompletableFuture<>();
			coordinator.triggerInstantClip(1_100L, 0, 60, context, future::complete);
			CaptureSessionCoordinator.SavedMediaResult result = future.get(5, TimeUnit.SECONDS);
			assertEquals(6, result.frameCount());
			try (SbClipCodec.SbClipReader reader = new SbClipCodec.SbClipReader(result.mediaPath())) {
				long prevTs = -1L;
				for (int i = 0; i < reader.frameCount(); i++) {
					long ts = reader.readFrame(i).timestampMs();
					assertTrue(ts >= prevTs, "Frame timestamps must remain monotonic");
					prevTs = ts;
				}
			}
		}
	}

	@Test
	void recordsPostRollClipWithZeroPrerollAndZeroBufferedRam() throws Exception {
		CrossInstanceLibrary library = new CrossInstanceLibrary(this.tempDir.resolve("MeltTapeZeroPre"));
		MeltTapeConfig cfg = new MeltTapeConfig();
		assertEquals(0, cfg.preSeconds);
		assertFalse(cfg.clipBufferEnabled);
		assertFalse(cfg.isPrerollActive());
		cfg.maxWidth = 64;
		cfg.maxHeight = 64;
		cfg.postSeconds = 1;

		CaptureSessionCoordinator.CaptureContext context = new CaptureSessionCoordinator.CaptureContext(
				new WorldSource("sp_zero", "Zero Preroll", false, ""),
				"minecraft:overworld",
				"minecraft:plains",
				"Zero Preroll");

		int[] abgr = new int[32 * 24];
		Arrays.fill(abgr, 0xFF4488BB);

		try (CaptureSessionCoordinator coordinator = new CaptureSessionCoordinator(library, cfg)) {
			// Idle frame with pre-roll disabled must not accumulate in RAM
			assertTrue(coordinator.submitRawFrameForBuffer(abgr, 32, 24, 1_000L, cfg, context, null));
			Thread.sleep(60L);
			assertEquals(0, coordinator.bufferedFrameCount());

			// Triggering an instant clip still records post-roll frames
			CompletableFuture<CaptureSessionCoordinator.SavedMediaResult> future = new CompletableFuture<>();
			coordinator.triggerInstantClip(2_000L, 1, cfg.targetFps, context, future::complete);
			assertTrue(coordinator.isCapturingPostRoll());

			assertTrue(coordinator.submitRawFrameForBuffer(abgr, 32, 24, 2_200L, cfg, context, null));
			assertTrue(coordinator.submitRawFrameForBuffer(abgr, 32, 24, 3_100L, cfg, context, null));

			CaptureSessionCoordinator.SavedMediaResult result = future.get(5, TimeUnit.SECONDS);
			assertEquals(EntryKind.CLIP, result.kind());
			assertEquals(2, result.frameCount());
			assertEquals(0, coordinator.bufferedFrameCount());
		}
	}
}
