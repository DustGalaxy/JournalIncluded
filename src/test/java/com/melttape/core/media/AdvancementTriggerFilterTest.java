package com.melttape.core.media;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.media.AdvancementTriggerFilter.AdvancementInfo;
import com.melttape.core.media.AdvancementTriggerFilter.AdvancementKind;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AdvancementTriggerFilterTest {
	private static final AdvancementInfo RECIPE = new AdvancementInfo(
			"minecraft:recipes/tools/wooden_pickaxe", "minecraft:recipes/root", "Recipes",
			"Wooden Pickaxe", AdvancementKind.TASK, true, false);
	private static final AdvancementInfo MINE_DIAMOND = new AdvancementInfo(
			"minecraft:story/mine_diamond", "minecraft:story/root", "Minecraft",
			"Diamonds!", AdvancementKind.TASK, true, false);
	private static final AdvancementInfo TRIVIAL_TASK = new AdvancementInfo(
			"minecraft:story/mine_stone", "minecraft:story/root", "Minecraft",
			"Stone Age", AdvancementKind.TASK, true, false);
	private static final AdvancementInfo MOD_CHALLENGE = new AdvancementInfo(
			"create:steam_engine_max", "create:root", "Create",
			"Full Steam Ahead", AdvancementKind.CHALLENGE, true, false);
	private static final AdvancementInfo MOD_TASK = new AdvancementInfo(
			"create:water_wheel", "create:root", "Create",
			"Harnessing Water", AdvancementKind.TASK, true, false);

	@Test
	void ignoresRecipesAndAppliesPresetsCorrectly() {
		Set<String> empty = Set.of();

		assertTrue(AdvancementTriggerFilter.isRecipeAdvancement(RECIPE.id()));
		assertFalse(AdvancementTriggerFilter.shouldTrigger(RECIPE, AdvancementTriggerPreset.ALL, empty, empty, empty));

		// KEY_MILESTONES: includes curated vanilla milestones + all GOAL/CHALLENGE (including mods), excludes trivial tasks
		assertTrue(AdvancementTriggerFilter.shouldTrigger(MINE_DIAMOND, AdvancementTriggerPreset.KEY_MILESTONES, empty, empty, empty));
		assertTrue(AdvancementTriggerFilter.shouldTrigger(MOD_CHALLENGE, AdvancementTriggerPreset.KEY_MILESTONES, empty, empty, empty));
		assertFalse(AdvancementTriggerFilter.shouldTrigger(TRIVIAL_TASK, AdvancementTriggerPreset.KEY_MILESTONES, empty, empty, empty));
		assertFalse(AdvancementTriggerFilter.shouldTrigger(MOD_TASK, AdvancementTriggerPreset.KEY_MILESTONES, empty, empty, empty));

		// GOALS_AND_CHALLENGES: only GOAL & CHALLENGE
		assertFalse(AdvancementTriggerFilter.shouldTrigger(MINE_DIAMOND, AdvancementTriggerPreset.GOALS_AND_CHALLENGES, empty, empty, empty));
		assertTrue(AdvancementTriggerFilter.shouldTrigger(MOD_CHALLENGE, AdvancementTriggerPreset.GOALS_AND_CHALLENGES, empty, empty, empty));

		// ALL: all visible non-recipe advancements, vanilla and modded
		assertTrue(AdvancementTriggerFilter.shouldTrigger(TRIVIAL_TASK, AdvancementTriggerPreset.ALL, empty, empty, empty));
		assertTrue(AdvancementTriggerFilter.shouldTrigger(MOD_TASK, AdvancementTriggerPreset.ALL, empty, empty, empty));

		// CUSTOM: disabled unless explicitly included
		assertFalse(AdvancementTriggerFilter.shouldTrigger(MOD_CHALLENGE, AdvancementTriggerPreset.CUSTOM, empty, empty, empty));
		assertTrue(AdvancementTriggerFilter.shouldTrigger(
				MOD_CHALLENGE, AdvancementTriggerPreset.CUSTOM, empty, Set.of(MOD_CHALLENGE.id()), empty));
	}

	@Test
	void supportsGroupAndIndividualToggles() {
		Set<String> disabledGroups = new LinkedHashSet<>();
		Set<String> included = new LinkedHashSet<>();
		Set<String> excluded = new LinkedHashSet<>();
		List<AdvancementInfo> createGroup = List.of(MOD_CHALLENGE, MOD_TASK);

		// Toggle individual modded task ON under KEY_MILESTONES
		AdvancementTriggerFilter.toggleAdvancement(
				MOD_TASK, AdvancementTriggerPreset.KEY_MILESTONES, disabledGroups, included, excluded);
		assertTrue(AdvancementTriggerFilter.shouldTrigger(
				MOD_TASK, AdvancementTriggerPreset.KEY_MILESTONES, disabledGroups, included, excluded));

		// Toggle entire Create group OFF
		AdvancementTriggerFilter.toggleGroup(
				"create:root", createGroup, AdvancementTriggerPreset.KEY_MILESTONES, disabledGroups, included, excluded);
		assertFalse(AdvancementTriggerFilter.shouldTrigger(
				MOD_CHALLENGE, AdvancementTriggerPreset.KEY_MILESTONES, disabledGroups, included, excluded));
		assertFalse(AdvancementTriggerFilter.shouldTrigger(
				MOD_TASK, AdvancementTriggerPreset.KEY_MILESTONES, disabledGroups, included, excluded));

		// Toggle Create group back ON
		AdvancementTriggerFilter.toggleGroup(
				"create:root", createGroup, AdvancementTriggerPreset.KEY_MILESTONES, disabledGroups, included, excluded);
		assertTrue(AdvancementTriggerFilter.shouldTrigger(
				MOD_CHALLENGE, AdvancementTriggerPreset.KEY_MILESTONES, disabledGroups, included, excluded));
	}
}
