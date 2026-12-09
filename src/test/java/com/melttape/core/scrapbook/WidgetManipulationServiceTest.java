package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class WidgetManipulationServiceTest {
	@Test
	void duplicateWidgetCreatesClampedOffsetCopyWithFreshId() {
		WidgetManipulationService service = new WidgetManipulationService();
		CanvasBook book = new CanvasBook();
		CanvasWidget original = new CanvasWidget(
				"note_1", "text", 0.85, 0.88, 0.25, 0.14, 4.0f, 3, "clean",
				Map.of("text", "Hello", "fontColor", "#1E293B"));
		service.addWidget(book, 0, original);

		Optional<CanvasWidget> dupOpt = service.duplicateWidget(book, 0, "note_1");
		assertTrue(dupOpt.isPresent());
		CanvasWidget dup = dupOpt.get();
		assertNotEquals("note_1", dup.id);
		assertEquals("Hello", dup.properties.get("text"));
		assertEquals(4.0f, dup.rotationDeg);
		assertTrue(dup.x <= 1.0 - Math.min(0.10, dup.width * 0.45) + 1e-6);
		assertTrue(dup.y <= 1.0 - Math.min(0.10, dup.height * 0.45) + 1e-6);
		assertEquals(2, book.page(0).widgets.size());
	}
}
