package com.melttape.api;

import com.melttape.core.scrapbook.ItemBadgeStyle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Central registry for built-in and addon-contributed widget types, timeline filters, and media exporters.
 */
public final class MeltTapeAddonRegistry {
	public record AddonSummary(
			String addonId,
			String displayName,
			boolean enabled,
			int widgetCount,
			int filterCount,
			int exporterCount,
			int stickerPackCount,
			int badgeStyleCount,
			int cardBackSectionCount,
			int captureMetadataCount,
			int pageActionCount) {
	}

	private record AddonOwnership(
			Set<String> widgetIds,
			Set<String> filterIds,
			Set<String> exporterIds,
			Set<String> stickerPackIds,
			Set<String> badgeStyleIds,
			Set<String> cardBackSectionIds,
			Set<String> captureMetadataIds,
			Set<String> pageActionIds,
			Set<String> widgetActionIds) {
	}

	private final Map<String, MeltTapeAddon> addons = new LinkedHashMap<>();
	private final Map<String, AddonOwnership> ownership = new LinkedHashMap<>();
	private final Set<String> disabledAddonIds = new LinkedHashSet<>();
	private final Map<String, WidgetTypeDescriptor> widgetTypes = new LinkedHashMap<>();
	private final Map<String, TimelineFilterContributor> timelineFilters = new LinkedHashMap<>();
	private final Map<String, MediaExporter> exporters = new LinkedHashMap<>();
	private final Map<String, StickerPackDescriptor> stickerPacks = new LinkedHashMap<>();
	private final Map<String, ItemBadgeStyle> itemBadgeStyles = new LinkedHashMap<>();
	private final Map<String, CardBackSectionProvider> cardBackProviders = new LinkedHashMap<>();
	private final Map<String, CaptureMetadataContributor> captureMetadataContributors = new LinkedHashMap<>();
	private final Map<String, PageContextActionContributor> pageContextActions = new LinkedHashMap<>();
	private final Map<String, WidgetContextActionContributor> widgetContextActions = new LinkedHashMap<>();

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
		Map<String, CaptureMetadataContributor> stagedCaptureMeta = new LinkedHashMap<>();
		Map<String, PageContextActionContributor> stagedPageActions = new LinkedHashMap<>();
		Map<String, WidgetContextActionContributor> stagedWidgetActions = new LinkedHashMap<>();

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

			@Override
			public void registerCaptureMetadataContributor(CaptureMetadataContributor contributor) {
				if (contributor == null) {
					throw new IllegalArgumentException("CaptureMetadataContributor must not be null");
				}
				String id = requireNonBlank(contributor.contributorId(), "contributorId");
				if (captureMetadataContributors.containsKey(id) || stagedCaptureMeta.containsKey(id)) {
					throw new IllegalArgumentException("Duplicate capture metadata contributorId: " + id);
				}
				stagedCaptureMeta.put(id, contributor);
			}

			@Override
			public void registerPageContextAction(PageContextActionContributor action) {
				if (action == null) {
					throw new IllegalArgumentException("PageContextActionContributor must not be null");
				}
				String id = requireNonBlank(action.actionId(), "actionId");
				if (pageContextActions.containsKey(id) || stagedPageActions.containsKey(id)) {
					throw new IllegalArgumentException("Duplicate page context actionId: " + id);
				}
				stagedPageActions.put(id, action);
			}

			@Override
			public void registerWidgetContextAction(WidgetContextActionContributor action) {
				if (action == null) {
					throw new IllegalArgumentException("WidgetContextActionContributor must not be null");
				}
				String id = requireNonBlank(action.actionId(), "actionId");
				if (widgetContextActions.containsKey(id) || stagedWidgetActions.containsKey(id)) {
					throw new IllegalArgumentException("Duplicate widget context actionId: " + id);
				}
				stagedWidgetActions.put(id, action);
			}
		};

		addon.onRegister(registrar);

		this.addons.put(addonId, addon);
		this.ownership.put(addonId, new AddonOwnership(
				Set.copyOf(stagedWidgets.keySet()),
				Set.copyOf(stagedFilters.keySet()),
				Set.copyOf(stagedExporters.keySet()),
				Set.copyOf(stagedStickerPacks.keySet()),
				Set.copyOf(stagedBadgeStyles.keySet()),
				Set.copyOf(stagedCardBackProviders.keySet()),
				Set.copyOf(stagedCaptureMeta.keySet()),
				Set.copyOf(stagedPageActions.keySet()),
				Set.copyOf(stagedWidgetActions.keySet())));
		this.widgetTypes.putAll(stagedWidgets);
		this.timelineFilters.putAll(stagedFilters);
		this.exporters.putAll(stagedExporters);
		this.stickerPacks.putAll(stagedStickerPacks);
		this.itemBadgeStyles.putAll(stagedBadgeStyles);
		this.cardBackProviders.putAll(stagedCardBackProviders);
		this.captureMetadataContributors.putAll(stagedCaptureMeta);
		this.pageContextActions.putAll(stagedPageActions);
		this.widgetContextActions.putAll(stagedWidgetActions);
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

	public synchronized void setDisabledAddons(Collection<String> ids) {
		this.disabledAddonIds.clear();
		if (ids != null) {
			for (String id : ids) {
				if (id != null && !id.isBlank()) {
					this.disabledAddonIds.add(id.trim());
				}
			}
		}
	}

	public synchronized boolean isAddonEnabled(String addonId) {
		if (addonId == null || addonId.isBlank()) {
			return false;
		}
		return !this.disabledAddonIds.contains(addonId.trim());
	}

	public synchronized void setAddonEnabled(String addonId, boolean enabled) {
		if (addonId == null || addonId.isBlank()) {
			return;
		}
		String trimmed = addonId.trim();
		if (enabled) {
			this.disabledAddonIds.remove(trimmed);
		} else {
			this.disabledAddonIds.add(trimmed);
		}
	}

	public synchronized List<AddonSummary> addonSummaries() {
		List<AddonSummary> list = new ArrayList<>();
		for (Map.Entry<String, MeltTapeAddon> entry : this.addons.entrySet()) {
			String id = entry.getKey();
			MeltTapeAddon addon = entry.getValue();
			AddonOwnership own = this.ownership.get(id);
			list.add(new AddonSummary(
					id,
					addon.displayName(),
					isAddonEnabled(id),
					own != null ? own.widgetIds().size() : 0,
					own != null ? own.filterIds().size() : 0,
					own != null ? own.exporterIds().size() : 0,
					own != null ? own.stickerPackIds().size() : 0,
					own != null ? own.badgeStyleIds().size() : 0,
					own != null ? own.cardBackSectionIds().size() : 0,
					own != null ? own.captureMetadataIds().size() : 0,
					own != null ? own.pageActionIds().size() : 0));
		}
		return Collections.unmodifiableList(list);
	}

	private boolean isWidgetEnabled(String widgetId) {
		return isComponentEnabled(widgetId, AddonOwnership::widgetIds);
	}

	private boolean isFilterEnabled(String filterId) {
		return isComponentEnabled(filterId, AddonOwnership::filterIds);
	}

	private boolean isExporterEnabled(String formatId) {
		return isComponentEnabled(formatId, AddonOwnership::exporterIds);
	}

	private boolean isStickerPackEnabled(String packId) {
		return isComponentEnabled(packId, AddonOwnership::stickerPackIds);
	}

	private boolean isBadgeStyleEnabled(String styleId) {
		return isComponentEnabled(styleId, AddonOwnership::badgeStyleIds);
	}

	private boolean isCardBackSectionEnabled(String sectionId) {
		return isComponentEnabled(sectionId, AddonOwnership::cardBackSectionIds);
	}

	private boolean isCaptureMetadataEnabled(String contributorId) {
		return isComponentEnabled(contributorId, AddonOwnership::captureMetadataIds);
	}

	private boolean isPageActionEnabled(String actionId) {
		return isComponentEnabled(actionId, AddonOwnership::pageActionIds);
	}

	private boolean isWidgetActionEnabled(String actionId) {
		return isComponentEnabled(actionId, AddonOwnership::widgetActionIds);
	}

	private boolean isComponentEnabled(
			String componentId,
			java.util.function.Function<AddonOwnership, Set<String>> extractor) {
		if (this.disabledAddonIds.isEmpty()) {
			return true;
		}
		for (String disabledId : this.disabledAddonIds) {
			AddonOwnership own = this.ownership.get(disabledId);
			if (own != null && extractor.apply(own).contains(componentId)) {
				return false;
			}
		}
		return true;
	}

	public synchronized Collection<WidgetTypeDescriptor> widgetTypes() {
		List<WidgetTypeDescriptor> result = new ArrayList<>();
		for (WidgetTypeDescriptor d : this.widgetTypes.values()) {
			if (isWidgetEnabled(d.typeId())) {
				result.add(d);
			}
		}
		return Collections.unmodifiableList(result);
	}

	public synchronized Optional<WidgetTypeDescriptor> findWidgetType(String typeId) {
		if (typeId == null) {
			return Optional.empty();
		}
		String trimmed = typeId.trim();
		if (!isWidgetEnabled(trimmed)) {
			return Optional.empty();
		}
		return Optional.ofNullable(this.widgetTypes.get(trimmed));
	}

	public synchronized Collection<TimelineFilterContributor> timelineFilters() {
		List<TimelineFilterContributor> result = new ArrayList<>();
		for (TimelineFilterContributor f : this.timelineFilters.values()) {
			if (isFilterEnabled(f.filterId())) {
				result.add(f);
			}
		}
		return Collections.unmodifiableList(result);
	}

	public synchronized Collection<MediaExporter> exporters() {
		List<MediaExporter> result = new ArrayList<>();
		for (MediaExporter e : this.exporters.values()) {
			if (isExporterEnabled(e.formatId())) {
				result.add(e);
			}
		}
		return Collections.unmodifiableList(result);
	}

	public synchronized Collection<MeltTapeAddon> registeredAddons() {
		return Collections.unmodifiableList(new java.util.ArrayList<>(this.addons.values()));
	}

	public synchronized Collection<StickerPackDescriptor> stickerPacks() {
		List<StickerPackDescriptor> result = new ArrayList<>();
		for (StickerPackDescriptor p : this.stickerPacks.values()) {
			if (isStickerPackEnabled(p.packId())) {
				result.add(p);
			}
		}
		return Collections.unmodifiableList(result);
	}

	public synchronized Collection<ItemBadgeStyle> itemBadgeStyles() {
		List<ItemBadgeStyle> result = new ArrayList<>();
		for (ItemBadgeStyle s : this.itemBadgeStyles.values()) {
			if (isBadgeStyleEnabled(s.id())) {
				result.add(s);
			}
		}
		return Collections.unmodifiableList(result);
	}

	public synchronized List<CardBackSectionProvider> cardBackProviders() {
		List<CardBackSectionProvider> list = new ArrayList<>();
		for (CardBackSectionProvider p : this.cardBackProviders.values()) {
			if (isCardBackSectionEnabled(p.sectionId())) {
				list.add(p);
			}
		}
		list.sort(Comparator.comparingInt(CardBackSectionProvider::order));
		return Collections.unmodifiableList(list);
	}

	public synchronized List<CaptureMetadataContributor> captureMetadataContributors() {
		List<CaptureMetadataContributor> list = new ArrayList<>();
		for (CaptureMetadataContributor c : this.captureMetadataContributors.values()) {
			if (isCaptureMetadataEnabled(c.contributorId())) {
				list.add(c);
			}
		}
		return Collections.unmodifiableList(list);
	}

	public synchronized List<PageContextActionContributor> pageContextActions() {
		List<PageContextActionContributor> list = new ArrayList<>();
		for (PageContextActionContributor a : this.pageContextActions.values()) {
			if (isPageActionEnabled(a.actionId())) {
				list.add(a);
			}
		}
		return Collections.unmodifiableList(list);
	}

	public synchronized List<WidgetContextActionContributor> widgetContextActions() {
		List<WidgetContextActionContributor> list = new ArrayList<>();
		for (WidgetContextActionContributor a : this.widgetContextActions.values()) {
			if (isWidgetActionEnabled(a.actionId())) {
				list.add(a);
			}
		}
		return Collections.unmodifiableList(list);
	}

	private static String requireNonBlank(String value, String fieldName) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(fieldName + " must not be blank");
		}
		return value.trim();
	}
}
