package com.melttape.client.ui.context;

import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.compat.McCompat.TexId;
import com.melttape.client.ui.slate.SlateTheme;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * Reusable declarative right-click context menu rendered above all page elements,
 * with crisp 8x8 pixel icons, hairline separators, hover flyout submenus,
 * optional row thumbnails, and floating hover preview cards.
 */
public final class ContextMenuOverlay {
	private static final int MIN_WIDTH = 126;
	private static final int ITEM_HEIGHT = 14;
	private static final int THUMB_ITEM_HEIGHT = 19;
	private static final int HEADER_HEIGHT = 12;
	private static final int SEPARATOR_HEIGHT = 5;
	private static final int ICON_SLOT_W = 12;
	private static final int THUMB_W = 24;
	private static final int THUMB_H = 14;
	private static final int PADDING = 4;

	public enum MenuIcon {
		NONE,
		ADD,
		TEXT,
		IMAGE,
		STICKER,
		STAMP,
		QUOTE,
		ITEM,
		BOOK,
		TIMELAPSE,
		EXPORT,
		ADDON,
		EDIT,
		TRASH,
		LAYERS,
		FLIP,
		EXPAND
	}

	public record MenuItem(
			Component label,
			int accentColor,
			boolean header,
			boolean isSeparator,
			MenuIcon icon,
			Supplier<TexId> thumbnailSupplier,
			List<MenuItem> children,
			Runnable action) {

		public static MenuItem header(Component label) {
			return new MenuItem(label, SlateTheme.TEXT_MUTED, true, false, MenuIcon.NONE, null, List.of(), null);
		}

		public static MenuItem separator() {
			return new MenuItem(Component.empty(), SlateTheme.BORDER_SUBTLE, true, true, MenuIcon.NONE, null, List.of(), null);
		}

		public static MenuItem item(Component label, Runnable action) {
			return new MenuItem(label, SlateTheme.TEXT_PRIMARY, false, false, MenuIcon.NONE, null, List.of(), action);
		}

		public static MenuItem colored(Component label, int color, Runnable action) {
			return new MenuItem(label, color, false, false, MenuIcon.NONE, null, List.of(), action);
		}

		public static MenuItem icon(MenuIcon icon, Component label, Runnable action) {
			return new MenuItem(label, SlateTheme.TEXT_PRIMARY, false, false,
					icon == null ? MenuIcon.NONE : icon, null, List.of(), action);
		}

		public static MenuItem iconColored(MenuIcon icon, Component label, int color, Runnable action) {
			return new MenuItem(label, color, false, false,
					icon == null ? MenuIcon.NONE : icon, null, List.of(), action);
		}

		public static MenuItem submenu(MenuIcon icon, Component label, int accentColor, List<MenuItem> children) {
			List<MenuItem> copy = children == null ? List.of() : List.copyOf(children);
			return new MenuItem(label, accentColor, false, false,
					icon == null ? MenuIcon.NONE : icon, null, copy, null);
		}

		public static MenuItem withThumbnail(
				Component label,
				int accentColor,
				Supplier<TexId> thumbnailSupplier,
				Runnable action) {
			return new MenuItem(label, accentColor, false, false, MenuIcon.NONE, thumbnailSupplier, List.of(), action);
		}

		boolean hasThumbnail() {
			return !this.header && !this.isSeparator && this.thumbnailSupplier != null;
		}

		boolean hasIcon() {
			return !this.header && !this.isSeparator && this.icon != null && this.icon != MenuIcon.NONE;
		}

		boolean hasSubmenu() {
			return !this.header && !this.isSeparator && this.children != null && !this.children.isEmpty();
		}
	}

	private record PanelMetrics(int width, int height) {}

	private final List<MenuItem> items = new ArrayList<>();
	private boolean open = false;
	private int menuX;
	private int menuY;
	private int menuWidth;
	private int menuHeight;
	private int screenW = 480;
	private int screenH = 270;

	private int activeSubmenuIndex = -1;
	private Font lastFont;
	private long openNanos = 0L;
	private int subX;
	private int subY;
	private int subWidth;
	private int subHeight;

	public boolean isOpen() {
		return this.open;
	}

	private static int rowHeight(MenuItem item) {
		if (item.isSeparator()) {
			return SEPARATOR_HEIGHT;
		}
		if (item.header()) {
			return HEADER_HEIGHT;
		}
		return item.hasThumbnail() ? THUMB_ITEM_HEIGHT : ITEM_HEIGHT;
	}

	public Optional<int[]> findItemCenter(String labelSubstring) {
		if (!this.open || labelSubstring == null) {
			return Optional.empty();
		}
		Optional<int[]> inRoot = findInPanel(this.items, this.menuX, this.menuY, this.menuWidth, labelSubstring);
		if (inRoot.isPresent()) {
			return inRoot;
		}
		if (this.activeSubmenuIndex >= 0 && this.activeSubmenuIndex < this.items.size()) {
			MenuItem parent = this.items.get(this.activeSubmenuIndex);
			if (parent.hasSubmenu()) {
				return findInPanel(parent.children(), this.subX, this.subY, this.subWidth, labelSubstring);
			}
		}
		return Optional.empty();
	}

	private static Optional<int[]> findInPanel(
			List<MenuItem> list, int panelX, int panelY, int panelW, String labelSubstring) {
		int cy = panelY + PADDING;
		for (MenuItem item : list) {
			int rowH = rowHeight(item);
			if (!item.header() && !item.isSeparator() && item.label().getString().contains(labelSubstring)) {
				return Optional.of(new int[] {panelX + panelW / 2, cy + rowH / 2});
			}
			cy += rowH;
		}
		return Optional.empty();
	}

	public void close() {
		this.open = false;
		this.items.clear();
		this.activeSubmenuIndex = -1;
		this.lastFont = null;
	}

	public void open(int anchorX, int anchorY, List<MenuItem> menuItems, Font font, int screenWidth, int screenHeight) {
		this.items.clear();
		this.activeSubmenuIndex = -1;
		this.lastFont = font;
		if (menuItems == null || menuItems.isEmpty()) {
			this.open = false;
			return;
		}
		this.items.addAll(menuItems);
		this.screenW = Math.max(160, screenWidth);
		this.screenH = Math.max(100, screenHeight);

		PanelMetrics metrics = measurePanel(this.items, font, this.screenW, this.screenH);
		this.menuWidth = metrics.width();
		this.menuHeight = metrics.height();
		this.menuX = Math.max(6, Math.min(anchorX, this.screenW - this.menuWidth - 6));
		this.menuY = Math.max(6, Math.min(anchorY, this.screenH - this.menuHeight - 6));
		this.openNanos = System.nanoTime();
		this.open = true;
	}

	private static PanelMetrics measurePanel(List<MenuItem> list, Font font, int screenW, int screenH) {
		int maxTextW = MIN_WIDTH;
		int totalH = PADDING * 2;
		for (MenuItem item : list) {
			if (!item.isSeparator()) {
				int extra = 0;
				if (item.hasIcon()) {
					extra += ICON_SLOT_W;
				}
				if (item.hasThumbnail()) {
					extra += THUMB_W + 6;
				}
				if (item.hasSubmenu()) {
					extra += 10;
				}
				maxTextW = Math.max(maxTextW, font.width(item.label()) + extra + PADDING * 4 + 8);
			}
			totalH += rowHeight(item);
		}
		int w = Math.min(maxTextW, Math.max(MIN_WIDTH, screenW - 16));
		int h = Math.min(totalH, Math.max(40, screenH - 16));
		return new PanelMetrics(w, h);
	}

	private void updateSubmenuLayout(int index, int rowY, Font font) {
		if (index < 0 || index >= this.items.size() || !this.items.get(index).hasSubmenu()) {
			this.activeSubmenuIndex = -1;
			return;
		}
		this.activeSubmenuIndex = index;
		List<MenuItem> children = this.items.get(index).children();
		PanelMetrics m = measurePanel(children, font, this.screenW, this.screenH);
		this.subWidth = m.width();
		this.subHeight = m.height();
		boolean fitsRight = this.menuX + this.menuWidth - 1 + this.subWidth <= this.screenW - 6;
		this.subX = fitsRight
				? this.menuX + this.menuWidth - 1
				: Math.max(6, this.menuX - this.subWidth + 1);
		this.subY = Math.max(6, Math.min(rowY - PADDING, this.screenH - this.subHeight - 6));
	}

	public void render(GuiDraw graphics, Font font, int mouseX, int mouseY) {
		if (!this.open) {
			return;
		}

		boolean hoveringSubmenu = this.activeSubmenuIndex >= 0
				&& mouseX >= this.subX && mouseX < this.subX + this.subWidth
				&& mouseY >= this.subY && mouseY < this.subY + this.subHeight;

		if (!hoveringSubmenu) {
			int cy = this.menuY + PADDING;
			for (int i = 0; i < this.items.size(); i++) {
				MenuItem item = this.items.get(i);
				int rowH = rowHeight(item);
				if (cy + rowH > this.menuY + this.menuHeight) {
					break;
				}
				boolean rowHovered = !item.header() && !item.isSeparator()
						&& mouseX >= this.menuX + 2 && mouseX < this.menuX + this.menuWidth - 2
						&& mouseY >= cy && mouseY < cy + rowH;
				if (rowHovered) {
					if (item.hasSubmenu()) {
						if (this.activeSubmenuIndex != i) {
							updateSubmenuLayout(i, cy, font);
						}
					} else {
						this.activeSubmenuIndex = -1;
					}
					break;
				}
				cy += rowH;
			}
		}

		MenuItem hoveredThumbItem = null;
		TexId hoveredThumbTex = null;
		int hoveredRowY = this.menuY;
		int previewAnchorX = this.menuX;
		int previewAnchorW = this.menuWidth;

		double openT = Math.clamp((System.nanoTime() - this.openNanos) / 90_000_000.0, 0.0, 1.0);
		double ease = 1.0 - Math.pow(1.0 - openT, 3.0);
		int slideY = (int) Math.round((1.0 - ease) * 3.0);

		RenderThumbHit rootHit = renderPanel(
				graphics, font, this.items,
				this.menuX, this.menuY + slideY, this.menuWidth, this.menuHeight,
				mouseX, mouseY, this.activeSubmenuIndex);
		if (rootHit != null) {
			hoveredThumbItem = rootHit.item();
			hoveredThumbTex = rootHit.tex();
			hoveredRowY = rootHit.rowY();
		}

		if (this.activeSubmenuIndex >= 0 && this.activeSubmenuIndex < this.items.size()) {
			MenuItem parent = this.items.get(this.activeSubmenuIndex);
			if (parent.hasSubmenu()) {
				RenderThumbHit subHit = renderPanel(
						graphics, font, parent.children(),
						this.subX, this.subY + slideY, this.subWidth, this.subHeight,
						mouseX, mouseY, -1);
				if (subHit != null) {
					hoveredThumbItem = subHit.item();
					hoveredThumbTex = subHit.tex();
					hoveredRowY = subHit.rowY();
					previewAnchorX = this.subX;
					previewAnchorW = this.subWidth;
				}
			}
		}

		if (hoveredThumbItem != null) {
			renderFloatingPreview(graphics, font, hoveredThumbItem, hoveredThumbTex, hoveredRowY, previewAnchorX, previewAnchorW);
		}
	}

	private record RenderThumbHit(MenuItem item, TexId tex, int rowY) {}

	private RenderThumbHit renderPanel(
			GuiDraw graphics,
			Font font,
			List<MenuItem> list,
			int px,
			int py,
			int pw,
			int ph,
			int mouseX,
			int mouseY,
			int activeHighlightIdx) {
		graphics.fill(px + 2, py + 2, px + pw + 2, py + ph + 2, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, px, py, pw, ph, SlateTheme.SURFACE_BG, SlateTheme.ACCENT_CYAN);

		RenderThumbHit thumbHit = null;
		int cy = py + PADDING;
		for (int i = 0; i < list.size(); i++) {
			MenuItem item = list.get(i);
			int rowH = rowHeight(item);
			if (cy + rowH > py + ph) {
				break;
			}
			if (item.isSeparator()) {
				int lineY = cy + rowH / 2;
				graphics.fill(px + PADDING + 2, lineY, px + pw - PADDING - 2, lineY + 1, SlateTheme.BORDER_SUBTLE);
				cy += rowH;
				continue;
			}
			boolean hovered = !item.header()
					&& mouseX >= px + 2 && mouseX < px + pw - 2
					&& mouseY >= cy && mouseY < cy + rowH;
			boolean activeSub = (i == activeHighlightIdx);
			if (hovered || activeSub) {
				graphics.fill(px + 2, cy, px + pw - 2, cy + rowH, SlateTheme.SURFACE_HOVER);
			}

			int textX = px + PADDING + 2;
			int textRight = px + pw - PADDING - 2;
			int color = item.header()
					? SlateTheme.TEXT_MUTED
					: ((hovered || activeSub) ? SlateTheme.ACCENT_CYAN : item.accentColor());

			if (item.hasIcon()) {
				int iconY = cy + (rowH - 8) / 2;
				drawMenuIcon(graphics, item.icon(), textX, iconY, color);
				textX += ICON_SLOT_W;
			}

			if (item.hasThumbnail()) {
				int tx = textX;
				int ty = cy + (rowH - THUMB_H) / 2;
				graphics.fill(tx, ty, tx + THUMB_W, ty + THUMB_H, 0xFF0B111E);
				TexId tex = item.thumbnailSupplier().get();
				if (tex != null) {
					graphics.blit(tex, tx, ty, THUMB_W, THUMB_H);
				}
				graphics.outline(tx, ty, THUMB_W, THUMB_H,
						hovered ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
				textX += THUMB_W + 6;
				if (hovered) {
					thumbHit = new RenderThumbHit(item, tex, cy);
				}
			}

			if (item.hasSubmenu()) {
				textRight -= 9;
				SlateTheme.drawText(graphics, font, "▸", px + pw - PADDING - 7, cy + (rowH - font.lineHeight) / 2, color);
			}

			int textAvail = Math.max(24, textRight - textX);
			String text = SlateTheme.ellipsize(font, item.label(), textAvail);
			int textY = cy + (rowH - font.lineHeight) / 2;
			SlateTheme.drawText(graphics, font, text, textX, textY, color);
			cy += rowH;
		}
		return thumbHit;
	}

	private void renderFloatingPreview(
			GuiDraw graphics,
			Font font,
			MenuItem item,
			TexId tex,
			int rowY,
			int anchorX,
			int anchorW) {
		int rightAvail = this.screenW - (anchorX + anchorW + 12);
		int leftAvail = anchorX - 12;
		boolean placeRight = rightAvail >= 180 || rightAvail >= leftAvail;
		int sideAvail = placeRight ? rightAvail : leftAvail;

		int maxW = Math.min(240, (int) Math.round(this.screenW * 0.42));
		int imgW = Math.clamp(sideAvail - 10, Math.min(120, maxW), Math.max(120, maxW));
		int imgH = Math.max(68, (int) Math.round(imgW * 9.0 / 16.0));
		int maxImgH = Math.max(48, this.screenH - 34);
		if (imgH > maxImgH) {
			imgH = maxImgH;
			imgW = Math.max(85, (int) Math.round(imgH * 16.0 / 9.0));
		}

		int cardW = imgW + 8;
		int cardH = imgH + 20;

		int px = placeRight
				? Math.min(this.screenW - cardW - 6, anchorX + anchorW + 6)
				: Math.max(6, anchorX - cardW - 6);
		int py = Math.max(6, Math.min(rowY - cardH / 3, this.screenH - cardH - 6));

		graphics.fill(px + 2, py + 2, px + cardW + 2, py + cardH + 2, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, px, py, cardW, cardH, SlateTheme.SURFACE_BG, SlateTheme.ACCENT_CYAN);
		int ix = px + 4;
		int iy = py + 4;
		graphics.fill(ix, iy, ix + imgW, iy + imgH, 0xFF0B111E);
		if (tex != null) {
			graphics.blit(tex, ix, iy, imgW, imgH);
		} else {
			SlateTheme.drawCenteredText(graphics, font, "...", ix + imgW / 2, iy + imgH / 2 - 4, SlateTheme.TEXT_MUTED);
		}
		graphics.outline(ix, iy, imgW, imgH, SlateTheme.BORDER_SUBTLE);
		String cap = SlateTheme.ellipsize(font, item.label(), imgW);
		SlateTheme.drawText(graphics, font, cap, ix, iy + imgH + 4, SlateTheme.TEXT_PRIMARY);
	}

	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (!this.open) {
			return false;
		}
		if (this.activeSubmenuIndex >= 0 && this.activeSubmenuIndex < this.items.size()) {
			boolean insideSub = mouseX >= this.subX && mouseX < this.subX + this.subWidth
					&& mouseY >= this.subY && mouseY < this.subY + this.subHeight;
			if (insideSub) {
				if (button != InputConstants.MOUSE_BUTTON_LEFT) {
					return true;
				}
				List<MenuItem> children = this.items.get(this.activeSubmenuIndex).children();
				int cy = this.subY + PADDING;
				for (MenuItem child : children) {
					int rowH = rowHeight(child);
					if (!child.header() && !child.isSeparator() && mouseY >= cy && mouseY < cy + rowH) {
						Runnable action = child.action();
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

		boolean insideRoot = mouseX >= this.menuX && mouseX < this.menuX + this.menuWidth
				&& mouseY >= this.menuY && mouseY < this.menuY + this.menuHeight;
		if (!insideRoot) {
			close();
			return true;
		}
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		int cy = this.menuY + PADDING;
		for (int i = 0; i < this.items.size(); i++) {
			MenuItem item = this.items.get(i);
			int rowH = rowHeight(item);
			if (!item.header() && !item.isSeparator() && mouseY >= cy && mouseY < cy + rowH) {
				if (item.hasSubmenu()) {
					if (this.lastFont != null) {
						updateSubmenuLayout(i, cy, this.lastFont);
					} else {
						this.activeSubmenuIndex = i;
					}
					return true;
				}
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

	private static void drawMenuIcon(GuiDraw g, MenuIcon icon, int x, int y, int c) {
		switch (icon) {
			case ADD -> {
				g.fill(x + 3, y + 1, x + 5, y + 7, c);
				g.fill(x + 1, y + 3, x + 7, y + 5, c);
			}
			case TEXT -> {
				g.fill(x + 1, y + 1, x + 7, y + 2, c);
				g.fill(x + 3, y + 2, x + 5, y + 7, c);
			}
			case IMAGE -> {
				g.outline(x + 1, y + 1, 6, 6, c);
				g.fill(x + 2, y + 5, x + 4, y + 6, c);
				g.fill(x + 4, y + 4, x + 6, y + 6, c);
			}
			case STICKER -> {
				g.fill(x + 3, y + 1, x + 5, y + 7, c);
				g.fill(x + 1, y + 3, x + 7, y + 5, c);
				g.fill(x + 2, y + 2, x + 6, y + 6, c);
			}
			case STAMP -> {
				g.fill(x + 2, y + 1, x + 6, y + 4, c);
				g.fill(x + 1, y + 5, x + 7, y + 7, c);
			}
			case QUOTE -> {
				g.outline(x + 1, y + 1, 6, 5, c);
				g.fill(x + 2, y + 6, x + 4, y + 7, c);
			}
			case ITEM -> {
				g.fill(x + 3, y + 1, x + 5, y + 3, c);
				g.fill(x + 2, y + 3, x + 6, y + 5, c);
				g.fill(x + 3, y + 5, x + 5, y + 7, c);
			}
			case BOOK -> {
				g.outline(x + 1, y + 1, 6, 6, c);
				g.fill(x + 3, y + 2, x + 4, y + 6, c);
			}
			case TIMELAPSE -> {
				g.outline(x + 1, y + 1, 6, 6, c);
				g.fill(x + 3, y + 2, x + 4, y + 5, c);
				g.fill(x + 4, y + 4, x + 6, y + 5, c);
			}
			case EXPORT -> {
				g.fill(x + 3, y + 1, x + 5, y + 5, c);
				g.fill(x + 2, y + 2, x + 6, y + 3, c);
				g.fill(x + 1, y + 6, x + 7, y + 7, c);
			}
			case ADDON -> {
				g.fill(x + 1, y + 1, x + 4, y + 4, c);
				g.fill(x + 4, y + 4, x + 7, y + 7, c);
				g.fill(x + 5, y + 1, x + 7, y + 3, c);
			}
			case EDIT -> {
				g.fill(x + 5, y + 1, x + 7, y + 3, c);
				g.fill(x + 3, y + 3, x + 5, y + 5, c);
				g.fill(x + 1, y + 5, x + 3, y + 7, c);
			}
			case TRASH -> {
				g.fill(x + 2, y + 1, x + 6, y + 2, c);
				g.outline(x + 2, y + 2, 4, 5, c);
			}
			case LAYERS -> {
				g.fill(x + 1, y + 1, x + 6, y + 3, c);
				g.fill(x + 2, y + 4, x + 7, y + 6, c);
				g.fill(x + 1, y + 6, x + 6, y + 7, c);
			}
			case FLIP -> {
				g.fill(x + 1, y + 2, x + 7, y + 3, c);
				g.fill(x + 5, y + 1, x + 7, y + 4, c);
				g.fill(x + 1, y + 5, x + 7, y + 6, c);
				g.fill(x + 1, y + 4, x + 3, y + 7, c);
			}
			case EXPAND -> {
				g.fill(x + 1, y + 1, x + 3, y + 2, c);
				g.fill(x + 1, y + 1, x + 2, y + 3, c);
				g.fill(x + 5, y + 1, x + 7, y + 2, c);
				g.fill(x + 6, y + 1, x + 7, y + 3, c);
				g.fill(x + 1, y + 6, x + 3, y + 7, c);
				g.fill(x + 1, y + 5, x + 2, y + 7, c);
				g.fill(x + 5, y + 6, x + 7, y + 7, c);
				g.fill(x + 6, y + 5, x + 7, y + 7, c);
			}
			case NONE -> {}
		}
	}
}
