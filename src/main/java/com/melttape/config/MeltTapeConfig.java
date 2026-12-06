package com.melttape.config;

import com.melttape.core.media.AdvancementTriggerPreset;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.PaperStyle;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Persistent configuration for Melt Tape capture, storage, auto-moments, and UI preferences.
 */
public final class MeltTapeConfig {
	public static final int MIN_PRE_SECONDS = 0;
	public static final int MAX_PRE_SECONDS = 120;
	public static final int DEFAULT_PRE_SECONDS = 0;

	public static final int MIN_POST_SECONDS = 0;
	public static final int MAX_POST_SECONDS = 60;
	public static final int DEFAULT_POST_SECONDS = 15;

	public static final int MIN_FPS = 10;
	public static final int MAX_FPS = 60;
	public static final int DEFAULT_FPS = 30;

	public static final int MIN_WIDTH = 320;
	public static final int MAX_WIDTH = 3840;
	public static final int DEFAULT_WIDTH = 1280;

	public static final int MIN_HEIGHT = 180;
	public static final int MAX_HEIGHT = 2160;
	public static final int DEFAULT_HEIGHT = 720;

	public static final float MIN_JPEG_QUALITY = 0.30f;
	public static final float MAX_JPEG_QUALITY = 0.98f;
	public static final float DEFAULT_JPEG_QUALITY = 0.82f;

	public static final int MIN_COOLDOWN_SECONDS = 15;
	public static final int MAX_COOLDOWN_SECONDS = 300;
	public static final int DEFAULT_COOLDOWN_SECONDS = 60;

	public static final float MIN_BOOK_SCALE = 0.55f;
	public static final float MAX_BOOK_SCALE = 1.25f;
	public static final float DEFAULT_BOOK_SCALE = 1.0f;

	public UiTheme uiTheme = UiTheme.DARK_SLATE;
	public BookCoverStyle defaultBookCover = BookCoverStyle.LEATHER;
	public PaperStyle defaultPaperStyle = PaperStyle.PARCHMENT;
	public String libraryPath = "";
	public boolean clipBufferEnabled = false;
	public int preSeconds = DEFAULT_PRE_SECONDS;
	public int postSeconds = DEFAULT_POST_SECONDS;
	public int targetFps = DEFAULT_FPS;
	public int maxWidth = DEFAULT_WIDTH;
	public int maxHeight = DEFAULT_HEIGHT;
	public float jpegQuality = DEFAULT_JPEG_QUALITY;
	public CaptureHudMode captureHudMode = CaptureHudMode.POST_HUD;
	public boolean autoMomentsEnabled = true;
	public int autoMomentCooldownSeconds = DEFAULT_COOLDOWN_SECONDS;
	public boolean autoTriggerAdvancements = true;
	public boolean autoTriggerDeath = true;
	public boolean autoTriggerClutch = true;
	public boolean autoTriggerDimension = true;
	public boolean autoTriggerBoss = true;
	public AdvancementTriggerPreset advancementPreset = AdvancementTriggerPreset.KEY_MILESTONES;
	public Set<String> disabledAdvancementGroups = new LinkedHashSet<>();
	public Set<String> includedAdvancements = new LinkedHashSet<>();
	public Set<String> excludedAdvancements = new LinkedHashSet<>();
	public boolean captureSoundEnabled = true;
	public boolean captureFlashEnabled = false;
	public boolean signDwellPromptEnabled = true;
	public boolean spyglassCameraEnabled = false;
	public String ffmpegPath = "";
	public float bookScaleW = DEFAULT_BOOK_SCALE;
	public float bookScaleH = DEFAULT_BOOK_SCALE;
	public String lastOpenedStoryId = "";
	public int lastOpenedSpreadIndex = 0;
	public boolean lastBookShelved = false;
	public Set<String> excludedWorlds = new LinkedHashSet<>();
	public Set<String> includedWorlds = new LinkedHashSet<>();
	public Set<String> disabledAddons = new LinkedHashSet<>();

	public boolean isPrerollActive() {
		return this.clipBufferEnabled && this.preSeconds > 0;
	}

	/**
	 * Clamps numeric settings and normalizes null or invalid collections/strings.
	 */
	public void sanitize() {
		if (this.uiTheme == null) {
			this.uiTheme = UiTheme.DARK_SLATE;
		}
		if (this.defaultBookCover == null) {
			this.defaultBookCover = BookCoverStyle.LEATHER;
		}
		if (this.defaultPaperStyle == null) {
			this.defaultPaperStyle = PaperStyle.PARCHMENT;
		}
		if (this.captureHudMode == null) {
			this.captureHudMode = CaptureHudMode.POST_HUD;
		}
		this.libraryPath = this.libraryPath == null ? "" : this.libraryPath.trim();
		this.ffmpegPath = this.ffmpegPath == null ? "" : this.ffmpegPath.trim();

		this.preSeconds = clampInt(this.preSeconds, MIN_PRE_SECONDS, MAX_PRE_SECONDS);
		if (this.preSeconds <= 0) {
			this.clipBufferEnabled = false;
		}
		this.postSeconds = clampInt(this.postSeconds, MIN_POST_SECONDS, MAX_POST_SECONDS);
		this.targetFps = clampInt(this.targetFps, MIN_FPS, MAX_FPS);
		this.maxWidth = clampInt(this.maxWidth, MIN_WIDTH, MAX_WIDTH);
		this.maxHeight = clampInt(this.maxHeight, MIN_HEIGHT, MAX_HEIGHT);
		this.autoMomentCooldownSeconds = clampInt(
				this.autoMomentCooldownSeconds, MIN_COOLDOWN_SECONDS, MAX_COOLDOWN_SECONDS);

		if (Float.isNaN(this.jpegQuality) || Float.isInfinite(this.jpegQuality)) {
			this.jpegQuality = DEFAULT_JPEG_QUALITY;
		} else {
			this.jpegQuality = Math.max(MIN_JPEG_QUALITY, Math.min(MAX_JPEG_QUALITY, this.jpegQuality));
		}
		this.bookScaleW = clampFloat(this.bookScaleW, MIN_BOOK_SCALE, MAX_BOOK_SCALE, DEFAULT_BOOK_SCALE);
		this.bookScaleH = clampFloat(this.bookScaleH, MIN_BOOK_SCALE, MAX_BOOK_SCALE, DEFAULT_BOOK_SCALE);
		this.lastOpenedStoryId = this.lastOpenedStoryId == null ? "" : this.lastOpenedStoryId.trim();
		this.lastOpenedSpreadIndex = Math.max(0, this.lastOpenedSpreadIndex);

		this.excludedWorlds = sanitizeWorldSet(this.excludedWorlds);
		this.includedWorlds = sanitizeWorldSet(this.includedWorlds);
		this.disabledAddons = sanitizeWorldSet(this.disabledAddons);
		this.captureFlashEnabled = false;
		if (this.advancementPreset == null) {
			this.advancementPreset = AdvancementTriggerPreset.KEY_MILESTONES;
		}
		this.disabledAdvancementGroups = sanitizeWorldSet(this.disabledAdvancementGroups);
		this.includedAdvancements = sanitizeWorldSet(this.includedAdvancements);
		this.excludedAdvancements = sanitizeWorldSet(this.excludedAdvancements);
	}

	private static int clampInt(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	private static float clampFloat(float value, float min, float max, float fallback) {
		if (Float.isNaN(value) || Float.isInfinite(value)) {
			return fallback;
		}
		return Math.max(min, Math.min(max, value));
	}

	private static Set<String> sanitizeWorldSet(Set<String> source) {
		Set<String> cleaned = new LinkedHashSet<>();
		if (source == null) {
			return cleaned;
		}
		for (String entry : source) {
			if (entry != null) {
				String trimmed = entry.trim();
				if (!trimmed.isEmpty()) {
					cleaned.add(trimmed);
				}
			}
		}
		return cleaned;
	}
}
