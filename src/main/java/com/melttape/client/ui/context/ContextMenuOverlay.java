package com.melttape.client.ui.context;

import com.melttape.client.ui.slate.SlateTheme;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Reusable declarative right-click context menu rendered above all page elements.
 */
public final class ContextMenuOverlay {
	private static final int MIN_WIDTH = 136;
	private static final int ITEM_HEIGHT = 15;
	private static final int HEADER_HEIGHT = 13;
	private static final int PADDING = 4;

	public record MenuItem(
			Component label,
			int accentColor,
			boolean header,
			Runnable action) {

		public static MenuItem header(Component label) {
			return new MenuItem(label, SlateTheme.TEXT_MUTED, true, null);
		}

		public static MenuItem item(Component label, Runnable action) {
			return new MenuItem(label, SlateTheme.TEXT_PRIMARY, false, action);
		}

		public static MenuItem colored(Component label, int color, Runnable action) {
			return new MenuItem(label, color, false, action);
		}
	}

	private final List<MenuItem> items = new ArrayList<>();
	private boolean open = false;
	private int menuX;
	private int menuY;
	private int menuWidth;
	private int menuHeight;

	public boolean isOpen() {
		return this.open;
	}

	public Optional<int[]> findItemCenter(String labelSubstring) {
		if (!this.open || labelSubstring == null) {
			return Optional.empty();
		}
		int cy = this.menuY + PADDING;
		for (MenuItem item : this.items) {
			int rowH = item.header() ? HEADER_HEIGHT : ITEM_HEIGHT;
			if (!item.header() && item.label().getString().contains(labelSubstring)) {
				return Optional.of(new int[] {this.menuX + this.menuWidth / 2, cy + rowH / 2});
			}
			cy += rowH;
		}
		return Optional.empty();
	}

	public void close() {
		this.open = false;
		this.items.clear();
	}

	public void open(int anchorX, int anchorY, List<MenuItem> menuItems, Font font, int screenWidth, int screenHeight) {
		this.items.clear();
		if (menuItems == null || menuItems.isEmpty()) {
			this.open = false;
			return;
		}
		this.items.addAll(menuItems);

		int maxTextW = MIN_WIDTH;
		int totalH = PADDING * 2;
		for (MenuItem item : this.items) {
			maxTextW = Math.max(maxTextW, font.width(item.label()) + PADDING * 4 + 8);
			totalH += item.header() ? HEADER_HEIGHT : ITEM_HEIGHT;
		}

		this.menuWidth = Math.min(maxTextW, Math.max(MIN_WIDTH, screenWidth - 16));
		this.menuHeight = Math.min(totalH, Math.max(40, screenHeight - 16));
		this.menuX = Math.max(6, Math.min(anchorX, screenWidth - this.menuWidth - 6));
		this.menuY = Math.max(6, Math.min(anchorY, screenHeight - this.menuHeight - 6));
		this.open = true;
	}

	public void render(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		if (!this.open) {
			return;
		}
		// Shadow + card
		graphics.fill(
				this.menuX + 2, this.menuY + 2,
				this.menuX + this.menuWidth + 2, this.menuY + this.menuHeight + 2,
				SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(
				graphics,
				this.menuX, this.menuY,
				this.menuWidth, this.menuHeight,
				SlateTheme.SURFACE_BG, SlateTheme.ACCENT_CYAN);

		int cy = this.menuY + PADDING;
		for (MenuItem item : this.items) {
			int rowH = item.header() ? HEADER_HEIGHT : ITEM_HEIGHT;
			if (cy + rowH > this.menuY + this.menuHeight) {
				break;
			}
			boolean hovered = !item.header()
					&& mouseX >= this.menuX + 2 && mouseX < this.menuX + this.menuWidth - 2
					&& mouseY >= cy && mouseY < cy + rowH;
			if (hovered) {
				graphics.fill(this.menuX + 2, cy, this.menuX + this.menuWidth - 2, cy + rowH, SlateTheme.SURFACE_HOVER);
			}

			String text = SlateTheme.ellipsize(font, item.label(), this.menuWidth - PADDING * 2 - 4);
			int textY = cy + (rowH - font.lineHeight) / 2;
			int color = item.header() ? SlateTheme.TEXT_MUTED : (hovered ? SlateTheme.ACCENT_CYAN : item.accentColor());
			SlateTheme.drawText(graphics, font, text, this.menuX + PADDING + 2, textY, color);
			cy += rowH;
		}
	}

	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (!this.open) {
			return false;
		}
		boolean inside = mouseX >= this.menuX && mouseX < this.menuX + this.menuWidth
				&& mouseY >= this.menuY && mouseY < this.menuY + this.menuHeight;
		if (!inside) {
			close();
			return true;
		}
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		int cy = this.menuY + PADDING;
		for (MenuItem item : this.items) {
			int rowH = item.header() ? HEADER_HEIGHT : ITEM_HEIGHT;
			if (!item.header() && mouseY >= cy && mouseY < cy + rowH) {
				Runnable action = item.action();
				close();
				if (action != null) {
					action.run();
				}
				return true;
			}
			cy += rowH;
		}
		close();
		return true;
	}
}
