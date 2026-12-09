package com.melttape.core.capture;

import com.melttape.core.scrapbook.InkStampCatalog;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java thread-safe ring buffer for recent in-game chat lines,
 * formatting-code stripping, and serialization into moment metadata.
 */
public final class ChatQuoteBuffer {
	public static final int MAX_BUFFER_LINES = 12;
	public static final int MAX_SNAPSHOT_LINES = 5;
	public static final long FRESH_WINDOW_MS = 120_000L;
	public static final int MAX_TEXT_LENGTH = 140;
	public static final int DEFAULT_ACCENT_COLOR = 0xFFD97706;

	public static final int[] QUOTE_ACCENTS = {
		0xFFD97706, // Amber
		0xFF0284C7, // Cyan
		0xFF059669, // Emerald
		0xFFE11D48, // Rose
		0xFF7C3AED, // Violet
		0xFF475569  // Slate
	};

	public record ChatLine(long epochMs, String sender, String text) {
		public String displayCompact() {
			if (this.sender != null && !this.sender.isBlank()) {
				return "<" + this.sender + "> " + this.text;
			}
			return this.text;
		}
	}

	private final Deque<ChatLine> lines = new ArrayDeque<>();

	public synchronized void recordMessage(long epochMs, String rawText, String optionalSender) {
		String cleaned = stripFormatting(rawText);
		if (cleaned.isEmpty()) {
			return;
		}
		String sender = stripFormatting(optionalSender);
		String body = cleaned;

		if (sender.isEmpty() && body.startsWith("<")) {
			int closeIdx = body.indexOf('>');
			if (closeIdx > 1 && closeIdx <= 32 && closeIdx + 1 < body.length()) {
				String parsedSender = body.substring(1, closeIdx).trim();
				String rest = body.substring(closeIdx + 1).trim();
				if (!parsedSender.isEmpty() && !rest.isEmpty() && !parsedSender.contains(" ")) {
					sender = parsedSender;
					body = rest;
				}
			}
		}

		if (body.length() > MAX_TEXT_LENGTH) {
			body = body.substring(0, MAX_TEXT_LENGTH - 3) + "...";
		}
		this.lines.addLast(new ChatLine(epochMs, sender, body));
		while (this.lines.size() > MAX_BUFFER_LINES) {
			this.lines.removeFirst();
		}
	}

	public synchronized List<ChatLine> recentSnapshot(long nowEpochMs, int maxCount) {
		if (this.lines.isEmpty() || maxCount <= 0) {
			return List.of();
		}
		List<ChatLine> fresh = new ArrayList<>();
		for (ChatLine line : this.lines) {
			if (nowEpochMs - line.epochMs() <= FRESH_WINDOW_MS) {
				fresh.add(line);
			}
		}
		if (fresh.size() <= maxCount) {
			return List.copyOf(fresh);
		}
		return List.copyOf(fresh.subList(fresh.size() - maxCount, fresh.size()));
	}

	public synchronized void clear() {
		this.lines.clear();
	}

	public static String stripFormatting(String raw) {
		if (raw == null || raw.isEmpty()) {
			return "";
		}
		StringBuilder sb = new StringBuilder(raw.length());
		for (int i = 0; i < raw.length(); i++) {
			char ch = raw.charAt(i);
			if (ch == '\u00A7' && i + 1 < raw.length()) {
				i++;
				continue;
			}
			if (ch == '\n' || ch == '\r' || ch == '\t') {
				sb.append(' ');
			} else {
				sb.append(ch);
			}
		}
		return sb.toString().replaceAll("\\s+", " ").trim();
	}

	public static String encodeLines(List<ChatLine> lines) {
		if (lines == null || lines.isEmpty()) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		for (ChatLine line : lines) {
			if (line == null || line.text() == null || line.text().isBlank()) {
				continue;
			}
			if (!sb.isEmpty()) {
				sb.append('\n');
			}
			String safeSender = stripFormatting(line.sender());
			String safeText = stripFormatting(line.text());
			sb.append(safeSender).append('\t').append(safeText);
		}
		return sb.toString();
	}

	public static List<ChatLine> decodeLines(String raw) {
		if (raw == null || raw.isBlank()) {
			return List.of();
		}
		String[] rows = raw.split("\\R");
		List<ChatLine> result = new ArrayList<>(rows.length);
		for (String row : rows) {
			if (row == null || row.isBlank()) {
				continue;
			}
			int tab = row.indexOf('\t');
			if (tab >= 0) {
				String sender = row.substring(0, tab).trim();
				String text = row.substring(tab + 1).trim();
				if (!text.isEmpty()) {
					result.add(new ChatLine(0L, sender, text));
				}
			} else {
				result.add(new ChatLine(0L, "", row.trim()));
			}
		}
		return List.copyOf(result);
	}

	public static int nextAccentColor(int currentRgb) {
		int opaque = currentRgb | 0xFF000000;
		for (int i = 0; i < QUOTE_ACCENTS.length; i++) {
			if (QUOTE_ACCENTS[i] == opaque) {
				return QUOTE_ACCENTS[(i + 1) % QUOTE_ACCENTS.length];
			}
		}
		return QUOTE_ACCENTS[0];
	}

	public static Map<String, String> buildQuoteWidgetProps(String sender, String text, int accentRgb) {
		Map<String, String> props = new LinkedHashMap<>();
		props.put("text", text != null ? text.trim() : "");
		if (sender != null && !sender.isBlank()) {
			props.put("sender", sender.trim());
		}
		props.put("accentColor", InkStampCatalog.formatHexRgb(accentRgb));
		return props;
	}
}
