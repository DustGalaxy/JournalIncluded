package com.melttape.core.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.melttape.core.scrapbook.PipNoteData;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistent store for the diegetic "Desk Notes Pile" ({@code ~/MeltTape/desk_notes.json}):
 * loose books and signs quickly captured in-world to paste into a Story Book later.
 */
public final class DeskNotesPile {
	public static final int MAX_NOTES = 40;
	private static final long DEDUP_WINDOW_MS = 3_000L;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public static final class DeskNote {
		public String id = "";
		public long capturedEpochMs = 0L;
		public String worldName = "";
		public Map<String, String> properties = new LinkedHashMap<>();

		public DeskNote() {
		}

		public DeskNote(String id, long capturedEpochMs, String worldName, Map<String, String> properties) {
			this.id = id;
			this.capturedEpochMs = capturedEpochMs;
			this.worldName = worldName == null ? "" : worldName;
			this.properties = properties == null ? new LinkedHashMap<>() : new LinkedHashMap<>(properties);
		}

		public PipNoteData toPipNoteData() {
			return PipNoteData.fromProperties(this.properties);
		}
	}

	private static final class StoreFile {
		int version = 1;
		List<DeskNote> notes = new ArrayList<>();
	}

	private final Path filePath;
	private final List<DeskNote> notes = new ArrayList<>();

	public DeskNotesPile(Path filePath) {
		this.filePath = filePath;
	}

	public synchronized void load() {
		this.notes.clear();
		if (this.filePath == null || !Files.isRegularFile(this.filePath)) {
			return;
		}
		try {
			String raw = Files.readString(this.filePath, StandardCharsets.UTF_8);
			StoreFile parsed = GSON.fromJson(raw, StoreFile.class);
			if (parsed != null && parsed.notes != null) {
				for (DeskNote note : parsed.notes) {
					if (note != null && note.properties != null && !note.properties.isEmpty()) {
						if (note.id == null || note.id.isBlank()) {
							note.id = "dn_" + UUID.randomUUID().toString().substring(0, 8);
						}
						this.notes.add(note);
					}
				}
			}
		} catch (IOException | RuntimeException ignored) {
			// Safe fallback on corrupt/empty file
		}
	}

	public synchronized void save() {
		if (this.filePath == null) {
			return;
		}
		try {
			Path parent = this.filePath.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			StoreFile store = new StoreFile();
			store.notes = new ArrayList<>(this.notes);
			String json = GSON.toJson(store);
			Path tmp = Files.createTempFile(parent, "desk_notes.", ".tmp");
			try {
				Files.writeString(tmp, json, StandardCharsets.UTF_8);
				Files.move(tmp, this.filePath, StandardCopyOption.REPLACE_EXISTING);
			} finally {
				Files.deleteIfExists(tmp);
			}
		} catch (IOException ignored) {
			// Best-effort persistence
		}
	}

	public synchronized DeskNote addNote(PipNoteData data, String worldName, long nowMs) {
		if (data == null) {
			return null;
		}
		String fp = data.contentFingerprint();
		if (!this.notes.isEmpty()) {
			DeskNote top = this.notes.get(0);
			if (Math.abs(nowMs - top.capturedEpochMs) <= DEDUP_WINDOW_MS
					&& fp.equals(top.toPipNoteData().contentFingerprint())) {
				return top;
			}
		}
		String id = "dn_" + Long.toHexString(nowMs) + "_" + UUID.randomUUID().toString().substring(0, 4);
		DeskNote created = new DeskNote(id, nowMs, worldName, data.withCollapsed(false).toProperties());
		this.notes.add(0, created);
		while (this.notes.size() > MAX_NOTES) {
			this.notes.remove(this.notes.size() - 1);
		}
		save();
		return created;
	}

	public synchronized boolean removeNote(String id) {
		if (id == null || id.isBlank()) {
			return false;
		}
		boolean removed = this.notes.removeIf(n -> id.equals(n.id));
		if (removed) {
			save();
		}
		return removed;
	}

	public synchronized List<DeskNote> notes() {
		return Collections.unmodifiableList(new ArrayList<>(this.notes));
	}

	public synchronized int size() {
		return this.notes.size();
	}

	public synchronized void clear() {
		this.notes.clear();
		save();
	}
}
