package com.melttape.core.scrapbook;

/**
 * Lightweight, allocation-free spring-damped physicality helper for tactile UI dragging:
 * computes smooth pickup lift, velocity-driven tilt angle, and landing/open easing.
 */
public final class DragPhysicsSpring {
	private final float maxTiltDeg;
	private final float velocityToTilt;
	private final float liftSpeed;
	private final float tiltDamping;

	private float tiltDeg = 0.0f;
	private float liftProgress = 0.0f;
	private double lastX = Double.NaN;
	private double smoothedVx = 0.0;

	public DragPhysicsSpring(float maxTiltDeg, float velocityToTilt, float liftSpeed, float tiltDamping) {
		this.maxTiltDeg = Math.max(0.0f, maxTiltDeg);
		this.velocityToTilt = velocityToTilt;
		this.liftSpeed = Math.max(1.0f, liftSpeed);
		this.tiltDamping = Math.max(1.0f, tiltDamping);
	}

	public static DragPhysicsSpring forBook() {
		return new DragPhysicsSpring(2.8f, 0.011f, 11.0f, 12.0f);
	}

	public static DragPhysicsSpring forFloatingWindow() {
		return new DragPhysicsSpring(2.0f, 0.0085f, 12.0f, 14.0f);
	}

	public static DragPhysicsSpring forPhotoCard() {
		return new DragPhysicsSpring(8.5f, 0.022f, 14.0f, 12.0f);
	}

	/**
	 * Advances the spring simulation by {@code dtSec} seconds.
	 *
	 * @param dtSec     frame delta in seconds (clamped internally to [0, 0.05])
	 * @param dragging  whether the object is currently held by the cursor
	 * @param currentX  current horizontal anchor coordinate (pixels)
	 */
	public void update(double dtSec, boolean dragging, double currentX) {
		double dt = Math.max(0.0, Math.min(0.05, dtSec));
		if (dt <= 0.0) {
			return;
		}

		float targetLift = dragging ? 1.0f : 0.0f;
		float liftAlpha = 1.0f - (float) Math.exp(-this.liftSpeed * dt);
		this.liftProgress += (targetLift - this.liftProgress) * liftAlpha;
		if (Math.abs(this.liftProgress - targetLift) < 0.002f) {
			this.liftProgress = targetLift;
		}

		float targetTilt = 0.0f;
		if (dragging && Double.isFinite(currentX)) {
			if (Double.isFinite(this.lastX)) {
				double instantVx = (currentX - this.lastX) / Math.max(0.004, dt);
				double velAlpha = 1.0 - Math.exp(-18.0 * dt);
				this.smoothedVx += (instantVx - this.smoothedVx) * velAlpha;
			}
			this.lastX = currentX;
			targetTilt = clampTilt((float) (this.smoothedVx * this.velocityToTilt));
		} else {
			this.lastX = Double.NaN;
			this.smoothedVx = 0.0;
		}

		float tiltAlpha = 1.0f - (float) Math.exp(-this.tiltDamping * dt);
		this.tiltDeg += (targetTilt - this.tiltDeg) * tiltAlpha;
		if (!dragging && Math.abs(this.tiltDeg) < 0.03f) {
			this.tiltDeg = 0.0f;
		}
	}

	public void reset() {
		this.tiltDeg = 0.0f;
		this.liftProgress = 0.0f;
		this.lastX = Double.NaN;
		this.smoothedVx = 0.0;
	}

	public float tiltDeg() {
		return this.tiltDeg;
	}

	public float liftProgress() {
		return this.liftProgress;
	}

	public boolean isResting() {
		return this.liftProgress == 0.0f && this.tiltDeg == 0.0f;
	}

	public static float easeOutCubic(float t) {
		float clamped = Math.max(0.0f, Math.min(1.0f, t));
		float inv = 1.0f - clamped;
		return 1.0f - inv * inv * inv;
	}

	private float clampTilt(float raw) {
		if (!Float.isFinite(raw)) {
			return 0.0f;
		}
		return Math.max(-this.maxTiltDeg, Math.min(this.maxTiltDeg, raw));
	}
}
