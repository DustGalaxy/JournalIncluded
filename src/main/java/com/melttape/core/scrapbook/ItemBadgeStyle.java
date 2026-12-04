package com.melttape.core.scrapbook;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Pure-Java model describing the visual style of an {@code item_chip} badge on a scrapbook page.
 * Supports built-in presets, user-created JSON/PNG styles under {@code ~/MeltTape/assets/badges/},
 * and Fabric addon-registered styles.
 */
public record ItemBadgeStyle(
		String id,
		String displayName,
		String translationKey,
		boolean usePaperColors,
		int bgColor,
		int borderColor,
		int accentColor,
		int textColor,
		boolean textShadow,
		String decoration,
		boolean iconSlotBg,
		Path customTexturePath) {

	public static final String DEC_STRIPE = "stripe";
	public static final String DEC_INVENTORY_SLOT = "inventory_slot";
	public static final String DEC_DOUBLE_BORDER = "double_border";
	public static final String DEC_TAG = "tag";
	public static final String DEC_MINIMAL = "minimal";
	public static final String DEC_NONE = "none";

	public static final List<String> DECORATIONS = List.of(
			DEC_STRIPE, DEC_INVENTORY_SLOT, DEC_DOUBLE_BORDER, DEC_TAG, DEC_MINIMAL, DEC_NONE);

	private static final Set<String> VALID_DECORATIONS = Set.copyOf(DECORATIONS);

	public static final ItemBadgeStyle CLASSIC = new ItemBadgeStyle(
			"classic", "Classic", "melt_tape.badge.style.classic",
			true, 0xFFFBF7EE, 0xFFCBBBA0, 0xFFC2822E, 0xFF2A241E,
			false, DEC_STRIPE, true, null);

	public static final ItemBadgeStyle INVENTORY_SLOT = new ItemBadgeStyle(
			"inventory_slot", "Inventory Slot", "melt_tape.badge.style.inventory_slot",
			false, 0xFFC6C6C6, 0xFF555555, 0xFFFFFFFF, 0xFF262626,
			false, DEC_INVENTORY_SLOT, true, null);

	public static final ItemBadgeStyle GOLD_RELIC = new ItemBadgeStyle(
			"gold_relic", "Gold Relic", "melt_tape.badge.style.gold_relic",
			false, 0xF21A1410, 0xFFD4AF37, 0xFFFACC15, 0xFFFEF3C7,
			true, DEC_DOUBLE_BORDER, true, null);

	public static final ItemBadgeStyle MUSEUM_TAG = new ItemBadgeStyle(
			"museum_tag", "Museum Tag", "melt_tape.badge.style.museum_tag",
			false, 0xF5EFE1C6, 0xFF9A7B4F, 0xFFB45309, 0xFF3E2723,
			false, DEC_TAG, false, null);

	public static final ItemBadgeStyle OBSIDIAN_NEON = new ItemBadgeStyle(
			"obsidian_neon", "Obsidian Neon", "melt_tape.badge.style.obsidian_neon",
			false, 0xF00B1120, 0xFF38BDF8, 0xFFC084FC, 0xFFF8FAFC,
			true, DEC_DOUBLE_BORDER, true, null);

	public static final ItemBadgeStyle MINIMAL = new ItemBadgeStyle(
			"minimal", "Minimal", "melt_tape.badge.style.minimal",
			true, 0x22FFFFFF, 0x9994A3B8, 0xFFD97706, 0xFF2A241E,
			false, DEC_MINIMAL, false, null);

	private static final List<ItemBadgeStyle> BUILT_IN = List.of(
			CLASSIC, INVENTORY_SLOT, GOLD_RELIC, MUSEUM_TAG, OBSIDIAN_NEON, MINIMAL);

	public ItemBadgeStyle {
		id = id == null || id.isBlank() ? "classic" : id.trim();
		displayName = displayName == null || displayName.isBlank() ? id : displayName.trim();
		translationKey = translationKey == null ? "" : translationKey.trim();
		decoration = sanitizeDecoration(decoration);
	}

	public static List<ItemBadgeStyle> builtInStyles() {
		return BUILT_IN;
	}

	public static Optional<ItemBadgeStyle> findBuiltIn(String id) {
		if (id == null || id.isBlank()) {
			return Optional.empty();
		}
		String needle = id.trim();
		for (ItemBadgeStyle style : BUILT_IN) {
			if (style.id.equals(needle)) {
				return Optional.of(style);
			}
		}
		return Optional.empty();
	}

	public static ItemBadgeStyle resolve(String id, List<ItemBadgeStyle> extraStyles) {
		if (id == null || id.isBlank()) {
			return CLASSIC;
		}
		String needle = id.trim();
		Optional<ItemBadgeStyle> builtIn = findBuiltIn(needle);
		if (builtIn.isPresent()) {
			return builtIn.get();
		}
		if (extraStyles != null) {
			for (ItemBadgeStyle style : extraStyles) {
				if (style != null && needle.equals(style.id)) {
					return style;
				}
			}
		}
		return CLASSIC;
	}

	public static String sanitizeDecoration(String raw) {
		if (raw == null || raw.isBlank()) {
			return DEC_STRIPE;
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		return VALID_DECORATIONS.contains(normalized) ? normalized : DEC_STRIPE;
	}

	public static String slugify(String name) {
		if (name == null || name.isBlank()) {
			return "style";
		}
		String lower = name.trim().toLowerCase(Locale.ROOT);
		StringBuilder sb = new StringBuilder();
		boolean prevDash = false;
		for (int i = 0; i < lower.length(); i++) {
			char ch = lower.charAt(i);
			if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
				sb.append(ch);
				prevDash = false;
			} else if (ch == '_' || ch == '-' || Character.isWhitespace(ch)) {
				if (!prevDash && !sb.isEmpty()) {
					sb.append(ch == '_' ? '_' : '-');
					prevDash = true;
				}
			}
			if (sb.length() >= 40) {
				break;
			}
		}
		while (!sb.isEmpty() && (sb.charAt(sb.length() - 1) == '-' || sb.charAt(sb.length() - 1) == '_')) {
			sb.deleteCharAt(sb.length() - 1);
		}
		return sb.isEmpty() ? "style" : sb.toString();
	}

	public static int parseArgbHex(String raw, int fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		String cleaned = raw.trim();
		if (cleaned.startsWith("#")) {
			cleaned = cleaned.substring(1);
		} else if (cleaned.startsWith("0x") || cleaned.startsWith("0X")) {
			cleaned = cleaned.substring(2);
		}
		try {
			if (cleaned.length() == 6) {
				return 0xFF000000 | (int) Long.parseLong(cleaned, 16);
			}
			if (cleaned.length() == 8) {
				return (int) Long.parseLong(cleaned, 16);
			}
			return fallback;
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}

	public static String formatArgbHex(int argb) {
		return String.format("#%08X", argb);
	}

	public static boolean isDarkColor(int argb) {
		int r = (argb >> 16) & 0xFF;
		int g = (argb >> 8) & 0xFF;
		int b = argb & 0xFF;
		double luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b;
		return luminance < 140.0;
	}
}
