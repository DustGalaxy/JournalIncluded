package com.melttape.api;

/**
 * Describes a widget type that can be placed onto a scrapbook page.
 */
public record WidgetTypeDescriptor(
		String typeId,
		String displayNameKey,
		int defaultWidth,
		int defaultHeight,
		boolean rotatable,
		boolean scalable) {

	public WidgetTypeDescriptor {
		if (typeId == null || typeId.isBlank()) {
			throw new IllegalArgumentException("typeId must not be blank");
		}
		if (displayNameKey == null || displayNameKey.isBlank()) {
			throw new IllegalArgumentException("displayNameKey must not be blank");
		}
		if (defaultWidth <= 0 || defaultHeight <= 0) {
			throw new IllegalArgumentException("defaultWidth and defaultHeight must be positive");
		}
		typeId = typeId.trim();
		displayNameKey = displayNameKey.trim();
	}
}
