package com.melttape.config;

import java.util.Locale;

/**
 * Unified INCLUDED UI color themes plus Melt Tape physical book binding/paper tokens.
 */
public enum UiTheme {
	DARK_SLATE(
		"dark_slate", false,
		0xF0141821, 0xFF1C2230, 0xFF252D3F, 0xFF28344B, 0xFF10141C, 0xFF171C28,
		0xFF2E374D, 0xFF475573, 0xFF38BDF8, 0xFF4F8EF7, 0xFF223C63, 0xFF2B4D7E,
		0xFF34D399, 0xFFFBBF24, 0xFFF87171, 0xFFE8EEF7, 0xFFB8C4D8, 0xFF8A97AD, 0xFF566277, 0xFF0E131B,
		0xFF2A1F1D, 0xFF6E5239, 0xFF1E2432, 0xFF34415C, 0xFF252E40, 0xFF1D2433
	),
	OBSIDIAN(
		"obsidian", false,
		0xF507080B, 0xFF0E1016, 0xFF161A24, 0xFF1B2230, 0xFF050608, 0xFF0A0C10,
		0xFF202534, 0xFF3B455E, 0xFF60A5FA, 0xFF3B82F6, 0xFF172554, 0xFF1E3A8A,
		0xFF34D399, 0xFFFBBF24, 0xFFF87171, 0xFFF1F5F9, 0xFFCBD5E1, 0xFF8492A6, 0xFF475569, 0xFF060911,
		0xFF191923, 0xFF3B455E, 0xFF12151F, 0xFF262D40, 0xFF1A1F2D, 0xFF141824
	),
	LIGHT_PAPER(
		"light_paper", true,
		0xF2F1F5F9, 0xFFFFFFFF, 0xFFE8EEF5, 0xFFDBEAFE, 0xFFE2E8F0, 0xFFE8EEF5,
		0xFFCBD5E1, 0xFF94A3B8, 0xFF0284C7, 0xFF2563EB, 0xFFBFDBFE, 0xFF93C5FD,
		0xFF059669, 0xFFD97706, 0xFFDC2626, 0xFF0F172A, 0xFF334155, 0xFF64748B, 0xFF94A3B8, 0xFFFFFFFF,
		0xFF5B3427, 0xFFC69C53, 0xFFFAF4E6, 0xFFD9CEB4, 0xFFEFE7D4, 0xFFE2D7BE
	),
	VANILLA_MC(
		"vanilla_mc", false,
		0xF21B1B1F, 0xFF27272C, 0xFF33333A, 0xFF383226, 0xFF141417, 0xFF202025,
		0xFF43434D, 0xFF686875, 0xFFF59E0B, 0xFF10B981, 0xFF4A3718, 0xFF624920,
		0xFF4ADE80, 0xFFFACC15, 0xFFEF4444, 0xFFF5F5F4, 0xFFD6D3D1, 0xFFA8A29E, 0xFF6B6763, 0xFF141210,
		0xFF3D2618, 0xFFA67C42, 0xFF2B2723, 0xFF564E43, 0xFF35302B, 0xFF292521
	),
	CLASSIC_MC(
		"classic_mc", true,
		0xF4C6C6C6, 0xFFD9D9D9, 0xFFE8E8E8, 0xFFFEF3C7, 0xFFA8A8A8, 0xFFB8B8B8,
		0xFF555555, 0xFF2B2B2B, 0xFFB45309, 0xFF047857, 0xFFD1FAE5, 0xFFA7F3D0,
		0xFF15803D, 0xFFB45309, 0xFFB91C1C, 0xFF1E1E1E, 0xFF3A3A3A, 0xFF525252, 0xFF787878, 0xFFFFFFFF,
		0xFF4A3123, 0xFF8C6239, 0xFFF5EBD6, 0xFFC2B295, 0xFFE8DCC2, 0xFFD8C9AA
	),
	FOREST_EMERALD(
		"forest_emerald", false,
		0xF00F1A17, 0xFF162420, 0xFF1E312B, 0xFF213C34, 0xFF0B1311, 0xFF121E1A,
		0xFF28423A, 0xFF3E665A, 0xFF34D399, 0xFF10B981, 0xFF184437, 0xFF205A49,
		0xFF4ADE80, 0xFFFBBF24, 0xFFF87171, 0xFFE6F4EF, 0xFFB3D1C6, 0xFF7FA699, 0xFF4E6B61, 0xFF081410,
		0xFF182C25, 0xFF3D735E, 0xFF162420, 0xFF2E4D42, 0xFF1E332B, 0xFF162721
	),
	AMETHYST_DUSK(
		"amethyst_dusk", false,
		0xF0171324, 0xFF201A31, 0xFF2B2342, 0xFF342852, 0xFF110E1B, 0xFF1B162A,
		0xFF372D54, 0xFF554680, 0xFFC084FC, 0xFFA855F7, 0xFF3B2461, 0xFF4C2E7D,
		0xFF34D399, 0xFFFBBF24, 0xFFFB7185, 0xFFF2ECFC, 0xFFCBBEE6, 0xFF9687B8, 0xFF5E537A, 0xFF120C1F,
		0xFF2A1B3D, 0xFFA855F7, 0xFF231D36, 0xFF4B3B75, 0xFF2B2344, 0xFF211B36
	);

	private final String id;
	private final boolean light;
	private final int panelBg;
	private final int surfaceBg;
	private final int surfaceHover;
	private final int surfaceActive;
	private final int inputBg;
	private final int headerBg;
	private final int borderSubtle;
	private final int borderHover;
	private final int accentPrimary;
	private final int accentSecondary;
	private final int accentFill;
	private final int accentFillHover;
	private final int success;
	private final int warning;
	private final int danger;
	private final int textPrimary;
	private final int textSecondary;
	private final int textMuted;
	private final int textDisabled;
	private final int textOnAccent;
	private final int bookCoverBg;
	private final int bookCoverTrim;
	private final int pagePaperBg;
	private final int pageBorder;
	private final int pageEdge1;
	private final int pageEdge2;

	UiTheme(
		String id, boolean light,
		int panelBg, int surfaceBg, int surfaceHover, int surfaceActive, int inputBg, int headerBg,
		int borderSubtle, int borderHover, int accentPrimary, int accentSecondary, int accentFill, int accentFillHover,
		int success, int warning, int danger, int textPrimary, int textSecondary, int textMuted, int textDisabled, int textOnAccent,
		int bookCoverBg, int bookCoverTrim, int pagePaperBg, int pageBorder, int pageEdge1, int pageEdge2
	) {
		this.id = id;
		this.light = light;
		this.panelBg = panelBg;
		this.surfaceBg = surfaceBg;
		this.surfaceHover = surfaceHover;
		this.surfaceActive = surfaceActive;
		this.inputBg = inputBg;
		this.headerBg = headerBg;
		this.borderSubtle = borderSubtle;
		this.borderHover = borderHover;
		this.accentPrimary = accentPrimary;
		this.accentSecondary = accentSecondary;
		this.accentFill = accentFill;
		this.accentFillHover = accentFillHover;
		this.success = success;
		this.warning = warning;
		this.danger = danger;
		this.textPrimary = textPrimary;
		this.textSecondary = textSecondary;
		this.textMuted = textMuted;
		this.textDisabled = textDisabled;
		this.textOnAccent = textOnAccent;
		this.bookCoverBg = bookCoverBg;
		this.bookCoverTrim = bookCoverTrim;
		this.pagePaperBg = pagePaperBg;
		this.pageBorder = pageBorder;
		this.pageEdge1 = pageEdge1;
		this.pageEdge2 = pageEdge2;
	}

	public String id() { return this.id; }
	public boolean isLight() { return this.light; }
	public String translationKey() { return "melt_tape.theme." + this.id; }
	public int panelBg() { return this.panelBg; }
	public int surfaceBg() { return this.surfaceBg; }
	public int surfaceHover() { return this.surfaceHover; }
	public int surfaceActive() { return this.surfaceActive; }
	public int inputBg() { return this.inputBg; }
	public int headerBg() { return this.headerBg; }
	public int borderSubtle() { return this.borderSubtle; }
	public int borderHover() { return this.borderHover; }
	public int accentPrimary() { return this.accentPrimary; }
	public int accentSecondary() { return this.accentSecondary; }
	public int accentFill() { return this.accentFill; }
	public int accentFillHover() { return this.accentFillHover; }
	public int success() { return this.success; }
	public int warning() { return this.warning; }
	public int danger() { return this.danger; }
	public int textPrimary() { return this.textPrimary; }
	public int textSecondary() { return this.textSecondary; }
	public int textMuted() { return this.textMuted; }
	public int textDisabled() { return this.textDisabled; }
	public int textOnAccent() { return this.textOnAccent; }
	public int bookCoverBg() { return this.bookCoverBg; }
	public int bookCoverTrim() { return this.bookCoverTrim; }
	public int pagePaperBg() { return this.pagePaperBg; }
	public int pageBorder() { return this.pageBorder; }
	public int pageEdge1() { return this.pageEdge1; }
	public int pageEdge2() { return this.pageEdge2; }
	public int dropdownShadow() { return this.light ? 0x45000000 : 0x90000000; }

	public UiTheme next() {
		UiTheme[] values = values();
		return values[(ordinal() + 1) % values.length];
	}

	public static UiTheme fromId(String id) {
		if (id == null || id.isBlank()) {
			return DARK_SLATE;
		}
		String normalized = id.trim().toLowerCase(Locale.ROOT);
		if ("dark".equals(normalized)) {
			return DARK_SLATE;
		}
		if ("light".equals(normalized)) {
			return LIGHT_PAPER;
		}
		for (UiTheme theme : values()) {
			if (theme.id.equals(normalized)) {
				return theme;
			}
		}
		return DARK_SLATE;
	}
}
