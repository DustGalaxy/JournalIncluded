package com.melttape.client.ui.book;

import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.storage.CustomAssetCatalog;
import com.melttape.core.storage.CustomAssetCatalog.CustomAsset;
import com.melttape.core.storage.EmbeddedAssetPool;
import com.melttape.core.storage.SamplePackGenerator;
import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Visual Frame Picker popup for photo & clip widgets displaying live miniature previews of all
 * 8 built-in frames (including thematic Minecraft frames) and custom PNG frames from
 * {@code ~/MeltTape/assets/frames/}, with Sample Pack generator and embedded snapshot caching.
 */
public final class FrameStylePicker {
	public record BuiltinFrame(String id, String translationKey) {
	}

	private record FrameChoice(String frameId, String displayName, Path customFile) {
	}

	private record FrameHit(Rect rect, FrameChoice choice) {
	}

	public static final List<BuiltinFrame> BUILTIN_FRAMES = List.of(
			new BuiltinFrame("polaroid", "melt_tape.frame.polaroid"),
			new BuiltinFrame("tape", "melt_tape.frame.tape"),
			new BuiltinFrame("corners", "melt_tape.frame.corners"),
			new BuiltinFrame("clean", "melt_tape.frame.clean"),
			new BuiltinFrame("oak_wood", "melt_tape.frame.oak_wood"),
			new BuiltinFrame("gilded_gold", "melt_tape.frame.gilded_gold"),
			new BuiltinFrame("netherite", "melt_tape.frame.netherite"),
			new BuiltinFrame("filmstrip", "melt_tape.frame.filmstrip")
	);

	private boolean open = false;
	private int targetPage = 0;
	private String targetWidgetId = "";
	private String activeFrameId = "polaroid";
	private int scroll = 0;

	private Rect panelRect = new Rect(0, 0, 0, 0);
	private Rect gridRect = new Rect(0, 0, 0, 0);
	private Rect closeBtn = new Rect(0, 0, 0, 0);
	private Rect sampleBtn = new Rect(0, 0, 0, 0);
	private Rect openFolderBtn = new Rect(0, 0, 0, 0);
	private Rect reloadBtn = new Rect(0, 0, 0, 0);
	private final List<FrameChoice> choices = new ArrayList<>();
	private final List<FrameHit> hits = new ArrayList<>();

	public boolean isOpen() {
		return this.open;
	}

	public void open(int pageIndex, String widgetId, String currentFrameId, Path libraryRoot) {
		this.open = true;
		this.targetPage = pageIndex;
		this.targetWidgetId = widgetId == null ? "" : widgetId;
		this.activeFrameId = currentFrameId == null || currentFrameId.isBlank() ? "polaroid" : currentFrameId;
		this.scroll = 0;
		refreshChoices(libraryRoot);
		JournalSounds.playClick();
	}

	public void close() {
		this.open = false;
	}

	public void refreshChoices(Path libraryRoot) {
		this.choices.clear();
		for (BuiltinFrame bf : BUILTIN_FRAMES) {
			this.choices.add(new FrameChoice(bf.id(), Component.translatable(bf.translationKey()).getString(), null));
		}
		if (libraryRoot != null) {
			for (CustomAsset asset : CustomAssetCatalog.listFrames(libraryRoot)) {
				this.choices.add(new FrameChoice("custom:" + asset.id(), asset.displayName(), asset.filePath()));
			}
		}
	}

	public Optional<Rect> frameCardRect(String frameId) {
		for (FrameHit hit : this.hits) {
			if (Objects.equals(hit.choice().frameId(), frameId)) {
				return Optional.of(hit.rect());
			}
		}
		return Optional.empty();
	}

	public Rect sampleBtnRect() {
		return this.sampleBtn;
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
		int pw = 274;
		int ph = 216;
		int px = layout.bookCover().x() + Math.max(8, (layout.bookCover().width() - pw) / 2);
		int py = layout.bookCover().y() + Math.max(8, (layout.bookCover().height() - ph) / 2);
		this.panelRect = new Rect(px, py, pw, ph);

		graphics.fill(px + 3, py + 3, px + pw + 3, py + ph + 3, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, px, py, pw, ph, SlateTheme.PANEL_BG, SlateTheme.BORDER_SUBTLE);

		// Header
		this.closeBtn = new Rect(px + pw - 20, py + 5, 14, 14);
		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.frame_picker.title"), pw - 34),
				px + 8, py + 8, SlateTheme.TEXT_PRIMARY);
		boolean hoverClose = this.closeBtn.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.closeBtn.x(), this.closeBtn.y(), this.closeBtn.width(), this.closeBtn.height(),
				hoverClose ? SlateTheme.SURFACE_HOVER : SlateTheme.SURFACE_BG,
				hoverClose ? SlateTheme.DANGER : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font, "x",
				this.closeBtn.x() + 7, this.closeBtn.y() + 3,
				hoverClose ? SlateTheme.DANGER : SlateTheme.TEXT_SECONDARY);

		// Grid of live frame previews (3 columns)
		PaperStyle paper = controller.activePaperStyle();
		int gx = px + 8;
		int gy = py + 24;
		int gw = pw - 16;
		int gh = ph - 52;
		this.gridRect = new Rect(gx, gy, gw, gh);
		SlateTheme.drawCard(graphics, gx, gy, gw, gh, paper.paperBg(), SlateTheme.BORDER_SUBTLE);

		int cols = 3;
		int gap = 5;
		int cardW = (gw - gap * (cols + 1)) / cols;
		int cardH = 48;
		int rows = (this.choices.size() + cols - 1) / cols;
		int totalH = rows * (cardH + gap) + gap;
		int maxScroll = Math.max(0, totalH - gh);
		this.scroll = Math.max(0, Math.min(this.scroll, maxScroll));

		this.hits.clear();
		graphics.enableScissor(gx + 1, gy + 1, gx + gw - 1, gy + gh - 1);
		for (int i = 0; i < this.choices.size(); i++) {
			FrameChoice choice = this.choices.get(i);
			int col = i % cols;
			int row = i / cols;
			int cx = gx + gap + col * (cardW + gap);
			int cy = gy + gap + row * (cardH + gap) - this.scroll;
			if (cy + cardH < gy || cy > gy + gh) {
				continue;
			}
			Rect card = new Rect(cx, cy, cardW, cardH);
			this.hits.add(new FrameHit(card, choice));

			boolean selected = Objects.equals(this.activeFrameId, choice.frameId());
			boolean hover = card.contains(mouseX, mouseY);
			int cardBorder = selected ? SlateTheme.ACCENT_CYAN : (hover ? paper.textPrimary() : SlateTheme.withAlpha(paper.borderColor(), 0x88));
			graphics.outline(cx - 1, cy - 1, cardW + 2, cardH + 2, cardBorder);

			Rect previewBox = new Rect(cx + 5, cy + 4, cardW - 10, cardH - 16);
			renderMiniatureFramePreview(graphics, previewBox, choice, paper, player);

			String lbl = SlateTheme.ellipsize(font, choice.displayName(), cardW - 4);
			SlateTheme.drawPaperText(graphics, font, lbl,
					cx + Math.max(2, (cardW - font.width(lbl)) / 2), cy + cardH - 10,
					selected ? (paper.isLight() ? 0xFF0284C7 : SlateTheme.ACCENT_CYAN) : paper.textPrimary(), paper);
		}
		graphics.disableScissor();

		// Footer buttons: Sample Pack | Open Folder | Reload
		int fy = py + ph - 22;
		int btnGap = 4;
		int bw = (pw - 16 - btnGap * 2) / 3;
		this.sampleBtn = new Rect(px + 8, fy, bw, 15);
		this.openFolderBtn = new Rect(px + 8 + bw + btnGap, fy, bw, 15);
		this.reloadBtn = new Rect(px + 8 + (bw + btnGap) * 2, fy, pw - 16 - (bw + btnGap) * 2, 15);
		drawFooterBtn(graphics, font, this.sampleBtn, Component.translatable("melt_tape.assets.create_sample"), mouseX, mouseY);
		drawFooterBtn(graphics, font, this.openFolderBtn, Component.translatable("melt_tape.assets.open_folder"), mouseX, mouseY);
		drawFooterBtn(graphics, font, this.reloadBtn, Component.translatable("melt_tape.assets.reload"), mouseX, mouseY);
	}

	private static void renderMiniatureFramePreview(
			GuiGraphicsExtractor graphics,
			Rect box,
			FrameChoice choice,
			PaperStyle paper,
			SbClipTexturePlayer player) {
		String frame = choice.frameId();
		int pad = "clean".equals(frame) ? 0 : 3;
		int bot = "polaroid".equals(frame) ? 7 : pad;

		// Outer frame background
		switch (frame) {
			case "oak_wood" -> SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), 0xFFB6925C, 0xFF6B4C27);
			case "gilded_gold" -> SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), 0xFFD99B26, 0xFF78350F);
			case "netherite" -> SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), 0xFF3A353C, 0xFF1F1C22);
			case "filmstrip" -> SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), 0xFF18181B, 0xFF3F3F46);
			case "clean" -> { /* borderless */ }
			default -> SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), paper.cardBg(), paper.borderColor());
		}

		// Inner mini landscape gradient
		int ix = box.x() + pad;
		int iy = box.y() + pad;
		int iw = Math.max(6, box.width() - pad * 2);
		int ih = Math.max(6, box.height() - pad - bot);
		graphics.fillGradient(ix, iy, ix + iw, iy + ih / 2, 0xFF38BDF8, 0xFF818CF8);
		graphics.fill(ix, iy + ih / 2, ix + iw, iy + ih, 0xFF15803D);

		if ("polaroid".equals(frame)) {
			graphics.fill(box.x() + box.width() / 2 - 7, box.y() - 1, box.x() + box.width() / 2 + 7, box.y() + 2, 0xCCF59E0B);
		} else if ("tape".equals(frame)) {
			graphics.fill(box.x() - 1, box.y() - 1, box.x() + 9, box.y() + 2, 0xCC38BDF8);
			graphics.fill(box.right() - 9, box.bottom() - 2, box.right() + 1, box.bottom() + 1, 0xCC38BDF8);
		} else if ("corners".equals(frame)) {
			int col = 0xFFD4AF37;
			graphics.fill(box.x(), box.y(), box.x() + 5, box.y() + 2, col);
			graphics.fill(box.right() - 5, box.y(), box.right(), box.y() + 2, col);
			graphics.fill(box.x(), box.bottom() - 2, box.x() + 5, box.bottom(), col);
			graphics.fill(box.right() - 5, box.bottom() - 2, box.right(), box.bottom(), col);
		} else if ("filmstrip".equals(frame)) {
			for (int sx = box.x() + 3; sx < box.right() - 3; sx += 7) {
				graphics.fill(sx, box.y() + 1, sx + 3, box.y() + 2, 0xFFE4E4E7);
				graphics.fill(sx, box.bottom() - 2, sx + 3, box.bottom() - 1, 0xFFE4E4E7);
			}
		} else if ("gilded_gold".equals(frame)) {
			graphics.fill(box.x() + 1, box.y() + 1, box.right() - 1, box.y() + 2, 0xFFFDE68A);
		} else if (choice.customFile() != null && player != null) {
			Identifier tex = player.customAssetTextureId(choice.customFile());
			if (tex != null) {
				graphics.blit(RenderPipelines.GUI_TEXTURED, tex,
						box.x(), box.y(), 0.0f, 0.0f, box.width(), box.height(), box.width(), box.height());
			}
		}
	}

	public boolean mouseClicked(
			double mouseX,
			double mouseY,
			int button,
			AlbumSessionController controller,
			SbClipTexturePlayer player) {
		if (!this.open) {
			return false;
		}
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		if (!this.panelRect.contains(mouseX, mouseY) || this.closeBtn.contains(mouseX, mouseY)) {
			close();
			return true;
		}
		if (this.sampleBtn.contains(mouseX, mouseY)) {
			try {
				SamplePackGenerator.SampleResult res = SamplePackGenerator.generateSamples(controller.library());
				player.clearCustomAssetCache();
				refreshChoices(controller.library().rootDir());
				JournalSounds.playPlaceWidget();
				Minecraft mc = Minecraft.getInstance();
				if (mc != null && mc.player != null) {
					mc.player.sendOverlayMessage(Component.translatable(
							"melt_tape.toast.sample_created", res.createdCount()));
				}
			} catch (IOException ignored) {
				// Best-effort sample creation
			}
			return true;
		}
		if (this.openFolderBtn.contains(mouseX, mouseY)) {
			try {
				Path dir = controller.library().framesDir();
				Files.createDirectories(dir);
				Blaze3D.openPath(dir);
			} catch (IOException ignored) {
				// Best-effort folder open
			}
			return true;
		}
		if (this.reloadBtn.contains(mouseX, mouseY)) {
			player.clearCustomAssetCache();
			refreshChoices(controller.library().rootDir());
			JournalSounds.playClick();
			return true;
		}
		for (FrameHit hit : this.hits) {
			if (hit.rect().contains(mouseX, mouseY)) {
				FrameChoice choice = hit.choice();
				String embeddedHash = "";
				if (choice.customFile() != null && Files.isRegularFile(choice.customFile())) {
					try {
						embeddedHash = controller.library().embeddedPool()
								.storeImageFile(choice.customFile(), EmbeddedAssetPool.MAX_FRAME_BADGE_DIM);
					} catch (IOException ignored) {
						// Fallback to direct path
					}
				}
				controller.setWidgetFrame(this.targetPage, this.targetWidgetId, choice.frameId(), embeddedHash);
				this.activeFrameId = choice.frameId();
				JournalSounds.playPlaceWidget();
				close();
				return true;
			}
		}
		return true;
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
		if (!this.open) {
			return false;
		}
		if (this.gridRect.contains(mouseX, mouseY)) {
			this.scroll = Math.max(0, this.scroll + (int) Math.round(-verticalAmount * 20.0));
		}
		return true;
	}

	private static void drawFooterBtn(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect rect,
			Component label,
			int mouseX,
			int mouseY) {
		boolean hover = rect.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(),
				hover ? SlateTheme.SURFACE_HOVER : SlateTheme.SURFACE_BG,
				hover ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		String txt = SlateTheme.ellipsize(font, label.getString(), rect.width() - 6);
		SlateTheme.drawCenteredText(graphics, font, txt, rect.x() + rect.width() / 2, rect.y() + 4,
				hover ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY);
	}
}
