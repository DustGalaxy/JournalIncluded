package com.melttape.core.scrapbook;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Pure-Java per-widget 3D-like horizontal flip animator for photo and clip cards.
 */
public final class CardFlipAnimator {
	private static final float FLIP_SPEED = 5.5f;

	private static final class FlipState {
		float progress;
		float target;
	}

	private final Map<String, FlipState> states = new HashMap<>();

	public void toggle(String widgetId) {
		if (widgetId == null || widgetId.isBlank()) {
			return;
		}
		FlipState state = this.states.computeIfAbsent(widgetId, ignored -> new FlipState());
		state.target = state.target >= 0.5f ? 0.0f : 1.0f;
	}

	public void setFlipped(String widgetId, boolean flipped) {
		if (widgetId == null || widgetId.isBlank()) {
			return;
		}
		FlipState state = this.states.computeIfAbsent(widgetId, ignored -> new FlipState());
		state.target = flipped ? 1.0f : 0.0f;
	}

	public boolean isTargetFlipped(String widgetId) {
		if (widgetId == null || widgetId.isBlank()) {
			return false;
		}
		FlipState state = this.states.get(widgetId);
		return state != null && state.target >= 0.5f;
	}

	public boolean isShowingBack(String widgetId) {
		if (widgetId == null || widgetId.isBlank()) {
			return false;
		}
		FlipState state = this.states.get(widgetId);
		return state != null && state.progress >= 0.5f;
	}

	public float horizontalScale(String widgetId) {
		if (widgetId == null || widgetId.isBlank()) {
			return 1.0f;
		}
		FlipState state = this.states.get(widgetId);
		if (state == null || state.progress <= 0.0001f || state.progress >= 0.9999f) {
			return 1.0f;
		}
		return Math.max(0.03f, Math.abs((float) Math.cos(state.progress * Math.PI)));
	}

	public boolean isAnimating() {
		for (FlipState state : this.states.values()) {
			if (Math.abs(state.progress - state.target) > 0.0001f) {
				return true;
			}
		}
		return false;
	}

	public void update(double dtSec) {
		if (dtSec <= 0.0 || this.states.isEmpty()) {
			return;
		}
		float step = (float) (Math.min(0.1, dtSec) * FLIP_SPEED);
		Iterator<Map.Entry<String, FlipState>> it = this.states.entrySet().iterator();
		while (it.hasNext()) {
			FlipState state = it.next().getValue();
			if (state.progress < state.target) {
				state.progress = Math.min(state.target, state.progress + step);
			} else if (state.progress > state.target) {
				state.progress = Math.max(state.target, state.progress - step);
			}
			if (state.target == 0.0f && state.progress <= 0.0001f) {
				it.remove();
			}
		}
	}

	public void clear() {
		this.states.clear();
	}
}
