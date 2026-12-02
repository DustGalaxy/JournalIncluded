package com.melttape.config;

/**
 * Determines whether clip and photo frames are captured before or after HUD rendering.
 */
public enum CaptureHudMode {
	PRE_HUD("melt_tape.capture_hud.pre_hud"),
	POST_HUD("melt_tape.capture_hud.post_hud");

	private final String translationKey;

	CaptureHudMode(String translationKey) {
		this.translationKey = translationKey;
	}

	public String translationKey() {
		return this.translationKey;
	}
}
