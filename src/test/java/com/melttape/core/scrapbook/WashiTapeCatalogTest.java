package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.scrapbook.WashiTapeCatalog.TapeCorner;
import com.melttape.core.scrapbook.WashiTapeCatalog.TapePlacement;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WashiTapeCatalogTest {
	@Test
	void recognizesBuiltinAndCustomWashiAssetIds() {
		for (String id : WashiTapeCatalog.BUILTIN_ASSET_IDS) {
			assertTrue(WashiTapeCatalog.isWashiAssetId(id));
		}
		assertTrue(WashiTapeCatalog.isWashiAssetId("file:stickers/washi_tape/custom.png"));
		assertFalse(WashiTapeCatalog.isWashiAssetId(null));
		assertFalse(WashiTapeCatalog.isWashiAssetId(""));
		assertFalse(WashiTapeCatalog.isWashiAssetId("res:journal_included:journal_included/stickers/minecraft_badges/heart.png"));
	}

	@Test
	void cyclesThroughAllBuiltinPatterns() {
		String cur = WashiTapeCatalog.DEFAULT_ASSET_ID;
		for (int i = 0; i < WashiTapeCatalog.BUILTIN_ASSET_IDS.size(); i++) {
			cur = WashiTapeCatalog.nextWashiAssetId(cur);
		}
		assertEquals(WashiTapeCatalog.DEFAULT_ASSET_ID, cur);
		assertEquals(WashiTapeCatalog.DEFAULT_ASSET_ID, WashiTapeCatalog.nextWashiAssetId("unknown"));
		assertEquals(WashiTapeCatalog.DEFAULT_ASSET_ID, WashiTapeCatalog.nextWashiAssetId(null));
	}

	@Test
	void computesCornerPlacementsWithinPageBounds() {
		CanvasWidget photo = new CanvasWidget(
				"w1", "photo", 0.15, 0.20, 0.50, 0.40, 0.0f, 1, "", Map.of());

		TapePlacement tl = WashiTapeCatalog.computeCornerPlacement(photo, TapeCorner.TOP_LEFT, 0.75);
		TapePlacement tr = WashiTapeCatalog.computeCornerPlacement(photo, TapeCorner.TOP_RIGHT, 0.75);
		TapePlacement tc = WashiTapeCatalog.computeCornerPlacement(photo, TapeCorner.TOP_CENTER, 0.75);

		assertTrue(tl.nx() >= 0.02 && tl.nx() + tl.width() <= 0.98);
		assertTrue(tr.nx() >= 0.02 && tr.nx() + tr.width() <= 0.98);
		assertTrue(tc.nx() >= 0.02 && tc.nx() + tc.width() <= 0.98);
		assertTrue(tl.ny() >= 0.02 && tl.ny() + tl.height() <= 0.98);
		assertEquals(-32.0f, tl.rotationDeg());
		assertEquals(32.0f, tr.rotationDeg());
		assertEquals(-3.0f, tc.rotationDeg());
		assertTrue(tl.nx() < tc.nx() && tc.nx() < tr.nx());
	}
}
