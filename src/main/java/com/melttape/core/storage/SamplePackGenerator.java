package com.melttape.core.storage;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Generates a ready-to-use demonstration set of custom assets (a sample sticker pack,
 * a sample PNG frame, and a sample JSON badge style) inside {@code ~/MeltTape/assets/}
 * so players immediately see the folder layout and file format.
 */
public final class SamplePackGenerator {
	public record SampleResult(int createdCount, Path assetsDir) {
	}

	private SamplePackGenerator() {
	}

	public static SampleResult generateSamples(CrossInstanceLibrary library) throws IOException {
		library.ensureDirectories();
		int created = 0;

		// 1. Sample Sticker Pack folder
		Path packDir = library.stickersDir().resolve("sample_pack");
		Files.createDirectories(packDir);
		Path packJson = packDir.resolve("pack.json");
		if (!Files.exists(packJson)) {
			Files.writeString(packJson, """
					{
					  "name": "Sample Pack",
					  "author": "Melt Tape",
					  "labels": {
					    "heart_seal": "Heart Seal",
					    "compass_star": "Compass Star"
					  }
					}
					""", StandardCharsets.UTF_8);
			created++;
		}
		Path heartFile = packDir.resolve("heart_seal.png");
		if (!Files.exists(heartFile)) {
			ImageIO.write(createHeartSticker(), "png", heartFile.toFile());
			created++;
		}
		Path starFile = packDir.resolve("compass_star.png");
		if (!Files.exists(starFile)) {
			ImageIO.write(createStarSticker(), "png", starFile.toFile());
			created++;
		}

		// 2. Sample PNG Frame (transparent center with gilded border)
		Path frameFile = library.framesDir().resolve("sample_gilded_border.png");
		if (!Files.exists(frameFile)) {
			ImageIO.write(createSampleGildedFrame(), "png", frameFile.toFile());
			created++;
		}

		// 3. Sample Badge Style JSON
		Path badgeFile = library.badgesDir().resolve("sample_emerald_relic.json");
		if (!Files.exists(badgeFile)) {
			Files.writeString(badgeFile, """
					{
					  "id": "sample_emerald_relic",
					  "name": "Emerald Relic",
					  "bgColor": "#EE0A2920",
					  "borderColor": "#FF34D399",
					  "accentColor": "#FF10B981",
					  "textColor": "#FFECFDF5",
					  "mutedColor": "#FF6EE7B7",
					  "borderWidth": 1,
					  "showAccentBar": true,
					  "showSubtitle": true
					}
					""", StandardCharsets.UTF_8);
			created++;
		}

		return new SampleResult(created, library.rootDir().resolve("assets"));
	}

	private static BufferedImage createHeartSticker() {
		BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 32; y++) {
			for (int x = 0; x < 32; x++) {
				double nx = (x - 15.5) / 11.0;
				double ny = -(y - 16.5) / 11.0;
				double eq = Math.pow(nx * nx + ny * ny - 0.72, 3) - nx * nx * ny * ny * ny;
				if (eq <= 0.0) {
					boolean edge = eq > -0.14;
					img.setRGB(x, y, edge ? 0xFF9F1239 : (y < 14 && x < 16 ? 0xFFFB7185 : 0xFFE11D48));
				}
			}
		}
		return img;
	}

	private static BufferedImage createStarSticker() {
		BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 32; y++) {
			for (int x = 0; x < 32; x++) {
				int dx = Math.abs(x - 15);
				int dy = Math.abs(y - 15);
				boolean inStar = (dx <= 2 && dy <= 12) || (dy <= 2 && dx <= 12) || (dx + dy <= 7);
				if (inStar) {
					boolean rim = (dx == 2 && dy > 5) || (dy == 2 && dx > 5) || (dx + dy == 7);
					img.setRGB(x, y, rim ? 0xFFB45309 : 0xFFFACC15);
				}
			}
		}
		return img;
	}

	private static BufferedImage createSampleGildedFrame() {
		int size = 64;
		BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				int distEdge = Math.min(Math.min(x, size - 1 - x), Math.min(y, size - 1 - y));
				if (distEdge < 4) {
					int col = switch (distEdge) {
						case 0 -> 0xFF78350F;
						case 1 -> 0xFFF59E0B;
						case 2 -> 0xFFFDE68A;
						default -> 0xFFB45309;
					};
					img.setRGB(x, y, col);
				} else if ((x < 9 && y < 9) || (x >= size - 9 && y < 9)
						|| (x < 9 && y >= size - 9) || (x >= size - 9 && y >= size - 9)) {
					if (distEdge < 7) {
						img.setRGB(x, y, 0xFFD97706);
					}
				}
			}
		}
		return img;
	}
}
