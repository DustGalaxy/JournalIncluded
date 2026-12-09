package com.melttape.core.scrapbook;

import java.util.List;
import java.util.Locale;

/**
 * Pure-Java state machine and spread timer for Story Playback presentation mode.
 */
public final class StoryPlaybackState {
	public static final long DEFAULT_SPREAD_DURATION_MS = 6500L;
	public static final long CLIP_TAIL_PADDING_MS = 800L;
	public static final long CLIP_GAP_MS = 400L;
	public static final long[] SPEED_PRESETS_MS = {4500L, 6500L, 10000L, 15000L};

	private boolean active = false;
	private boolean paused = false;
	private long elapsedMs = 0L;
	private long spreadDurationMs = DEFAULT_SPREAD_DURATION_MS;
	private long effectiveSpreadDurationMs = DEFAULT_SPREAD_DURATION_MS;

	public void start(long longestClipMs) {
		this.active = true;
		this.paused = false;
		this.elapsedMs = 0L;
		this.effectiveSpreadDurationMs = computeEffectiveDuration(longestClipMs);
	}

	public void stop() {
		this.active = false;
		this.paused = false;
		this.elapsedMs = 0L;
	}

	public boolean isActive() {
		return this.active;
	}

	public boolean isPaused() {
		return this.paused;
	}

	public long spreadDurationMs() {
		return this.spreadDurationMs;
	}

	public long effectiveSpreadDurationMs() {
		return this.effectiveSpreadDurationMs;
	}

	public long elapsedMs() {
		return this.elapsedMs;
	}

	public static long totalSequentialClipDurationMs(List<Long> clipDurationsMs) {
		if (clipDurationsMs == null || clipDurationsMs.isEmpty()) {
			return 0L;
		}
		long total = 0L;
		for (int i = 0; i < clipDurationsMs.size(); i++) {
			if (i > 0) {
				total += CLIP_GAP_MS;
			}
			long dur = clipDurationsMs.get(i) != null ? clipDurationsMs.get(i) : 0L;
			total += Math.max(1000L, dur);
		}
		return total;
	}

	public static int activeClipIndex(long elapsedMs, List<Long> clipDurationsMs) {
		if (elapsedMs < 0L || clipDurationsMs == null || clipDurationsMs.isEmpty()) {
			return -1;
		}
		long cursor = 0L;
		for (int i = 0; i < clipDurationsMs.size(); i++) {
			long dur = Math.max(1000L, clipDurationsMs.get(i) != null ? clipDurationsMs.get(i) : 0L);
			if (elapsedMs >= cursor && elapsedMs < cursor + dur) {
				return i;
			}
			cursor += dur + CLIP_GAP_MS;
		}
		return -1;
	}

	public void togglePause() {
		if (this.active) {
			this.paused = !this.paused;
		}
	}

	public void cycleSpeed(long longestClipMs) {
		int idx = 0;
		for (int i = 0; i < SPEED_PRESETS_MS.length; i++) {
			if (SPEED_PRESETS_MS[i] == this.spreadDurationMs) {
				idx = i;
				break;
			}
		}
		this.spreadDurationMs = SPEED_PRESETS_MS[(idx + 1) % SPEED_PRESETS_MS.length];
		this.effectiveSpreadDurationMs = computeEffectiveDuration(longestClipMs);
	}

	public void onSpreadChanged(long longestClipMs) {
		this.elapsedMs = 0L;
		this.effectiveSpreadDurationMs = computeEffectiveDuration(longestClipMs);
	}

	public double progress() {
		return Math.clamp((double) this.elapsedMs / Math.max(1L, this.effectiveSpreadDurationMs), 0.0, 1.0);
	}

	/**
	 * Advances the spread timer. Returns {@code true} when it is time to flip to the next spread.
	 */
	public boolean tick(long deltaMs) {
		if (!this.active || this.paused) {
			return false;
		}
		this.elapsedMs += Math.max(0L, deltaMs);
		if (this.elapsedMs >= this.effectiveSpreadDurationMs) {
			this.elapsedMs = 0L;
			return true;
		}
		return false;
	}

	public String speedLabel() {
		if (this.spreadDurationMs % 1000L == 0L) {
			return (this.spreadDurationMs / 1000L) + "s";
		}
		return String.format(Locale.ROOT, "%.1fs", this.spreadDurationMs / 1000.0);
	}

	private long computeEffectiveDuration(long longestClipMs) {
		long clipTarget = longestClipMs > 0L ? longestClipMs + CLIP_TAIL_PADDING_MS : 0L;
		return Math.max(this.spreadDurationMs, clipTarget);
	}
}
