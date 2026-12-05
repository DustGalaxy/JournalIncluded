package com.melttape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LocalizationParityTest {
	private static final Gson GSON = new Gson();
	private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {}.getType();

	@Test
	void englishAndRussianLocalizationsHaveIdenticalKeysAndNonEmptyValues() throws Exception {
		Map<String, String> en = loadLang("assets/journal_included/lang/en_us.json");
		Map<String, String> ru = loadLang("assets/journal_included/lang/ru_ru.json");

		assertFalse(en.isEmpty(), "en_us.json must not be empty");
		assertEquals(en.keySet(), ru.keySet(), "en_us.json and ru_ru.json must contain identical keys");

		for (Map.Entry<String, String> entry : en.entrySet()) {
			assertFalse(entry.getValue().isBlank(), "Blank English translation for key: " + entry.getKey());
		}
		for (Map.Entry<String, String> entry : ru.entrySet()) {
			assertFalse(entry.getValue().isBlank(), "Blank Russian translation for key: " + entry.getKey());
		}
	}

	private static Map<String, String> loadLang(String resourcePath) throws Exception {
		try (InputStream stream = LocalizationParityTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
			assertNotNull(stream, "Missing localization resource: " + resourcePath);
			try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
				return GSON.fromJson(reader, MAP_TYPE);
			}
		}
	}
}
