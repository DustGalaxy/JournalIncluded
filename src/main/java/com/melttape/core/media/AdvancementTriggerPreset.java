package com.melttape.core.media;

/**
 * Built-in presets controlling which completed advancements automatically trigger a clip.
 */
public enum AdvancementTriggerPreset {
	KEY_MILESTONES("melt_tape.advancement.preset.key_milestones"),
	GOALS_AND_CHALLENGES("melt_tape.advancement.preset.goals_challenges"),
	ALL("melt_tape.advancement.preset.all"),
	CUSTOM("melt_tape.advancement.preset.custom");

	private final String translationKey;

	AdvancementTriggerPreset(String translationKey) {
		this.translationKey = translationKey;
	}

	public String translationKey() {
		return this.translationKey;
	}

	public AdvancementTriggerPreset next() {
		AdvancementTriggerPreset[] values = values();
		return values[(ordinal() + 1) % values.length];
	}
}
