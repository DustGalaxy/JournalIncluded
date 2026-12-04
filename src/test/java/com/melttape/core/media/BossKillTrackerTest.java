package com.melttape.core.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BossKillTrackerTest {
	@Test
	void triggersOnZeroProgressWithoutDoubleFiringOnRemove() {
		BossKillTracker tracker = new BossKillTracker();
		UUID dragonId = UUID.randomUUID();

		tracker.onAdd(dragonId, "Ender Dragon", 1.0f);
		assertTrue(tracker.onUpdateProgress(dragonId, 0.45f).isEmpty());

		Optional<String> kill = tracker.onUpdateProgress(dragonId, 0.0f);
		assertEquals(Optional.of("Ender Dragon"), kill);

		// Subsequent remove after already reporting defeat should not fire again
		assertTrue(tracker.onRemove(dragonId).isEmpty());
		assertEquals(0, tracker.activeCount());
	}

	@Test
	void triggersOnRemoveWhenBossBarDisappearsAtNearZeroHealth() {
		BossKillTracker tracker = new BossKillTracker();
		UUID moddedBossId = UUID.randomUUID();

		tracker.onAdd(moddedBossId, "Twilight Lich", 1.0f);
		assertTrue(tracker.onUpdateProgress(moddedBossId, 0.03f).isEmpty());
		assertEquals(Optional.of("Twilight Lich"), tracker.onRemove(moddedBossId));
	}

	@Test
	void ignoresWalkingAwayFromHealthyBossOrDecorativeZeroBar() {
		BossKillTracker tracker = new BossKillTracker();
		UUID witherId = UUID.randomUUID();
		UUID decorativeId = UUID.randomUUID();

		tracker.onAdd(witherId, "Wither", 1.0f);
		assertTrue(tracker.onUpdateProgress(witherId, 0.65f).isEmpty());
		assertTrue(tracker.onRemove(witherId).isEmpty());

		// Decorative bar that never had positive health
		tracker.onAdd(decorativeId, "Server Event", 0.0f);
		assertTrue(tracker.onUpdateProgress(decorativeId, 0.0f).isEmpty());
		assertTrue(tracker.onRemove(decorativeId).isEmpty());
	}

	@Test
	void updatesNameAndResetsCleanly() {
		BossKillTracker tracker = new BossKillTracker();
		UUID raidId = UUID.randomUUID();

		tracker.onAdd(raidId, "Raid", 0.8f);
		tracker.onUpdateName(raidId, "Raid - Victory");
		assertEquals(Optional.of("Raid - Victory"), tracker.onUpdateProgress(raidId, 0.0f));

		tracker.onAdd(UUID.randomUUID(), "Wither", 1.0f);
		tracker.reset();
		assertEquals(0, tracker.activeCount());
	}
}
