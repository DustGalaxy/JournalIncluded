package com.melttape.client.ui.panels;

import com.melttape.client.ui.book.PageFlipAnimator;
import com.melttape.client.ui.book.PlayerAvatarRenderer;
import com.melttape.client.ui.context.ContextMenuOverlay;
import com.melttape.client.ui.context.ContextMenuOverlay.MenuItem;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.NearbyPlayer;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.WorldSource;
import com.melttape.core.timeline.TimelineQuery.InstanceSource;
import com.mojang.blaze3d.platform.InputConstants;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.compat.McCompat.TexId;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Windowless bottom horizontal dot-timeline with Instance/World/Kind filters,
 * floating 3-card Focus Fan, quick paste/view actions, and drag-to-paste support.
 */
public final class TimelineRailPanel {
	private static final int MAX_VISIBLE_DOTS = 12;
	private static final int CENTER_CARD_W = 70;
	private static final int CENTER_CARD_H = 50;
	private static final int SIDE_CARD_W = 54;
	private static final int SIDE_CARD_H = 34;
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM");

	private record NodeHit(Rect rect, String entryId, int index) {
	}

	private boolean searchFocused = false;
	private int scrollOffset = 0;
	private String hoveredEntryId = "";
	private String lastSelectedForScroll = "";

	private Rect searchTriggerRect = new Rect(0, 0, 0, 0);
	private Rect favBtnRect = new Rect(0, 0, 0, 0);
	private Rect instanceBtnRect = new Rect(0, 0, 0, 0);
	private Rect worldBtnRect = new Rect(0, 0, 0, 0);
	private Rect playerBtnRect = new Rect(0, 0, 0, 0);
	private Rect kindBtnRect = new Rect(0, 0, 0, 0);
	private Rect momentsBtnRect = new Rect(0, 0, 0, 0);
	private Rect scrollLeftRect = new Rect(0, 0, 0, 0);
	private Rect scrollRightRect = new Rect(0, 0, 0, 0);
	private Rect trackBounds = new Rect(0, 0, 0, 0);
	private Rect fanBounds = new Rect(0, 0, 0, 0);
	private Rect lastFanBounds = new Rect(0, 0, 0, 0);
	private Rect activeFanViewRect = new Rect(0, 0, 0, 0);
	private Rect activeFanPasteRect = new Rect(0, 0, 0, 0);

	private final List<NodeHit> nodeHits = new ArrayList<>();
	private final List<NodeHit> fanCardHits = new ArrayList<>();

	private String draggingEntryId = "";
	private double dragStartX;
	private double dragStartY;
	private boolean dragThresholdCrossed = false;
	private Runnable onOpenMomentPreview;
	private Runnable onToggleMomentPreview;
	private boolean momentPreviewOpen = false;

	public void setOnOpenMomentPreview(Runnable callback) {
		this.onOpenMomentPreview = callback;
	}

	public void setOnToggleMomentPreview(Runnable callback) {
		this.onToggleMomentPreview = callback;
	}

	public void setMomentPreviewOpen(boolean open) {
		this.momentPreviewOpen = open;
	}

	public Rect momentsBtnRect() {
		return this.momentsBtnRect;
	}

	public boolean isSearchFocused() {
		return this.searchFocused;
	}

	public void unfocusSearch(Screen owner) {
		setSearchFocused(owner, false);
	}

	public Rect instanceBtnRect() {
		return this.instanceBtnRect;
	}

	public Rect worldBtnRect() {
		return this.worldBtnRect;
	}

	public Rect kindBtnRect() {
		return this.kindBtnRect;
	}

	public Rect activeFanPasteRect() {
		return this.activeFanPasteRect;
	}

	public Rect activeFanViewRect() {
		return this.activeFanViewRect;
	}

	public Rect firstNodeRect() {
		return this.nodeHits.isEmpty() ? new Rect(0, 0, 0, 0) : this.nodeHits.get(0).rect();
	}

	public boolean isActivelyDragging() {
		return !this.draggingEntryId.isEmpty() && this.dragThresholdCrossed;
	}

	public String draggingEntryId() {
		return this.draggingEntryId;
	}

	public void clearDrag() {
		this.draggingEntryId = "";
		this.dragThresholdCrossed = false;
	}

	private void setSearchFocused(Screen owner, boolean focused) {
		if (this.searchFocused != focused) {
			this.searchFocused = focused;
			McCompat.setTextInputFocus(owner, focused);
		}
	}

	public void render(
			GuiDraw graphics,
			Font font,
			Rect rail,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			int mouseX,
			int mouseY) {
		this.nodeHits.clear();
		this.fanCardHits.clear();
		this.scrollLeftRect = new Rect(0, 0, 0, 0);
		this.scrollRightRect = new Rect(0, 0, 0, 0);
		this.fanBounds = new Rect(0, 0, 0, 0);
		this.activeFanViewRect = new Rect(0, 0, 0, 0);
		this.activeFanPasteRect = new Rect(0, 0, 0, 0);

		// Left inline filter cluster: Search · ★ · Instance · World · Kind
		int filterX = rail.x();
		int filterY = rail.y() + 4;
		int searchW = Math.min(62, Math.max(46, rail.width() / 9));
		this.searchTriggerRect = new Rect(filterX, filterY, searchW, 13);

		String searchVal = controller.searchText();
		boolean showInputLine = this.searchFocused || !searchVal.isEmpty();
		boolean hoverSearch = this.searchTriggerRect.contains(mouseX, mouseY);
		int iconColor = this.searchFocused ? SlateTheme.ACCENT_CYAN : (hoverSearch ? 0xFFFFFFFF : 0xCCCBD5E1);
		graphics.outline(filterX + 1, filterY + 2, 6, 6, iconColor);
		graphics.fill(filterX + 6, filterY + 7, filterX + 8, filterY + 9, iconColor);
		graphics.fill(filterX + 7, filterY + 8, filterX + 9, filterY + 10, iconColor);

		if (showInputLine) {
			String shown = SlateTheme.ellipsize(font, searchVal + (this.searchFocused ? "_" : ""), searchW - 13);
			graphics.text(font, shown, filterX + 12, filterY + 2, 0xFFF8FAFC, true);
			graphics.fill(filterX + 11, filterY + 12, this.searchTriggerRect.right(), filterY + 13,
					this.searchFocused ? SlateTheme.ACCENT_CYAN : 0x66FFFFFF);
		} else {
			String hint = SlateTheme.ellipsize(
					font, Component.translatable("melt_tape.screen.timeline.search"), searchW - 13);
			graphics.text(font, hint, filterX + 12, filterY + 2, hoverSearch ? 0xFFE2E8F0 : 0x99CBD5E1, true);
		}

		this.favBtnRect = new Rect(this.searchTriggerRect.right() + 3, filterY, 12, 13);
		boolean fav = controller.isFavoritesOnly();
		boolean hoverFav = this.favBtnRect.contains(mouseX, mouseY);
		int starColor = fav ? SlateTheme.WARNING : (hoverFav ? 0xFFFDE68A : 0xAAFFFFFF);
		graphics.text(font, "★", this.favBtnRect.x() + 2, filterY + 2, starColor, true);

		int chipX = this.favBtnRect.right() + 4;
		// Instance filter chip
		String instFilter = controller.activeInstanceFilterId();
		String instLabel = instFilter.isEmpty()
				? Component.translatable("melt_tape.filter.instance").getString()
				: controller.distinctInstances().stream()
						.filter(i -> i.instanceId().equals(instFilter))
						.map(InstanceSource::displayName)
						.findFirst()
						.orElse(instFilter);
		this.instanceBtnRect = drawFilterChip(graphics, font, chipX, filterY, "⊞ " + instLabel, 54,
				!instFilter.isEmpty(), mouseX, mouseY);
		chipX = this.instanceBtnRect.right() + 3;

		// World filter chip
		String worldFilter = controller.activeWorldFilterId();
		String worldLabel = worldFilter.isEmpty()
				? Component.translatable("melt_tape.filter.world").getString()
				: controller.distinctWorlds().stream()
						.filter(w -> w.worldId().equals(worldFilter))
						.map(WorldSource::displayName)
						.findFirst()
						.orElse(worldFilter);
		this.worldBtnRect = drawFilterChip(graphics, font, chipX, filterY, "◈ " + worldLabel, 54,
				!worldFilter.isEmpty(), mouseX, mouseY);
		chipX = this.worldBtnRect.right() + 3;

		// Nearby players filter chip (shown when SMP friends exist or filter is active)
		String playerFilter = controller.activePlayerFilterKey();
		if (!controller.distinctNearbyPlayers().isEmpty() || !playerFilter.isEmpty()) {
			String playerLabel = playerFilter.isEmpty()
					? Component.translatable("melt_tape.filter.players").getString()
					: controller.distinctNearbyPlayers().stream()
							.filter(p -> p.filterKey().equalsIgnoreCase(playerFilter))
							.map(NearbyPlayer::name)
							.findFirst()
							.orElse(playerFilter);
			this.playerBtnRect = drawFilterChip(graphics, font, chipX, filterY, "☺ " + playerLabel, 52,
					!playerFilter.isEmpty(), mouseX, mouseY);
			chipX = this.playerBtnRect.right() + 3;
		} else {
			this.playerBtnRect = new Rect(0, 0, 0, 0);
		}

		// Kind filter chip (All / Clips / Photos)
		EntryKind kindFilter = controller.activeKindFilter();
		String kindKey = kindFilter == EntryKind.CLIP ? "melt_tape.filter.kind_clips"
				: (kindFilter == EntryKind.PHOTO ? "melt_tape.filter.kind_photos" : "melt_tape.filter.kind_all");
		this.kindBtnRect = drawFilterChip(graphics, font, chipX, filterY,
				Component.translatable(kindKey).getString(), 38, kindFilter != null, mouseX, mouseY);
		chipX = this.kindBtnRect.right() + 3;

		// Detached Moments preview toggle chip right beside the All/Clips/Photos filter
		int count = controller.filteredEntries().size();
		String momLabel = Component.translatable("melt_tape.tab.moments").getString()
				+ (count > 0 ? " (" + count + ")" : "");
		this.momentsBtnRect = drawFilterChip(graphics, font, chipX, filterY,
				momLabel, 76, this.momentPreviewOpen, mouseX, mouseY);

		// Horizontal timeline track on the right of the filter cluster
		int trackX0 = this.momentsBtnRect.right() + 10;
		int trackX1 = rail.right() - 4;
		this.trackBounds = new Rect(trackX0, rail.y(), Math.max(40, trackX1 - trackX0), rail.height());
		int lineY = rail.y() + 8;

		List<ScrapbookEntryMetadata> entries = controller.filteredEntries();
		if (entries.isEmpty()) {
			graphics.fill(trackX0, lineY, trackX1, lineY + 1, 0x44FFFFFF);
			String empty = SlateTheme.ellipsize(
					font, Component.translatable("melt_tape.screen.timeline.empty"), Math.max(40, this.trackBounds.width() - 8));
			graphics.text(
					font, empty,
					trackX0 + Math.max(4, (this.trackBounds.width() - font.width(empty)) / 2),
					lineY - 11, 0xCCF1F5F9, true);
			this.hoveredEntryId = "";
			return;
		}

		int visibleCount = Math.min(entries.size(), MAX_VISIBLE_DOTS);
		int maxScroll = Math.max(0, entries.size() - visibleCount);
		String selectedId = controller.selectedEntry().map(e -> e.id).orElse("");
		if (!Objects.equals(selectedId, this.lastSelectedForScroll)) {
			this.lastSelectedForScroll = selectedId;
			int selIdx = indexOfEntry(entries, selectedId);
			if (selIdx >= 0) {
				if (selIdx < this.scrollOffset) {
					this.scrollOffset = selIdx;
				} else if (selIdx >= this.scrollOffset + visibleCount) {
					this.scrollOffset = Math.max(0, selIdx - visibleCount + 1);
				}
			}
		}
		this.scrollOffset = Math.max(0, Math.min(this.scrollOffset, maxScroll));

		boolean showScrollArrows = entries.size() > visibleCount;
		int arrowSpace = showScrollArrows ? 14 : 0;
		int nodesAreaX0 = trackX0 + arrowSpace + 12;
		int nodesAreaX1 = trackX1 - arrowSpace - 12;
		int nodesAreaW = Math.max(32, nodesAreaX1 - nodesAreaX0);

		if (showScrollArrows) {
			this.scrollLeftRect = new Rect(trackX0, lineY - 5, 12, 11);
			this.scrollRightRect = new Rect(trackX1 - 12, lineY - 5, 12, 11);
			graphics.text(font, "◀", this.scrollLeftRect.x() + 2, this.scrollLeftRect.y() + 1,
					this.scrollOffset > 0 ? 0xFFE2E8F0 : 0x4494A3B8, true);
			graphics.text(font, "▶", this.scrollRightRect.x() + 2, this.scrollRightRect.y() + 1,
					this.scrollOffset < maxScroll ? 0xFFE2E8F0 : 0x4494A3B8, true);
		}

		// Anchor nodes from the left start of the track so the first moment sits at the beginning
		int step = visibleCount <= 1 ? 0 : Math.min(54, nodesAreaW / (visibleCount - 1));
		int startX = nodesAreaX0;

		graphics.fill(trackX0 + arrowSpace, lineY + 1, trackX1 - arrowSpace, lineY + 2, 0x33000000);
		graphics.fill(trackX0 + arrowSpace, lineY, trackX1 - arrowSpace, lineY + 1, 0x55FFFFFF);

		String activeHover = "";
		int[] nodeXs = new int[visibleCount];
		for (int i = 0; i < visibleCount; i++) {
			int nx = startX + i * step;
			nodeXs[i] = nx;
			ScrapbookEntryMetadata entry = entries.get(this.scrollOffset + i);
			Rect hitRect = new Rect(nx - 12, lineY - 8, 24, 22);
			this.nodeHits.add(new NodeHit(hitRect, entry.id, this.scrollOffset + i));
			if (hitRect.contains(mouseX, mouseY)) {
				activeHover = entry.id;
			}
		}

		String focusId = !activeHover.isEmpty() ? activeHover
				: (!this.hoveredEntryId.isEmpty() && containsEntry(entries, this.hoveredEntryId) ? this.hoveredEntryId : selectedId);
		if (focusId.isEmpty()) {
			focusId = entries.get(this.scrollOffset).id;
		}
		int focusIndex = indexOfEntry(entries, focusId);
		if (focusIndex < 0) {
			focusIndex = this.scrollOffset;
			focusId = entries.get(focusIndex).id;
		}

		for (int i = 0; i < visibleCount; i++) {
			ScrapbookEntryMetadata entry = entries.get(this.scrollOffset + i);
			int nx = nodeXs[i];
			boolean isSel = controller.viewMode() == AlbumSessionController.ViewMode.MOMENTS
					&& !controller.isSettingsOpen()
					&& Objects.equals(entry.id, selectedId);
			boolean isFocus = !activeHover.isEmpty() && Objects.equals(entry.id, focusId);
			boolean isAuto = entry.tags.contains("auto");
			int dotColor = entry.kind == EntryKind.CLIP ? SlateTheme.ACCENT_CYAN : SlateTheme.SUCCESS;

			if (isSel || isFocus) {
				graphics.fill(nx - 4, lineY - 4, nx + 5, lineY + 5,
						(dotColor & 0x00FFFFFF) | (isFocus ? 0x66000000 : 0x44000000));
			}
			int r = isFocus ? 3 : 2;
			graphics.fill(nx - r, lineY - r, nx + r + 1, lineY + r + 1, isSel ? dotColor : 0xDD0F172A);
			graphics.outline(nx - r, lineY - r, r * 2 + 1, r * 2 + 1, dotColor);
			if (isAuto) {
				graphics.fill(nx, lineY, nx + 1, lineY + 1, SlateTheme.WARNING);
			}

			String dateLabel = DATE_FORMAT.format(
					LocalDate.ofInstant(Instant.ofEpochMilli(entry.createdEpochMs), ZoneId.systemDefault()));
			int dw = font.width(dateLabel);
			graphics.text(font, dateLabel, nx - dw / 2, lineY + 6,
					isFocus ? 0xFFFFFFFF : (isSel ? 0xFFE2E8F0 : 0x99CBD5E1), true);
		}

		boolean hoverTimeline = this.trackBounds.contains(mouseX, mouseY)
				|| this.lastFanBounds.contains(mouseX, mouseY)
				|| isActivelyDragging();

		if (hoverTimeline) {
			int fanAnchorX = rail.x() + rail.width() / 2;
			if (focusIndex >= this.scrollOffset && focusIndex < this.scrollOffset + visibleCount) {
				fanAnchorX = nodeXs[focusIndex - this.scrollOffset];
			}
			int minFanX = Math.max(rail.x() + 74, trackX0 + 36);
			int maxFanX = Math.max(minFanX, rail.right() - 74);
			fanAnchorX = Math.max(minFanX, Math.min(maxFanX, fanAnchorX));

			renderFocusFan(graphics, font, entries, focusIndex, fanAnchorX, lineY - 5, selectedId, controller, player, mouseX, mouseY);
			this.lastFanBounds = this.fanBounds;

			if (activeHover.isEmpty() && this.fanBounds.contains(mouseX, mouseY)) {
				for (int i = this.fanCardHits.size() - 1; i >= 0; i--) {
					if (this.fanCardHits.get(i).rect().contains(mouseX, mouseY)) {
						activeHover = this.fanCardHits.get(i).entryId();
						break;
					}
				}
				if (activeHover.isEmpty()) {
					activeHover = focusId;
				}
			}
			this.hoveredEntryId = activeHover;
		} else {
			this.fanBounds = new Rect(0, 0, 0, 0);
			this.lastFanBounds = new Rect(0, 0, 0, 0);
			this.hoveredEntryId = "";
		}
	}

	private static Rect drawFilterChip(
			GuiDraw graphics,
			Font font,
			int x,
			int y,
			String rawText,
			int maxW,
			boolean active,
			int mouseX,
			int mouseY) {
		String ell = SlateTheme.ellipsize(font, rawText, maxW - 8);
		int w = Math.min(maxW, Math.max(24, font.width(ell) + 8));
		Rect rect = new Rect(x, y, w, 13);
		boolean hovered = rect.contains(mouseX, mouseY);
		int bg = active ? 0xCC1E3A5F : (hovered ? 0xBB1E293B : 0x880F172A);
		int border = active ? SlateTheme.ACCENT_CYAN : (hovered ? 0xFFE2E8F0 : 0x55CBD5E1);
		graphics.fill(rect.x(), rect.y(), rect.right(), rect.bottom(), bg);
		graphics.outline(rect.x(), rect.y(), rect.width(), rect.height(), border);
		graphics.text(font, ell, rect.x() + 4, rect.y() + 2,
				active ? SlateTheme.ACCENT_CYAN : 0xFFE2E8F0, true);
		return rect;
	}

	private void renderFocusFan(
			GuiDraw graphics,
			Font font,
			List<ScrapbookEntryMetadata> entries,
			int focusIdx,
			int centerX,
			int bottomY,
			String selectedId,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			int mouseX,
			int mouseY) {
		int centerX0 = centerX - CENTER_CARD_W / 2;
		int centerY0 = bottomY - CENTER_CARD_H;

		boolean hasLeft = focusIdx - 1 >= 0;
		boolean hasRight = focusIdx + 1 < entries.size();

		int fanLeft = hasLeft ? centerX0 - 38 : centerX0;
		int fanRight = hasRight ? centerX0 + CENTER_CARD_W + 38 : centerX0 + CENTER_CARD_W;
		this.fanBounds = new Rect(fanLeft, centerY0 - 4, fanRight - fanLeft, CENTER_CARD_H + 8);

		if (hasLeft) {
			ScrapbookEntryMetadata leftEntry = entries.get(focusIdx - 1);
			Rect leftRect = new Rect(centerX0 - 34, bottomY - SIDE_CARD_H - 2, SIDE_CARD_W, SIDE_CARD_H);
			drawFanCard(graphics, font, leftRect, leftEntry, -5.5f, false,
					Objects.equals(leftEntry.id, selectedId), controller, player);
			this.fanCardHits.add(new NodeHit(leftRect, leftEntry.id, focusIdx - 1));
		}

		if (hasRight) {
			ScrapbookEntryMetadata rightEntry = entries.get(focusIdx + 1);
			Rect rightRect = new Rect(centerX0 + CENTER_CARD_W - 16, bottomY - SIDE_CARD_H - 2, SIDE_CARD_W, SIDE_CARD_H);
			drawFanCard(graphics, font, rightRect, rightEntry, 5.5f, false,
					Objects.equals(rightEntry.id, selectedId), controller, player);
			this.fanCardHits.add(new NodeHit(rightRect, rightEntry.id, focusIdx + 1));
		}

		ScrapbookEntryMetadata focusEntry = entries.get(focusIdx);
		Rect centerRect = new Rect(centerX0, centerY0, CENTER_CARD_W, CENTER_CARD_H);
		drawFanCard(graphics, font, centerRect, focusEntry, 0.0f, true,
				Objects.equals(focusEntry.id, selectedId), controller, player);
		this.fanCardHits.add(new NodeHit(centerRect, focusEntry.id, focusIdx));

		// Quick action pills on active Focus Fan card when browsing a Story Book
		if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK) {
			this.activeFanPasteRect = new Rect(centerRect.right() - 14, centerRect.y() + 2, 12, 11);
			this.activeFanViewRect = new Rect(this.activeFanPasteRect.x() - 13, centerRect.y() + 2, 12, 11);

			boolean hoverPaste = this.activeFanPasteRect.contains(mouseX, mouseY);
			graphics.fill(this.activeFanPasteRect.x(), this.activeFanPasteRect.y(),
					this.activeFanPasteRect.right(), this.activeFanPasteRect.bottom(),
					hoverPaste ? SlateTheme.ACCENT_CYAN : 0xD00F172A);
			graphics.outline(this.activeFanPasteRect.x(), this.activeFanPasteRect.y(), 12, 11, SlateTheme.ACCENT_CYAN);
			graphics.text(font, "+", this.activeFanPasteRect.x() + 3, this.activeFanPasteRect.y() + 2,
					hoverPaste ? 0xFF0F172A : 0xFFF8FAFC, false);

			boolean hoverView = this.activeFanViewRect.contains(mouseX, mouseY);
			graphics.fill(this.activeFanViewRect.x(), this.activeFanViewRect.y(),
					this.activeFanViewRect.right(), this.activeFanViewRect.bottom(),
					hoverView ? 0xFFFDE68A : 0xD00F172A);
			graphics.outline(this.activeFanViewRect.x(), this.activeFanViewRect.y(), 12, 11, 0xFFCBD5E1);
			graphics.text(font, "👁", this.activeFanViewRect.x() + 2, this.activeFanViewRect.y() + 2,
					hoverView ? 0xFF0F172A : 0xFFF8FAFC, false);
		}
	}

	private static void drawFanCard(
			GuiDraw graphics,
			Font font,
			Rect rect,
			ScrapbookEntryMetadata entry,
			float tiltDeg,
			boolean focused,
			boolean selected,
			AlbumSessionController controller,
			SbClipTexturePlayer player) {
		boolean rotated = Math.abs(tiltDeg) > 0.01f;
		if (rotated) {
			float cx = rect.x() + rect.width() / 2.0f;
			float cy = rect.y() + rect.height() / 2.0f;
			graphics.pushPose();
			graphics.rotateAbout((float) Math.toRadians(tiltDeg), cx, cy);
		}
		try {
			graphics.fill(rect.x() + 2, rect.y() + 2, rect.right() + 2, rect.bottom() + 2, 0x44000000);
			int border = selected ? SlateTheme.ACCENT_CYAN : (focused ? 0xFFF8FAFC : 0xFFD6CBB4);
			SlateTheme.drawCard(graphics, rect.x(), rect.y(), rect.width(), rect.height(), 0xFFFAF6EE, border);

			int pad = 3;
			int imgX = rect.x() + pad;
			int imgY = rect.y() + pad;
			int imgW = rect.width() - pad * 2;
			int imgH = focused ? rect.height() - 14 : rect.height() - pad * 2;

			TexId thumbId = player != null ? player.thumbTextureIdFor(controller.library(), entry) : null;
			if (thumbId != null) {
				graphics.blit(thumbId, imgX, imgY, imgW, imgH);
			} else {
				int phColor = entry.kind == EntryKind.CLIP ? 0xFF164E63 : 0xFF1E3A2F;
				graphics.fill(imgX, imgY, imgX + imgW, imgY + imgH, phColor);
			}

			if (entry.kind == EntryKind.CLIP) {
				for (int sx = imgX + 2; sx < imgX + imgW - 2; sx += 6) {
					graphics.fill(sx, imgY + 1, sx + 3, imgY + 2, 0xCCFFFFFF);
				}
			}

			String badge = entry.kind == EntryKind.CLIP
					? formatDuration(entry.durationMs)
					: DATE_FORMAT.format(LocalDate.ofInstant(Instant.ofEpochMilli(entry.createdEpochMs), ZoneId.systemDefault()));
			if (focused) {
				if (entry.nearbyPlayers != null && !entry.nearbyPlayers.isEmpty()) {
					int headCount = Math.min(3, entry.nearbyPlayers.size());
					int hx = imgX + 2;
					int hy = imgY + imgH - 9;
					for (int i = 0; i < headCount; i++) {
						PlayerAvatarRenderer.renderMiniHead(graphics, font, entry.nearbyPlayers.get(i), hx, hy, 7);
						hx += 8;
					}
				}
				int bw = font.width(badge) + 4;
				graphics.fill(imgX + imgW - bw, imgY + imgH - 10, imgX + imgW, imgY + imgH, 0xB8000000);
				graphics.text(font, badge, imgX + imgW - bw + 2, imgY + imgH - 9, 0xFFF8FAFC, false);

				String title = SlateTheme.ellipsize(font, entry.title.isEmpty() ? entry.id : entry.title, rect.width() - 6);
				graphics.text(font, title, rect.x() + 3, rect.bottom() - 10, 0xFF1E293B, false);
			}
		} finally {
			if (rotated) {
				graphics.popPose();
			}
		}
	}

	public boolean mouseClicked(
			double mouseX,
			double mouseY,
			int button,
			Rect rail,
			Screen owner,
			AlbumSessionController controller,
			PageFlipAnimator flipAnimator,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		boolean inZone = rail.contains(mouseX, mouseY) || this.fanBounds.contains(mouseX, mouseY);
		if (!inZone) {
			setSearchFocused(owner, false);
			return false;
		}

		// Right-click on filter chips clears them immediately
		if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			if (this.instanceBtnRect.contains(mouseX, mouseY)) {
				controller.setActiveInstanceFilterId("");
				this.scrollOffset = 0;
				JournalSounds.playClick();
				return true;
			}
			if (this.worldBtnRect.contains(mouseX, mouseY)) {
				controller.setActiveWorldFilterId("");
				this.scrollOffset = 0;
				JournalSounds.playClick();
				return true;
			}
			if (this.playerBtnRect.contains(mouseX, mouseY)) {
				controller.setActivePlayerFilter("");
				this.scrollOffset = 0;
				JournalSounds.playClick();
				return true;
			}
			if (this.kindBtnRect.contains(mouseX, mouseY)) {
				controller.clearKindFilter();
				this.scrollOffset = 0;
				JournalSounds.playClick();
				return true;
			}
			return false;
		}

		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return false;
		}

		// Active Focus Fan quick buttons when in Story Book mode
		if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK) {
			if (this.activeFanPasteRect.contains(mouseX, mouseY) && !this.fanCardHits.isEmpty()) {
				String entryId = this.fanCardHits.get(this.fanCardHits.size() - 1).entryId();
				if (controller.pasteMomentIntoStory(entryId, controller.activeStoryBookId())) {
					JournalSounds.playPlaceWidget();
				}
				return true;
			}
			if (this.activeFanViewRect.contains(mouseX, mouseY) && !this.fanCardHits.isEmpty()) {
				String entryId = this.fanCardHits.get(this.fanCardHits.size() - 1).entryId();
				controller.selectEntry(entryId);
				if (this.onOpenMomentPreview != null) {
					this.onOpenMomentPreview.run();
					JournalSounds.playClick();
				} else {
					controller.openMomentsViewForEntry(entryId);
					if (flipAnimator != null) {
						flipAnimator.trigger(-1);
					}
				}
				return true;
			}
		}

		// Fan cards sit highest — select + arm drag-to-paste
		for (int i = this.fanCardHits.size() - 1; i >= 0; i--) {
			NodeHit hit = this.fanCardHits.get(i);
			if (hit.rect().contains(mouseX, mouseY)) {
				this.draggingEntryId = hit.entryId();
				this.dragStartX = mouseX;
				this.dragStartY = mouseY;
				this.dragThresholdCrossed = false;
				selectEntryWithFlip(controller, hit.entryId(), flipAnimator);
				return true;
			}
		}

		if (this.searchTriggerRect.contains(mouseX, mouseY)) {
			setSearchFocused(owner, true);
			JournalSounds.playClick();
			return true;
		}
		setSearchFocused(owner, false);

		if (this.favBtnRect.contains(mouseX, mouseY)) {
			controller.toggleFavoritesOnly();
			this.scrollOffset = 0;
			JournalSounds.playClick();
			return true;
		}

		if (this.instanceBtnRect.contains(mouseX, mouseY) && contextMenu != null) {
			List<MenuItem> items = new ArrayList<>();
			items.add(MenuItem.header(Component.translatable("melt_tape.filter.instance")));
			String cur = controller.activeInstanceFilterId();
			items.add(MenuItem.colored(
					Component.translatable("melt_tape.filter.all_instances"),
					cur.isEmpty() ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY,
					() -> {
						if (!cur.isEmpty()) {
							controller.setActiveInstanceFilterId("");
						}
						this.scrollOffset = 0;
					}));
			for (InstanceSource inst : controller.distinctInstances()) {
				int count = controller.countEntriesInInstance(inst.instanceId());
				boolean active = Objects.equals(cur, inst.instanceId());
				items.add(MenuItem.colored(
						Component.literal((active ? "✓ " : "") + inst.displayName() + " (" + count + ")"),
						active ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY,
						() -> {
							controller.setActiveInstanceFilterId(inst.instanceId());
							this.scrollOffset = 0;
						}));
			}
			contextMenu.open(this.instanceBtnRect.x(), this.instanceBtnRect.y(), items, font, screenW, screenH);
			JournalSounds.playClick();
			return true;
		}

		if (this.worldBtnRect.contains(mouseX, mouseY) && contextMenu != null) {
			List<MenuItem> items = new ArrayList<>();
			items.add(MenuItem.header(Component.translatable("melt_tape.filter.world")));
			String cur = controller.activeWorldFilterId();
			items.add(MenuItem.colored(
					Component.translatable("melt_tape.filter.all_worlds"),
					cur.isEmpty() ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY,
					() -> {
						if (!cur.isEmpty()) {
							controller.setActiveWorldFilterId("");
						}
						this.scrollOffset = 0;
					}));
			for (WorldSource world : controller.distinctWorlds()) {
				int count = controller.countEntriesInWorld(world.worldId());
				boolean active = Objects.equals(cur, world.worldId());
				items.add(MenuItem.colored(
						Component.literal((active ? "✓ " : "") + world.displayName() + " (" + count + ")"),
						active ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY,
						() -> {
							controller.setActiveWorldFilterId(world.worldId());
							this.scrollOffset = 0;
						}));
			}
			contextMenu.open(this.worldBtnRect.x(), this.worldBtnRect.y(), items, font, screenW, screenH);
			JournalSounds.playClick();
			return true;
		}

		if (this.playerBtnRect.contains(mouseX, mouseY) && contextMenu != null) {
			List<MenuItem> items = new ArrayList<>();
			items.add(MenuItem.header(Component.translatable("melt_tape.filter.players")));
			String cur = controller.activePlayerFilterKey();
			items.add(MenuItem.colored(
					Component.translatable("melt_tape.filter.all_players"),
					cur.isEmpty() ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY,
					() -> {
						if (!cur.isEmpty()) {
							controller.setActivePlayerFilter("");
						}
						this.scrollOffset = 0;
					}));
			for (NearbyPlayer np : controller.distinctNearbyPlayers()) {
				boolean active = cur.equalsIgnoreCase(np.filterKey());
				items.add(MenuItem.colored(
						Component.literal((active ? "✓ " : "") + np.name()),
						active ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY,
						() -> {
							controller.setActivePlayerFilter(np.filterKey());
							this.scrollOffset = 0;
						}));
			}
			contextMenu.open(this.playerBtnRect.x(), this.playerBtnRect.y(), items, font, screenW, screenH);
			JournalSounds.playClick();
			return true;
		}

		if (this.kindBtnRect.contains(mouseX, mouseY)) {
			controller.cycleKindFilter();
			this.scrollOffset = 0;
			JournalSounds.playClick();
			return true;
		}

		if (this.momentsBtnRect.contains(mouseX, mouseY)) {
			if (this.onToggleMomentPreview != null) {
				this.onToggleMomentPreview.run();
			} else if (this.onOpenMomentPreview != null) {
				this.onOpenMomentPreview.run();
			}
			JournalSounds.playClick();
			return true;
		}

		if (this.scrollLeftRect.contains(mouseX, mouseY)) {
			if (this.scrollOffset > 0) {
				this.scrollOffset--;
				JournalSounds.playClick();
			}
			return true;
		}
		if (this.scrollRightRect.contains(mouseX, mouseY)) {
			int maxScroll = Math.max(0, controller.filteredEntries().size() - MAX_VISIBLE_DOTS);
			if (this.scrollOffset < maxScroll) {
				this.scrollOffset++;
				JournalSounds.playClick();
			}
			return true;
		}

		for (NodeHit hit : this.nodeHits) {
			if (hit.rect().contains(mouseX, mouseY)) {
				selectEntryWithFlip(controller, hit.entryId(), flipAnimator);
				return true;
			}
		}
		return false;
	}

	public boolean mouseDragged(double mouseX, double mouseY) {
		if (this.draggingEntryId.isEmpty()) {
			return false;
		}
		if (!this.dragThresholdCrossed) {
			double dist = Math.hypot(mouseX - this.dragStartX, mouseY - this.dragStartY);
			if (dist >= 6.0) {
				this.dragThresholdCrossed = true;
			}
		}
		return true;
	}

	private static void selectEntryWithFlip(
			AlbumSessionController controller,
			String nextId,
			PageFlipAnimator flipAnimator) {
		List<ScrapbookEntryMetadata> entries = controller.filteredEntries();
		String prevId = controller.selectedEntry().map(e -> e.id).orElse("");
		int prevIdx = indexOfEntry(entries, prevId);
		int nextIdx = indexOfEntry(entries, nextId);
		controller.selectEntry(nextId);
		if (controller.viewMode() == AlbumSessionController.ViewMode.MOMENTS
				&& !Objects.equals(prevId, nextId) && flipAnimator != null) {
			flipAnimator.trigger(nextIdx < prevIdx ? -1 : 1);
		} else {
			JournalSounds.playClick();
		}
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double verticalDelta, AlbumSessionController controller) {
		if (!this.trackBounds.contains(mouseX, mouseY) && !this.fanBounds.contains(mouseX, mouseY)) {
			return false;
		}
		int total = controller.filteredEntries().size();
		int maxScroll = Math.max(0, total - MAX_VISIBLE_DOTS);
		if (verticalDelta < 0) {
			this.scrollOffset = Math.min(maxScroll, this.scrollOffset + 1);
		} else if (verticalDelta > 0) {
			this.scrollOffset = Math.max(0, this.scrollOffset - 1);
		}
		return true;
	}

	public boolean handleKeyPressed(int keyCode, AlbumSessionController controller, Screen owner) {
		if (!this.searchFocused) {
			return false;
		}
		if (keyCode == InputConstants.KEY_BACKSPACE) {
			String cur = controller.searchText();
			if (!cur.isEmpty()) {
				controller.setSearchText(cur.substring(0, cur.length() - 1));
			}
			return true;
		}
		if (keyCode == InputConstants.KEY_ESCAPE || keyCode == InputConstants.KEY_RETURN) {
			setSearchFocused(owner, false);
			return true;
		}
		return true;
	}

	public boolean handleCharTyped(String ch, AlbumSessionController controller) {
		if (!this.searchFocused || ch == null || ch.isEmpty()) {
			return false;
		}
		controller.setSearchText(controller.searchText() + ch);
		return true;
	}

	private static boolean containsEntry(List<ScrapbookEntryMetadata> entries, String id) {
		return indexOfEntry(entries, id) >= 0;
	}

	private static int indexOfEntry(List<ScrapbookEntryMetadata> entries, String id) {
		for (int i = 0; i < entries.size(); i++) {
			if (Objects.equals(entries.get(i).id, id)) {
				return i;
			}
		}
		return -1;
	}

	private static String formatDuration(long durationMs) {
		long totalSec = Math.max(0L, durationMs / 1000L);
		long mins = totalSec / 60L;
		long secs = totalSec % 60L;
		return mins + ":" + String.format("%02d", secs);
	}
}
