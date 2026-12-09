package com.melttape.core.scrapbook;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java catalog and formatting helpers for contextual postmark stamps
 * (day, time of day, weather, biome) and manual ink seal stamps.
 */
public final class InkStampCatalog {
	public enum StampKind {
		CONTEXT("context"),
		DAY("day"),
		WEATHER("weather"),
		SEAL("seal");

		private final String id;

		StampKind(String id) {
			this.id = id;
		}

		public String id() {
			return this.id;
		}

		public static StampKind fromId(String raw) {
			if (raw == null || raw.isBlank()) {
				return SEAL;
			}
			String norm = raw.trim().toLowerCase(Locale.ROOT);
			for (StampKind k : values()) {
				if (k.id.equals(norm)) {
					return k;
				}
			}
			return SEAL;
		}
	}

	public enum SealPreset {
		SURVIVED("survived", "melt_tape.stamp.preset.survived", 0xFF15803D),
		SECRET("secret", "melt_tape.stamp.preset.secret", 0xFFB91C1C),
		BUILT("built", "melt_tape.stamp.preset.built", 0xFFB45309),
		DIED_HERE("died_here", "melt_tape.stamp.preset.died_here", 0xFF991B1B),
		DISCOVERED("discovered", "melt_tape.stamp.preset.discovered", 0xFF1D4ED8),
		VICTORY("victory", "melt_tape.stamp.preset.victory", 0xFF7E22CE);

		private final String id;
		private final String translationKey;
		private final int defaultInkRgb;

		SealPreset(String id, String translationKey, int defaultInkRgb) {
			this.id = id;
			this.translationKey = translationKey;
			this.defaultInkRgb = defaultInkRgb;
		}

		public String id() {
			return this.id;
		}

		public String translationKey() {
			return this.translationKey;
		}

		public int defaultInkRgb() {
			return this.defaultInkRgb;
		}
	}

	public record IconCell(int col, int row) {
	}

	public static final IconCell CALENDAR_CELL = new IconCell(0, 3);
	public static final IconCell BIOME_CELL = new IconCell(7, 2);
	public static final int DEFAULT_INK_COLOR = 0xFF92400E;

	public static final int[] INK_PALETTE = {
		0xFFB91C1C, // Crimson
		0xFF1E40AF, // Navy
		0xFF15803D, // Forest
		0xFF92400E, // Sepia
		0xFF7E22CE, // Amethyst
		0xFF334155  // Charcoal
	};

	private InkStampCatalog() {
	}

	public static int nextInkColor(int currentRgb) {
		int masked = currentRgb | 0xFF000000;
		for (int i = 0; i < INK_PALETTE.length; i++) {
			if (INK_PALETTE[i] == masked) {
				return INK_PALETTE[(i + 1) % INK_PALETTE.length];
			}
		}
		return INK_PALETTE[0];
	}

	public static String formatGameClock(long dayTicks) {
		long normalized = Math.floorMod(dayTicks, 24000L);
		int totalMin = (int) (((normalized + 6000L) % 24000L) * 1440L / 24000L);
		int hours = (totalMin / 60) % 24;
		int minutes = totalMin % 60;
		return String.format(Locale.ROOT, "%02d:%02d", hours, minutes);
	}

	public static String timeOfDayTranslationKey(long dayTicks) {
		long t = Math.floorMod(dayTicks, 24000L);
		if (t >= 23000L || t < 1500L) {
			return "melt_tape.stamp.time.dawn";
		}
		if (t < 11500L) {
			return "melt_tape.stamp.time.day";
		}
		if (t < 13800L) {
			return "melt_tape.stamp.time.sunset";
		}
		return "melt_tape.stamp.time.night";
	}

	public static String weatherTranslationKey(String weatherId) {
		String norm = normalizeWeatherId(weatherId);
		return "melt_tape.stamp.weather." + norm;
	}

	public static IconCell weatherIconCell(String weatherId, int moonPhase) {
		String norm = normalizeWeatherId(weatherId);
		int safeMoon = Math.floorMod(moonPhase, 8);
		return switch (norm) {
			case "clear_night" -> new IconCell(safeMoon, 1);
			case "rain" -> new IconCell(1, 0);
			case "snow" -> new IconCell(2, 0);
			case "thunder_rain" -> new IconCell(3, 0);
			case "thunder_snow" -> new IconCell(4, 0);
			case "dry_rain" -> new IconCell(5, 0);
			case "dry_thunder" -> new IconCell(6, 0);
			case "nether" -> new IconCell(0, 2);
			case "end" -> new IconCell(1, 2);
			default -> new IconCell(0, 0);
		};
	}

	public static String normalizeWeatherId(String weatherId) {
		if (weatherId == null || weatherId.isBlank()) {
			return "clear_day";
		}
		return switch (weatherId.trim().toLowerCase(Locale.ROOT)) {
			case "clear_night", "rain", "snow", "thunder_rain", "thunder_snow",
					"dry_rain", "dry_thunder", "nether", "end" -> weatherId.trim().toLowerCase(Locale.ROOT);
			default -> "clear_day";
		};
	}

	public static String formatBiomeShort(String biomeId) {
		if (biomeId == null || biomeId.isBlank()) {
			return "";
		}
		String clean = biomeId.trim();
		int colon = clean.indexOf(':');
		if (colon >= 0 && colon + 1 < clean.length()) {
			clean = clean.substring(colon + 1);
		}
		String[] parts = clean.replace('_', ' ').split("\\s+");
		StringBuilder out = new StringBuilder();
		for (String part : parts) {
			if (part.isEmpty()) {
				continue;
			}
			if (out.length() > 0) {
				out.append(' ');
			}
			out.append(Character.toUpperCase(part.charAt(0)));
			if (part.length() > 1) {
				out.append(part.substring(1));
			}
		}
		return out.toString();
	}

	public static Map<String, String> buildContextStampProps(
			StampKind kind,
			long day,
			long timeTicks,
			String weatherId,
			int moonPhase,
			String biomeId,
			int inkColor) {
		Map<String, String> props = new LinkedHashMap<>();
		StampKind safeKind = kind == null || kind == StampKind.SEAL ? StampKind.CONTEXT : kind;
		props.put("stampKind", safeKind.id());
		props.put("day", Long.toString(Math.max(1L, day)));
		props.put("timeTicks", Long.toString(Math.floorMod(timeTicks, 24000L)));
		props.put("weather", normalizeWeatherId(weatherId));
		props.put("moon", Integer.toString(Math.floorMod(moonPhase, 8)));
		if (biomeId != null && !biomeId.isBlank()) {
			props.put("biome", biomeId.trim());
		}
		props.put("inkColor", formatHexRgb(inkColor));
		return props;
	}

	public static Map<String, String> buildSealStampProps(String label, String subtitle, int inkColor) {
		Map<String, String> props = new LinkedHashMap<>();
		props.put("stampKind", StampKind.SEAL.id());
		props.put("text", label != null ? label.trim() : "");
		if (subtitle != null && !subtitle.isBlank()) {
			props.put("subtitle", subtitle.trim());
		}
		props.put("inkColor", formatHexRgb(inkColor));
		return props;
	}

	public static String formatHexRgb(int argb) {
		return String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF);
	}

	public static int parseInkColor(String raw, int fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback | 0xFF000000;
		}
		String s = raw.trim();
		try {
			if (s.startsWith("#")) {
				return Integer.parseUnsignedInt(s.substring(1), 16) | 0xFF000000;
			}
			return Integer.parseInt(s) | 0xFF000000;
		} catch (NumberFormatException ex) {
			return fallback | 0xFF000000;
		}
	}
}
