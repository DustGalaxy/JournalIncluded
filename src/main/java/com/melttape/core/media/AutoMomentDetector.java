package com.melttape.core.media;

import java.util.Objects;
import java.util.Optional;

/**
 * Pure-Java detector for noteworthy survival moments (death, clutch low-HP recovery,
 * dimension travel, advancements, and boss kills) with configurable per-trigger toggles
 * and cooldowns to prevent clip spam.
 */
public final class AutoMomentDetector {
	public static final float LOW_HP_THRESHOLD = 4.0f;
	public static final float RECOVERED_HP_THRESHOLD = 10.0f;
	public static final long CLUTCH_WINDOW_MS = 20_000L;

	public enum MomentReason {
		DEATH("melt_tape.moment.death"),
		CLUTCH_SURVIVAL("melt_tape.moment.clutch"),
		DIMENSION_TRAVEL("melt_tape.moment.dimension"),
		ADVANCEMENT("melt_tape.moment.advancement"),
		BOSS_KILL("melt_tape.moment.boss");

		private final String translationKey;

		MomentReason(String translationKey) {
			this.translationKey = translationKey;
		}

		public String translationKey() {
			return this.translationKey;
		}
	}

	private long lastTriggerMs = Long.MIN_VALUE;
	private long lowHpStartedMs = Long.MIN_VALUE;
	private boolean wasLowHp = false;
	private boolean wasAlive = false;
	private String lastDimension = null;

	public Optional<MomentReason> evaluateTick(
			long nowMs,
			float health,
			boolean alive,
			String dimension,
			boolean enabled,
			int cooldownSeconds) {
		return evaluateTick(nowMs, health, alive, dimension, enabled, cooldownSeconds, true, true, true);
	}

	public Optional<MomentReason> evaluateTick(
			long nowMs,
			float health,
			boolean alive,
			String dimension,
			boolean enabled,
			int cooldownSeconds,
			boolean deathEnabled,
			boolean clutchEnabled,
			boolean dimensionEnabled) {
		String normalizedDim = dimension == null ? "" : dimension.trim();
		if (!alive) {
			boolean justDied = this.wasAlive;
			this.wasAlive = false;
			this.wasLowHp = false;
			this.lowHpStartedMs = Long.MIN_VALUE;
			this.lastDimension = normalizedDim.isEmpty() ? this.lastDimension : normalizedDim;
			if (justDied && enabled && deathEnabled && isCooldownElapsed(nowMs, cooldownSeconds)) {
				this.lastTriggerMs = nowMs;
				return Optional.of(MomentReason.DEATH);
			}
			return Optional.empty();
		}

		this.wasAlive = true;

		if (!normalizedDim.isEmpty()) {
			if (this.lastDimension == null) {
				this.lastDimension = normalizedDim;
			} else if (!Objects.equals(this.lastDimension, normalizedDim)) {
				this.lastDimension = normalizedDim;
				if (enabled && dimensionEnabled && isCooldownElapsed(nowMs, cooldownSeconds)) {
					this.lastTriggerMs = nowMs;
					return Optional.of(MomentReason.DIMENSION_TRAVEL);
				}
			}
		}

		if (health > 0.0f && health <= LOW_HP_THRESHOLD) {
			if (!this.wasLowHp) {
				this.wasLowHp = true;
				this.lowHpStartedMs = nowMs;
			}
		} else if (this.wasLowHp && health >= RECOVERED_HP_THRESHOLD) {
			boolean withinWindow = (nowMs - this.lowHpStartedMs) <= CLUTCH_WINDOW_MS;
			this.wasLowHp = false;
			this.lowHpStartedMs = Long.MIN_VALUE;
			if (enabled && clutchEnabled && withinWindow && isCooldownElapsed(nowMs, cooldownSeconds)) {
				this.lastTriggerMs = nowMs;
				return Optional.of(MomentReason.CLUTCH_SURVIVAL);
			}
		}

		return Optional.empty();
	}

	public Optional<MomentReason> recordSpecialMoment(
			long nowMs,
			MomentReason reason,
			boolean enabled,
			int cooldownSeconds) {
		Objects.requireNonNull(reason, "reason must not be null");
		if (!enabled || !isCooldownElapsed(nowMs, cooldownSeconds)) {
			return Optional.empty();
		}
		this.lastTriggerMs = nowMs;
		return Optional.of(reason);
	}

	public void reset() {
		this.lastTriggerMs = Long.MIN_VALUE;
		this.lowHpStartedMs = Long.MIN_VALUE;
		this.wasLowHp = false;
		this.wasAlive = false;
		this.lastDimension = null;
	}

	private boolean isCooldownElapsed(long nowMs, int cooldownSeconds) {
		if (this.lastTriggerMs == Long.MIN_VALUE) {
			return true;
		}
		long cooldownMs = Math.max(1L, cooldownSeconds) * 1000L;
		return (nowMs - this.lastTriggerMs) >= cooldownMs;
	}
}
