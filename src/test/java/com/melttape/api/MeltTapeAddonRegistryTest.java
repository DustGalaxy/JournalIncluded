package com.melttape.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.ItemBadgeStyle;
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

	@Test
	void registersCustomItemBadgeStylesFromAddonsAndRejectsBuiltInOverrides() {
		MeltTapeAddonRegistry registry = new MeltTapeAddonRegistry();

		MeltTapeAddon styleAddon = new MeltTapeAddon() {
			@Override
			public String addonId() {
				return "badge_style_addon";
			}

			@Override
			public String displayName() {
				return "Badge Style Addon";
			}

			@Override
			public void onRegister(MeltTapeAddonRegistrar registrar) {
				registrar.registerItemBadgeStyle(new ItemBadgeStyle(
						"addon:crimson_seal",
						"Crimson Seal",
						"",
						false,
						0xEE450A0A,
						0xFFF87171,
						0xFFFCA5A5,
						0xFFFEF2F2,
						true,
						ItemBadgeStyle.DEC_DOUBLE_BORDER,
						true,
						null));
			}
		};

		registry.registerAddon(styleAddon);
		assertEquals(1, registry.itemBadgeStyles().size());
		assertEquals("addon:crimson_seal", registry.itemBadgeStyles().iterator().next().id());

		MeltTapeAddon builtInOverrideAddon = new MeltTapeAddon() {
			@Override
			public String addonId() {
				return "override_addon";
			}

			@Override
			public String displayName() {
				return "Override Addon";
			}

			@Override
			public void onRegister(MeltTapeAddonRegistrar registrar) {
				registrar.registerItemBadgeStyle(ItemBadgeStyle.GOLD_RELIC);
			}
		};
		assertThrows(IllegalArgumentException.class, () -> registry.registerAddon(builtInOverrideAddon));
	}

	@Test
	void registersCardBackSectionProvidersOrderedAndRejectsDuplicates() {
		MeltTapeAddonRegistry registry = new MeltTapeAddonRegistry();
		MeltTapeAddon addon = new MeltTapeAddon() {
			@Override
			public String addonId() {
				return "card_back_addon";
			}

			@Override
			public String displayName() {
				return "Card Back Addon";
			}

			@Override
			public void onRegister(MeltTapeAddonRegistrar registrar) {
				registrar.registerCardBackSectionProvider(new CardBackSectionProvider() {
					@Override
					public String sectionId() {
						return "late_section";
					}

					@Override
					public String titleTranslationKey() {
						return "addon.late";
					}

					@Override
					public int order() {
						return 200;
					}

					@Override
					public List<SectionRow> buildRows(ScrapbookEntryMetadata entry, CanvasWidget widget) {
						return List.of(new SectionRow("K", "V"));
					}
				});
				registrar.registerCardBackSectionProvider(new CardBackSectionProvider() {
					@Override
					public String sectionId() {
						return "early_section";
					}

					@Override
					public String titleTranslationKey() {
						return "addon.early";
					}

					@Override
					public int order() {
						return 10;
					}

					@Override
					public List<SectionRow> buildRows(ScrapbookEntryMetadata entry, CanvasWidget widget) {
						return List.of(new SectionRow("A", "B", 0xFF38BDF8));
					}
				});
			}
		};

		registry.registerAddon(addon);
		List<CardBackSectionProvider> providers = registry.cardBackProviders();
		assertEquals(2, providers.size());
		assertEquals("early_section", providers.get(0).sectionId());
		assertEquals("late_section", providers.get(1).sectionId());

		MeltTapeAddon duplicateSectionAddon = new MeltTapeAddon() {
			@Override
			public String addonId() {
				return "dup_section_addon";
			}

			@Override
			public String displayName() {
				return "Dup";
			}

			@Override
			public void onRegister(MeltTapeAddonRegistrar registrar) {
				registrar.registerCardBackSectionProvider(new CardBackSectionProvider() {
					@Override
					public String sectionId() {
						return "early_section";
					}

					@Override
					public String titleTranslationKey() {
						return "addon.dup";
					}

					@Override
					public List<SectionRow> buildRows(ScrapbookEntryMetadata entry, CanvasWidget widget) {
						return List.of();
					}
				});
			}
		};
		assertThrows(IllegalArgumentException.class, () -> registry.registerAddon(duplicateSectionAddon));
	}

	@Test
	void disablesAndReEnablesAddonComponentsWithoutAffectingBuiltIns() {
		MeltTapeAddonRegistry registry = new MeltTapeAddonRegistry();
		registry.registerBuiltInExporter(new MediaExporter() {
			@Override
			public String formatId() {
				return "builtin_png";
			}

			@Override
			public String fileExtension() {
				return "png";
			}

			@Override
			public boolean isAvailable() {
				return true;
			}

			@Override
			public void export(Path sourceSbClip, Path targetFile) {
			}
		});

		MeltTapeAddon toggleAddon = new MeltTapeAddon() {
			@Override
			public String addonId() {
				return "toggle_addon";
			}

			@Override
			public String displayName() {
				return "Toggle Addon";
			}

			@Override
			public void onRegister(MeltTapeAddonRegistrar registrar) {
				registrar.registerWidgetType(
						new WidgetTypeDescriptor("toggle_widget", "addon.toggle", 32, 32, false, false));
				registrar.registerTimelineFilter(new TimelineFilterContributor() {
					@Override
					public String filterId() {
						return "toggle_filter";
					}

					@Override
					public boolean matches(ScrapbookEntryMetadata entry, String queryToken) {
						return false;
					}
				});
				registrar.registerCardBackSectionProvider(new CardBackSectionProvider() {
					@Override
					public String sectionId() {
						return "toggle_section";
					}

					@Override
					public String titleTranslationKey() {
						return "addon.section";
					}

					@Override
					public List<SectionRow> buildRows(ScrapbookEntryMetadata entry, CanvasWidget widget) {
						return List.of(new SectionRow("A", "B"));
					}
				});
			}
		};

		registry.registerAddon(toggleAddon);
		assertEquals(1, registry.addonSummaries().size());
		MeltTapeAddonRegistry.AddonSummary summary = registry.addonSummaries().get(0);
		assertTrue(summary.enabled());
		assertEquals(1, summary.widgetCount());
		assertEquals(1, summary.filterCount());
		assertEquals(1, summary.cardBackSectionCount());

		registry.setAddonEnabled("toggle_addon", false);
		assertTrue(registry.findWidgetType("toggle_widget").isEmpty());
		assertTrue(registry.findWidgetType("photo").isPresent());
		assertEquals(0, registry.timelineFilters().size());
		assertEquals(0, registry.cardBackProviders().size());
		assertEquals(1, registry.exporters().size());

		registry.setAddonEnabled("toggle_addon", true);
		assertTrue(registry.findWidgetType("toggle_widget").isPresent());
		assertEquals(1, registry.timelineFilters().size());
		assertEquals(1, registry.cardBackProviders().size());
	}

	@Test
	void widgetContextActionsRespectEnableDisableAndDuplicateRejection() {
		MeltTapeAddonRegistry registry = new MeltTapeAddonRegistry();
		WidgetContextActionContributor action = new WidgetContextActionContributor() {
			@Override
			public String actionId() {
				return "custom_widget_action";
			}

			@Override
			public String labelTranslationKey() {
				return "custom.widget.action";
			}

			@Override
			public boolean isAvailable(AlbumSessionController controller, int pageIndex, CanvasWidget widget) {
				return widget != null;
			}

			@Override
			public void execute(AlbumSessionController controller, int pageIndex, CanvasWidget widget) {
			}
		};

		registry.registerAddon(new MeltTapeAddon() {
			@Override
			public String addonId() {
				return "widget_action_addon";
			}

			@Override
			public String displayName() {
				return "Widget Action Addon";
			}

			@Override
			public void onRegister(MeltTapeAddonRegistrar registrar) {
				registrar.registerWidgetContextAction(action);
			}
		});

		assertEquals(1, registry.widgetContextActions().size());
		assertEquals("custom_widget_action", registry.widgetContextActions().get(0).actionId());

		registry.setAddonEnabled("widget_action_addon", false);
		assertTrue(registry.widgetContextActions().isEmpty());

		registry.setAddonEnabled("widget_action_addon", true);
		assertEquals(1, registry.widgetContextActions().size());

		assertThrows(IllegalArgumentException.class, () -> registry.registerAddon(new MeltTapeAddon() {
			@Override
			public String addonId() {
				return "duplicate_action_addon";
			}

			@Override
			public String displayName() {
				return "Duplicate Action Addon";
			}

			@Override
			public void onRegister(MeltTapeAddonRegistrar registrar) {
				registrar.registerWidgetContextAction(action);
			}
		}));
	}
}
