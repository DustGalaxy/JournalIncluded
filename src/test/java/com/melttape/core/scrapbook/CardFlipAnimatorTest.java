package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class CardFlipAnimatorTest {
	@Test
	void animatesFlipMidpointAndHorizontalScale() {
		CardFlipAnimator animator = new CardFlipAnimator();
		assertFalse(animator.isTargetFlipped("w1"));
		assertFalse(animator.isShowingBack("w1"));
		assertEquals(1.0f, animator.horizontalScale("w1"), 0.001f);

		animator.toggle("w1");
		assertTrue(animator.isTargetFlipped("w1"));
		assertTrue(animator.isAnimating());

		// Advance partway (~0.09s -> progress ~0.5)
		animator.update(0.09);
		assertTrue(animator.horizontalScale("w1") < 0.3f);

		// Finish flip
		animator.update(0.25);
		assertTrue(animator.isShowingBack("w1"));
		assertFalse(animator.isAnimating());
		assertEquals(1.0f, animator.horizontalScale("w1"), 0.001f);

		// Flip back to front and settle
		animator.toggle("w1");
		assertFalse(animator.isTargetFlipped("w1"));
		for (int i = 0; i < 6; i++) {
			animator.update(0.05);
		}
		assertFalse(animator.isShowingBack("w1"));
		assertFalse(animator.isAnimating());
		assertEquals(1.0f, animator.horizontalScale("w1"), 0.001f);
	}
}
