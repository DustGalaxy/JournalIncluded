package com.melttape.client.ui.book;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.compat.McCompat.TexId;
import com.melttape.client.ui.media.ClientStickerPackCatalog;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.storage.CustomAssetCatalog.StickerAsset;
import com.melttape.core.storage.CustomAssetCatalog.StickerPack;
import com.melttape.core.scrapbook.WashiTapeCatalog;
import com.melttape.core.storage.EmbeddedAssetPool;
import com.melttape.core.storage.SamplePackGenerator;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Floating sticker &amp; wax-seal picker overlay with pack tabs, scrolling,
 * sample-pack creation, folder shortcut, and die-cut sticker rendering.
 */
public final class StickerPickerOverlay {
	private static final Logger LOGGER = LoggerFactory.getLogger(MeltTapeClientMod.MOD_ID);

	private record BuiltinSticker(String text, int bgHex, int borderHex) {
	}

	private record StickerChoiceHit(Rect rect, String text, int bgHex, int borderHex, String assetId) {
	}

	private record PackTabHit(Rect rect, String packId) {
	}

	private static final List<BuiltinSticker> BUILTIN_STICKERS = List.of(
			new BuiltinSticker("★ GG!", 0xE67C2D12, 0xFFF59E0B),
			new BuiltinSticker("❤ Love", 0xE6881337, 0xFFFB7185),
			new BuiltinSticker("☠ Clutch", 0xE61E293B, 0xFF94A3B8),
			new BuiltinSticker("⚔ Boss", 0xE6451A03, 0xFFFBBF24),
			new BuiltinSticker("✦ Epic", 0xE64C1D95, 0xFFC084FC),
			new BuiltinSticker("⛏ Mine", 0xE6064E3B, 0xFF34D399),
			new BuiltinSticker("🔥 Lit", 0xE69A3412, 0xFFFB923C),
			new BuiltinSticker("👑 Win", 0xE6713F12, 0xFFFACC15));

	private final ClientStickerPackCatalog stickerCatalog;
	private final List<StickerChoiceHit> choiceHits = new ArrayList<>();
	private final List<PackTabHit> packTabHits = new ArrayList<>();

	private boolean open = false;
	private Rect pickerRect = new Rect(0, 0, 0, 0);
	private int targetPage = 0;
	private double targetNx = 0.2;
	private double targetNy = 0.2;
	private Rect openFolderRect = new Rect(0, 0, 0, 0);
	private Rect refreshRect = new Rect(0, 0, 0, 0);
	private Rect sampleRect = new Rect(0, 0, 0, 0);
	private String activePackId = "res:journal_included:starter";
	private int scrollRow = 0;
	private int maxScroll = 0;

	public StickerPickerOverlay(ClientStickerPackCatalog stickerCatalog) {
		this.stickerCatalog = stickerCatalog;
	}

	public boolean isOpen() {
		return this.open;
	}

	public void close() {
		this.open = false;
	}

	public Rect pickerRect() {
		return this.pickerRect;
	}

	public void open(int pageIndex, double nx, double ny, int x, int y) {
		this.targetPage = pageIndex;
		this.targetNx = nx;
		this.targetNy = ny;
		this.pickerRect = new Rect(x, y, 216, 156);
		this.open = true;
	}

	public void openPackBySuffix(
			int pageIndex,
			double nx,
			double ny,
			int x,
			int y,
			Path libraryRoot,
			String suffix) {
		this.targetPage = pageIndex;
		this.targetNx = nx;
		this.targetNy = ny;
		if (suffix != null && !suffix.isBlank()) {
			for (StickerPack p : this.stickerCatalog.packs(libraryRoot)) {
				if (p.id().endsWith(suffix) || suffix.equals(p.id())) {
					this.activePackId = p.id();
					break;
				}
			}
		}
		this.scrollRow = 0;
		this.pickerRect = new Rect(x, y, 216, 156);
		this.open = true;
	}

	public Optional<Rect> firstCustomPackTabRect() {
		for (PackTabHit hit : this.packTabHits) {
			if (!"stamps".equals(hit.packId()) && !hit.packId().endsWith(":starter")) {
				return Optional.of(hit.rect());
			}
		}
		return Optional.empty();
	}

	public Optional<Rect> packTabRect(String packId) {
		for (PackTabHit hit : this.packTabHits) {
			if (Objects.equals(hit.packId(), packId)) {
				return Optional.of(hit.rect());
			}
		}
		return Optional.empty();
	}

	public Optional<Rect> firstChoiceRect() {
		if (this.choiceHits.isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(this.choiceHits.get(0).rect());
	}

	public void render(
			GuiDraw graphics,
			Font font,
			AlbumSessionController controller,
			DraftCLayout layout,
			SbClipTexturePlayer player,
			int mouseX,
			int mouseY) {
		this.choiceHits.clear();
		this.packTabHits.clear();

		List<StickerPack> allPacks = this.stickerCatalog.packs(controller.library().rootDir());
		boolean activeExists = "stamps".equals(this.activePackId);
		StickerPack selectedPack = null;
		for (StickerPack pack : allPacks) {
			if (pack.id().equals(this.activePackId)) {
				selectedPack = pack;
				activeExists = true;
				break;
			}
		}
		if (!activeExists) {
			this.activePackId = "stamps";
			this.scrollRow = 0;
		}

		int pad = 6;
		int w = 216;
		int tabGap = 4;
		int tabH = 14;
		int tabsStartY = 19;

		record TabEntry(String id, String label, int width) {}
		List<TabEntry> tabs = new ArrayList<>();
		for (StickerPack pack : allPacks) {
			if (pack.id().endsWith(":starter")) {
				String ell = SlateTheme.ellipsize(font, pack.displayName(), 96);
				tabs.add(new TabEntry(pack.id(), ell, Math.min(106, Math.max(36, font.width(ell) + 10))));
				break;
			}
		}
		String stampsLbl = Component.translatable("melt_tape.sticker.pack.stamps").getString();
		tabs.add(new TabEntry("stamps", stampsLbl, Math.min(82, Math.max(36, font.width(stampsLbl) + 10))));
		for (StickerPack pack : allPacks) {
			if (pack.id().endsWith(":starter")) {
				continue;
			}
			String lbl = "custom".equals(pack.id())
					? Component.translatable("melt_tape.sticker.pack.custom").getString()
					: pack.displayName();
			String ell = SlateTheme.ellipsize(font, lbl, 84);
			tabs.add(new TabEntry(pack.id(), ell, Math.min(94, Math.max(36, font.width(ell) + 10))));
		}

		int tabRows = 1;
		int probeX = pad;
		for (TabEntry t : tabs) {
			if (probeX > pad && probeX + t.width() > w - pad) {
				tabRows++;
				probeX = pad;
			}
			probeX += t.width() + tabGap;
		}
		int tabsBlockH = tabRows * (tabH + 3);
		int contentBodyH = selectedPack == null
				? 4 * (18 + 4) + (allPacks.isEmpty() ? 14 : 0)
				: 2 * 48 + 6;
		int h = tabsStartY + tabsBlockH + 4 + contentBodyH + pad;

		int sx = Math.max(8, Math.min(layout.outerPanel().right() - w - 8, this.pickerRect.x()));
		int sy = Math.max(8, Math.min(layout.outerPanel().bottom() - h - 8, this.pickerRect.y()));
		this.pickerRect = new Rect(sx, sy, w, h);

		graphics.fill(sx + 2, sy + 2, sx + w + 2, sy + h + 2, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, sx, sy, w, h, SlateTheme.SURFACE_BG, SlateTheme.ACCENT_CYAN);

		this.sampleRect = new Rect(sx + w - 54, sy + 3, 14, 12);
		this.openFolderRect = new Rect(sx + w - 37, sy + 3, 14, 12);
		this.refreshRect = new Rect(sx + w - 20, sy + 3, 14, 12);
		String headerTitle = Component.translatable("melt_tape.menu.insert_sticker").getString();
		if (this.sampleRect.contains(mouseX, mouseY)) {
			headerTitle = Component.translatable("melt_tape.assets.create_sample").getString();
		} else if (this.openFolderRect.contains(mouseX, mouseY)) {
			headerTitle = Component.translatable("melt_tape.sticker.open_folder").getString();
		} else if (this.refreshRect.contains(mouseX, mouseY)) {
			headerTitle = Component.translatable("melt_tape.sticker.refresh").getString();
		}
		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, headerTitle, w - 64),
				sx + pad, sy + 5, SlateTheme.TEXT_MUTED);

		SlateTheme.drawCard(graphics,
				this.sampleRect.x(), this.sampleRect.y(),
				this.sampleRect.width(), this.sampleRect.height(),
				SlateTheme.INPUT_BG,
				this.sampleRect.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		graphics.text(font, "+", this.sampleRect.x() + 4, this.sampleRect.y() + 2,
				SlateTheme.ACCENT_CYAN, SlateTheme.TEXT_SHADOW);

		SlateTheme.drawCard(graphics,
				this.openFolderRect.x(), this.openFolderRect.y(),
				this.openFolderRect.width(), this.openFolderRect.height(),
				SlateTheme.INPUT_BG,
				this.openFolderRect.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		graphics.text(font, "📁", this.openFolderRect.x() + 3, this.openFolderRect.y() + 2,
				SlateTheme.TEXT_PRIMARY, SlateTheme.TEXT_SHADOW);

		SlateTheme.drawCard(graphics,
				this.refreshRect.x(), this.refreshRect.y(),
				this.refreshRect.width(), this.refreshRect.height(),
				SlateTheme.INPUT_BG,
				this.refreshRect.contains(mouseX, mouseY) ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		graphics.text(font, "↻", this.refreshRect.x() + 4, this.refreshRect.y() + 2,
				SlateTheme.TEXT_PRIMARY, SlateTheme.TEXT_SHADOW);

		int tx = sx + pad;
		int ty = sy + tabsStartY;
		for (TabEntry t : tabs) {
			if (tx > sx + pad && tx + t.width() > sx + w - pad) {
				tx = sx + pad;
				ty += tabH + 3;
			}
			Rect tabRect = new Rect(tx, ty, t.width(), tabH);
			boolean active = t.id().equals(this.activePackId);
			boolean hover = tabRect.contains(mouseX, mouseY);
			SlateTheme.drawCard(graphics, tabRect.x(), tabRect.y(), tabRect.width(), tabRect.height(),
					active ? SlateTheme.SURFACE_ACTIVE : SlateTheme.INPUT_BG,
					active || hover ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
			String ell = SlateTheme.ellipsize(font, t.label(), tabRect.width() - 6);
			graphics.text(font, ell,
					tabRect.x() + (tabRect.width() - font.width(ell)) / 2,
					tabRect.y() + 3,
					active ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY,
					SlateTheme.TEXT_SHADOW);
			this.packTabHits.add(new PackTabHit(tabRect, t.id()));
			tx += t.width() + tabGap;
		}

		int contentY = sy + tabsStartY + tabsBlockH + 4;
		if (selectedPack == null) {
			this.maxScroll = 0;
			this.scrollRow = 0;
			int cols = 2;
			int cellW = (w - pad * 2 - 4) / cols;
			int cellH = 18;
			int idx = 0;
			for (BuiltinSticker bs : BUILTIN_STICKERS) {
				int r = idx / cols;
				int c = idx % cols;
				int cx = sx + pad + c * (cellW + 4);
				int cy = contentY + r * (cellH + 4);
				Rect cell = new Rect(cx, cy, cellW, cellH);
				boolean hover = cell.contains(mouseX, mouseY);
				drawRoundedSticker(graphics, cx, cy, cellW, cellH, bs.bgHex(), bs.borderHex(), hover);
				String lbl = SlateTheme.ellipsize(font, bs.text(), cellW - 8);
				graphics.text(font, lbl, cx + (cellW - font.width(lbl)) / 2, cy + 5, 0xFFFEF3C7, true);
				this.choiceHits.add(new StickerChoiceHit(cell, bs.text(), bs.bgHex(), bs.borderHex(), ""));
				idx++;
			}
			if (allPacks.isEmpty()) {
				String hint = SlateTheme.ellipsize(font,
						Component.translatable("melt_tape.sticker.empty_pack").getString(), w - pad * 2);
				graphics.text(font, hint, sx + pad, contentY + 4 * (cellH + 4) + 2, SlateTheme.TEXT_MUTED, SlateTheme.TEXT_SHADOW);
			}
		} else {
			List<StickerAsset> stickers = selectedPack.stickers();
			int cols = 3;
			int gap = 5;
			int cellW = (w - pad * 2 - gap * (cols - 1) - 6) / cols;
			int cellH = 48;
			int visibleRows = 2;
			int totalRows = (stickers.size() + cols - 1) / cols;
			this.maxScroll = Math.max(0, totalRows - visibleRows);
			this.scrollRow = Math.max(0, Math.min(this.maxScroll, this.scrollRow));

			int startIdx = this.scrollRow * cols;
			int endIdx = Math.min(stickers.size(), startIdx + visibleRows * cols);
			for (int i = startIdx; i < endIdx; i++) {
				int rel = i - startIdx;
				int r = rel / cols;
				int c = rel % cols;
				int cx = sx + pad + c * (cellW + gap);
				int cy = contentY + r * (cellH + 4);
				Rect cell = new Rect(cx, cy, cellW, cellH);
				boolean hover = cell.contains(mouseX, mouseY);
				SlateTheme.drawCard(graphics, cx, cy, cellW, cellH,
						SlateTheme.INPUT_BG, hover ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);

				StickerAsset asset = stickers.get(i);
				TexId previewTex = player.customAssetTextureId(asset);
				if (previewTex != null) {
					if (WashiTapeCatalog.isWashiAssetId(asset.assetId())) {
						graphics.blit(previewTex, cx + (cellW - 34) / 2, cy + 13, 34, 10);
					} else {
						graphics.blit(previewTex, cx + (cellW - 30) / 2, cy + 3, 30, 30);
					}
				} else {
					graphics.text(font, "...", cx + (cellW - font.width("...")) / 2, cy + 14,
							SlateTheme.TEXT_MUTED, SlateTheme.TEXT_SHADOW);
				}
				String lbl = SlateTheme.ellipsize(font, asset.displayName(), cellW - 6);
				graphics.text(font, lbl,
						cx + (cellW - font.width(lbl)) / 2,
						cy + 36,
						SlateTheme.TEXT_PRIMARY, SlateTheme.TEXT_SHADOW);
				if (hover && !asset.displayName().isBlank()) {
					graphics.tooltip(font, Component.literal(asset.displayName()), mouseX, mouseY);
				}
				this.choiceHits.add(new StickerChoiceHit(cell, asset.displayName(), 0, 0, asset.assetId()));
			}

			if (this.maxScroll > 0) {
				int trackX = sx + w - 6;
				int trackY = contentY;
				int trackH = visibleRows * cellH + 4;
				graphics.fill(trackX, trackY, trackX + 2, trackY + trackH, SlateTheme.BORDER_SUBTLE);
				int thumbH = Math.max(16, trackH * visibleRows / Math.max(1, totalRows));
				int thumbY = trackY + (int) ((trackH - thumbH) * (this.scrollRow / (double) this.maxScroll));
				graphics.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, SlateTheme.ACCENT_CYAN);
			}
		}
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
		if (!this.open || !this.pickerRect.contains((int) mouseX, (int) mouseY)) {
			return false;
		}
		if (this.maxScroll > 0 && verticalAmount != 0.0) {
			int delta = verticalAmount < 0 ? 1 : -1;
			this.scrollRow = Math.max(0, Math.min(this.maxScroll, this.scrollRow + delta));
		}
		return true;
	}

	public boolean mouseClicked(
			int mouseX,
			int mouseY,
			int button,
			AlbumSessionController controller,
			DraftCLayout layout,
			SbClipTexturePlayer player) {
		if (!this.open) {
			return false;
		}
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			if (this.sampleRect.contains(mouseX, mouseY)) {
				try {
					SamplePackGenerator.SampleResult res = SamplePackGenerator.generateSamples(controller.library());
					player.clearCustomAssetCache();
					this.stickerCatalog.refresh(controller.library().rootDir());
					this.scrollRow = 0;
					JournalSounds.playPlaceWidget();
					Minecraft mc = Minecraft.getInstance();
					if (mc != null && mc.player != null) {
						McCompat.sendOverlayMessage(mc.player, Component.translatable(
								"melt_tape.toast.sample_created", res.createdCount()));
					}
				} catch (IOException ex) {
					LOGGER.warn("Failed to generate sample pack", ex);
				}
				return true;
			}
			if (this.openFolderRect.contains(mouseX, mouseY)) {
				try {
					Path dir = controller.library().stickersDir();
					Files.createDirectories(dir);
					McCompat.openPath(dir);
				} catch (IOException ex) {
					LOGGER.warn("Failed to open stickers folder", ex);
				}
				return true;
			}
			if (this.refreshRect.contains(mouseX, mouseY)) {
				player.clearCustomAssetCache();
				this.stickerCatalog.refresh(controller.library().rootDir());
				this.scrollRow = 0;
				return true;
			}
			for (PackTabHit tab : this.packTabHits) {
				if (tab.rect().contains(mouseX, mouseY)) {
					this.activePackId = tab.packId();
					this.scrollRow = 0;
					return true;
				}
			}
			for (StickerChoiceHit hit : this.choiceHits) {
				if (hit.rect().contains(mouseX, mouseY)) {
					Map<String, String> props;
					if (hit.assetId().isEmpty()) {
						props = Map.of(
								"text", hit.text(),
								"bgHex", Integer.toHexString(hit.bgHex()),
								"borderHex", Integer.toHexString(hit.borderHex()));
					} else {
						String embeddedHash = "";
						if (!hit.assetId().startsWith("res:")) {
							byte[] raw = this.stickerCatalog.readAssetBytes(controller.library().rootDir(), hit.assetId());
							if (raw != null && raw.length > 0) {
								try {
									embeddedHash = controller.library().embeddedPool()
											.storeImageBytes(raw, EmbeddedAssetPool.MAX_STICKER_DIM);
								} catch (IOException ignored) {
									// Keep assetId fallback
								}
							}
						}
						props = embeddedHash.isEmpty()
								? Map.of("assetId", hit.assetId(), "text", hit.text())
								: Map.of("assetId", hit.assetId(), "text", hit.text(), "embeddedHash", embeddedHash);
					}
					double w;
					double h;
					float rotationDeg = 3.0f;
					if (hit.assetId().isEmpty()) {
						w = 0.28;
						h = 0.14;
					} else if (WashiTapeCatalog.isWashiAssetId(hit.assetId())) {
						Rect targetPageRect = this.targetPage == controller.leftPageIndex()
								? layout.leftPage() : layout.rightPage();
						w = 0.24;
						h = Math.max(0.035, w * WashiTapeCatalog.ASPECT_RATIO * targetPageRect.width()
								/ Math.max(1.0, targetPageRect.height()));
						rotationDeg = -18.0f;
					} else {
						Rect targetPageRect = this.targetPage == controller.leftPageIndex()
								? layout.leftPage() : layout.rightPage();
						w = 0.20;
						h = Math.min(0.50, w * targetPageRect.width() / Math.max(1.0, targetPageRect.height()));
					}
					controller.addWidget(this.targetPage, new CanvasWidget(
							controller.nextWidgetId("sticker"), "sticker",
							this.targetNx, this.targetNy, w, h, rotationDeg, 5, "", props));
					JournalSounds.playPlaceWidget();
					this.open = false;
					return true;
				}
			}
			if (this.pickerRect.contains(mouseX, mouseY)) {
				return true;
			}
		}
		this.open = false;
		return true;
	}

	public static void drawRoundedSticker(
			GuiDraw graphics,
			int x,
			int y,
			int w,
			int h,
			int bg,
			int border,
			boolean hovered) {
		if (w < 8 || h < 8) {
			SlateTheme.drawCard(graphics, x, y, w, h, bg, hovered ? 0xFFFFFFFF : border);
			return;
		}
		int right = x + w;
		int bottom = y + h;
		int dieCut = 0xFFFFFFFF;
		graphics.fill(x + 2, y, right - 2, y + 1, dieCut);
		graphics.fill(x + 1, y + 1, right - 1, y + 2, dieCut);
		graphics.fill(x, y + 2, right, bottom - 2, dieCut);
		graphics.fill(x + 1, bottom - 2, right - 1, bottom - 1, dieCut);
		graphics.fill(x + 2, bottom - 1, right - 2, bottom, dieCut);

		graphics.fill(x + 2, y + 1, right - 2, bottom - 1, bg);
		graphics.fill(x + 1, y + 2, right - 1, bottom - 2, bg);

		int innerTrim = hovered ? 0xFFFFFFFF : SlateTheme.withAlpha(border, 0xCC);
		graphics.fill(x + 3, y + 2, right - 3, y + 3, innerTrim);
		graphics.fill(x + 3, bottom - 3, right - 3, bottom - 2, innerTrim);
		graphics.fill(x + 2, y + 3, x + 3, bottom - 3, innerTrim);
		graphics.fill(right - 3, y + 3, right - 2, bottom - 3, innerTrim);
	}
}
