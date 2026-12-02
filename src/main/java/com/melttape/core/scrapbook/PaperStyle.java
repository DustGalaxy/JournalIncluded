package com.melttape.core.scrapbook;

import java.util.Locale;

/**
 * Independent page paper styles and textures, decoupled from UI chrome themes.
 */
public enum PaperStyle {
	PARCHMENT(
		"parchment", "melt_tape.paper.parchment", true, Pattern.DOTS,
		0xFFFBF3E0, 0xFFD8CCB0, 0xFF2A241E, 0xFF6F6456, 0xFFEFE7D4, 0xFFE2D7BE, 0xFFFFFFFF, 0xFFF7ECCB, 0xFFE6C999
	),
	DOTTED(
		"dotted", "melt_tape.paper.dotted", true, Pattern.DOTS,
		0xFFF7F5EF, 0xFFCBD5E1, 0xFF1E293B, 0xFF64748B, 0xFFECEAE2, 0xFFDFDDD4, 0xFFFFFFFF, 0xFFFEF3C7, 0xFFE7C697
	),
	GRID(
		"grid", "melt_tape.paper.grid", true, Pattern.GRID,
		0xFFF8F6EE, 0xFFCBD5E1, 0xFF1E293B, 0xFF64748B, 0xFFEAE8DF, 0xFFDDDAD0, 0xFFFFFFFF, 0xFFFEF3C7, 0xFFE7C697
	),
	RULED(
		"ruled", "melt_tape.paper.ruled", true, Pattern.RULED,
		0xFFFCF7EA, 0xFFD6CBB4, 0xFF292524, 0xFF78716C, 0xFFEFE9D8, 0xFFE3DBC6, 0xFFFFFFFF, 0xFFFDE68A, 0xFFE2C08D
	),
	KRAFT(
		"kraft", "melt_tape.paper.kraft", true, Pattern.DOTS,
		0xFFDFC79E, 0xFFB09265, 0xFF2C1E12, 0xFF5C4530, 0xFFD1B688, 0xFFC2A472, 0xFFF7ECD8, 0xFFF4E2BE, 0xFFCFA874
	),
	NIGHT(
		"night", "melt_tape.paper.night", false, Pattern.DOTS,
		0xFF1D2230, 0xFF36415C, 0xFFE5ECF6, 0xFF95A4BE, 0xFF252D40, 0xFF1B2130, 0xFF141824, 0xFF332B1E, 0xFF4A3623
	);

	public enum Pattern {
		DOTS,
		GRID,
		RULED,
		PLAIN
	}

	private final String id;
	private final String translationKey;
	private final boolean light;
	private final Pattern pattern;
	private final int paperBg;
	private final int borderColor;
	private final int textPrimary;
	private final int textMuted;
	private final int edge1;
	private final int edge2;
	private final int cardBg;
	private final int pipBookBg;
	private final int pipSignBg;

	PaperStyle(
		String id, String translationKey, boolean light, Pattern pattern,
		int paperBg, int borderColor, int textPrimary, int textMuted,
		int edge1, int edge2, int cardBg, int pipBookBg, int pipSignBg
	) {
		this.id = id;
		this.translationKey = translationKey;
		this.light = light;
		this.pattern = pattern;
		this.paperBg = paperBg;
		this.borderColor = borderColor;
		this.textPrimary = textPrimary;
		this.textMuted = textMuted;
		this.edge1 = edge1;
		this.edge2 = edge2;
		this.cardBg = cardBg;
		this.pipBookBg = pipBookBg;
		this.pipSignBg = pipSignBg;
	}

	public String id() { return this.id; }
	public String translationKey() { return this.translationKey; }
	public boolean isLight() { return this.light; }
	public Pattern pattern() { return this.pattern; }
	public int paperBg() { return this.paperBg; }
	public int borderColor() { return this.borderColor; }
	public int textPrimary() { return this.textPrimary; }
	public int textMuted() { return this.textMuted; }
	public int edge1() { return this.edge1; }
	public int edge2() { return this.edge2; }
	public int cardBg() { return this.cardBg; }
	public int pipBookBg() { return this.pipBookBg; }
	public int pipSignBg() { return this.pipSignBg; }

	public PaperStyle next() {
		PaperStyle[] values = values();
		return values[(ordinal() + 1) % values.length];
	}

	public static PaperStyle fromId(String id) {
		if (id == null || id.isBlank()) {
			return PARCHMENT;
		}
		String normalized = id.trim().toLowerCase(Locale.ROOT);
		for (PaperStyle style : values()) {
			if (style.id.equals(normalized)) {
				return style;
			}
		}
		return PARCHMENT;
	}
}
