package com.melttape.core.scrapbook;

import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java math and property helpers for interactive Before / After comparison photo cards.
 */
public final class BeforeAfterSlider {
	public static final String KEY_COMPARE_ENTRY_ID = "compareEntryId";
	public static final String KEY_COMPARE_MEDIA = "compareMedia";
	public static final String KEY_COMPARE_SPLIT = "compareSplit";

	public static final double MIN_SPLIT = 0.05;
	public static final double MAX_SPLIT = 0.95;
	public static final double DEFAULT_SPLIT = 0.50;
	public static final int TEX_SCALE = 1000;

	public record SplitRegions(
			int splitPx,
			int leftW,
			int rightX,
			int rightW,
			int leftRegionU,
			int leftRegionW,
			int rightRegionU,
			int rightRegionW,
			int texScale) {}

	private BeforeAfterSlider() {}

	public static boolean hasCompare(Map<String, String> props) {
		return !compareEntryId(props).isEmpty();
	}

	public static String compareEntryId(Map<String, String> props) {
		if (props == null) {
			return "";
		}
		String raw = props.get(KEY_COMPARE_ENTRY_ID);
		return raw == null ? "" : raw.trim();
	}

	public static String compareMedia(Map<String, String> props) {
		if (props == null) {
			return "";
		}
		String raw = props.get(KEY_COMPARE_MEDIA);
		return raw == null ? "" : raw.trim();
	}

	public static double split(Map<String, String> props) {
		if (props == null) {
			return DEFAULT_SPLIT;
		}
		String raw = props.get(KEY_COMPARE_SPLIT);
		if (raw == null || raw.isBlank()) {
			return DEFAULT_SPLIT;
		}
		try {
			return clampSplit(Double.parseDouble(raw.trim()));
		} catch (NumberFormatException ex) {
			return DEFAULT_SPLIT;
		}
	}

	public static double clampSplit(double value) {
		if (!Double.isFinite(value)) {
			return DEFAULT_SPLIT;
		}
		return Math.clamp(value, MIN_SPLIT, MAX_SPLIT);
	}

	public static String formatSplit(double value) {
		return String.format(Locale.ROOT, "%.3f", clampSplit(value));
	}

	public static SplitRegions computeRegions(Rect fit, double split) {
		double clamped = clampSplit(split);
		int totalW = Math.max(2, fit.width());
		int leftW = Math.clamp((int) Math.round(totalW * clamped), 1, totalW - 1);
		int splitPx = fit.x() + leftW;
		int rightW = totalW - leftW;
		int leftRegionW = Math.clamp((int) Math.round(TEX_SCALE * (leftW / (double) totalW)), 1, TEX_SCALE - 1);
		int rightRegionU = leftRegionW;
		int rightRegionW = TEX_SCALE - rightRegionU;
		return new SplitRegions(
				splitPx,
				leftW,
				splitPx,
				rightW,
				0,
				leftRegionW,
				rightRegionU,
				rightRegionW,
				TEX_SCALE);
	}
}
