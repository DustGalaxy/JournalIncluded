package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.scrapbook.InkStampCatalog.IconCell;
import com.melttape.core.scrapbook.InkStampCatalog.StampKind;
import java.util.Map;
import org.junit.jupiter.api.Test;

class InkStampCatalogTest {
	@Test
	void formatsMinecraftClockAndDayPhases() {
		assertEquals("06:00", InkStampCatalog.formatGameClock(0L));
		assertEquals("12:00", InkStampCatalog.formatGameClock(6000L));
		assertEquals("18:00", InkStampCatalog.formatGameClock(12000L));
		assertEquals("00:00", InkStampCatalog.formatGameClock(18000L));

		assertEquals("melt_tape.stamp.time.dawn", InkStampCatalog.timeOfDayTranslationKey(0L));
		assertEquals("melt_tape.stamp.time.day", InkStampCatalog.timeOfDayTranslationKey(6000L));
		assertEquals("melt_tape.stamp.time.sunset", InkStampCatalog.timeOfDayTranslationKey(12500L));
		assertEquals("melt_tape.stamp.time.night", InkStampCatalog.timeOfDayTranslationKey(18000L));
	}

	@Test
	void resolvesWeatherIconsIncludingMoonPhasesAndDimensions() {
		assertEquals(new IconCell(0, 0), InkStampCatalog.weatherIconCell("clear_day", 0));
		assertEquals(new IconCell(1, 0), InkStampCatalog.weatherIconCell("rain", 0));
		assertEquals(new IconCell(2, 0), InkStampCatalog.weatherIconCell("snow", 0));
		assertEquals(new IconCell(3, 0), InkStampCatalog.weatherIconCell("thunder_rain", 0));
		assertEquals(new IconCell(4, 0), InkStampCatalog.weatherIconCell("thunder_snow", 0));
		assertEquals(new IconCell(5, 0), InkStampCatalog.weatherIconCell("dry_rain", 0));
		assertEquals(new IconCell(6, 0), InkStampCatalog.weatherIconCell("dry_thunder", 0));
		assertEquals(new IconCell(0, 2), InkStampCatalog.weatherIconCell("nether", 0));
		assertEquals(new IconCell(1, 2), InkStampCatalog.weatherIconCell("end", 0));

		assertEquals(new IconCell(5, 1), InkStampCatalog.weatherIconCell("clear_night", 5));
		assertEquals(new IconCell(2, 1), InkStampCatalog.weatherIconCell("clear_night", 10));
	}

	@Test
	void cyclesInkColorsAndBuildsStampProperties() {
		int first = InkStampCatalog.INK_PALETTE[0];
		int second = InkStampCatalog.nextInkColor(first);
		assertNotEquals(first, second);
		assertEquals(InkStampCatalog.INK_PALETTE[1], second);

		Map<String, String> ctx = InkStampCatalog.buildContextStampProps(
				StampKind.CONTEXT, 142L, 12500L, "rain", 3, "minecraft:cherry_grove", second);
		assertEquals("context", ctx.get("stampKind"));
		assertEquals("142", ctx.get("day"));
		assertEquals("12500", ctx.get("timeTicks"));
		assertEquals("rain", ctx.get("weather"));
		assertEquals("3", ctx.get("moon"));
		assertEquals("minecraft:cherry_grove", ctx.get("biome"));
		assertEquals(second, InkStampCatalog.parseInkColor(ctx.get("inkColor"), 0));

		Map<String, String> seal = InkStampCatalog.buildSealStampProps("SURVIVED", "Day 142", 0xFF15803D);
		assertEquals("seal", seal.get("stampKind"));
		assertEquals("SURVIVED", seal.get("text"));
		assertEquals("Day 142", seal.get("subtitle"));
		assertTrue(seal.get("inkColor").startsWith("#"));
		assertEquals("Cherry Grove", InkStampCatalog.formatBiomeShort("minecraft:cherry_grove"));
	}
}
