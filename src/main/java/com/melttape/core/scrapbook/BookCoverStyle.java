package com.melttape.core.scrapbook;

import java.util.Locale;

/**
 * Physical hardcover binding styles, completely decoupled from the mod's UI chrome theme.
 */
public enum BookCoverStyle {
	LEATHER("leather", "melt_tape.cover.leather", 0xFF593224, 0xFFC69C53),
	LINEN("linen", "melt_tape.cover.linen", 0xFF4E5D6C, 0xFFCBD5E1),
	GRIMOIRE("grimoire", "melt_tape.cover.grimoire", 0xFF211D2B, 0xFF9CA3AF),
	EMERALD("emerald", "melt_tape.cover.emerald", 0xFF1B3B31, 0xFFD4AF37),
	AMETHYST("amethyst", "melt_tape.cover.amethyst", 0xFF351E4A, 0xFFC084FC);

	private final String id;
	private final String translationKey;
	private final int coverBg;
	private final int trimColor;

	BookCoverStyle(String id, String translationKey, int coverBg, int trimColor) {
		this.id = id;
		this.translationKey = translationKey;
		this.coverBg = coverBg;
		this.trimColor = trimColor;
	}

	public String id() { return this.id; }
	public String translationKey() { return this.translationKey; }
	public int coverBg() { return this.coverBg; }
	public int trimColor() { return this.trimColor; }

	public BookCoverStyle next() {
		BookCoverStyle[] values = values();
		return values[(ordinal() + 1) % values.length];
	}

	public static BookCoverStyle fromId(String id) {
		if (id == null || id.isBlank()) {
			return LEATHER;
		}
		String normalized = id.trim().toLowerCase(Locale.ROOT);
		for (BookCoverStyle style : values()) {
			if (style.id.equals(normalized)) {
				return style;
			}
		}
		return LEATHER;
	}
}
