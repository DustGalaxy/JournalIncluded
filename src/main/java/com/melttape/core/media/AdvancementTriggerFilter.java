package com.melttape.core.media;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure-Java filter determining whether a completed advancement (vanilla or modded) should
 * automatically trigger a Melt Tape clip based on preset, group toggles, and per-advancement overrides.
 */
public final class AdvancementTriggerFilter {
	public enum AdvancementKind {
		TASK,
		GOAL,
		CHALLENGE
	}

	public record AdvancementInfo(
			String id,
			String groupId,
			String groupTitle,
			String title,
			AdvancementKind kind,
			boolean hasDisplay,
			boolean hidden) {
		public AdvancementInfo {
			id = id == null ? "" : id.trim();
			groupId = groupId == null ? "" : groupId.trim();
			groupTitle = groupTitle == null || groupTitle.isBlank() ? formatFallbackGroupTitle(groupId) : groupTitle.trim();
			title = title == null || title.isBlank() ? id : title.trim();
			kind = kind != null ? kind : AdvancementKind.TASK;
		}
	}

	/**
	 * Iconic vanilla TASK advancements included in {@link AdvancementTriggerPreset#KEY_MILESTONES}
	 * alongside all GOAL and CHALLENGE advancements from both vanilla and installed mods.
	 */
	public static final Set<String> KEY_MILESTONE_IDS = Set.of(
			"minecraft:story/mine_diamond",
			"minecraft:story/enter_the_nether",
			"minecraft:story/enter_the_end",
			"minecraft:story/enchant_item",
			"minecraft:story/cure_zombie_villager",
			"minecraft:nether/find_fortress",
			"minecraft:nether/find_bastion",
			"minecraft:nether/obtain_ancient_debris",
			"minecraft:nether/summon_wither",
			"minecraft:end/kill_dragon",
			"minecraft:end/find_end_city",
			"minecraft:end/elytra",
			"minecraft:adventure/hero_of_the_village",
			"minecraft:adventure/totem_of_undying",
			"minecraft:adventure/minecraft_trials_edition",
			"minecraft:adventure/crafters_crafting_crafters"
	);

	private AdvancementTriggerFilter() {
	}

	public static boolean isRecipeAdvancement(String advancementId) {
		if (advancementId == null || advancementId.isBlank()) {
			return true;
		}
		String normalized = advancementId.trim().toLowerCase(Locale.ROOT);
		int colon = normalized.indexOf(':');
		String path = colon >= 0 ? normalized.substring(colon + 1) : normalized;
		return path.startsWith("recipes/");
	}

	public static boolean matchesPreset(AdvancementInfo info, AdvancementTriggerPreset preset) {
		if (info == null || !info.hasDisplay() || isRecipeAdvancement(info.id())) {
			return false;
		}
		AdvancementTriggerPreset effective = preset != null ? preset : AdvancementTriggerPreset.KEY_MILESTONES;
		return switch (effective) {
			case ALL -> true;
			case GOALS_AND_CHALLENGES ->
					info.kind() == AdvancementKind.GOAL || info.kind() == AdvancementKind.CHALLENGE;
			case KEY_MILESTONES ->
					info.kind() == AdvancementKind.GOAL
							|| info.kind() == AdvancementKind.CHALLENGE
							|| KEY_MILESTONE_IDS.contains(info.id());
			case CUSTOM -> false;
		};
	}

	public static boolean shouldTrigger(
			AdvancementInfo info,
			AdvancementTriggerPreset preset,
			Set<String> disabledGroups,
			Set<String> includedIds,
			Set<String> excludedIds) {
		if (info == null || !info.hasDisplay() || isRecipeAdvancement(info.id())) {
			return false;
		}
		if (excludedIds != null && excludedIds.contains(info.id())) {
			return false;
		}
		if (includedIds != null && includedIds.contains(info.id())) {
			return true;
		}
		if (disabledGroups != null && !info.groupId().isEmpty() && disabledGroups.contains(info.groupId())) {
			return false;
		}
		return matchesPreset(info, preset);
	}

	/**
	 * Toggles a single advancement relative to the current preset & group state, storing minimal
	 * overrides in {@code includedIds} / {@code excludedIds}.
	 */
	public static void toggleAdvancement(
			AdvancementInfo info,
			AdvancementTriggerPreset preset,
			Set<String> disabledGroups,
			Set<String> includedIds,
			Set<String> excludedIds) {
		if (info == null || info.id().isEmpty()) {
			return;
		}
		boolean currentlyEnabled = shouldTrigger(info, preset, disabledGroups, includedIds, excludedIds);
		boolean groupDisabled = disabledGroups != null && disabledGroups.contains(info.groupId());
		boolean defaultEnabled = !groupDisabled && matchesPreset(info, preset);

		includedIds.remove(info.id());
		excludedIds.remove(info.id());

		boolean target = !currentlyEnabled;
		if (target && !defaultEnabled) {
			includedIds.add(info.id());
		} else if (!target && defaultEnabled) {
			excludedIds.add(info.id());
		}
	}

	/**
	 * Toggles an entire advancement group/tab on or off, clearing per-item overrides within that group.
	 */
	public static void toggleGroup(
			String groupId,
			List<AdvancementInfo> groupEntries,
			AdvancementTriggerPreset preset,
			Set<String> disabledGroups,
			Set<String> includedIds,
			Set<String> excludedIds) {
		if (groupId == null || groupId.isBlank()) {
			return;
		}
		boolean anyEnabled = false;
		if (groupEntries != null) {
			for (AdvancementInfo info : groupEntries) {
				if (shouldTrigger(info, preset, disabledGroups, includedIds, excludedIds)) {
					anyEnabled = true;
					break;
				}
			}
		}

		if (groupEntries != null) {
			for (AdvancementInfo info : groupEntries) {
				includedIds.remove(info.id());
				excludedIds.remove(info.id());
			}
		}

		if (anyEnabled) {
			disabledGroups.add(groupId);
		} else {
			disabledGroups.remove(groupId);
			if (preset == AdvancementTriggerPreset.CUSTOM && groupEntries != null) {
				for (AdvancementInfo info : groupEntries) {
					includedIds.add(info.id());
				}
			}
		}
	}

	public static String formatFallbackGroupTitle(String groupId) {
		if (groupId == null || groupId.isBlank()) {
			return "General";
		}
		String cleaned = groupId.trim();
		int colon = cleaned.indexOf(':');
		String ns = colon >= 0 ? cleaned.substring(0, colon) : "minecraft";
		String path = colon >= 0 ? cleaned.substring(colon + 1) : cleaned;
		int slash = path.indexOf('/');
		String section = slash >= 0 ? path.substring(0, slash) : path;
		String base = section.isBlank() ? ns : section;
		String label = capitalizeWords(base.replace('_', ' '));
		if (!"minecraft".equalsIgnoreCase(ns) && !ns.equalsIgnoreCase(section)) {
			return capitalizeWords(ns.replace('_', ' ')) + " · " + label;
		}
		return label;
	}

	private static String capitalizeWords(String input) {
		String[] parts = input.trim().split("\\s+");
		StringBuilder sb = new StringBuilder();
		for (String part : parts) {
			if (part.isEmpty()) {
				continue;
			}
			if (!sb.isEmpty()) {
				sb.append(' ');
			}
			sb.append(Character.toUpperCase(part.charAt(0)));
			if (part.length() > 1) {
				sb.append(part.substring(1));
			}
		}
		return sb.isEmpty() ? "General" : sb.toString();
	}
}
