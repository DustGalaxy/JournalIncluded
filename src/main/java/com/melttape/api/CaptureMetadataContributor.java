package com.melttape.api;

import java.util.Map;

/**
 * Extension point allowing addons to attach custom key/value metadata fields
 * to newly captured photos and clips ({@code ScrapbookEntryMetadata#extraFields}).
 */
public interface CaptureMetadataContributor {
	String contributorId();

	void populateExtraFields(Map<String, String> extraFields);
}
