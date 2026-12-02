package com.melttape.core.storage;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Named, pinned story collection grouping scrapbook entries across worlds and instances.
 */
public final class StoryCollection {
	public String id = "";
	public String title = "";
	public String coverEntryId = "";
	public int accentHex = 0xFF5A9DF2;
	public long createdEpochMs = 0L;
	public String coverStyle = "";
	public String paperStyle = "";
	public String musicTrackId = "";
	public List<String> entryIds = new ArrayList<>();

	public StoryCollection() {
	}

	public StoryCollection(
			String id,
			String title,
			String coverEntryId,
			int accentHex,
			long createdEpochMs,
			List<String> entryIds) {
		this.id = id;
		this.title = title;
		this.coverEntryId = coverEntryId;
		this.accentHex = accentHex;
		this.createdEpochMs = createdEpochMs;
		this.entryIds = entryIds != null ? new ArrayList<>(entryIds) : new ArrayList<>();
		sanitize();
	}

	public void sanitize() {
		this.id = this.id == null ? "" : this.id.trim();
		this.title = this.title == null ? "" : this.title.trim();
		this.coverEntryId = this.coverEntryId == null ? "" : this.coverEntryId.trim();
		this.coverStyle = this.coverStyle == null ? "" : this.coverStyle.trim();
		this.paperStyle = this.paperStyle == null ? "" : this.paperStyle.trim();
		this.musicTrackId = this.musicTrackId == null ? "" : this.musicTrackId.trim();
		if (this.createdEpochMs < 0L) {
			this.createdEpochMs = 0L;
		}
		Set<String> unique = new LinkedHashSet<>();
		if (this.entryIds != null) {
			for (String entryId : this.entryIds) {
				if (entryId != null) {
					String trimmed = entryId.trim();
					if (!trimmed.isEmpty()) {
						unique.add(trimmed);
					}
				}
			}
		}
		this.entryIds = new ArrayList<>(unique);
	}
}
