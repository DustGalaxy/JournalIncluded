package com.melttape.api;

import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import java.util.List;

/**
 * Extension point allowing addons to contribute structured rows to the postcard back
 * of {@code photo} and {@code clip} widgets.
 */
public interface CardBackSectionProvider {
	/**
	 * A single labeled row rendered on the card back.
	 * Pass {@code accentColor == 0} to use the active paper theme's default ink color.
	 */
	record SectionRow(String label, String value, int accentColor) {
		public SectionRow {
			label = label == null ? "" : label.trim();
			value = value == null ? "" : value.trim();
		}

		public SectionRow(String label, String value) {
			this(label, value, 0);
		}
	}

	String sectionId();

	String titleTranslationKey();

	List<SectionRow> buildRows(ScrapbookEntryMetadata entry, CanvasWidget widget);

	default int order() {
		return 100;
	}
}
