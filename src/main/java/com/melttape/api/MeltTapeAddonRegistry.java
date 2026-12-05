package com.melttape.api;

import com.melttape.core.scrapbook.ItemBadgeStyle;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Central registry for built-in and addon-contributed widget types, timeline filters, and media exporters.
 */
public final class MeltTapeAddonRegistry {
	private final Map<String, MeltTapeAddon> addons = new LinkedHashMap<>();
	private final Map<String, WidgetTypeDescriptor> widgetTypes = new LinkedHashMap<>();
	private final Map<String, TimelineFilterContributor> timelineFilters = new LinkedHashMap<>();
	private final Map<String, MediaExporter> exporters = new LinkedHashMap<>();
	private final Map<String, StickerPackDescriptor> stickerPacks = new LinkedHashMap<>();
	private final Map<String, ItemBadgeStyle> itemBadgeStyles = new LinkedHashMap<>();
	private final Map<String, CardBackSectionProvider> cardBackProviders = new LinkedHashMap<>();

	public MeltTapeAddonRegistry() {
		registerBuiltInWidgetTypes();
	}

	private void registerBuiltInWidgetTypes() {
		registerWidgetTypeInternal(new WidgetTypeDescriptor("photo", "melt_tape.widget.photo", 180, 120, true, true));
		registerWidgetTypeInternal(new WidgetTypeDescriptor("clip", "melt_tape.widget.clip", 200, 120, true, true));
		registerWidgetTypeInternal(new WidgetTypeDescriptor("text", "melt_tape.widget.text", 160, 64, true, true));
		registerWidgetTypeInternal(new WidgetTypeDescriptor("sticker", "melt_tape.widget.sticker", 64, 64, true, true));
		registerWidgetTypeInternal(new WidgetTypeDescriptor("item_chip", "melt_tape.widget.item_chip", 96, 28, false, true));
		registerWidgetTypeInternal(new WidgetTypeDescriptor("pip_note", "melt_tape.widget.pip_note", 140, 110, false, true));
		registerWidgetTypeInternal(new WidgetTypeDescriptor("skin_badge", "melt_tape.widget.skin_badge", 56, 72, false, false));
	}

	/**
	 * Validates and registers an addon and all components it exposes through its registrar.
	 */
	public synchronized void registerAddon(MeltTapeAddon addon) {
		if (addon == null) {
			throw new IllegalArgumentException("addon must not be null");
		}
		String addonId = requireNonBlank(addon.addonId(), "addonId");
		String displayName = requireNonBlank(addon.displayName(), "displayName");
		if (displayName.isEmpty()) {
			throw new IllegalArgumentException("displayName must not be blank");
		}
		if (this.addons.containsKey(addonId)) {
			throw new IllegalArgumentException("Duplicate addonId: " + addonId);
		}

		// Stage registrations into temporary collections so a failing addon never leaves partial state.
		Map<String, WidgetTypeDescriptor> stagedWidgets = new LinkedHashMap<>();
		Map<String, TimelineFilterContributor> stagedFilters = new LinkedHashMap<>();
		Map<String, MediaExporter> stagedExporters = new LinkedHashMap<>();
		Map<String, StickerPackDescriptor> stagedStickerPacks = new LinkedHashMap<>();
		Map<String, ItemBadgeStyle> stagedBadgeStyles = new LinkedHashMap<>();
		Map<String, CardBackSectionProvider> stagedCardBackProviders = new LinkedHashMap<>();

		MeltTapeAddonRegistrar registrar = new MeltTapeAddonRegistrar() {
			@Override
			public void registerWidgetType(WidgetTypeDescriptor descriptor) {
				if (descriptor == null) {
					throw new IllegalArgumentException("WidgetTypeDescriptor must not be null");
				}
				String id = descriptor.typeId();
				if (widgetTypes.containsKey(id) || stagedWidgets.containsKey(id)) {
					throw new IllegalArgumentException("Duplicate widget typeId: " + id);
				}
				stagedWidgets.put(id, descriptor);
			}

			@Override
			public void registerTimelineFilter(TimelineFilterContributor filter) {
				if (filter == null) {
					throw new IllegalArgumentException("TimelineFilterContributor must not be null");
				}
				String id = requireNonBlank(filter.filterId(), "filterId");
				if (timelineFilters.containsKey(id) || stagedFilters.containsKey(id)) {
					throw new IllegalArgumentException("Duplicate timeline filterId: " + id);
				}
				stagedFilters.put(id, filter);
			}

			@Override
			public void registerExporter(MediaExporter exporter) {
				if (exporter == null) {
					throw new IllegalArgumentException("MediaExporter must not be null");
				}
				String id = requireNonBlank(exporter.formatId(), "formatId");
				requireNonBlank(exporter.fileExtension(), "fileExtension");
				if (exporters.containsKey(id) || stagedExporters.containsKey(id)) {
					throw new IllegalArgumentException("Duplicate exporter formatId: " + id);
				}
				stagedExporters.put(id, exporter);
			}

			@Override
			public void registerStickerPack(StickerPackDescriptor pack) {
				if (pack == null) {
					throw new IllegalArgumentException("StickerPackDescriptor must not be null");
				}
				String id = requireNonBlank(pack.packId(), "packId");
				if (stickerPacks.containsKey(id) || stagedStickerPacks.containsKey(id)) {
					throw new IllegalArgumentException("Duplicate sticker packId: " + id);
				}
				stagedStickerPacks.put(id, pack);
			}

			@Override
			public void registerItemBadgeStyle(ItemBadgeStyle style) {
				if (style == null) {
					throw new IllegalArgumentException("ItemBadgeStyle must not be null");
				}
				String id = requireNonBlank(style.id(), "styleId");
				if (ItemBadgeStyle.findBuiltIn(id).isPresent()
						|| itemBadgeStyles.containsKey(id)
						|| stagedBadgeStyles.containsKey(id)) {
					throw new IllegalArgumentException("Duplicate item badge styleId: " + id);
				}
				stagedBadgeStyles.put(id, style);
			}

			@Override
			public void registerCardBackSectionProvider(CardBackSectionProvider provider) {
				if (provider == null) {
					throw new IllegalArgumentException("CardBackSectionProvider must not be null");
				}
				String id = requireNonBlank(provider.sectionId(), "sectionId");
				if (cardBackProviders.containsKey(id) || stagedCardBackProviders.containsKey(id)) {
					throw new IllegalArgumentException("Duplicate card back sectionId: " + id);
				}
				stagedCardBackProviders.put(id, provider);
			}
		};

		addon.onRegister(registrar);

		this.addons.put(addonId, addon);
		this.widgetTypes.putAll(stagedWidgets);
		this.timelineFilters.putAll(stagedFilters);
		this.exporters.putAll(stagedExporters);
		this.stickerPacks.putAll(stagedStickerPacks);
		this.itemBadgeStyles.putAll(stagedBadgeStyles);
		this.cardBackProviders.putAll(stagedCardBackProviders);
	}

	private void registerWidgetTypeInternal(WidgetTypeDescriptor descriptor) {
		if (this.widgetTypes.containsKey(descriptor.typeId())) {
			throw new IllegalArgumentException("Duplicate widget typeId: " + descriptor.typeId());
		}
		this.widgetTypes.put(descriptor.typeId(), descriptor);
	}

	/**
	 * Registers a built-in exporter during mod initialization without requiring an external addon.
	 */
	public synchronized void registerBuiltInExporter(MediaExporter exporter) {
		if (exporter == null) {
			throw new IllegalArgumentException("MediaExporter must not be null");
		}
		String id = requireNonBlank(exporter.formatId(), "formatId");
		requireNonBlank(exporter.fileExtension(), "fileExtension");
		if (this.exporters.containsKey(id)) {
			throw new IllegalArgumentException("Duplicate exporter formatId: " + id);
		}
		this.exporters.put(id, exporter);
	}

	public synchronized Collection<WidgetTypeDescriptor> widgetTypes() {
		return Collections.unmodifiableList(new java.util.ArrayList<>(this.widgetTypes.values()));
	}

	public synchronized Optional<WidgetTypeDescriptor> findWidgetType(String typeId) {
		if (typeId == null) {
			return Optional.empty();
		}
		return Optional.ofNullable(this.widgetTypes.get(typeId.trim()));
	}

	public synchronized Collection<TimelineFilterContributor> timelineFilters() {
		return Collections.unmodifiableList(new java.util.ArrayList<>(this.timelineFilters.values()));
	}

	public synchronized Collection<MediaExporter> exporters() {
		return Collections.unmodifiableList(new java.util.ArrayList<>(this.exporters.values()));
	}

	public synchronized Collection<MeltTapeAddon> registeredAddons() {
		return Collections.unmodifiableList(new java.util.ArrayList<>(this.addons.values()));
	}

	public synchronized Collection<StickerPackDescriptor> stickerPacks() {
		return Collections.unmodifiableCollection(this.stickerPacks.values());
	}

	public synchronized Collection<ItemBadgeStyle> itemBadgeStyles() {
		return Collections.unmodifiableList(new java.util.ArrayList<>(this.itemBadgeStyles.values()));
	}

	public synchronized List<CardBackSectionProvider> cardBackProviders() {
		List<CardBackSectionProvider> list = new java.util.ArrayList<>(this.cardBackProviders.values());
		list.sort(Comparator.comparingInt(CardBackSectionProvider::order));
		return Collections.unmodifiableList(list);
	}

	private static String requireNonBlank(String value, String fieldName) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(fieldName + " must not be blank");
		}
		return value.trim();
	}
}
