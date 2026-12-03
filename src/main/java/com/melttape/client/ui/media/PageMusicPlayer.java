package com.melttape.client.ui.media;

import java.util.Map;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Plays and stops page-level Minecraft music tracks through {@link SoundManager}.
 */
public final class PageMusicPlayer implements AutoCloseable {
	private static final Map<String, Holder<SoundEvent>> TRACK_EVENTS = Map.of(
			"C418 — Sweden", SoundEvents.MUSIC_GAME,
			"Lena Raine — Otherside", SoundEvents.MUSIC_DISC_OTHERSIDE,
			"Lena Raine — Pigstep", SoundEvents.MUSIC_DISC_PIGSTEP,
			"C418 — Aria Math", SoundEvents.MUSIC_CREATIVE);

	private SoundInstance activeSound;
	private String activeTrackId = "";

	public boolean isPlaying() {
		if (this.activeSound == null) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getSoundManager() == null) {
			return false;
		}
		if (!mc.getSoundManager().isActive(this.activeSound)) {
			this.activeSound = null;
			this.activeTrackId = "";
			return false;
		}
		return true;
	}

	public String activeTrackId() {
		return isPlaying() ? this.activeTrackId : "";
	}

	public void playTrack(String trackId) {
		stop();
		if (trackId == null || trackId.isBlank()) {
			return;
		}
		Holder<SoundEvent> holder = TRACK_EVENTS.get(trackId.trim());
		if (holder == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getSoundManager() == null) {
			return;
		}
		mc.getMusicManager().stopPlaying();
		mc.getSoundManager().stop(null, SoundSource.MUSIC);
		this.activeSound = SimpleSoundInstance.forMusic(holder.value());
		this.activeTrackId = trackId.trim();
		mc.getSoundManager().play(this.activeSound);
	}

	public void tick() {
		if (isPlaying()) {
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.getMusicManager() != null) {
				mc.getMusicManager().stopPlaying();
			}
		}
	}

	public void toggleTrack(String trackId) {
		if (isPlaying() && Objects.equals(this.activeTrackId, trackId == null ? "" : trackId.trim())) {
			stop();
		} else {
			playTrack(trackId);
		}
	}

	public void stop() {
		if (this.activeSound != null) {
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.getSoundManager() != null) {
				mc.getSoundManager().stop(this.activeSound);
			}
			this.activeSound = null;
		}
		this.activeTrackId = "";
	}

	@Override
	public void close() {
		stop();
	}
}
