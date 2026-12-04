package com.melttape.client.ui.book;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.InlineTextEditor;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.ItemBadgeStyle;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.storage.CustomAssetCatalog;
import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Floating style picker &amp; custom badge creator popup for {@code item_chip} widgets.
 */
public final class ItemBadgeStylePicker {
	private static final Logger LOGGER = LoggerFactory.getLogger(MeltTapeClientMod.MOD_ID);

	private static final int[] BG_PALETTE = {
			0xEE1E293B, 0xEE0F172A, 0xEE1C1612, 0xEE064E3B,
			0xEE4C1D95, 0xF2EFE3C8, 0xFFF8FAFC, 0xFF8B8B8B
	};
	private static final int[] ACCENT_PALETTE = {
			0xFF38BDF8, 0xFFFACC15, 0xFFFB7185, 0xFF34D399,
			0xFFC084FC, 0xFFD4AF37, 0xFF9A7B4F, 0xFFFFFFFF
	};

	private record StyleCardHit(Rect rect, String styleId) {
	}

	private record SwatchHit(Rect rect, int color) {
	}

	private boolean open = false;
	private boolean creatorMode = false;
	private int targetPage = 0;
	private String targetWidgetId = "";
	private String activeStyleId = "classic";
	private ItemStack previewStack = ItemStack.EMPTY;
	private List<ItemBadgeStyle> cachedStyles = ItemBadgeStyle.builtInStyles();

	private Rect pickerRect = new Rect(0, 0, 218, 148);
	private Rect openFolderRect = new Rect(0, 0, 0, 0);
	private Rect refreshRect = new Rect(0, 0, 0, 0);
	private Rect newStyleBtnRect = new Rect(0, 0, 0, 0);
	private Rect backBtnRect = new Rect(0, 0, 0, 0);
	private Rect nameFieldRect = new Rect(0, 0, 0, 0);
	private Rect decorationBtnRect = new Rect(0, 0, 0, 0);
	private Rect slotToggleRect = new Rect(0, 0, 0, 0);
	private Rect saveBtnRect = new Rect(0, 0, 0, 0);

	private final List<StyleCardHit> styleCardHits = new ArrayList<>();
	private final List<SwatchHit> bgSwatchHits = new ArrayList<>();
	private final List<SwatchHit> accentSwatchHits = new ArrayList<>();

	private int scrollRow = 0;
	private int maxScroll = 0;

	// Creator draft state
	private String draftName = "Custom Relic";
	private int draftBg = BG_PALETTE[0];
	private int draftBorder = ACCENT_PALETTE[0];
	private int draftAccent = ACCENT_PALETTE[0];
	private int draftDecIndex = 2; // double_border
	private boolean draftSlotBg = true;

	public boolean isOpen() {
		return this.open;
	}

	public void close() {
		this.open = false;
		this.creatorMode = false;
	}

	public Rect pickerRect() {
		return this.pickerRect;
	}

	public Rect newStyleBtnRect() {
		return this.newStyleBtnRect;
	}

	public Rect saveBtnRect() {
		return this.saveBtnRect;
	}

	public Optional<Rect> styleCardRect(String styleId) {
		for (StyleCardHit hit : this.styleCardHits) {
			if (Objects.equals(hit.styleId(), styleId)) {
				return Optional.of(hit.rect());
			}
		}
		return Optional.empty();
	}

	public void open(
			int pageIndex,
			String widgetId,
			CanvasWidget widget,
			int anchorX,
			int anchorY,
			Path libraryRoot) {
		this.targetPage = pageIndex;
		this.targetWidgetId = widgetId == null ? "" : widgetId;
		this.activeStyleId = widget != null && widget.frameId != null && !widget.frameId.isBlank()
				? widget.frameId.trim() : ItemBadgeStyle.CLASSIC.id();
		this.previewStack = ClientItemBadgeRenderer.resolveStack(widget);
		this.cachedStyles = ClientItemBadgeRenderer.allStyles(libraryRoot);
		this.pickerRect = new Rect(anchorX, anchorY, 218, 148);
		this.scrollRow = 0;
		this.creatorMode = false;
		this.open = true;
	}

	public void render(
			GuiGraphicsExtractor graphics,
			Font font,
			AlbumSessionController controller,
			DraftCLayout layout,
			SbClipTexturePlayer player,
			int mouseX,
			int mouseY) {
		if (!this.open) {
			return;
		}

		this.styleCardHits.clear();
		this.bgSwatchHits.clear();
		this.accentSwatchHits.clear();
		this.openFolderRect = new Rect(0, 0, 0, 0);
		this.refreshRect = new Rect(0, 0, 0, 0);
		this.newStyleBtnRect = new Rect(0, 0, 0, 0);
		this.backBtnRect = new Rect(0, 0, 0, 0);
		this.nameFieldRect = new Rect(0, 0, 0, 0);
		this.decorationBtnRect = new Rect(0, 0, 0, 0);
		this.slotToggleRect = new Rect(0, 0, 0, 0);
		this.saveBtnRect = new Rect(0, 0, 0, 0);

		int pad = 6;
		int w = 222;
		int h = this.creatorMode ? 160 : 148;
		int sx = Math.max(8, Math.min(layout.outerPanel().right() - w - 8, this.pickerRect.x()));
		int sy = Math.max(8, Math.min(layout.outerPanel().bottom() - h - 8, this.pickerRect.y()));
		this.pickerRect = new Rect(sx, sy, w, h);

		graphics.fill(sx + 2, sy + 2, sx + w + 2, sy + h + 2, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, sx, sy, w, h, SlateTheme.SURFACE_BG, SlateTheme.ACCENT_CYAN);

		if (this.creatorMode) {
			renderCreatorView(graphics, font, controller.activePaperStyle(), player, sx, sy, w, h, pad, mouseX, mouseY);
		} else {
			renderBrowseView(graphics, font, controller.activePaperStyle(), player, sx, sy, w, h, pad, mouseX, mouseY);
		}
	}

	private void renderBrowseView(
			GuiGraphicsExtractor graphics,
			Font font,
			PaperStyle paper,
			SbClipTexturePlayer player,
			int sx,
			int sy,
			int w,
			int h,
			int pad,
			int mouseX,
			int mouseY) {
		this.openFolderRect = new Rect(sx + w - 37, sy + 4, 14, 12);
		this.refreshRect = new Rect(sx + w - 20, sy + 4, 14, 12);

		String title = Component.translatable("melt_tape.badge.picker_title").getString();
		if (this.openFolderRect.contains(mouseX, mouseY)) {
			title = Component.translatable("melt_tape.badge.open_folder").getString();
		} else if (this.refreshRect.contains(mouseX, mouseY)) {
			title = Component.translatable("melt_tape.badge.refresh").getString();
		}
		SlateTheme.drawText(graphics, font, SlateTheme.ellipsize(font, title, w - 48), sx + pad, sy + 6, SlateTheme.TEXT_MUTED);

		drawHeaderIconBtn(graphics, font, this.openFolderRect, "📁", mouseX, mouseY);
		drawHeaderIconBtn(graphics, font, this.refreshRect, "↻", mouseX, mouseY);

		int gridY = sy + 20;
		int footerH = 22;
		int cols = 2;
		int gapX = 5;
		int gapY = 4;
		int cellW = (w - pad * 2 - gapX - 6) / cols;
		int cellH = 28;
		int visibleRows = 3;
		int totalRows = (this.cachedStyles.size() + cols - 1) / cols;
		this.maxScroll = Math.max(0, totalRows - visibleRows);
		this.scrollRow = Math.max(0, Math.min(this.maxScroll, this.scrollRow));

		int startIdx = this.scrollRow * cols;
		int endIdx = Math.min(this.cachedStyles.size(), startIdx + visibleRows * cols);
		for (int i = startIdx; i < endIdx; i++) {
			int rel = i - startIdx;
			int r = rel / cols;
			int c = rel % cols;
			int cx = sx + pad + c * (cellW + gapX);
			int cy = gridY + r * (cellH + gapY);
			Rect cell = new Rect(cx, cy, cellW, cellH);

			ItemBadgeStyle style = this.cachedStyles.get(i);
			boolean active = Objects.equals(style.id(), this.activeStyleId);
			boolean hover = cell.contains(mouseX, mouseY);

			// Draw paper-matched backing swatch behind transparent/paper-adapted styles so previews stay crisp
			if (style.usePaperColors()) {
				graphics.fill(cx, cy, cx + cellW, cy + cellH, paper.paperBg());
			}
			ClientItemBadgeRenderer.drawBadgeFrame(graphics, cell, style, paper, player);
			if (active || hover) {
				graphics.outline(cx - 1, cy - 1, cellW + 2, cellH + 2,
						active ? SlateTheme.ACCENT_CYAN : 0xFFFFFFFF);
			}

			int iconX = cx + 5;
			int iconY = cy + (cellH - 16) / 2;
			ClientItemBadgeRenderer.drawIconSlotWell(graphics, iconX, iconY, cellW, cellH, style, paper);
			if (!this.previewStack.isEmpty()) {
				graphics.item(this.previewStack, iconX, iconY);
			} else {
				SlateTheme.drawCenteredText(graphics, font, "★", iconX + 8, iconY + 4, style.accentColor());
			}

			String label = (active ? "✓ " : "") + ClientItemBadgeRenderer.styleDisplayName(style).getString();
			String ell = SlateTheme.ellipsize(font, label, cellW - 29);
			int textY = cy + (cellH - font.lineHeight) / 2;
			if (style.usePaperColors()) {
				SlateTheme.drawPaperText(graphics, font, ell, iconX + 19, textY, paper.textPrimary(), paper);
			} else {
				graphics.text(font, ell, iconX + 19, textY, style.textColor(), style.textShadow());
			}
			this.styleCardHits.add(new StyleCardHit(cell, style.id()));
		}

		if (this.maxScroll > 0) {
			int trackX = sx + w - 6;
			int trackY = gridY;
			int trackH = visibleRows * (cellH + gapY) - gapY;
			graphics.fill(trackX, trackY, trackX + 2, trackY + trackH, SlateTheme.BORDER_SUBTLE);
			int thumbH = Math.max(14, trackH * visibleRows / Math.max(1, totalRows));
			int thumbY = trackY + (int) ((trackH - thumbH) * (this.scrollRow / (double) this.maxScroll));
			graphics.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, SlateTheme.ACCENT_CYAN);
		}

		this.newStyleBtnRect = new Rect(sx + pad, sy + h - footerH, w - pad * 2, 16);
		boolean hoverNew = this.newStyleBtnRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics,
				this.newStyleBtnRect.x(), this.newStyleBtnRect.y(),
				this.newStyleBtnRect.width(), this.newStyleBtnRect.height(),
				hoverNew ? SlateTheme.ACCENT_FILL_HOVER : SlateTheme.ACCENT_FILL,
				hoverNew ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_HOVER);
		SlateTheme.drawCenteredText(graphics, font,
				Component.translatable("melt_tape.badge.new_style"),
				this.newStyleBtnRect.x() + this.newStyleBtnRect.width() / 2,
				this.newStyleBtnRect.y() + 4,
				SlateTheme.TEXT_PRIMARY);
	}

	private void renderCreatorView(
			GuiGraphicsExtractor graphics,
			Font font,
			PaperStyle paper,
			SbClipTexturePlayer player,
			int sx,
			int sy,
			int w,
			int h,
			int pad,
			int mouseX,
			int mouseY) {
		this.backBtnRect = new Rect(sx + w - 48, sy + 4, 42, 12);
		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.badge.creator_title"), w - 58),
				sx + pad, sy + 6, SlateTheme.TEXT_MUTED);
		boolean hoverBack = this.backBtnRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.backBtnRect.x(), this.backBtnRect.y(),
				this.backBtnRect.width(), this.backBtnRect.height(),
				SlateTheme.INPUT_BG, hoverBack ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font,
				Component.translatable("melt_tape.badge.back"),
				this.backBtnRect.x() + this.backBtnRect.width() / 2, this.backBtnRect.y() + 2, SlateTheme.TEXT_PRIMARY);

		// Live preview card over a subtle paper backdrop strip
		ItemBadgeStyle draft = buildDraftStyle();
		graphics.fill(sx + pad - 1, sy + 19, sx + w - pad + 1, sy + 45, paper.paperBg());
		Rect previewBox = new Rect(sx + pad + 1, sy + 20, w - pad * 2 - 2, 24);
		ClientItemBadgeRenderer.drawBadgeFrame(graphics, previewBox, draft, paper, player);
		int pIconX = previewBox.x() + 6;
		int pIconY = previewBox.y() + 4;
		ClientItemBadgeRenderer.drawIconSlotWell(graphics, pIconX, pIconY, previewBox.width(), previewBox.height(), draft, paper);
		if (!this.previewStack.isEmpty()) {
			graphics.item(this.previewStack, pIconX, pIconY);
			String previewLabel = SlateTheme.ellipsize(font, this.previewStack.getHoverName().getString(), previewBox.width() - 32);
			graphics.text(font, previewLabel, pIconX + 20, previewBox.y() + 8, draft.textColor(), draft.textShadow());
		} else {
			String previewLabel = SlateTheme.ellipsize(font, this.draftName, previewBox.width() - 32);
			graphics.text(font, previewLabel, pIconX + 20, previewBox.y() + 8, draft.textColor(), draft.textShadow());
		}

		// Name field
		int rowY = sy + 49;
		String namePrefix = Component.translatable("melt_tape.badge.field_name").getString();
		SlateTheme.drawText(graphics, font, namePrefix, sx + pad, rowY + 3, SlateTheme.TEXT_SECONDARY);
		int nameX = sx + pad + font.width(namePrefix) + 6;
		this.nameFieldRect = new Rect(nameX, rowY, Math.max(40, sx + w - pad - nameX), 14);
		SlateTheme.drawCard(graphics, this.nameFieldRect.x(), this.nameFieldRect.y(),
				this.nameFieldRect.width(), this.nameFieldRect.height(),
				SlateTheme.INPUT_BG,
				this.nameFieldRect.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, this.draftName, this.nameFieldRect.width() - 8),
				this.nameFieldRect.x() + 4, this.nameFieldRect.y() + 3, SlateTheme.TEXT_PRIMARY);

		// Background color swatches
		rowY += 18;
		String bgLbl = Component.translatable("melt_tape.badge.field_bg").getString();
		SlateTheme.drawText(graphics, font, bgLbl, sx + pad, rowY + 3, SlateTheme.TEXT_SECONDARY);
		int swStartX = sx + 54;
		for (int i = 0; i < BG_PALETTE.length; i++) {
			int color = BG_PALETTE[i];
			Rect sw = new Rect(swStartX + i * 19, rowY, 15, 13);
			this.bgSwatchHits.add(new SwatchHit(sw, color));
			graphics.fill(sw.x(), sw.y(), sw.right(), sw.bottom(), color | 0xFF000000);
			graphics.outline(sw.x(), sw.y(), sw.width(), sw.height(),
					this.draftBg == color ? 0xFFFFFFFF : SlateTheme.BORDER_SUBTLE);
		}

		// Accent/Border color swatches
		rowY += 17;
		String accLbl = Component.translatable("melt_tape.badge.field_accent").getString();
		SlateTheme.drawText(graphics, font, accLbl, sx + pad, rowY + 3, SlateTheme.TEXT_SECONDARY);
		for (int i = 0; i < ACCENT_PALETTE.length; i++) {
			int color = ACCENT_PALETTE[i];
			Rect sw = new Rect(swStartX + i * 19, rowY, 15, 13);
			this.accentSwatchHits.add(new SwatchHit(sw, color));
			graphics.fill(sw.x(), sw.y(), sw.right(), sw.bottom(), color);
			graphics.outline(sw.x(), sw.y(), sw.width(), sw.height(),
					this.draftAccent == color ? 0xFFFFFFFF : SlateTheme.BORDER_SUBTLE);
		}

		// Decoration selector + Icon Slot toggle
		rowY += 18;
		int halfW = (w - pad * 2 - 4) / 2;
		this.decorationBtnRect = new Rect(sx + pad, rowY, halfW, 15);
		this.slotToggleRect = new Rect(sx + pad + halfW + 4, rowY, halfW, 15);

		String decName = Component.translatable("melt_tape.badge.dec." + currentDraftDecoration()).getString();
		String decText = Component.translatable("melt_tape.badge.field_frame").getString() + ": " + decName;
		drawCompactBtn(graphics, font, this.decorationBtnRect, decText, mouseX, mouseY);

		String slotText = Component.translatable("melt_tape.badge.field_slot").getString()
				+ ": " + (this.draftSlotBg ? "ON" : "OFF");
		drawCompactBtn(graphics, font, this.slotToggleRect, slotText, mouseX, mouseY);

		// Save & Apply button
		this.saveBtnRect = new Rect(sx + pad, sy + h - 22, w - pad * 2, 16);
		boolean hoverSave = this.saveBtnRect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.saveBtnRect.x(), this.saveBtnRect.y(),
				this.saveBtnRect.width(), this.saveBtnRect.height(),
				hoverSave ? SlateTheme.ACCENT_FILL_HOVER : SlateTheme.ACCENT_FILL,
				hoverSave ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_HOVER);
		SlateTheme.drawCenteredText(graphics, font,
				Component.translatable("melt_tape.badge.save_apply"),
				this.saveBtnRect.x() + this.saveBtnRect.width() / 2,
				this.saveBtnRect.y() + 4,
				SlateTheme.TEXT_PRIMARY);
	}

	private static void drawHeaderIconBtn(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect rect,
			String glyph,
			int mouseX,
			int mouseY) {
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(),
				SlateTheme.INPUT_BG,
				rect.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		graphics.text(font, glyph, rect.x() + 3, rect.y() + 2, SlateTheme.TEXT_PRIMARY, SlateTheme.TEXT_SHADOW);
	}

	private static void drawCompactBtn(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect rect,
			String label,
			int mouseX,
			int mouseY) {
		boolean hover = rect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(),
				hover ? SlateTheme.SURFACE_HOVER : SlateTheme.INPUT_BG,
				hover ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font,
				SlateTheme.ellipsize(font, label, rect.width() - 6),
				rect.x() + rect.width() / 2, rect.y() + 3, SlateTheme.TEXT_PRIMARY);
	}

	private String currentDraftDecoration() {
		return ItemBadgeStyle.DECORATIONS.get(Math.floorMod(this.draftDecIndex, ItemBadgeStyle.DECORATIONS.size()));
	}

	private ItemBadgeStyle buildDraftStyle() {
		boolean dark = ItemBadgeStyle.isDarkColor(this.draftBg);
		int textColor = dark ? 0xFFF8FAFC : 0xFF1E293B;
		String name = this.draftName == null || this.draftName.isBlank() ? "Custom Relic" : this.draftName.trim();
		return new ItemBadgeStyle(
				"custom:draft",
				name,
				"",
				false,
				this.draftBg,
				this.draftBorder,
				this.draftAccent,
				textColor,
				dark,
				currentDraftDecoration(),
				this.draftSlotBg,
				null);
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
		if (!this.open || !this.pickerRect.contains((int) mouseX, (int) mouseY)) {
			return false;
		}
		if (!this.creatorMode && this.maxScroll > 0 && verticalAmount != 0.0) {
			int delta = verticalAmount < 0 ? 1 : -1;
			this.scrollRow = Math.max(0, Math.min(this.maxScroll, this.scrollRow + delta));
		}
		return true;
	}

	public boolean mouseClicked(
			double mouseX,
			double mouseY,
			int button,
			Screen owner,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			InlineTextEditor inlineEditor) {
		if (!this.open) {
			return false;
		}
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			this.open = false;
			this.creatorMode = false;
			return true;
		}

		if (this.creatorMode) {
			if (this.backBtnRect.contains(mouseX, mouseY)) {
				this.creatorMode = false;
				JournalSounds.playClick();
				return true;
			}
			if (this.nameFieldRect.contains(mouseX, mouseY) && inlineEditor != null) {
				inlineEditor.open(
						owner,
						Component.translatable("melt_tape.editor.new_badge_style"),
						this.draftName,
						32,
						next -> {
							if (!next.isBlank()) {
								this.draftName = next.trim();
							}
						});
				return true;
			}
			for (SwatchHit sw : this.bgSwatchHits) {
				if (sw.rect().contains(mouseX, mouseY)) {
					this.draftBg = sw.color();
					JournalSounds.playClick();
					return true;
				}
			}
			for (SwatchHit sw : this.accentSwatchHits) {
				if (sw.rect().contains(mouseX, mouseY)) {
					this.draftAccent = sw.color();
					this.draftBorder = sw.color();
					JournalSounds.playClick();
					return true;
				}
			}
			if (this.decorationBtnRect.contains(mouseX, mouseY)) {
				this.draftDecIndex = (this.draftDecIndex + 1) % ItemBadgeStyle.DECORATIONS.size();
				JournalSounds.playClick();
				return true;
			}
			if (this.slotToggleRect.contains(mouseX, mouseY)) {
				this.draftSlotBg = !this.draftSlotBg;
				JournalSounds.playClick();
				return true;
			}
			if (this.saveBtnRect.contains(mouseX, mouseY)) {
				try {
					ItemBadgeStyle saved = CustomAssetCatalog.saveCustomBadgeStyle(
							controller.library().rootDir(), buildDraftStyle());
					this.cachedStyles = ClientItemBadgeRenderer.allStyles(controller.library().rootDir());
					controller.setItemChipStyle(this.targetPage, this.targetWidgetId, saved.id());
					JournalSounds.playPlaceWidget();
				} catch (IOException ex) {
					LOGGER.warn("Failed to save custom badge style", ex);
				}
				close();
				return true;
			}
			if (this.pickerRect.contains(mouseX, mouseY)) {
				return true;
			}
			close();
			return true;
		}

		// Browse mode
		if (this.openFolderRect.contains(mouseX, mouseY)) {
			try {
				Path dir = controller.library().badgesDir();
				Files.createDirectories(dir);
				Blaze3D.openPath(dir);
			} catch (IOException ex) {
				LOGGER.warn("Failed to open badge styles folder", ex);
			}
			return true;
		}
		if (this.refreshRect.contains(mouseX, mouseY)) {
			if (player != null) {
				player.clearCustomAssetCache();
			}
			this.cachedStyles = ClientItemBadgeRenderer.allStyles(controller.library().rootDir());
			this.scrollRow = 0;
			JournalSounds.playClick();
			return true;
		}
		for (StyleCardHit hit : this.styleCardHits) {
			if (hit.rect().contains(mouseX, mouseY)) {
				controller.setItemChipStyle(this.targetPage, this.targetWidgetId, hit.styleId());
				JournalSounds.playClick();
				close();
				return true;
			}
		}
		if (this.newStyleBtnRect.contains(mouseX, mouseY)) {
			this.creatorMode = true;
			JournalSounds.playClick();
			return true;
		}
		if (this.pickerRect.contains(mouseX, mouseY)) {
			return true;
		}
		close();
		return true;
	}
}
