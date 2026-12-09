package com.melttape.core.scrapbook;

import java.util.List;

/**
 * Built-in decorative Washi tape catalog and corner placement math.
 */
public final class WashiTapeCatalog {
	public static final double ASPECT_RATIO = 18.0 / 64.0;

	public static final List<String> BUILTIN_ASSET_IDS = List.of(
			"res:journal_included:journal_included/stickers/washi_tape/washi_kraft_grid.png",
			"res:journal_included:journal_included/stickers/washi_tape/washi_cherry_blossom.png",
			"res:journal_included:journal_included/stickers/washi_tape/washi_gold_stars.png",
			"res:journal_included:journal_included/stickers/washi_tape/washi_emerald_stripes.png",
			"res:journal_included:journal_included/stickers/washi_tape/washi_crimson_gingham.png",
			"res:journal_included:journal_included/stickers/washi_tape/washi_amethyst_dots.png",
			"res:journal_included:journal_included/stickers/washi_tape/washi_ocean_waves.png",
			"res:journal_included:journal_included/stickers/washi_tape/washi_caution_craft.png");

	public static final String DEFAULT_ASSET_ID = BUILTIN_ASSET_IDS.get(0);

	private WashiTapeCatalog() {}

	public enum TapeCorner {
		TOP_LEFT,
		TOP_RIGHT,
		TOP_CENTER
	}

	public record TapePlacement(double nx, double ny, double width, double height, float rotationDeg) {}

	public static boolean isWashiAssetId(String assetId) {
		return assetId != null && (BUILTIN_ASSET_IDS.contains(assetId) || assetId.contains("/washi_tape/"));
	}

	public static String nextWashiAssetId(String currentAssetId) {
		if (currentAssetId == null) {
			return DEFAULT_ASSET_ID;
		}
		int idx = BUILTIN_ASSET_IDS.indexOf(currentAssetId);
		if (idx < 0) {
			return DEFAULT_ASSET_ID;
		}
		return BUILTIN_ASSET_IDS.get((idx + 1) % BUILTIN_ASSET_IDS.size());
	}

	/**
	 * Computes normalized page placement for a decorative tape strip pinned to a widget corner.
	 */
	public static TapePlacement computeCornerPlacement(
			CanvasWidget target, TapeCorner corner, double pageAspect) {
		double safeAspect = Math.max(0.25, pageAspect);
		double tapeW = Math.clamp(target.width * 0.42, 0.14, 0.28);
		double tapeH = Math.clamp(tapeW * ASPECT_RATIO * safeAspect, 0.032, 0.12);

		double cx = switch (corner) {
			case TOP_LEFT -> target.x + target.width * 0.06;
			case TOP_RIGHT -> target.x + target.width * 0.94;
			case TOP_CENTER -> target.x + target.width * 0.50;
		};
		double cy = target.y + target.height * 0.02;

		double nx = Math.clamp(cx - tapeW * 0.5, 0.02, 0.98 - tapeW);
		double ny = Math.clamp(cy - tapeH * 0.5, 0.02, 0.98 - tapeH);
		float rotationDeg = switch (corner) {
			case TOP_LEFT -> -32.0f;
			case TOP_RIGHT -> 32.0f;
			case TOP_CENTER -> -3.0f;
		};
		return new TapePlacement(nx, ny, tapeW, tapeH, rotationDeg);
	}
}
