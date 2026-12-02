package com.melttape.core.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class AutoMomentDetectorTest {
	@Test
	void detectsClutchSurvivalAndDimensionTravelWithCooldown() {
		AutoMomentDetector detector = new AutoMomentDetector();

		// Initial baseline tick in overworld at full health
		assertTrue(detector.evaluateTick(1_000L, 20.0f, true, "minecraft:overworld", true, 60).isEmpty());

		// Drop to critical HP (<= 4.0) then recover within 20s -> triggers CLUTCH_SURVIVAL
		assertTrue(detector.evaluateTick(2_000L, 2.0f, true, "minecraft:overworld", true, 60).isEmpty());
		Optional<AutoMomentDetector.MomentReason> clutch =
				detector.evaluateTick(6_000L, 12.0f, true, "minecraft:overworld", true, 60);
		assertEquals(Optional.of(AutoMomentDetector.MomentReason.CLUTCH_SURVIVAL), clutch);

		// Dimension change within cooldown (60s) is suppressed
		assertTrue(detector.evaluateTick(10_000L, 20.0f, true, "minecraft:the_nether", true, 60).isEmpty());

		// After cooldown elapses, dimension change triggers
		Optional<AutoMomentDetector.MomentReason> dimTravel =
				detector.evaluateTick(70_000L, 20.0f, true, "minecraft:the_end", true, 60);
		assertEquals(Optional.of(AutoMomentDetector.MomentReason.DIMENSION_TRAVEL), dimTravel);
	}

	@Test
	void respectsDisabledFlagAndDeathReset() {
		AutoMomentDetector detector = new AutoMomentDetector();
		assertTrue(detector.evaluateTick(1_000L, 2.0f, true, "minecraft:overworld", false, 30).isEmpty());
		assertTrue(detector.evaluateTick(2_000L, 18.0f, true, "minecraft:overworld", false, 30).isEmpty());

		// Death resets low-HP state so respawn does not false-trigger clutch
		assertTrue(detector.evaluateTick(3_000L, 2.0f, true, "minecraft:overworld", true, 30).isEmpty());
		assertTrue(detector.evaluateTick(4_000L, 0.0f, false, "minecraft:overworld", true, 30).isEmpty());
		assertTrue(detector.evaluateTick(5_000L, 20.0f, true, "minecraft:overworld", true, 30).isEmpty());
	}
}
