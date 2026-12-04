package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.storage.CustomAssetCatalog;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ItemBadgeStyleTest {
	@TempDir
	Path tempDir;

	@Test
	void resolvesBuiltInsParsesHexAndSlugifiesSafely() {
		assertEquals(6, ItemBadgeStyle.builtInStyles().size());
		assertEquals(ItemBadgeStyle.GOLD_RELIC, ItemBadgeStyle.resolve("gold_relic", List.of()));
		assertEquals(ItemBadgeStyle.CLASSIC, ItemBadgeStyle.resolve("missing_id", List.of()));

		assertEquals(0xFF38BDF8, ItemBadgeStyle.parseArgbHex("#38BDF8", 0));
		assertEquals(0xEE1C1612, ItemBadgeStyle.parseArgbHex("#EE1C1612", 0));
		assertEquals(0x12345678, ItemBadgeStyle.parseArgbHex("not-a-color", 0x12345678));
		assertEquals("#EE1C1612", ItemBadgeStyle.formatArgbHex(0xEE1C1612));

		assertTrue(ItemBadgeStyle.isDarkColor(0xEE1C1612));
		assertFalse(ItemBadgeStyle.isDarkColor(0xFFF8FAFC));

		assertEquals("my-epic_style", ItemBadgeStyle.slugify("My Epic_Style!!"));
		assertEquals("style", ItemBadgeStyle.slugify("???"));
		assertEquals(ItemBadgeStyle.DEC_STRIPE, ItemBadgeStyle.sanitizeDecoration("unknown_dec"));
	}

	@Test
	void savesAndDiscoversCustomJsonAndPngBadgeStyles() throws Exception {
		Path badgesDir = this.tempDir.resolve("assets").resolve("badges");
		Files.createDirectories(badgesDir);

		// Standalone PNG badge background
		Files.write(badgesDir.resolve("royal_scroll.png"), new byte[] {1, 2, 3});
		// Corrupt JSON should be skipped gracefully
		Files.writeString(badgesDir.resolve("broken.json"), "{not valid json");

		ItemBadgeStyle draft = new ItemBadgeStyle(
				"custom:draft",
				"Emerald Crest",
				"",
				false,
				0xEE064E3B,
				0xFF34D399,
				0xFF34D399,
				0xFFF8FAFC,
				true,
				ItemBadgeStyle.DEC_DOUBLE_BORDER,
				true,
				null);

		ItemBadgeStyle saved1 = CustomAssetCatalog.saveCustomBadgeStyle(this.tempDir, draft);
		ItemBadgeStyle saved2 = CustomAssetCatalog.saveCustomBadgeStyle(this.tempDir, draft);
		assertEquals("custom:emerald-crest", saved1.id());
		assertEquals("custom:emerald-crest_2", saved2.id());

		List<ItemBadgeStyle> loaded = CustomAssetCatalog.listCustomBadgeStyles(this.tempDir);
		assertEquals(3, loaded.size());

		ItemBadgeStyle resolvedJson = ItemBadgeStyle.resolve("custom:emerald-crest", loaded);
		assertEquals("Emerald Crest", resolvedJson.displayName());
		assertEquals(0xEE064E3B, resolvedJson.bgColor());
		assertEquals(ItemBadgeStyle.DEC_DOUBLE_BORDER, resolvedJson.decoration());
		assertTrue(resolvedJson.iconSlotBg());

		ItemBadgeStyle resolvedPng = ItemBadgeStyle.resolve("custom:royal_scroll", loaded);
		assertNotNull(resolvedPng.customTexturePath());
		assertEquals("royal scroll", resolvedPng.displayName());
	}
}
