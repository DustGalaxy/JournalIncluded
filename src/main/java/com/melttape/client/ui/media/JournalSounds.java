package com.melttape.client.ui.media;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Plays lightweight tactile book, paper, and UI sounds through Minecraft's sound manager.
 */
public final class JournalSounds {
	private JournalSounds() {
	}

	public static void playPageTurn() {
		playUi(SoundEvents.BOOK_PAGE_TURN, 1.0f, 0.75f);
	}

	public static void playBookClose() {
		playUi(SoundEvents.BOOK_PUT, 0.95f, 0.65f);
	}

	public static void playPlaceWidget() {
		playUi(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1.05f, 0.60f);
	}

	public static void playClick() {
		playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.45f);
	}

	public static void playShutter() {
		playUi(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1.35f, 0.55f);
	}

	public static void playAutoMoment() {
		playUi(SoundEvents.BOOK_PAGE_TURN, 1.25f, 0.55f);
	}

	public static void playStamp() {
		playUi(SoundEvents.BOOK_PUT, 1.32f, 0.60f);
	}

	public static void playTape() {
		playUi(SoundEvents.BOOK_PAGE_TURN, 1.38f, 0.50f);
	}

	public static void playDelete() {
		playUi(SoundEvents.UI_BUTTON_CLICK.value(), 0.72f, 0.42f);
	}

	public static void playDuplicate() {
		playUi(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1.22f, 0.52f);
	}

	private static void playUi(SoundEvent event, float pitch, float volume) {
		if (event == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && mc.getSoundManager() != null) {
			mc.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
		}
	}
}
