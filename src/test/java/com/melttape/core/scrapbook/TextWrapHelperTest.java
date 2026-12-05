package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.scrapbook.TextWrapHelper.CursorPosition;
import com.melttape.core.scrapbook.TextWrapHelper.WrappedLine;
import java.util.List;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

final class TextWrapHelperTest {
	// Monospace 6px per character for deterministic unit tests
	private static final ToIntFunction<String> MONO_6PX = s -> s.length() * 6;

	@Test
	void wrapsLongCyrillicSentenceAcrossMultipleLines() {
		String text = "Здесь мы начнём нашу историю, своё начало она берёт у старого дуба";
		List<WrappedLine> lines = TextWrapHelper.wrap(text, 120, MONO_6PX); // 20 chars/line
		assertTrue(lines.size() >= 3, "Expected at least 3 wrapped lines, got: " + lines);
		for (WrappedLine line : lines) {
			assertTrue(MONO_6PX.applyAsInt(line.text()) <= 120, "Line exceeded width: " + line.text());
		}
		assertEquals("Здесь мы начнём нашу", lines.get(0).text());
	}

	@Test
	void preservesExplicitNewlinesAndEmptyLines() {
		List<WrappedLine> lines = TextWrapHelper.wrap("Line 1\n\nLine 3", 200, MONO_6PX);
		assertEquals(3, lines.size());
		assertEquals("Line 1", lines.get(0).text());
		assertEquals("", lines.get(1).text());
		assertEquals("Line 3", lines.get(2).text());
	}

	@Test
	void breaksSingleVeryLongWordWithoutInfiniteLoop() {
		List<WrappedLine> lines = TextWrapHelper.wrap("ABCDEFGHIJKLMNO", 30, MONO_6PX); // 5 chars/line
		assertEquals(3, lines.size());
		assertEquals("ABCDE", lines.get(0).text());
		assertEquals("FGHIJ", lines.get(1).text());
		assertEquals("KLMNO", lines.get(2).text());
	}

	@Test
	void locatesCursorOnWrappedLineAccurately() {
		String text = "hello world again";
		List<WrappedLine> lines = TextWrapHelper.wrap(text, 66, MONO_6PX); // 11 chars: "hello world" / "again"
		assertEquals(2, lines.size());
		CursorPosition atEnd = TextWrapHelper.locateCursor(lines, text.length());
		assertEquals(1, atEnd.lineIndex());
		assertEquals(5, atEnd.column());
	}
}
