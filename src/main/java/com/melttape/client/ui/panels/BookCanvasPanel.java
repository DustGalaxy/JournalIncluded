package com.melttape.client.ui.panels;

import com.melttape.MeltTapeClientMod;
import com.melttape.api.MediaExporter;
import com.melttape.api.MeltTapeAddon;
import com.melttape.client.ui.book.WidgetHandleRenderer;
import com.melttape.client.ui.book.WidgetHandleRenderer.HandleHit;
import com.melttape.client.ui.context.ContextMenuOverlay;
import com.melttape.client.ui.context.ContextMenuOverlay.MenuItem;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookCoverStyle;
import com.melttape.core.scrapbook.BookLayoutCalculator;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.DrawStroke;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.scrapbook.ScrapbookPage;
import com.melttape.core.scrapbook.StrokePoint;
import com.melttape.core.scrapbook.StrokeTool;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.StoryCollection;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.WrittenBookContent;

/**
 * Physical 2-page open book panel with direct-manipulation handles, right-click context menus,
 * autonomous {@code .sbclip} playback, Item Chips, collapsible PiP notes, and arrow drawing.
 */
public final class BookCanvasPanel {
	private static final List<String> VANILLA_TRACKS = List.of(
			"", "C418 — Sweden", "Lena Raine — Otherside", "Lena Raine — Pigstep", "C418 — Aria Math");
	private static final List<String> FRAME_STYLES = List.of("polaroid", "tape", "corners", "clean");

	private boolean editMode = false;
	private Rect musicPillRect = new Rect(0, 0, 0, 0);
	private Rect favBtnRect = new Rect(0, 0, 0, 0);
	private Rect editBtnRect = new Rect(0, 0, 0, 0);
	private Rect toolSelRect = new Rect(0, 0, 0, 0);
	private Rect toolArrowRect = new Rect(0, 0, 0, 0);
	private Rect toolUndoRect = new Rect(0, 0, 0, 0);
	private Rect prevSpreadRect = new Rect(0, 0, 0, 0);
	private Rect nextSpreadRect = new Rect(0, 0, 0, 0);
	private Rect addSpreadRect = new Rect(0, 0, 0, 0);
	private Rect clipPlayRect = new Rect(0, 0, 0, 0);
	private Rect clipScrubRect = new Rect(0, 0, 0, 0);

	private String activeDragWidgetId = "";
	private int activeDragPage = -1;
	private HandleHit activeHandle = HandleHit.NONE;
	private double dragStartMouseX;
	private double dragStartMouseY;
	private double origWidgetX;
	private double origWidgetY;
	private double origWidgetW;
	private double origWidgetH;

	private int drawingPage = -1;
	private StrokePoint drawStartPt;
	private StrokePoint drawCurPt;

	public boolean isEditMode() {
		return this.editMode;
	}

	public Rect editBtnRect() {
		return this.editBtnRect;
	}

	public void render(
			GuiGraphicsExtractor graphics,
			Font font,
			DraftCLayout layout,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			int mouseX,
			int mouseY) {
		ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);
		player.loadEntry(controller.library(), entry);

		renderTopBar(graphics, font, layout.bookHeaderBar(), controller, entry, mouseX, mouseY);
		renderStoryBookmarks(graphics, font, layout.bookCover(), controller);

		BookCoverStyle coverStyle = controller.activeCoverStyle();
		PaperStyle paperStyle = controller.activePaperStyle();
		SlateTheme.drawPhysicalBook(graphics, layout, coverStyle, paperStyle);

		CanvasBook book = controller.activeBook();
		int leftIdx = controller.leftPageIndex();
		int rightIdx = controller.rightPageIndex();

		if (leftIdx < book.pageCount()) {
			renderPageContent(graphics, font, layout.leftPage(), book.page(leftIdx), controller, player, entry, paperStyle, true, mouseX, mouseY);
		}
		if (rightIdx < book.pageCount()) {
			renderPageContent(graphics, font, layout.rightPage(), book.page(rightIdx), controller, player, entry, paperStyle, false, mouseX, mouseY);
		}

		// Live stroke preview while drawing an arrow
		if (this.drawingPage == leftIdx || this.drawingPage == rightIdx) {
			Rect pageRect = this.drawingPage == leftIdx ? layout.leftPage() : layout.rightPage();
			if (this.drawStartPt != null && this.drawCurPt != null) {
				drawArrowStroke(graphics, pageRect, this.drawStartPt, this.drawCurPt, SlateTheme.WARNING);
			}
		}

		// Slim 1-line bottom hint (replaces bulky bottom toolbar)
		Rect hintRect = layout.toolbar();
		String hintText = this.editMode
				? Component.translatable("melt_tape.book.hint_edit").getString()
				: Component.translatable("melt_tape.book.hint_read").getString();
		SlateTheme.drawText(
				graphics, font,
				SlateTheme.ellipsize(font, hintText, hintRect.width() - 90),
				hintRect.x(), hintRect.y() + 2, SlateTheme.TEXT_MUTED);
		String styleTag = coverStyle.name() + " / " + paperStyle.name();
		SlateTheme.drawText(
				graphics, font, styleTag,
				hintRect.right() - font.width(styleTag), hintRect.y() + 2, SlateTheme.TEXT_MUTED);
	}

	private void renderTopBar(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect bar,
			AlbumSessionController controller,
			ScrapbookEntryMetadata entry,
			int mouseX,
			int mouseY) {
		int x = bar.x();
		int y = bar.y() + 2;
		int h = 16;

		// Music track pill
		String track = entry != null && !entry.musicTrackId.isEmpty() ? entry.musicTrackId : "♪ Track";
		String trackLabel = SlateTheme.ellipsize(font, "♪ " + track, 95);
		int trackW = font.width(trackLabel) + 8;
		this.musicPillRect = new Rect(x, y, trackW, h);
		SlateTheme.drawCard(graphics, x, y, trackW, h,
				this.musicPillRect.contains(mouseX, mouseY) ? SlateTheme.SURFACE_HOVER : SlateTheme.SURFACE_BG,
				SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawText(graphics, font, trackLabel, x + 4, y + 4, SlateTheme.ACCENT_CYAN);
		x += trackW + 4;

		// Favorite toggle
		boolean fav = entry != null && entry.favorite;
		this.favBtnRect = new Rect(x, y, 16, h);
		SlateTheme.drawCard(graphics, x, y, 16, h,
				fav ? SlateTheme.SURFACE_ACTIVE : SlateTheme.SURFACE_BG,
				fav ? SlateTheme.WARNING : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font, "★", x + 8, y + 4, fav ? SlateTheme.WARNING : SlateTheme.TEXT_MUTED);
		x += 20;

		// Edit mode toggle
		Component editComp = Component.translatable(this.editMode ? "melt_tape.book.done" : "melt_tape.book.edit");
		int editW = Math.min(82, font.width(editComp) + 10);
		this.editBtnRect = new Rect(x, y, editW, h);
		SlateTheme.drawCard(graphics, x, y, editW, h,
				this.editMode ? SlateTheme.ACCENT_FILL : SlateTheme.SURFACE_BG,
				this.editMode ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font,
				SlateTheme.ellipsize(font, editComp, editW - 6), x + editW / 2, y + 4,
				this.editMode ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_SECONDARY);
		x += editW + 4;

		if (this.editMode) {
			this.toolSelRect = new Rect(x, y, 16, h);
			this.toolArrowRect = new Rect(x + 18, y, 16, h);
			this.toolUndoRect = new Rect(x + 36, y, 16, h);
			boolean isSel = controller.activeTool() == AlbumSessionController.Tool.SELECT;
			boolean isArr = controller.activeTool() == AlbumSessionController.Tool.ARROW;
			SlateTheme.drawCard(graphics, this.toolSelRect.x(), y, 16, h,
					isSel ? SlateTheme.ACCENT_FILL : SlateTheme.SURFACE_BG,
					isSel ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
			SlateTheme.drawCenteredText(graphics, font, "↖", this.toolSelRect.x() + 8, y + 4,
					isSel ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_SECONDARY);
			SlateTheme.drawCard(graphics, this.toolArrowRect.x(), y, 16, h,
					isArr ? SlateTheme.ACCENT_FILL : SlateTheme.SURFACE_BG,
					isArr ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
			SlateTheme.drawCenteredText(graphics, font, "↗", this.toolArrowRect.x() + 8, y + 4,
					isArr ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_SECONDARY);
			SlateTheme.drawCard(graphics, this.toolUndoRect.x(), y, 16, h,
					SlateTheme.SURFACE_BG, SlateTheme.BORDER_SUBTLE);
			SlateTheme.drawCenteredText(graphics, font, "↶", this.toolUndoRect.x() + 8, y + 4,
					controller.canUndo() ? SlateTheme.TEXT_PRIMARY : SlateTheme.TEXT_DISABLED);
		} else {
			this.toolSelRect = new Rect(0, 0, 0, 0);
			this.toolArrowRect = new Rect(0, 0, 0, 0);
			this.toolUndoRect = new Rect(0, 0, 0, 0);
		}

		// Right side: Spread navigation + (+ Page)
		Component addPageComp = Component.translatable("melt_tape.screen.scrapbook.add_page");
		int addW = Math.min(68, font.width(addPageComp) + 8);
		this.addSpreadRect = new Rect(bar.right() - addW, y, addW, h);
		SlateTheme.drawCard(graphics, this.addSpreadRect.x(), y, addW, h,
				SlateTheme.ACCENT_FILL, SlateTheme.ACCENT_CYAN);
		SlateTheme.drawCenteredText(graphics, font,
				SlateTheme.ellipsize(font, addPageComp, addW - 4),
				this.addSpreadRect.x() + addW / 2, y + 4, SlateTheme.ACCENT_CYAN);

		this.nextSpreadRect = new Rect(this.addSpreadRect.x() - 18, y, 15, h);
		String pageCounter = (controller.leftPageIndex() + 1) + "-" + (controller.rightPageIndex() + 1)
				+ "/" + controller.activeBook().pageCount();
		int counterW = font.width(pageCounter) + 8;
		int counterX = this.nextSpreadRect.x() - counterW;
		this.prevSpreadRect = new Rect(counterX - 16, y, 15, h);

		SlateTheme.drawCard(graphics, this.prevSpreadRect.x(), y, 15, h, SlateTheme.SURFACE_BG, SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font, "◀", this.prevSpreadRect.x() + 7, y + 4, SlateTheme.TEXT_SECONDARY);
		SlateTheme.drawText(graphics, font, pageCounter, counterX + 4, y + 4, SlateTheme.TEXT_SECONDARY);
		SlateTheme.drawCard(graphics, this.nextSpreadRect.x(), y, 15, h, SlateTheme.SURFACE_BG, SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font, "▶", this.nextSpreadRect.x() + 7, y + 4, SlateTheme.TEXT_SECONDARY);
	}

	private void renderStoryBookmarks(GuiGraphicsExtractor graphics, Font font, Rect bookCover, AlbumSessionController controller) {
		List<StoryCollection> stories = controller.stories();
		int rx = bookCover.right() - 12;
		int ry = bookCover.y() - 9;
		for (int i = 0; i < Math.min(3, stories.size()); i++) {
			StoryCollection story = stories.get(i);
			String label = SlateTheme.ellipsize(font, story.title, 48);
			int tabW = font.width(label) + 8;
			rx -= (tabW + 3);
			if (rx <= bookCover.x() + 10) {
				break;
			}
			int color = story.accentHex | 0xFF000000;
			graphics.fill(rx, ry, rx + tabW, bookCover.y() + 1, color);
			graphics.outline(rx, ry, tabW, bookCover.y() - ry + 1, 0x66FFFFFF);
			graphics.text(font, label, rx + 4, ry + 2, 0xFFFFFFFF, true);
		}
	}

	private void renderPageContent(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect pageRect,
			ScrapbookPage page,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			ScrapbookEntryMetadata entry,
			PaperStyle paper,
			boolean isLeftPage,
			int mouseX,
			int mouseY) {
		graphics.enableScissor(pageRect.x(), pageRect.y(), pageRect.right(), pageRect.bottom());

		if (isLeftPage && entry != null) {
			String header = SlateTheme.ellipsize(font, entry.title.isEmpty() ? entry.id : entry.title, pageRect.width() - 16);
			SlateTheme.drawPaperText(graphics, font, header, pageRect.x() + 8, pageRect.y() + 5, paper.textPrimary(), paper);
		} else if (!isLeftPage && entry != null) {
			String worldLine = SlateTheme.ellipsize(font, entry.world.displayName(), pageRect.width() - 16);
			SlateTheme.drawPaperText(graphics, font, worldLine, pageRect.x() + 8, pageRect.y() + 5, paper.textMuted(), paper);
		}

		// Render widgets
		for (CanvasWidget widget : page.widgets) {
			Rect box = widgetScreenRect(pageRect, widget);
			renderWidget(graphics, font, box, widget, controller, player, entry, paper, mouseX, mouseY);
		}

		// Render drawn strokes
		for (DrawStroke stroke : page.strokes) {
			List<StrokePoint> pts = stroke.points;
			for (int i = 1; i < pts.size(); i++) {
				StrokePoint a = pts.get(i - 1);
				StrokePoint b = pts.get(i);
				if (stroke.tool == StrokeTool.ARROW && i == pts.size() - 1) {
					drawArrowStroke(graphics, pageRect, a, b, stroke.argbColor);
				} else {
					int x0 = BookLayoutCalculator.pageToScreenX(pageRect, a.x());
					int y0 = BookLayoutCalculator.pageToScreenY(pageRect, a.y());
					int x1 = BookLayoutCalculator.pageToScreenX(pageRect, b.x());
					int y1 = BookLayoutCalculator.pageToScreenY(pageRect, b.y());
					SlateTheme.drawLine(graphics, x0, y0, x1, y1, Math.max(1, Math.round(stroke.thickness)), stroke.argbColor);
				}
			}
		}

		// Corner Player Skin/Armor Micro-Badge on left page
		if (isLeftPage) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null) {
				int bx = pageRect.x() + 7;
				int by = pageRect.bottom() - 16;
				PlayerFaceExtractor.extractRenderState(graphics, mc.player.getSkin(), bx, by, 10);
				String name = SlateTheme.ellipsize(font, mc.player.getName().getString(), pageRect.width() - 46);
				SlateTheme.drawPaperText(graphics, font, name, bx + 13, by + 1, paper.textMuted(), paper);
			}
		}

		// Page number at bottom
		String pageNum = "— " + (page.pageIndex + 1) + " —";
		SlateTheme.drawPaperText(
				graphics, font, pageNum,
				pageRect.right() - font.width(pageNum) - 8,
				pageRect.bottom() - 12,
				paper.textMuted(), paper);

		graphics.disableScissor();

		// Draw selection handles OUTSIDE scissor so the top rotate knob never clips
		if (this.editMode && !controller.selectedWidgetId().isEmpty()) {
			for (CanvasWidget widget : page.widgets) {
				if (Objects.equals(widget.id, controller.selectedWidgetId())) {
					Rect box = widgetScreenRect(pageRect, widget);
					boolean rotating = this.activeHandle == HandleHit.ROTATE
							&& Objects.equals(this.activeDragWidgetId, widget.id);
					WidgetHandleRenderer.renderSelectionHandles(graphics, font, box, widget.rotationDeg, rotating);
					break;
				}
			}
		}
	}

	private void renderWidget(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			ScrapbookEntryMetadata entry,
			PaperStyle paper,
			int mouseX,
			int mouseY) {
		switch (widget.typeId) {
			case "photo", "clip" -> renderMediaWidget(graphics, font, box, widget, player, entry, paper);
			case "item_chip" -> renderItemChipWidget(graphics, font, box, widget, paper, mouseX, mouseY);
			case "pip_note" -> renderPipNoteWidget(graphics, font, box, widget, paper);
			case "sticker" -> renderStickerWidget(graphics, font, box, widget);
			default -> renderTextWidget(graphics, font, box, widget, paper);
		}
	}

	private void renderMediaWidget(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			SbClipTexturePlayer player,
			ScrapbookEntryMetadata entry,
			PaperStyle paper) {
		String frame = widget.frameId == null || widget.frameId.isBlank() ? "polaroid" : widget.frameId;
		int pad = "clean".equals(frame) ? 0 : 4;
		int bottomPad = "polaroid".equals(frame) ? 12 : pad;

		if (!"clean".equals(frame)) {
			SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), paper.cardBg(), paper.borderColor());
		}
		if ("polaroid".equals(frame) || "tape".equals(frame)) {
			int tapeW = Math.min(28, box.width() / 3);
			graphics.fill(box.x() + box.width() / 2 - tapeW / 2, box.y() - 2,
					box.x() + box.width() / 2 + tapeW / 2, box.y() + 3, 0xBBF59E0B);
		}

		int imgX = box.x() + pad;
		int imgY = box.y() + pad;
		int imgW = Math.max(8, box.width() - pad * 2);
		int imgH = Math.max(8, box.height() - pad - bottomPad);

		Identifier texId = player.textureId();
		if (texId != null) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, texId, imgX, imgY, 0.0f, 0.0f, imgW, imgH, imgW, imgH);
		} else {
			graphics.fill(imgX, imgY, imgX + imgW, imgY + imgH, 0xFF1E293B);
			SlateTheme.drawCenteredText(graphics, font, "No Media", imgX + imgW / 2, imgY + imgH / 2 - 4, SlateTheme.TEXT_MUTED);
		}

		// Clip player controls overlay
		if ("clip".equals(widget.typeId) || (entry != null && entry.kind == EntryKind.CLIP)) {
			int ctrlY = imgY + imgH - 13;
			graphics.fill(imgX, ctrlY, imgX + imgW, imgY + imgH, 0xAA000000);
			this.clipPlayRect = new Rect(imgX + 2, ctrlY + 1, 14, 11);
			graphics.fill(this.clipPlayRect.x(), this.clipPlayRect.y(),
					this.clipPlayRect.right(), this.clipPlayRect.bottom(), SlateTheme.ACCENT_CYAN);
			graphics.text(font, player.isPlaying() ? "||" : ">", this.clipPlayRect.x() + 4, this.clipPlayRect.y() + 2, 0xFF0F172A, false);

			int barX = this.clipPlayRect.right() + 4;
			int barW = Math.max(12, imgX + imgW - barX - 4);
			this.clipScrubRect = new Rect(barX, ctrlY + 4, barW, 5);
			graphics.fill(barX, ctrlY + 5, barX + barW, ctrlY + 8, 0x55FFFFFF);
			double frac = player.totalDurationMs() > 0
					? (double) player.playheadMs() / player.totalDurationMs()
					: 0.0;
			int fillW = Math.max(0, Math.min(barW, (int) Math.round(barW * frac)));
			graphics.fill(barX, ctrlY + 5, barX + fillW, ctrlY + 8, SlateTheme.ACCENT_CYAN);
		} else {
			this.clipPlayRect = new Rect(0, 0, 0, 0);
			this.clipScrubRect = new Rect(0, 0, 0, 0);
		}

		if ("polaroid".equals(frame) && entry != null && box.height() > 28) {
			String cap = SlateTheme.ellipsize(font, entry.biome.replace("minecraft:", ""), box.width() - 10);
			SlateTheme.drawPaperText(graphics, font, cap, box.x() + 5, box.bottom() - 10, paper.textMuted(), paper);
		}
	}

	private void renderItemChipWidget(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			PaperStyle paper,
			int mouseX,
			int mouseY) {
		SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), paper.cardBg(), paper.borderColor());
		String itemId = widget.properties.getOrDefault("itemId", "minecraft:netherite_sword");
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.tryParse(itemId));
		if (item == Items.AIR) {
			item = Items.NETHERITE_SWORD;
		}
		ItemStack iconStack = new ItemStack(item);
		graphics.pose().pushMatrix();
		graphics.pose().translate(box.x() + 2, box.y() + 2);
		float s = Math.max(0.5f, Math.min(1.0f, (box.height() - 4) / 16.0f));
		graphics.pose().scale(s, s);
		graphics.item(iconStack, 0, 0);
		graphics.pose().popMatrix();

		String label = widget.properties.getOrDefault("itemName", iconStack.getHoverName().getString());
		int textX = box.x() + Math.round(16 * s) + 5;
		SlateTheme.drawPaperText(
				graphics, font,
				SlateTheme.ellipsize(font, label, Math.max(12, box.right() - textX - 4)),
				textX, box.y() + Math.max(2, (box.height() - font.lineHeight) / 2),
				paper.textPrimary(), paper);

		if (box.contains(mouseX, mouseY) && !this.editMode) {
			String rawLines = widget.properties.getOrDefault("tooltipLines", label);
			List<Component> tip = new ArrayList<>();
			for (String line : rawLines.split("\n")) {
				if (!line.isBlank()) {
					tip.add(Component.literal(line));
				}
			}
			if (!tip.isEmpty()) {
				graphics.setComponentTooltipForNextFrame(font, tip, mouseX, mouseY);
			}
		}
	}

	private void renderPipNoteWidget(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			PaperStyle paper) {
		boolean collapsed = "true".equalsIgnoreCase(widget.properties.get("collapsed"));
		String kind = widget.properties.getOrDefault("kind", "book");
		int bg = "sign".equals(kind) ? paper.pipSignBg() : paper.pipBookBg();
		int accent = paper.isLight() ? 0xFF92400E : 0xFFFBBF24;
		int drawH = collapsed ? 16 : box.height();

		SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), drawH, bg, accent);
		String title = ("sign".equals(kind) ? "🪧 " : "📖 ") + widget.properties.getOrDefault("title", "Note");
		String btn = collapsed ? "[+]" : "[-]";
		int btnW = font.width(btn);
		SlateTheme.drawPaperText(graphics, font,
				SlateTheme.ellipsize(font, title, Math.max(16, box.width() - btnW - 10)),
				box.x() + 4, box.y() + 4, accent, paper);
		SlateTheme.drawPaperText(graphics, font, btn, box.right() - btnW - 4, box.y() + 4, paper.textPrimary(), paper);

		if (!collapsed && drawH > 24) {
			String body = widget.properties.getOrDefault("text", "");
			List<FormattedCharSequence> lines = font.split(Component.literal(body), Math.max(20, box.width() - 8));
			int textY = box.y() + 16;
			boolean shadow = !paper.isLight();
			for (FormattedCharSequence line : lines) {
				if (textY + font.lineHeight > box.y() + drawH - 2) {
					break;
				}
				graphics.text(font, line, box.x() + 4, textY, paper.textPrimary(), shadow);
				textY += font.lineHeight + 1;
			}
		}
	}

	private void renderStickerWidget(GuiGraphicsExtractor graphics, Font font, Rect box, CanvasWidget widget) {
		SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), SlateTheme.ACCENT_FILL, SlateTheme.ACCENT_CYAN);
		String text = widget.properties.getOrDefault("text", "★ GG!");
		SlateTheme.drawCenteredText(graphics, font,
				SlateTheme.ellipsize(font, text, box.width() - 6),
				box.x() + box.width() / 2, box.y() + (box.height() - font.lineHeight) / 2, SlateTheme.ACCENT_CYAN);
	}

	private void renderTextWidget(GuiGraphicsExtractor graphics, Font font, Rect box, CanvasWidget widget, PaperStyle paper) {
		SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), paper.cardBg(), paper.borderColor());
		String text = widget.properties.getOrDefault("text", "Note");
		SlateTheme.drawPaperText(graphics, font,
				SlateTheme.ellipsize(font, text, box.width() - 8),
				box.x() + 4, box.y() + 4, paper.textPrimary(), paper);
	}

	public boolean mouseClicked(
			double mouseX,
			double mouseY,
			int button,
			DraftCLayout layout,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			if (this.musicPillRect.contains(mouseX, mouseY)) {
				String cur = controller.selectedEntry().map(e -> e.musicTrackId).orElse("");
				int nextIdx = (VANILLA_TRACKS.indexOf(cur) + 1) % VANILLA_TRACKS.size();
				controller.setSelectedMusicTrack(VANILLA_TRACKS.get(nextIdx));
				return true;
			}
			if (this.favBtnRect.contains(mouseX, mouseY)) {
				controller.toggleSelectedFavorite();
				return true;
			}
			if (this.editBtnRect.contains(mouseX, mouseY)) {
				this.editMode = !this.editMode;
				controller.setActiveTool(AlbumSessionController.Tool.SELECT);
				return true;
			}
			if (this.editMode) {
				if (this.toolSelRect.contains(mouseX, mouseY)) {
					controller.setActiveTool(AlbumSessionController.Tool.SELECT);
					return true;
				}
				if (this.toolArrowRect.contains(mouseX, mouseY)) {
					controller.setActiveTool(AlbumSessionController.Tool.ARROW);
					return true;
				}
				if (this.toolUndoRect.contains(mouseX, mouseY)) {
					controller.undo();
					return true;
				}
			}
			if (this.prevSpreadRect.contains(mouseX, mouseY)) {
				controller.prevSpread();
				return true;
			}
			if (this.nextSpreadRect.contains(mouseX, mouseY)) {
				controller.nextSpread();
				return true;
			}
			if (this.addSpreadRect.contains(mouseX, mouseY)) {
				controller.addSpread();
				return true;
			}
		}

		// Playback buttons inside clip widget when not editing
		if (!this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT) {
			if (this.clipPlayRect.contains(mouseX, mouseY)) {
				player.togglePlay();
				return true;
			}
			if (this.clipScrubRect.contains(mouseX, mouseY)) {
				double frac = (mouseX - this.clipScrubRect.x()) / Math.max(1, this.clipScrubRect.width());
				player.seekFraction(frac);
				return true;
			}
		}

		// Determine which page was clicked
		int pageIndex = -1;
		Rect pageRect = null;
		if (layout.leftPage().contains(mouseX, mouseY)) {
			pageIndex = controller.leftPageIndex();
			pageRect = layout.leftPage();
		} else if (layout.rightPage().contains(mouseX, mouseY)) {
			pageIndex = controller.rightPageIndex();
			pageRect = layout.rightPage();
		}
		if (pageIndex < 0 || pageIndex >= controller.activeBook().pageCount()) {
			return false;
		}

		ScrapbookPage page = controller.activeBook().page(pageIndex);

		// Arrow drawing mode
		if (this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT
				&& controller.activeTool() == AlbumSessionController.Tool.ARROW) {
			this.drawingPage = pageIndex;
			this.drawStartPt = new StrokePoint(
					(float) BookLayoutCalculator.screenToPageX(pageRect, mouseX),
					(float) BookLayoutCalculator.screenToPageY(pageRect, mouseY));
			this.drawCurPt = this.drawStartPt;
			return true;
		}

		// Hit test widgets top-to-bottom
		for (int i = page.widgets.size() - 1; i >= 0; i--) {
			CanvasWidget widget = page.widgets.get(i);
			Rect box = widgetScreenRect(pageRect, widget);
			boolean selected = Objects.equals(widget.id, controller.selectedWidgetId());
			HandleHit hit = WidgetHandleRenderer.hitTest(box, mouseX, mouseY, this.editMode && selected);
			if (hit == HandleHit.NONE && this.editMode) {
				hit = box.contains(mouseX, mouseY) ? HandleHit.BODY : HandleHit.NONE;
			}
			if (hit != HandleHit.NONE) {
				if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
					openWidgetContextMenu(pageIndex, widget, (int) mouseX, (int) mouseY,
							controller, contextMenu, font, screenW, screenH);
					return true;
				}
				if ("pip_note".equals(widget.typeId) && !this.editMode) {
					controller.togglePipNoteCollapsed(pageIndex, widget.id);
					return true;
				}
				if (this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT) {
					controller.setSelectedWidgetId(widget.id);
					this.activeDragWidgetId = widget.id;
					this.activeDragPage = pageIndex;
					this.activeHandle = hit;
					this.dragStartMouseX = mouseX;
					this.dragStartMouseY = mouseY;
					this.origWidgetX = widget.x;
					this.origWidgetY = widget.y;
					this.origWidgetW = widget.width;
					this.origWidgetH = widget.height;
					return true;
				}
			}
		}

		// Right click on empty page opens page context menu
		if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			openPageContextMenu(pageIndex, pageRect, (int) mouseX, (int) mouseY,
					controller, contextMenu, font, screenW, screenH);
			return true;
		}

		if (this.editMode && button == InputConstants.MOUSE_BUTTON_LEFT) {
			controller.setSelectedWidgetId("");
			return true;
		}
		return false;
	}

	public boolean mouseDragged(double mouseX, double mouseY, DraftCLayout layout, AlbumSessionController controller) {
		if (this.drawingPage >= 0) {
			Rect pageRect = this.drawingPage == controller.leftPageIndex() ? layout.leftPage() : layout.rightPage();
			this.drawCurPt = new StrokePoint(
					(float) BookLayoutCalculator.screenToPageX(pageRect, mouseX),
					(float) BookLayoutCalculator.screenToPageY(pageRect, mouseY));
			return true;
		}
		if (this.activeDragPage < 0 || this.activeDragWidgetId.isEmpty() || this.activeHandle == HandleHit.NONE) {
			return false;
		}
		Rect pageRect = this.activeDragPage == controller.leftPageIndex() ? layout.leftPage() : layout.rightPage();
		double dxNorm = (mouseX - this.dragStartMouseX) / Math.max(1, pageRect.width());
		double dyNorm = (mouseY - this.dragStartMouseY) / Math.max(1, pageRect.height());

		switch (this.activeHandle) {
			case BODY -> controller.moveWidget(
					this.activeDragPage, this.activeDragWidgetId,
					this.origWidgetX + dxNorm, this.origWidgetY + dyNorm);
			case RESIZE_BR, RESIZE_TR, RESIZE_BL, RESIZE_TL -> controller.resizeWidget(
					this.activeDragPage, this.activeDragWidgetId,
					this.origWidgetW + dxNorm, this.origWidgetH + dyNorm);
			case ROTATE -> {
				int cx = BookLayoutCalculator.pageToScreenX(pageRect, this.origWidgetX + this.origWidgetW / 2.0);
				int cy = BookLayoutCalculator.pageToScreenY(pageRect, this.origWidgetY + this.origWidgetH / 2.0);
				float angleDeg = (float) Math.toDegrees(Math.atan2(mouseY - cy, mouseX - cx)) + 90.0f;
				controller.setWidgetRotation(this.activeDragPage, this.activeDragWidgetId, Math.max(-45f, Math.min(45f, angleDeg)));
			}
			default -> {
			}
		}
		return true;
	}

	public boolean mouseReleased(AlbumSessionController controller) {
		if (this.drawingPage >= 0 && this.drawStartPt != null && this.drawCurPt != null) {
			float dist = (float) Math.hypot(this.drawCurPt.x() - this.drawStartPt.x(), this.drawCurPt.y() - this.drawStartPt.y());
			if (dist > 0.03f) {
				controller.addStroke(this.drawingPage, new DrawStroke(
						controller.nextWidgetId("stroke"),
						StrokeTool.ARROW,
						SlateTheme.WARNING,
						2.0f,
						List.of(this.drawStartPt, this.drawCurPt)));
			}
			this.drawingPage = -1;
			this.drawStartPt = null;
			this.drawCurPt = null;
			return true;
		}
		if (this.activeHandle != HandleHit.NONE) {
			controller.commitCurrentGesture();
			this.activeHandle = HandleHit.NONE;
			this.activeDragWidgetId = "";
			this.activeDragPage = -1;
			return true;
		}
		return false;
	}

	private void openWidgetContextMenu(
			int pageIndex,
			CanvasWidget widget,
			int x,
			int y,
			AlbumSessionController controller,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		controller.setSelectedWidgetId(widget.id);
		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.menu.widget_header")));

		if ("photo".equals(widget.typeId) || "clip".equals(widget.typeId)) {
			items.add(MenuItem.item(Component.translatable("melt_tape.menu.cycle_frame"), () -> {
				int idx = FRAME_STYLES.indexOf(widget.frameId);
				String next = FRAME_STYLES.get((idx + 1) % FRAME_STYLES.size());
				controller.setWidgetFrame(pageIndex, widget.id, next);
			}));
		}
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.reset_rotation"), () -> {
			controller.setWidgetRotation(pageIndex, widget.id, 0.0f);
			controller.commitCurrentGesture();
		}));
		if ("pip_note".equals(widget.typeId)) {
			items.add(MenuItem.item(Component.translatable("melt_tape.menu.toggle_pip_kind"),
					() -> controller.togglePipKind(pageIndex, widget.id)));
		}
		if ("clip".equals(widget.typeId)) {
			items.add(MenuItem.colored(Component.translatable("melt_tape.menu.export_mp4"), SlateTheme.ACCENT_CYAN,
					() -> exportSelectedClip(controller)));
		}
		items.add(MenuItem.colored(Component.translatable("melt_tape.menu.delete_widget"), SlateTheme.DANGER, () -> {
			controller.setSelectedWidgetId(widget.id);
			controller.deleteSelectedWidget();
		}));
		contextMenu.open(x, y, items, font, screenW, screenH);
	}

	private void openPageContextMenu(
			int pageIndex,
			Rect pageRect,
			int x,
			int y,
			AlbumSessionController controller,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		double nx = Math.min(0.65, BookLayoutCalculator.screenToPageX(pageRect, x));
		double ny = Math.min(0.75, BookLayoutCalculator.screenToPageY(pageRect, y));

		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.menu.page_header")));
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.insert_held_item"),
				() -> insertHeldItemChip(pageIndex, nx, ny, controller)));
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.insert_pip_note"),
				() -> insertBookOrSignPip(pageIndex, nx, ny, controller)));
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.insert_sticker"),
				() -> controller.addWidget(pageIndex, new CanvasWidget(
						controller.nextWidgetId("sticker"), "sticker", nx, ny, 0.28, 0.14, 4.0f, 5, "",
						Map.of("text", "★ GG!")))));
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.next_paper"),
				() -> controller.setActivePaperStyle(controller.activePaperStyle().next())));
		items.add(MenuItem.item(Component.translatable("melt_tape.menu.next_cover"),
				() -> controller.setActiveCoverStyle(controller.activeCoverStyle().next())));

		for (MeltTapeAddon addon : MeltTapeClientMod.addonRegistry().registeredAddons()) {
			items.add(MenuItem.header(Component.literal("🧩 " + addon.displayName())));
		}
		contextMenu.open(x, y, items, font, screenW, screenH);
	}

	private static void insertHeldItemChip(int pageIndex, double nx, double ny, AlbumSessionController controller) {
		Minecraft mc = Minecraft.getInstance();
		ItemStack held = mc.player != null && !mc.player.getMainHandItem().isEmpty()
				? mc.player.getMainHandItem()
				: new ItemStack(Items.NETHERITE_SWORD);
		String itemId = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
		String itemName = held.getHoverName().getString();
		StringBuilder tipBuilder = new StringBuilder();
		if (mc.level != null) {
			List<Component> lines = held.getTooltipLines(
					Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
			for (Component line : lines) {
				if (!tipBuilder.isEmpty()) {
					tipBuilder.append('\n');
				}
				tipBuilder.append(line.getString());
			}
		} else {
			tipBuilder.append(itemName);
		}
		controller.addWidget(pageIndex, new CanvasWidget(
				controller.nextWidgetId("chip"), "item_chip", nx, ny, 0.44, 0.14, 0.0f, 3, "",
				Map.of("itemId", itemId, "itemName", itemName, "tooltipLines", tipBuilder.toString())));
	}

	private static void insertBookOrSignPip(int pageIndex, double nx, double ny, AlbumSessionController controller) {
		Minecraft mc = Minecraft.getInstance();
		String title = "Note";
		String text = "Adventure memory note";
		if (mc.player != null) {
			ItemStack held = mc.player.getMainHandItem();
			WrittenBookContent bookContent = held.get(DataComponents.WRITTEN_BOOK_CONTENT);
			if (bookContent != null) {
				title = held.getHoverName().getString();
				List<Component> pages = bookContent.getPages(false);
				if (!pages.isEmpty()) {
					text = pages.get(0).getString();
				}
			}
		}
		controller.addWidget(pageIndex, new CanvasWidget(
				controller.nextWidgetId("pip"), "pip_note", nx, ny, 0.72, 0.30, 0.0f, 4, "",
				Map.of("kind", "book", "collapsed", "false", "title", title, "text", text)));
	}

	private static void exportSelectedClip(AlbumSessionController controller) {
		ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);
		if (entry == null || entry.kind != EntryKind.CLIP) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		for (MediaExporter exporter : MeltTapeClientMod.addonRegistry().exporters()) {
			if ("mp4".equals(exporter.formatId()) && exporter.isAvailable()) {
				try {
					Path dir = controller.library().entryDirectory(entry.id);
					Path src = dir.resolve(entry.mediaFileName);
					Path out = dir.resolve(entry.id + "." + exporter.fileExtension());
					exporter.export(src, out);
					if (mc.player != null) {
						mc.player.sendOverlayMessage(Component.translatable("melt_tape.toast.export_done", out.getFileName().toString()));
					}
				} catch (Exception ex) {
					if (mc.player != null) {
						mc.player.sendOverlayMessage(Component.translatable("melt_tape.toast.export_failed"));
					}
				}
				return;
			}
		}
		if (mc.player != null) {
			mc.player.sendOverlayMessage(Component.translatable("melt_tape.toast.ffmpeg_missing"));
		}
	}

	private static Rect widgetScreenRect(Rect pageRect, CanvasWidget widget) {
		int x = BookLayoutCalculator.pageToScreenX(pageRect, widget.x);
		int y = BookLayoutCalculator.pageToScreenY(pageRect, widget.y);
		int w = Math.max(16, (int) Math.round(widget.width * pageRect.width()));
		int h = Math.max(14, (int) Math.round(widget.height * pageRect.height()));
		return new Rect(x, y, w, h);
	}

	private static void drawArrowStroke(GuiGraphicsExtractor graphics, Rect pageRect, StrokePoint a, StrokePoint b, int color) {
		int x0 = BookLayoutCalculator.pageToScreenX(pageRect, a.x());
		int y0 = BookLayoutCalculator.pageToScreenY(pageRect, a.y());
		int x1 = BookLayoutCalculator.pageToScreenX(pageRect, b.x());
		int y1 = BookLayoutCalculator.pageToScreenY(pageRect, b.y());
		SlateTheme.drawLine(graphics, x0, y0, x1, y1, 2, color);

		double angle = Math.atan2(y1 - y0, x1 - x0);
		int hx1 = x1 - (int) Math.round(6 * Math.cos(angle - Math.PI / 6));
		int hy1 = y1 - (int) Math.round(6 * Math.sin(angle - Math.PI / 6));
		int hx2 = x1 - (int) Math.round(6 * Math.cos(angle + Math.PI / 6));
		int hy2 = y1 - (int) Math.round(6 * Math.sin(angle + Math.PI / 6));
		SlateTheme.drawLine(graphics, x1, y1, hx1, hy1, 2, color);
		SlateTheme.drawLine(graphics, x1, y1, hx2, hy2, 2, color);
	}
}
