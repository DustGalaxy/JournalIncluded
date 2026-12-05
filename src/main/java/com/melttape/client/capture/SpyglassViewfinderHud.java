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
 * Optional unobtrusive Spyglass Camera viewfinder overlay rendered when {@code spyglassCameraEnabled}
 * is active and the player is scoping through a spyglass.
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
		int marginX = Math.max(24, sw / 8);
		int marginY = Math.max(18, sh / 8);
		int x0 = marginX;
		int y0 = marginY;
		int x1 = sw - marginX;
		int y1 = sh - marginY;
		int arm = 14;
		int bracketCol = 0xCCFDE68A;

		// Four crisp viewfinder corner brackets
		graphics.fill(x0, y0, x0 + arm, y0 + 2, bracketCol);
		graphics.fill(x0, y0, x0 + 2, y0 + arm, bracketCol);

		graphics.fill(x1 - arm, y0, x1, y0 + 2, bracketCol);
		graphics.fill(x1 - 2, y0, x1, y0 + arm, bracketCol);

		graphics.fill(x0, y1 - 2, x0 + arm, y1, bracketCol);
		graphics.fill(x0, y1 - arm, x0 + 2, y1, bracketCol);

		graphics.fill(x1 - arm, y1 - 2, x1, y1, bracketCol);
		graphics.fill(x1 - 2, y1 - arm, x1, y1, bracketCol);

		// Subtle center reticle ticks
		int cx = sw / 2;
		int cy = sh / 2;
		int retCol = 0x88F8FAFC;
		graphics.fill(cx - 6, cy, cx - 2, cy + 1, retCol);
		graphics.fill(cx + 3, cy, cx + 7, cy + 1, retCol);
		graphics.fill(cx, cy - 6, cx + 1, cy - 2, retCol);
		graphics.fill(cx, cy + 3, cx + 1, cy + 7, retCol);

		// Bottom-center unobtrusive keybind hint
		Font font = mc.font;
		if (font != null) {
			String pKey = photoKey != null ? photoKey.getTranslatedKeyMessage().getString() : "F8";
			String cKey = clipKey != null ? clipKey.getTranslatedKeyMessage().getString() : "F9";
			String hint = Component.translatable("melt_tape.hud.spyglass_hint", pKey, cKey).getString();
			int hw = font.width(hint);
			int hx = (sw - hw) / 2;
			int hy = y1 + 5;
			graphics.fill(hx - 6, hy - 2, hx + hw + 6, hy + 10, 0x88090D16);
			graphics.text(font, hint, hx, hy, 0xFFF8FAFC, true);
		}
	}
}
