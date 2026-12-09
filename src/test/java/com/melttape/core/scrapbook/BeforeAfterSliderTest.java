package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.BeforeAfterSlider.SplitRegions;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BeforeAfterSliderTest {
	@Test
	void parsesAndClampsCompareProperties() {
		assertFalse(BeforeAfterSlider.hasCompare(Map.of()));
		assertTrue(BeforeAfterSlider.hasCompare(Map.of(BeforeAfterSlider.KEY_COMPARE_ENTRY_ID, "after_1")));
		assertEquals("after_1", BeforeAfterSlider.compareEntryId(Map.of(BeforeAfterSlider.KEY_COMPARE_ENTRY_ID, " after_1 ")));
		assertEquals(BeforeAfterSlider.DEFAULT_SPLIT, BeforeAfterSlider.split(Map.of("compareSplit", "bad")), 1e-6);
		assertEquals(BeforeAfterSlider.MIN_SPLIT, BeforeAfterSlider.split(Map.of("compareSplit", "0.01")), 1e-6);
		assertEquals(BeforeAfterSlider.MAX_SPLIT, BeforeAfterSlider.split(Map.of("compareSplit", "0.99")), 1e-6);
		assertEquals("0.350", BeforeAfterSlider.formatSplit(0.35));
	}

	@Test
	void computesExactComplementarySplitRegions() {
		Rect fit = new Rect(100, 50, 200, 120);
		SplitRegions reg = BeforeAfterSlider.computeRegions(fit, 0.25);
		assertEquals(150, reg.splitPx());
		assertEquals(50, reg.leftW());
		assertEquals(150, reg.rightX());
		assertEquals(150, reg.rightW());
		assertEquals(250, reg.leftRegionW());
		assertEquals(250, reg.rightRegionU());
		assertEquals(750, reg.rightRegionW());
		assertEquals(BeforeAfterSlider.TEX_SCALE, reg.leftRegionW() + reg.rightRegionW());
	}
}
