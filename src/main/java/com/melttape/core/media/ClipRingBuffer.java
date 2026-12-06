package com.melttape.core.media;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Thread-safe ShadowPlay-style rolling pre-roll + post-roll frame ring buffer.
 */
public final class ClipRingBuffer {
	private final long maxPreDurationMs;
	private final int maxPreFrames;
	private final long maxMemoryBytes;

	private final Deque<VideoFrame> preRoll = new ArrayDeque<>();
	private final Deque<List<VideoFrame>> completedCaptures = new ArrayDeque<>();
	private long currentBytes = 0L;
	private ActiveCapture activeCapture;

	public ClipRingBuffer(long maxPreDurationMs, int maxPreFrames, long maxMemoryBytes) {
		if (maxPreDurationMs < 0L) {
			throw new IllegalArgumentException("maxPreDurationMs must be non-negative");
		}
		if (maxPreFrames < 0) {
			throw new IllegalArgumentException("maxPreFrames must be non-negative");
		}
		if (maxMemoryBytes <= 0L) {
			throw new IllegalArgumentException("maxMemoryBytes must be positive");
		}
		this.maxPreDurationMs = maxPreDurationMs;
		this.maxPreFrames = maxPreFrames;
		this.maxMemoryBytes = maxMemoryBytes;
	}

	public synchronized void pushFrame(VideoFrame frame) {
		Objects.requireNonNull(frame, "frame must not be null");
		this.preRoll.addLast(frame);
		this.currentBytes += frame.byteSize();
		evictPreRoll(frame.timestampMs());

		if (this.activeCapture != null
				&& (this.maxPreFrames > 0 || frame.timestampMs() >= this.activeCapture.triggerTimestampMs)) {
			this.activeCapture.frames.add(frame);
			if (frame.timestampMs() - this.activeCapture.triggerTimestampMs >= this.activeCapture.postDurationMs) {
				finalizeActiveCapture();
			}
		}
	}

	/**
	 * Snapshots current pre-roll frames and begins collecting post-roll frames until
	 * {@code triggerTimestampMs + postDurationMs}.
	 */
	public synchronized void startCapture(long triggerTimestampMs, long postDurationMs) {
		if (postDurationMs < 0L) {
			throw new IllegalArgumentException("postDurationMs must be non-negative");
		}
		if (this.activeCapture != null) {
			finalizeActiveCapture();
		}
		evictPreRoll(triggerTimestampMs);
		List<VideoFrame> snapshot = new ArrayList<>(this.preRoll);
		if (postDurationMs == 0L) {
			this.completedCaptures.addLast(List.copyOf(snapshot));
		} else {
			this.activeCapture = new ActiveCapture(triggerTimestampMs, postDurationMs, snapshot);
		}
	}

	public synchronized void finishCaptureNow() {
		if (this.activeCapture != null) {
			finalizeActiveCapture();
		}
	}

	public synchronized Optional<List<VideoFrame>> pollCompletedCapture() {
		if (this.completedCaptures.isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(this.completedCaptures.removeFirst());
	}

	public synchronized int frameCount() {
		return this.preRoll.size();
	}

	public synchronized long estimatedMemoryBytes() {
		return this.currentBytes;
	}

	public synchronized boolean isCapturingPostRoll() {
		return this.activeCapture != null;
	}

	public synchronized void clear() {
		this.preRoll.clear();
		this.completedCaptures.clear();
		this.currentBytes = 0L;
		this.activeCapture = null;
	}

	private void evictPreRoll(long latestTimestampMs) {
		while (!this.preRoll.isEmpty()) {
			boolean overFrames = this.preRoll.size() > this.maxPreFrames;
			boolean overBytes = this.currentBytes > this.maxMemoryBytes;
			boolean overDuration = (latestTimestampMs - this.preRoll.peekFirst().timestampMs()) > this.maxPreDurationMs;
			if (!overFrames && !overBytes && !overDuration) {
				break;
			}
			VideoFrame removed = this.preRoll.removeFirst();
			this.currentBytes -= removed.byteSize();
		}
	}

	private void finalizeActiveCapture() {
		this.completedCaptures.addLast(List.copyOf(this.activeCapture.frames));
		this.activeCapture = null;
	}

	private static final class ActiveCapture {
		final long triggerTimestampMs;
		final long postDurationMs;
		final List<VideoFrame> frames;

		ActiveCapture(long triggerTimestampMs, long postDurationMs, List<VideoFrame> frames) {
			this.triggerTimestampMs = triggerTimestampMs;
			this.postDurationMs = postDurationMs;
			this.frames = frames;
		}
	}
}
