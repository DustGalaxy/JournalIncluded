package com.melttape.api;

import com.melttape.core.scrapbook.ItemBadgeStyle;

/**
 * Registrar passed to {@link MeltTapeAddon#onRegister(MeltTapeAddonRegistrar)}.
 */
public interface MeltTapeAddonRegistrar {
	void registerWidgetType(WidgetTypeDescriptor descriptor);

	void registerTimelineFilter(TimelineFilterContributor filter);

	void registerExporter(MediaExporter exporter);

	default void registerStickerPack(StickerPackDescriptor pack) {
	}

	default void registerItemBadgeStyle(ItemBadgeStyle style) {
	}

	default void registerCardBackSectionProvider(CardBackSectionProvider provider) {
	}

	default void registerCaptureMetadataContributor(CaptureMetadataContributor contributor) {
	}

	default void registerPageContextAction(PageContextActionContributor action) {
	}

	default void registerWidgetContextAction(WidgetContextActionContributor action) {
	}
}
