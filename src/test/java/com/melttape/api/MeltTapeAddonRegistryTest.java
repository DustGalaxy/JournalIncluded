package com.melttape.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.storage.ScrapbookEntryMetadata;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class MeltTapeAddonRegistryTest {
	@Test
	void preRegistersBuiltInWidgetTypes() {
		MeltTapeAddonRegistry registry = new MeltTapeAddonRegistry();
		assertTrue(registry.findWidgetType("photo").isPresent());
		assertTrue(registry.findWidgetType("clip").isPresent());
		assertTrue(registry.findWidgetType("text").isPresent());
		assertTrue(registry.findWidgetType("sticker").isPresent());
		assertTrue(registry.findWidgetType("item_chip").isPresent());
		assertTrue(registry.findWidgetType("pip_note").isPresent());
		assertTrue(registry.findWidgetType("skin_badge").isPresent());
		assertEquals(7, registry.widgetTypes().size());
	}

	@Test
	void registersCustomAddonAndRejectsDuplicatesOrPartialFailures() {
		MeltTapeAddonRegistry registry = new MeltTapeAddonRegistry();

		MeltTapeAddon atlasAddon = new MeltTapeAddon() {
			@Override
			public String addonId() {
				return "melt_tape_atlas";
			}

			@Override
			public String displayName() {
				return "Melt Tape Atlas";
			}

			@Override
			public void onRegister(MeltTapeAddonRegistrar registrar) {
				registrar.registerWidgetType(
						new WidgetTypeDescriptor("atlas_pin", "addon.atlas.pin", 48, 48, false, true));
				registrar.registerTimelineFilter(new TimelineFilterContributor() {
					@Override
					public String filterId() {
						return "atlas_coords";
					}

					@Override
					public boolean matches(ScrapbookEntryMetadata entry, String queryToken) {
						return entry.dimension.contains(queryToken);
					}
				});
				registrar.registerExporter(new MediaExporter() {
					@Override
					public String formatId() {
						return "webm";
					}

					@Override
					public String fileExtension() {
						return "webm";
					}

					@Override
					public boolean isAvailable() {
						return false;
					}

					@Override
					public void export(Path sourceSbClip, Path targetFile) {
					}
				});
			}
		};

		registry.registerAddon(atlasAddon);
		assertEquals(1, registry.registeredAddons().size());
		assertTrue(registry.findWidgetType("atlas_pin").isPresent());
		assertEquals(1, registry.timelineFilters().size());
		assertEquals(1, registry.exporters().size());

		// Duplicate addon ID rejected
		assertThrows(IllegalArgumentException.class, () -> registry.registerAddon(atlasAddon));

		// Partial failure rolls back staged widget registration
		MeltTapeAddon brokenAddon = new MeltTapeAddon() {
			@Override
			public String addonId() {
				return "broken_addon";
			}

			@Override
			public String displayName() {
				return "Broken";
			}

			@Override
			public void onRegister(MeltTapeAddonRegistrar registrar) {
				registrar.registerWidgetType(
						new WidgetTypeDescriptor("temp_widget", "addon.temp", 32, 32, false, false));
				registrar.registerWidgetType(
						new WidgetTypeDescriptor("photo", "duplicate.photo", 32, 32, false, false));
			}
		};
		assertThrows(IllegalArgumentException.class, () -> registry.registerAddon(brokenAddon));
		assertTrue(registry.findWidgetType("temp_widget").isEmpty());
	}

	@Test
	void registersStickerPacksFromAddonsAndRejectsDuplicatePackIds() {
		MeltTapeAddonRegistry registry = new MeltTapeAddonRegistry();

		MeltTapeAddon packAddon = new MeltTapeAddon() {
			@Override
			public String addonId() {
				return "sticker_pack_addon";
			}

			@Override
			public String displayName() {
				return "Sticker Pack Addon";
			}

			@Override
			public void onRegister(MeltTapeAddonRegistrar registrar) {
				registrar.registerStickerPack(new StickerPackDescriptor(
						"cozy_pack",
						"Cozy Stickers",
						"Author",
						List.of(new StickerPackDescriptor.StickerEntry(
								"mug",
								"Warm Mug",
								"cozy_mod:melt_tape/stickers/cozy_pack/mug.png",
								null))));
			}
		};

		registry.registerAddon(packAddon);
		assertEquals(1, registry.stickerPacks().size());
		StickerPackDescriptor registered = registry.stickerPacks().iterator().next();
		assertEquals("cozy_pack", registered.packId());
		assertEquals("Cozy Stickers", registered.displayName());
		assertEquals(1, registered.stickers().size());

		MeltTapeAddon duplicatePackAddon = new MeltTapeAddon() {
			@Override
			public String addonId() {
				return "duplicate_pack_addon";
			}

			@Override
			public String displayName() {
				return "Duplicate Pack Addon";
			}

			@Override
			public void onRegister(MeltTapeAddonRegistrar registrar) {
				registrar.registerStickerPack(new StickerPackDescriptor(
						"cozy_pack",
						"Conflicting Pack",
						"",
						List.of(new StickerPackDescriptor.StickerEntry(
								"star",
								"Star",
								"dup:textures/star.png",
								null))));
			}
		};
		assertThrows(IllegalArgumentException.class, () -> registry.registerAddon(duplicatePackAddon));
		assertEquals(1, registry.stickerPacks().size());
	}
}
