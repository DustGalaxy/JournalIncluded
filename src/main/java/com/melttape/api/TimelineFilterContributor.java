package com.melttape.api;

import com.melttape.core.storage.ScrapbookEntryMetadata;

/**
 * Contributes custom search/filter matching logic to the Melt Tape Timeline.
 */
public interface TimelineFilterContributor {
	String filterId();

	boolean matches(ScrapbookEntryMetadata entry, String queryToken);
}
