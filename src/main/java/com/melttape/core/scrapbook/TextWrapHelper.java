package com.melttape.core.scrapbook;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Pure-Java word-wrapping utility for multiline text widgets and the in-place text editor.
 * Preserves explicit newlines, wraps on spaces when possible, and breaks long words safely.
 */
public final class TextWrapHelper {
	public record WrappedLine(String text, int startIndex, int endIndex) {
	}

	public record CursorPosition(int lineIndex, int column) {
	}

	private TextWrapHelper() {
	}

	public static List<WrappedLine> wrap(String text, int maxWidth, ToIntFunction<String> widthOf) {
		String src = text != null ? text : "";
		int safeWidth = Math.max(8, maxWidth);
		List<WrappedLine> out = new ArrayList<>();

		int len = src.length();
		int paraStart = 0;
		while (paraStart <= len) {
			int nl = src.indexOf('\n', paraStart);
			int paraEnd = nl >= 0 ? nl : len;
			wrapParagraph(src, paraStart, paraEnd, safeWidth, widthOf, out);
			if (nl < 0) {
				break;
			}
			paraStart = nl + 1;
		}
		if (out.isEmpty()) {
			out.add(new WrappedLine("", 0, 0));
		}
		return out;
	}

	private static void wrapParagraph(
			String src,
			int paraStart,
			int paraEnd,
			int maxWidth,
			ToIntFunction<String> widthOf,
			List<WrappedLine> out) {
		if (paraStart == paraEnd) {
			out.add(new WrappedLine("", paraStart, paraEnd));
			return;
		}
		int pos = paraStart;
		while (pos < paraEnd) {
			String rest = src.substring(pos, paraEnd);
			if (widthOf.applyAsInt(rest) <= maxWidth) {
				out.add(new WrappedLine(rest, pos, paraEnd));
				return;
			}
			// Find longest prefix [pos, end) that fits within maxWidth
			int fit = findMaxFitLength(src, pos, paraEnd, maxWidth, widthOf);
			int breakEnd = pos + fit;
			int nextPos = breakEnd;

			// Prefer breaking at an exact word boundary right after breakEnd, or the last space inside [pos+1, breakEnd)
			if (breakEnd < paraEnd && src.charAt(breakEnd) == ' ') {
				nextPos = breakEnd + 1;
			} else {
				int lastSpace = src.lastIndexOf(' ', breakEnd - 1);
				if (lastSpace > pos) {
					breakEnd = lastSpace;
					nextPos = lastSpace + 1;
				}
			}
			out.add(new WrappedLine(src.substring(pos, breakEnd), pos, breakEnd));
			pos = nextPos;
		}
		// Trailing space that wrapped cleanly onto a fresh line
		if (pos == paraEnd && src.charAt(paraEnd - 1) == ' ') {
			WrappedLine last = out.get(out.size() - 1);
			if (last.endIndex() < paraEnd) {
				out.add(new WrappedLine("", paraEnd, paraEnd));
			}
		}
	}

	private static int findMaxFitLength(
			String src,
			int start,
			int end,
			int maxWidth,
			ToIntFunction<String> widthOf) {
		int lo = 1;
		int hi = end - start;
		while (lo < hi) {
			int mid = (lo + hi + 1) >>> 1;
			if (widthOf.applyAsInt(src.substring(start, start + mid)) <= maxWidth) {
				lo = mid;
			} else {
				hi = mid - 1;
			}
		}
		return Math.max(1, lo);
	}

	public static CursorPosition locateCursor(List<WrappedLine> lines, int cursorIndex) {
		if (lines == null || lines.isEmpty()) {
			return new CursorPosition(0, 0);
		}
		int clamped = Math.max(0, cursorIndex);
		for (int i = 0; i < lines.size(); i++) {
			WrappedLine line = lines.get(i);
			if (clamped >= line.startIndex() && clamped <= line.endIndex()) {
				return new CursorPosition(i, clamped - line.startIndex());
			}
			if (clamped < line.startIndex()) {
				int prev = Math.max(0, i - 1);
				return new CursorPosition(prev, lines.get(prev).text().length());
			}
		}
		WrappedLine last = lines.get(lines.size() - 1);
		return new CursorPosition(lines.size() - 1, last.text().length());
	}
}
