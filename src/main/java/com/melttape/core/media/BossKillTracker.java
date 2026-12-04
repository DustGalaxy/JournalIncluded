package com.melttape.core.media;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Pure-Java tracker for client bossbars (Ender Dragon, Wither, Raids, modded bosses).
 * Distinguishes actual boss defeats (progress dropping to ~0) from simply walking out of range.
 */
public final class BossKillTracker {
	public static final float DEFEAT_PROGRESS_THRESHOLD = 0.05f;

	private static final class TrackedBoss {
		String name;
		float minProgress;
		boolean hadPositiveProgress;
		boolean defeatedReported;

		TrackedBoss(String name, float initialProgress) {
			this.name = normalizeName(name);
			this.minProgress = clampProgress(initialProgress);
			this.hadPositiveProgress = initialProgress > 0.0f;
			this.defeatedReported = false;
		}
	}

	private final Map<UUID, TrackedBoss> active = new HashMap<>();

	public void onAdd(UUID id, String name, float progress) {
		if (id == null) {
			return;
		}
		this.active.put(id, new TrackedBoss(name, progress));
	}

	public Optional<String> onUpdateProgress(UUID id, float progress) {
		if (id == null) {
			return Optional.empty();
		}
		TrackedBoss boss = this.active.get(id);
		if (boss == null) {
			return Optional.empty();
		}
		float clamped = clampProgress(progress);
		if (clamped > 0.0f) {
			boss.hadPositiveProgress = true;
		}
		if (clamped < boss.minProgress) {
			boss.minProgress = clamped;
		}
		if (clamped <= 0.0f && boss.hadPositiveProgress && !boss.defeatedReported) {
			boss.defeatedReported = true;
			return Optional.of(boss.name);
		}
		return Optional.empty();
	}

	public void onUpdateName(UUID id, String name) {
		if (id == null) {
			return;
		}
		TrackedBoss boss = this.active.get(id);
		if (boss != null && name != null && !name.isBlank()) {
			boss.name = normalizeName(name);
		}
	}

	public Optional<String> onRemove(UUID id) {
		if (id == null) {
			return Optional.empty();
		}
		TrackedBoss boss = this.active.remove(id);
		if (boss == null || boss.defeatedReported) {
			return Optional.empty();
		}
		if (boss.hadPositiveProgress && boss.minProgress <= DEFEAT_PROGRESS_THRESHOLD) {
			boss.defeatedReported = true;
			return Optional.of(boss.name);
		}
		return Optional.empty();
	}

	public void reset() {
		this.active.clear();
	}

	public int activeCount() {
		return this.active.size();
	}

	private static String normalizeName(String raw) {
		if (raw == null || raw.isBlank()) {
			return "Boss";
		}
		return raw.trim();
	}

	private static float clampProgress(float value) {
		if (Float.isNaN(value) || Float.isInfinite(value)) {
			return 0.0f;
		}
		return Math.max(0.0f, Math.min(1.0f, value));
	}
}
