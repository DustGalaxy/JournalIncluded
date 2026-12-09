package com.melttape.client.capture;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.compat.McCompat.TexId;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.LightboxViewport;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Semi-transparent HUD ghost framing overlay so players can line up exact timelapse angles in-world.
 */
public final class GhostOverlayHud {
	private static final Logger LOGGER = LoggerFactory.getLogger(MeltTapeClientMod.MOD_ID);
	private static final TexId GHOST_TEX_ID = McCompat.texId(MeltTapeClientMod.MOD_ID, "ghost_overlay_hud");

	private static boolean active = false;
	private static float opacity = 0.35f;
	private static String label = "";
	private static DynamicTexture texture;
	private static int imgW = 16;
	private static int imgH = 9;

	private GhostOverlayHud() {}

	public static boolean isActive() {
		return active && texture != null;
	}

	public static String label() {
		return label;
	}

	public static float opacity() {
		return opacity;
	}

	public static boolean pinPhoto(Path photoPath, String title) {
		if (photoPath == null || !Files.isRegularFile(photoPath)) {
			return false;
		}
		try {
			NativeImage image = loadAsNativeImage(photoPath);
			if (image == null) {
				return false;
			}
			clear();
			imgW = Math.max(1, image.getWidth());
			imgH = Math.max(1, image.getHeight());
			texture = McCompat.createDynamicTexture("ghost_overlay_hud", image);
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.getTextureManager() != null) {
				McCompat.registerTexture(mc.getTextureManager(), GHOST_TEX_ID, texture);
			}
			label = title == null ? "" : title.trim();
			opacity = 0.35f;
			active = true;
			return true;
		} catch (IOException | RuntimeException ex) {
			LOGGER.warn("Failed to pin ghost overlay from {}", photoPath, ex);
			clear();
			return false;
		}
	}

	public static void cycleOpacity() {
		if (!isActive()) {
			return;
		}
		if (opacity < 0.30f) {
			opacity = 0.40f;
		} else if (opacity < 0.48f) {
			opacity = 0.55f;
		} else {
			clear();
		}
	}

	public static void clear() {
		active = false;
		label = "";
		if (texture != null) {
			Minecraft mc = Minecraft.getInstance();
			TextureManager manager = mc != null ? mc.getTextureManager() : null;
			if (manager != null) {
				McCompat.releaseTexture(manager, GHOST_TEX_ID);
			}
			texture.close();
			texture = null;
		}
	}

	public static void render(GuiDraw graphics) {
		if (!isActive()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || mc.level == null || McCompat.currentScreen(mc) != null) {
			return;
		}
		int sw = graphics.guiWidth();
		int sh = graphics.guiHeight();
		Rect fit = LightboxViewport.computeFittedRect(0, 0, sw, sh, imgW, imgH);
		int alpha = Math.clamp(Math.round(opacity * 255.0f), 16, 220);
		int tint = (alpha << 24) | 0x00FFFFFF;
		graphics.blitTinted(GHOST_TEX_ID, fit.x(), fit.y(), fit.width(), fit.height(), tint);

		Font font = mc.font;
		if (font != null) {
			int pct = Math.round(opacity * 100.0f);
			String badge = Component.translatable("melt_tape.ghost.hud_active", pct).getString();
			if (!label.isEmpty()) {
				badge = badge + " · " + SlateTheme.ellipsize(font, label, Math.max(60, sw / 3));
			}
			int bw = font.width(badge) + 12;
			int bx = (sw - bw) / 2;
			int by = 8;
			graphics.fill(bx, by, bx + bw, by + 14, 0x990F172A);
			graphics.outline(bx, by, bw, 14, 0xAA38BDF8);
			SlateTheme.drawText(graphics, font, badge, bx + 6, by + 3, 0xFFE2E8F0);
		}
	}

	private static NativeImage loadAsNativeImage(Path photoPath) throws IOException {
		String lower = photoPath.getFileName().toString().toLowerCase(Locale.ROOT);
		if (lower.endsWith(".png")) {
			try (InputStream in = Files.newInputStream(photoPath)) {
				return NativeImage.read(in);
			}
		}
		BufferedImage buffered = ImageIO.read(photoPath.toFile());
		if (buffered == null) {
			return null;
		}
		ByteArrayOutputStream pngOut = new ByteArrayOutputStream(64 * 1024);
		ImageIO.write(buffered, "png", pngOut);
		try (InputStream in = new ByteArrayInputStream(pngOut.toByteArray())) {
			return NativeImage.read(in);
		}
	}
}
