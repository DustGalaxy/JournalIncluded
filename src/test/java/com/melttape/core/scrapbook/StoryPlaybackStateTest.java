package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class StoryPlaybackStateTest {
	@Test
	void advancesTimerAndRespectsPauseAndLongClips() {
		StoryPlaybackState state = new StoryPlaybackState();
		assertFalse(state.isActive());

		state.start(12000L);
		assertTrue(state.isActive());
		assertEquals(12000L + StoryPlaybackState.CLIP_TAIL_PADDING_MS, state.effectiveSpreadDurationMs());

		assertFalse(state.tick(5000L));
		state.togglePause();
		assertTrue(state.isPaused());
		assertFalse(state.tick(20000L));

		state.togglePause();
		assertTrue(state.tick(8000L));
		assertEquals(0.0, state.progress(), 1e-6);
	}

	@Test
	void cyclesSpeedPresetsAndResetsOnSpreadChange() {
		StoryPlaybackState state = new StoryPlaybackState();
		state.start(0L);
		assertEquals("6.5s", state.speedLabel());

		state.cycleSpeed(0L);
		assertEquals("10s", state.speedLabel());
		state.cycleSpeed(0L);
		assertEquals("15s", state.speedLabel());
		state.cycleSpeed(0L);
		assertEquals("4.5s", state.speedLabel());

		assertFalse(state.tick(2250L));
		assertEquals(0.5, state.progress(), 1e-6);

		state.onSpreadChanged(0L);
		assertEquals(0.0, state.progress(), 1e-6);

		state.stop();
		assertFalse(state.isActive());
	}

	@Test
	void schedulesMultipleClipsSequentiallyWithGaps() {
		List<Long> durs = List.of(2000L, 3000L);
		assertEquals(0L, StoryPlaybackState.totalSequentialClipDurationMs(List.of()));
		assertEquals(5400L, StoryPlaybackState.totalSequentialClipDurationMs(durs));

		assertEquals(0, StoryPlaybackState.activeClipIndex(0L, durs));
		assertEquals(0, StoryPlaybackState.activeClipIndex(1999L, durs));
		assertEquals(-1, StoryPlaybackState.activeClipIndex(2100L, durs));
		assertEquals(1, StoryPlaybackState.activeClipIndex(2400L, durs));
		assertEquals(1, StoryPlaybackState.activeClipIndex(5399L, durs));
		assertEquals(-1, StoryPlaybackState.activeClipIndex(5400L, durs));
	}
}
