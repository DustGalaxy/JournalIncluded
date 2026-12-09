package com.melttape.core.capture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.capture.ChatQuoteBuffer.ChatLine;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ChatQuoteBufferTest {
	@Test
	void parsesSenderStripsFormattingAndRespectsFreshWindow() {
		ChatQuoteBuffer buf = new ChatQuoteBuffer();
		long now = 1_000_000L;

		buf.recordMessage(now - 200_000L, "<Old> too old", "");
		buf.recordMessage(now - 5_000L, "\u00A7a<Steve>\u00A7r Found \u00A7bdiamonds!", "");
		buf.recordMessage(now - 1_000L, "\u00A7eAlex fell from a high place", "");

		List<ChatLine> snap = buf.recentSnapshot(now, 5);
		assertEquals(2, snap.size());
		assertEquals("Steve", snap.get(0).sender());
		assertEquals("Found diamonds!", snap.get(0).text());
		assertEquals("<Steve> Found diamonds!", snap.get(0).displayCompact());

		assertEquals("", snap.get(1).sender());
		assertEquals("Alex fell from a high place", snap.get(1).text());

		buf.clear();
		assertTrue(buf.recentSnapshot(now, 5).isEmpty());
	}

	@Test
	void capsBufferSizeAndRoundTripsSerialization() {
		ChatQuoteBuffer buf = new ChatQuoteBuffer();
		long now = 500_000L;
		for (int i = 1; i <= 15; i++) {
			buf.recordMessage(now + i * 100L, "<P" + i + "> msg " + i, "");
		}

		List<ChatLine> snap = buf.recentSnapshot(now + 2_000L, 5);
		assertEquals(5, snap.size());
		assertEquals("P11", snap.get(0).sender());
		assertEquals("P15", snap.get(4).sender());

		String encoded = ChatQuoteBuffer.encodeLines(snap);
		List<ChatLine> decoded = ChatQuoteBuffer.decodeLines(encoded);
		assertEquals(5, decoded.size());
		assertEquals("P11", decoded.get(0).sender());
		assertEquals("msg 11", decoded.get(0).text());
		assertEquals("P15", decoded.get(4).sender());
		assertEquals("msg 15", decoded.get(4).text());
	}

	@Test
	void cyclesAccentColorsAndBuildsWidgetProps() {
		int first = ChatQuoteBuffer.QUOTE_ACCENTS[0];
		int second = ChatQuoteBuffer.nextAccentColor(first);
		assertNotEquals(first, second);
		assertEquals(ChatQuoteBuffer.QUOTE_ACCENTS[1], second);

		Map<String, String> props = ChatQuoteBuffer.buildQuoteWidgetProps("Alex", "Hold my bucket!", second);
		assertEquals("Alex", props.get("sender"));
		assertEquals("Hold my bucket!", props.get("text"));
		assertTrue(props.get("accentColor").startsWith("#"));
	}
}
