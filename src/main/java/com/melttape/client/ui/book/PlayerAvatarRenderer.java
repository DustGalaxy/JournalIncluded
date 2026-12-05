package com.melttape.client.ui.book;

import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.storage.NearbyPlayer;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.gui.Font;

/**
 * Renders miniature player skin heads (using live {@link PlayerInfo} skin textures when online
 * or a crisp deterministic colored avatar tile with initial when offline).
 */
public final class PlayerAvatarRenderer {
	private static final int[] PALETTE = {
		0xFF0284C7, 0xFF059669, 0xFFD97706, 0xFF7C3AED,
		0xFFDB2777, 0xFF0D9488, 0xFFEA580C, 0xFF2563EB
	};

	private PlayerAvatarRenderer() {
	}

	public static void renderMiniHead(
			GuiDraw graphics,
			Font font,
			NearbyPlayer player,
			int x,
			int y,
			int size) {
		if (player == null || !player.isValid() || size <= 0) {
			return;
		}
		boolean drewLive = false;
		if (!player.uuid().isEmpty()) {
			try {
				UUID parsed = UUID.fromString(player.uuid());
				drewLive = McCompat.drawPlayerFace(graphics, parsed, x, y, size);
			} catch (IllegalArgumentException ignored) {
				drewLive = false;
			}
		}
		if (!drewLive) {
			int hash = Math.abs(player.filterKey().hashCode());
			int base = PALETTE[hash % PALETTE.length];
			int border = 0xCC0F172A;
			graphics.fill(x, y, x + size, y + size, base);
			graphics.fill(x + 1, y + 1, x + size - 1, y + 2, 0x44FFFFFF);
			graphics.outline(x, y, size, size, border);
			if (size >= 9 && font != null) {
				String letter = player.name().substring(0, 1).toUpperCase(Locale.ROOT);
				int lw = font.width(letter);
				graphics.text(font, letter, x + (size - lw) / 2, y + Math.max(1, (size - 7) / 2), 0xFFF8FAFC, false);
			}
		}
	}

	public static Rect renderAvatarRow(
			GuiDraw graphics,
			Font font,
			List<NearbyPlayer> players,
			int x,
			int y,
			int headSize,
			int maxHeads,
			int textColor) {
		if (players == null || players.isEmpty()) {
			return new Rect(x, y, 0, 0);
		}
		int shown = Math.min(players.size(), Math.max(1, maxHeads));
		int cx = x;
		for (int i = 0; i < shown; i++) {
			renderMiniHead(graphics, font, players.get(i), cx, y, headSize);
			cx += headSize + 2;
		}
		if (players.size() > shown && font != null) {
			String more = "+" + (players.size() - shown);
			graphics.text(font, more, cx + 1, y + Math.max(0, (headSize - 7) / 2), textColor, false);
			cx += font.width(more) + 2;
		}
		return new Rect(x, y, Math.max(0, cx - x), headSize);
	}
}
