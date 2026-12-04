package com.melttape.core.scrapbook;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java structured model for {@code pip_note} widgets (multi-page vanilla Books and
 * double-sided Signs with wood type) with full backwards compatibility with legacy {@code text} fields.
 */
public final class PipNoteData {
	private static final Gson GSON = new Gson();
	private static final Type STRING_LIST_TYPE = new TypeToken<List<String>>() { }.getType();

	public static final String KIND_BOOK = "book";
	public static final String KIND_SIGN = "sign";
	public static final String SIDE_FRONT = "front";
	public static final String SIDE_BACK = "back";

	public record SignWoodPalette(int bgColor, int borderColor, int textColor, int accentColor) {
	}

	private final String kind;
	private final String title;
	private final String author;
	private final List<String> pages;
	private final int currentPage;
	private final String woodType;
	private final List<String> frontLines;
	private final List<String> backLines;
	private final String activeSide;
	private final String coords;
	private final boolean collapsed;

	public PipNoteData(
			String kind,
			String title,
			String author,
			List<String> pages,
			int currentPage,
			String woodType,
			List<String> frontLines,
			List<String> backLines,
			String activeSide,
			String coords,
			boolean collapsed) {
		this.kind = KIND_SIGN.equalsIgnoreCase(kind) ? KIND_SIGN : KIND_BOOK;
		this.title = title == null ? "" : title.trim();
		this.author = author == null ? "" : author.trim();
		List<String> normalizedPages = normalizePages(pages);
		this.pages = List.copyOf(normalizedPages);
		this.currentPage = Math.max(0, Math.min(this.pages.size() - 1, currentPage));
		this.woodType = woodType == null || woodType.isBlank() ? "oak" : woodType.trim().toLowerCase(Locale.ROOT);
		this.frontLines = List.copyOf(normalizeSignLines(frontLines));
		this.backLines = List.copyOf(normalizeSignLines(backLines));
		this.activeSide = SIDE_BACK.equalsIgnoreCase(activeSide) ? SIDE_BACK : SIDE_FRONT;
		this.coords = coords == null ? "" : coords.trim();
		this.collapsed = collapsed;
	}

	public static PipNoteData forBook(String title, String author, List<String> pages, boolean collapsed) {
		return new PipNoteData(
				KIND_BOOK, title, author, pages, 0, "oak",
				List.of("", "", "", ""), List.of("", "", "", ""), SIDE_FRONT, "", collapsed);
	}

	public static PipNoteData forSign(
			String title,
			String woodType,
			List<String> frontLines,
			List<String> backLines,
			String activeSide,
			String coords,
			boolean collapsed) {
		String effectiveTitle = title;
		if (effectiveTitle == null || effectiveTitle.isBlank()) {
			effectiveTitle = firstNonBlankLine(frontLines, backLines);
		}
		return new PipNoteData(
				KIND_SIGN, effectiveTitle, "", List.of(""), 0, woodType,
				frontLines, backLines, activeSide, coords, collapsed);
	}

	public static PipNoteData fromProperties(Map<String, String> props) {
		if (props == null || props.isEmpty()) {
			return forBook("Note", "", List.of(""), false);
		}
		String kind = props.getOrDefault("kind", KIND_BOOK);
		String title = props.getOrDefault("title", "");
		String author = props.getOrDefault("author", "");
		boolean collapsed = "true".equalsIgnoreCase(props.get("collapsed"));
		String legacyText = props.getOrDefault("text", "");

		if (KIND_SIGN.equalsIgnoreCase(kind)) {
			String wood = props.getOrDefault("woodType", "oak");
			List<String> front = parseStringList(props.get("frontLines"));
			List<String> back = parseStringList(props.get("backLines"));
			if (front.isEmpty() && !legacyText.isEmpty()) {
				front = splitLegacySignLines(legacyText);
			}
			String side = props.getOrDefault("activeSide", SIDE_FRONT);
			String coords = props.getOrDefault("coords", "");
			return forSign(title, wood, front, back, side, coords, collapsed);
		}

		List<String> pages = parseStringList(props.get("pagesJson"));
		if (pages.isEmpty()) {
			pages = List.of(legacyText);
		}
		int curPage = parseIntSafe(props.get("currentPage"), 0);
		return new PipNoteData(
				KIND_BOOK, title, author, pages, curPage, "oak",
				List.of("", "", "", ""), List.of("", "", "", ""), SIDE_FRONT, "", collapsed);
	}

	public Map<String, String> toProperties() {
		Map<String, String> map = new LinkedHashMap<>();
		map.put("kind", this.kind);
		map.put("title", this.title);
		map.put("collapsed", Boolean.toString(this.collapsed));
		if (isSign()) {
			map.put("woodType", this.woodType);
			map.put("frontLines", GSON.toJson(this.frontLines));
			map.put("backLines", GSON.toJson(this.backLines));
			map.put("activeSide", this.activeSide);
			if (!this.coords.isEmpty()) {
				map.put("coords", this.coords);
			}
			map.put("text", String.join("\n", activeSignLines()).trim());
		} else {
			if (!this.author.isEmpty()) {
				map.put("author", this.author);
			}
			map.put("pagesJson", GSON.toJson(this.pages));
			map.put("currentPage", Integer.toString(this.currentPage));
			map.put("text", currentPageText());
		}
		return map;
	}

	public boolean isBook() {
		return KIND_BOOK.equals(this.kind);
	}

	public boolean isSign() {
		return KIND_SIGN.equals(this.kind);
	}

	public String kind() {
		return this.kind;
	}

	public String title() {
		return this.title;
	}

	public String displayTitle() {
		if (!this.title.isBlank()) {
			return this.title;
		}
		if (isSign()) {
			String first = firstNonBlankLine(this.frontLines, this.backLines);
			return first.isEmpty() ? "Sign" : first;
		}
		return "Book";
	}

	public String author() {
		return this.author;
	}

	public List<String> pages() {
		return this.pages;
	}

	public int pageCount() {
		return this.pages.size();
	}

	public int currentPage() {
		return this.currentPage;
	}

	public String currentPageText() {
		return this.pages.get(this.currentPage);
	}

	public String woodType() {
		return this.woodType;
	}

	public List<String> frontLines() {
		return this.frontLines;
	}

	public List<String> backLines() {
		return this.backLines;
	}

	public String activeSide() {
		return this.activeSide;
	}

	public boolean isBackSideActive() {
		return SIDE_BACK.equals(this.activeSide);
	}

	public List<String> activeSignLines() {
		return isBackSideActive() ? this.backLines : this.frontLines;
	}

	public boolean hasBackSideText() {
		return hasAnyNonBlank(this.backLines);
	}

	public boolean hasFrontSideText() {
		return hasAnyNonBlank(this.frontLines);
	}

	public String coords() {
		return this.coords;
	}

	public boolean collapsed() {
		return this.collapsed;
	}

	public PipNoteData withCollapsed(boolean collapsed) {
		return new PipNoteData(this.kind, this.title, this.author, this.pages, this.currentPage,
				this.woodType, this.frontLines, this.backLines, this.activeSide, this.coords, collapsed);
	}

	public PipNoteData withTitle(String newTitle) {
		return new PipNoteData(this.kind, newTitle, this.author, this.pages, this.currentPage,
				this.woodType, this.frontLines, this.backLines, this.activeSide, this.coords, this.collapsed);
	}

	public PipNoteData withCurrentPage(int newPage) {
		int clamped = Math.max(0, Math.min(this.pages.size() - 1, newPage));
		return new PipNoteData(this.kind, this.title, this.author, this.pages, clamped,
				this.woodType, this.frontLines, this.backLines, this.activeSide, this.coords, this.collapsed);
	}

	public PipNoteData withCurrentPageText(String text) {
		List<String> updated = new ArrayList<>(this.pages);
		updated.set(this.currentPage, text == null ? "" : text);
		return new PipNoteData(this.kind, this.title, this.author, updated, this.currentPage,
				this.woodType, this.frontLines, this.backLines, this.activeSide, this.coords, this.collapsed);
	}

	public PipNoteData withAddedPage() {
		List<String> updated = new ArrayList<>(this.pages);
		updated.add("");
		return new PipNoteData(this.kind, this.title, this.author, updated, updated.size() - 1,
				this.woodType, this.frontLines, this.backLines, this.activeSide, this.coords, this.collapsed);
	}

	public PipNoteData withRemovedCurrentPage() {
		if (this.pages.size() <= 1) {
			return withCurrentPageText("");
		}
		List<String> updated = new ArrayList<>(this.pages);
		updated.remove(this.currentPage);
		int nextIdx = Math.min(this.currentPage, updated.size() - 1);
		return new PipNoteData(this.kind, this.title, this.author, updated, nextIdx,
				this.woodType, this.frontLines, this.backLines, this.activeSide, this.coords, this.collapsed);
	}

	public PipNoteData withActiveSignText(String rawMultiline) {
		List<String> lines = splitLegacySignLines(rawMultiline == null ? "" : rawMultiline);
		List<String> nextFront = isBackSideActive() ? this.frontLines : lines;
		List<String> nextBack = isBackSideActive() ? lines : this.backLines;
		return new PipNoteData(this.kind, this.title, this.author, this.pages, this.currentPage,
				this.woodType, nextFront, nextBack, this.activeSide, this.coords, this.collapsed);
	}

	public PipNoteData withToggledSignSide() {
		String nextSide = isBackSideActive() ? SIDE_FRONT : SIDE_BACK;
		return new PipNoteData(this.kind, this.title, this.author, this.pages, this.currentPage,
				this.woodType, this.frontLines, this.backLines, nextSide, this.coords, this.collapsed);
	}

	public String contentFingerprint() {
		if (isSign()) {
			return "sign:" + this.woodType + ":" + String.join("|", this.frontLines) + "||" + String.join("|", this.backLines);
		}
		return "book:" + this.title + ":" + this.author + ":" + String.join("\u001E", this.pages);
	}

	public static SignWoodPalette paletteForWood(String woodType) {
		String w = woodType == null ? "oak" : woodType.trim().toLowerCase(Locale.ROOT);
		return switch (w) {
			case "spruce" -> new SignWoodPalette(0xFF7B5A38, 0xFF4F3821, 0xFF1F140A, 0xFFB8926A);
			case "birch" -> new SignWoodPalette(0xFFD7C89E, 0xFF9F8F64, 0xFF261E14, 0xFF7A6A47);
			case "jungle" -> new SignWoodPalette(0xFFB17F5B, 0xFF7A5338, 0xFF26170D, 0xFFD9B293);
			case "acacia" -> new SignWoodPalette(0xFFB36339, 0xFF7B3E20, 0xFF231108, 0xFFE39E74);
			case "dark_oak" -> new SignWoodPalette(0xFF4C331D, 0xFF2E1D0E, 0xFFF3E7D3, 0xFFA67C52);
			case "mangrove" -> new SignWoodPalette(0xFF7B3835, 0xFF4E201E, 0xFFF7E6E4, 0xFFD0837F);
			case "cherry" -> new SignWoodPalette(0xFFE6B5C1, 0xFFB07887, 0xFF3A1D26, 0xFF8C4E60);
			case "bamboo" -> new SignWoodPalette(0xFFD4BC59, 0xFF9A8331, 0xFF2A2309, 0xFF73621E);
			case "crimson" -> new SignWoodPalette(0xFF72354D, 0xFF4A1D2F, 0xFFF8E5EC, 0xFFD382A1);
			case "warped" -> new SignWoodPalette(0xFF2E746F, 0xFF1A4B47, 0xFFE2FAF7, 0xFF78CFC7);
			case "pale_oak" -> new SignWoodPalette(0xFFDCD8D3, 0xFF9E9993, 0xFF262422, 0xFF76716B);
			default -> new SignWoodPalette(0xFFB6925C, 0xFF7C5E35, 0xFF24190C, 0xFFE5C792); // oak
		};
	}

	private static List<String> normalizePages(List<String> raw) {
		List<String> out = new ArrayList<>();
		if (raw != null) {
			for (String p : raw) {
				out.add(p == null ? "" : p);
			}
		}
		if (out.isEmpty()) {
			out.add("");
		}
		return out;
	}

	private static List<String> normalizeSignLines(List<String> raw) {
		List<String> out = new ArrayList<>(4);
		for (int i = 0; i < 4; i++) {
			String line = (raw != null && i < raw.size() && raw.get(i) != null) ? raw.get(i) : "";
			out.add(line);
		}
		return out;
	}

	private static List<String> splitLegacySignLines(String raw) {
		String[] split = raw.split("\\r?\\n", -1);
		List<String> out = new ArrayList<>(4);
		for (int i = 0; i < 4; i++) {
			out.add(i < split.length ? split[i] : "");
		}
		return out;
	}

	private static List<String> parseStringList(String json) {
		if (json == null || json.isBlank()) {
			return List.of();
		}
		try {
			List<String> parsed = GSON.fromJson(json, STRING_LIST_TYPE);
			return parsed != null ? parsed : List.of();
		} catch (RuntimeException ex) {
			return List.of();
		}
	}

	private static boolean hasAnyNonBlank(List<String> lines) {
		for (String line : lines) {
			if (line != null && !line.isBlank()) {
				return true;
			}
		}
		return false;
	}

	private static String firstNonBlankLine(List<String> front, List<String> back) {
		if (front != null) {
			for (String s : front) {
				if (s != null && !s.isBlank()) {
					return s.trim();
				}
			}
		}
		if (back != null) {
			for (String s : back) {
				if (s != null && !s.isBlank()) {
					return s.trim();
				}
			}
		}
		return "";
	}

	private static int parseIntSafe(String raw, int fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		try {
			return Integer.parseInt(raw.trim());
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}
}
