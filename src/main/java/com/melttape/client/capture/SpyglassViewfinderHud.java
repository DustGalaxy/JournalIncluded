package com.melttape.client.capture;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.config.MeltTapeConfig;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * Refined Spyglass Camera viewfinder overlay rendered neatly inside the vanilla spyglass
 * glass aperture when {@code spyglassCameraEnabled} is active and the player is scoping.
 */
public final class SpyglassViewfinderHud {
	private SpyglassViewfinderHud() {
	}

	public static void render(
			GuiDraw graphics,
			KeyMapping photoKey,
			KeyMapping clipKey) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || mc.level == null || McCompat.currentScreen(mc) != null) {
			return;
		}
		MeltTapeConfig cfg = MeltTapeClientMod.configManager().config();
		if (!cfg.spyglassCameraEnabled || !mc.player.isScoping()) {
			return;
		}

		int sw = graphics.guiWidth();
		int sh = graphics.guiHeight();

		// Vanilla spyglass glass aperture is a centered square (~84% of min(sw, sh) inside the copper rim)
		int glassSide = Math.max(80, Math.round(Math.min(sw, sh) * 0.84f));
		int inset = Math.max(8, glassSide / 18);
		int frameSide = Math.max(48, glassSide - inset * 2);

		int cx = sw / 2;
		int cy = sh / 2;
		int x0 = cx - frameSide / 2;
		int y0 = cy - frameSide / 2;
		int x1 = x0 + frameSide;
		int y1 = y0 + frameSide;

		int arm = Math.max(10, Math.min(18, frameSide / 12));
		int bracketCol = 0xE6FDE68A;
		int shadowCol = 0x66090D16;

		// Subtle rule-of-thirds focus ticks inside the glass
		int thirdCol = 0x3AFFFFFF;
		int tx1 = x0 + frameSide / 3;
		int tx2 = x0 + (frameSide * 2) / 3;
		int ty1 = y0 + frameSide / 3;
		int ty2 = y0 + (frameSide * 2) / 3;
		drawMicroCross(graphics, tx1, ty1, thirdCol);
		drawMicroCross(graphics, tx2, ty1, thirdCol);
		drawMicroCross(graphics, tx1, ty2, thirdCol);
		drawMicroCross(graphics, tx2, ty2, thirdCol);

		// Four viewfinder corner brackets with soft 1px shadow for bright-sky contrast
		drawCornerBracket(graphics, x0 + 1, y0 + 1, arm, 1, 1, shadowCol);
		drawCornerBracket(graphics, x1 + 1, y0 + 1, arm, -1, 1, shadowCol);
		drawCornerBracket(graphics, x0 + 1, y1 + 1, arm, 1, -1, shadowCol);
		drawCornerBracket(graphics, x1 + 1, y1 + 1, arm, -1, -1, shadowCol);

		drawCornerBracket(graphics, x0, y0, arm, 1, 1, bracketCol);
		drawCornerBracket(graphics, x1, y0, arm, -1, 1, bracketCol);
		drawCornerBracket(graphics, x0, y1, arm, 1, -1, bracketCol);
		drawCornerBracket(graphics, x1, y1, arm, -1, -1, bracketCol);

		// Subtle center focus frame ticks (open center around vanilla crosshair)
		int retCol = 0x99F8FAFC;
		graphics.fill(cx - 11, cy, cx - 6, cy + 1, retCol);
		graphics.fill(cx + 7, cy, cx + 12, cy + 1, retCol);
		graphics.fill(cx, cy - 11, cx + 1, cy - 6, retCol);
		graphics.fill(cx, cy + 7, cx + 1, cy + 12, retCol);

		Font font = mc.font;
		if (font == null) {
			return;
		}

		// Top-left compact CAM / REC status pill inside the glass
		boolean pulse = ((System.currentTimeMillis() / 600L) & 1L) == 0L;
		ClientCaptureController capture = ClientCaptureController.instance();
		boolean recActive = cfg.isPrerollActive()
				|| (capture != null && capture.coordinator().isCapturingPostRoll());
		int dotCol = recActive ? (pulse ? 0xFFEF4444 : 0xAA991B1B) : 0xFF38BDF8;
		String camText = recActive ? "REC" : "CAM";
		int camW = 10 + font.width(camText) + 5;
		int topY = y0 + 6;
		int leftX = x0 + 6;
		graphics.fill(leftX, topY, leftX + camW, topY + 12, 0x88090D16);
		graphics.fill(leftX + 3, topY + 4, leftX + 7, topY + 8, dotCol);
		graphics.text(font, camText, leftX + 10, topY + 2, 0xFFF8FAFC, true);

		// Top-right compact compass + FPS/PRE badge inside the glass
		String facing = compassLabel(mc.player.getYRot());
		String metaText = facing + " · " + cfg.targetFps + "fps";
		int metaW = font.width(metaText) + 8;
		int rightX = x1 - 6 - metaW;
		if (rightX > leftX + camW + 6) {
			graphics.fill(rightX, topY, rightX + metaW, topY + 12, 0x88090D16);
			graphics.text(font, metaText, rightX + 4, topY + 2, 0xFFE2E8F0, true);
		}

		// Bottom-center compact keybind pill inside the glass, safely above the hotbar
		String pKey = photoKey != null ? photoKey.getTranslatedKeyMessage().getString() : "F8";
		String cKey = clipKey != null ? clipKey.getTranslatedKeyMessage().getString() : "F9";
		String hint = Component.translatable("melt_tape.hud.spyglass_hint", pKey, cKey).getString();
		int hw = font.width(hint);
		int pillW = hw + 12;
		int hx = cx - pillW / 2;
		int hy = Math.min(y1 - 18, sh - 44);
		graphics.fill(hx, hy, hx + pillW, hy + 13, 0x99090D16);
		graphics.outline(hx, hy, pillW, 13, 0x55FDE68A);
		graphics.text(font, hint, hx + 6, hy + 3, 0xFFF8FAFC, true);
	}

	private static void drawCornerBracket(
			GuiDraw graphics,
			int cornerX,
			int cornerY,
			int arm,
			int dirX,
			int dirY,
			int color) {
		int hx0 = dirX > 0 ? cornerX : cornerX - arm;
		int hx1 = dirX > 0 ? cornerX + arm : cornerX;
		int hy0 = dirY > 0 ? cornerY : cornerY - 2;
		int hy1 = dirY > 0 ? cornerY + 2 : cornerY;
		graphics.fill(hx0, hy0, hx1, hy1, color);

		int vx0 = dirX > 0 ? cornerX : cornerX - 2;
		int vx1 = dirX > 0 ? cornerX + 2 : cornerX;
		int vy0 = dirY > 0 ? cornerY : cornerY - arm;
		int vy1 = dirY > 0 ? cornerY + arm : cornerY;
		graphics.fill(vx0, vy0, vx1, vy1, color);
	}

	private static void drawMicroCross(GuiDraw graphics, int x, int y, int color) {
		graphics.fill(x - 2, y, x + 3, y + 1, color);
		graphics.fill(x, y - 2, x + 1, y + 3, color);
	}

	private static String compassLabel(float yRot) {
		float norm = ((yRot % 360.0f) + 360.0f) % 360.0f;
		if (norm < 22.5f || norm >= 337.5f) {
			return "S";
		}
		if (norm < 67.5f) {
			return "SW";
		}
		if (norm < 112.5f) {
			return "W";
		}
		if (norm < 157.5f) {
			return "NW";
		}
		if (norm < 202.5f) {
			return "N";
		}
		if (norm < 247.5f) {
			return "NE";
		}
		if (norm < 292.5f) {
			return "E";
		}
		return "SE";
	}
}
