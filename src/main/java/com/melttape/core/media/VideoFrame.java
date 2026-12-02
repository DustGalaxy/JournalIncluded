package com.melttape.core.media;

import java.util.Arrays;
import java.util.Objects;

/**
 * Immutable JPEG-encoded video frame stored in the rolling buffer or {@code .sbclip} container.
 */
public record VideoFrame(
		long timestampMs,
		int width,
		int height,
		byte[] jpegBytes) {

	public VideoFrame {
		if (width <= 0 || height <= 0) {
			throw new IllegalArgumentException("Frame dimensions must be positive: " + width + "x" + height);
		}
		Objects.requireNonNull(jpegBytes, "jpegBytes must not be null");
		if (jpegBytes.length == 0) {
			throw new IllegalArgumentException("jpegBytes must not be empty");
		}
		jpegBytes = Arrays.copyOf(jpegBytes, jpegBytes.length);
	}

	@Override
	public byte[] jpegBytes() {
		return Arrays.copyOf(this.jpegBytes, this.jpegBytes.length);
	}

	public int byteSize() {
		return this.jpegBytes.length;
	}
}
