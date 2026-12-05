package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class DragPhysicsSpringTest {

	@Test
	void tiltsWithDragVelocityAndSettlesToZeroOnRelease() {
		DragPhysicsSpring spring = DragPhysicsSpring.forBook();
		assertTrue(spring.isResting());

		double x = 100.0;
		for (int i = 0; i < 12; i++) {
			x += 12.0;
			spring.update(0.016, true, x);
		}
		assertTrue(spring.liftProgress() > 0.5f, "Lift should engage while dragging");
		assertTrue(spring.tiltDeg() > 0.2f && spring.tiltDeg() <= 2.8f,
				"Rightward drag should produce clamped positive tilt");

		for (int i = 0; i < 60; i++) {
			spring.update(0.016, false, x);
		}
		assertEquals(0.0f, spring.tiltDeg(), 0.001f);
		assertEquals(0.0f, spring.liftProgress(), 0.001f);
		assertTrue(spring.isResting());
	}

	@Test
	void clampsExtremeVelocityToMaxTilt() {
		DragPhysicsSpring card = DragPhysicsSpring.forPhotoCard();
		card.update(0.016, true, 0.0);
		for (int i = 0; i < 10; i++) {
			card.update(0.016, true, (i + 1) * 200.0);
		}
		assertTrue(card.tiltDeg() <= 8.5f && card.tiltDeg() >= -8.5f);
	}

	@Test
	void easeOutCubicBounds() {
		assertEquals(0.0f, DragPhysicsSpring.easeOutCubic(-0.5f), 0.0001f);
		assertEquals(1.0f, DragPhysicsSpring.easeOutCubic(1.5f), 0.0001f);
		assertTrue(DragPhysicsSpring.easeOutCubic(0.5f) > 0.5f);
	}
}
