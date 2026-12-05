package com.melttape.client.ui.book;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.config.ConfigManager;
import com.melttape.config.MeltTapeConfig;
import com.melttape.core.media.AdvancementTriggerFilter;
import com.melttape.core.media.AdvancementTriggerFilter.AdvancementInfo;
import com.melttape.core.media.AdvancementTriggerFilter.AdvancementKind;
import com.melttape.core.media.AdvancementTriggerPreset;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import com.melttape.client.compat.McCompat.GuiDraw;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;

/**
 * Modal Slate overlay for configuring automatic Advancement clip triggers:
 * preset selector, live search, dynamic mod-aware advancement tabs/groups from
 * {@code ClientAdvancements#tree()}, and per-group / per-advancement toggles.
 */
public final class AdvancementFilterOverlay {
	private record GroupEntry(String groupId, String title, List<AdvancementInfo> items) {
	}

	private record PresetHit(Rect rect, AdvancementTriggerPreset preset) {
	}

	private record GroupHit(Rect rowRect, Rect checkRect, GroupEntry group) {
	}

	private record ItemHit(Rect rowRect, AdvancementInfo info) {
	}

	private static final int ROW_H = 16;
	private static final int GROUP_ROW_H = 18;

	private boolean open = false;
	private final List<GroupEntry> groups = new ArrayList<>();
	private String selectedGroupId = "";
	private String searchQuery = "";
	private boolean searchFocused = false;
	private int groupScroll = 0;
	private int itemScroll = 0;

	private Rect panelRect = new Rect(0, 0, 0, 0);
	private Rect closeBtn = new Rect(0, 0, 0, 0);
	private Rect searchRect = new Rect(0, 0, 0, 0);
	private Rect groupListRect = new Rect(0, 0, 0, 0);
	private Rect itemListRect = new Rect(0, 0, 0, 0);
	private Rect resetBtn = new Rect(0, 0, 0, 0);
	private Rect doneBtn = new Rect(0, 0, 0, 0);
	private final List<PresetHit> presetHits = new ArrayList<>();
	private final List<GroupHit> groupHits = new ArrayList<>();
	private final List<ItemHit> itemHits = new ArrayList<>();

	public boolean isOpen() {
		return this.open;
	}

	public void open() {
		this.open = true;
		this.searchQuery = "";
		this.searchFocused = false;
		this.groupScroll = 0;
		this.itemScroll = 0;
		refreshFromClientTree();
		JournalSounds.playClick();
	}

	public void close() {
		this.open = false;
		this.searchFocused = false;
	}

	public Rect panelRect() {
		return this.panelRect;
	}

	public void refreshFromClientTree() {
		Map<String, List<AdvancementInfo>> byGroup = new LinkedHashMap<>();
		Map<String, String> groupTitles = new LinkedHashMap<>();

		Minecraft mc = Minecraft.getInstance();
		ClientPacketListener conn = mc != null ? mc.getConnection() : null;
		//? if >=26.1 {
		var tree = conn != null && conn.getAdvancements() != null ? conn.getAdvancements().tree() : null;
		//? } else {
		/*var tree = conn != null && conn.getAdvancements() != null ? conn.getAdvancements().getTree() : null;*/
		//? }
		if (tree != null) {
			for (AdvancementNode node : tree.nodes()) {
				AdvancementInfo info = ClientCaptureController.toAdvancementInfo(node);
				if (!info.hasDisplay() || AdvancementTriggerFilter.isRecipeAdvancement(info.id())) {
					continue;
				}
				byGroup.computeIfAbsent(info.groupId(), k -> new ArrayList<>()).add(info);
				groupTitles.putIfAbsent(info.groupId(), info.groupTitle());
			}
		}

		if (byGroup.isEmpty()) {
			populateFallbackVanillaGroups(byGroup, groupTitles);
		}

		this.groups.clear();
		for (Map.Entry<String, List<AdvancementInfo>> entry : byGroup.entrySet()) {
			List<AdvancementInfo> sorted = new ArrayList<>(entry.getValue());
			sorted.sort(Comparator.comparing(AdvancementInfo::title, String.CASE_INSENSITIVE_ORDER));
			this.groups.add(new GroupEntry(entry.getKey(), groupTitles.getOrDefault(entry.getKey(), entry.getKey()), sorted));
		}
		this.groups.sort(Comparator.comparing(GroupEntry::title, String.CASE_INSENSITIVE_ORDER));

		if (this.groups.isEmpty()) {
			this.selectedGroupId = "";
		} else if (this.groups.stream().noneMatch(g -> g.groupId().equals(this.selectedGroupId))) {
			this.selectedGroupId = this.groups.get(0).groupId();
		}
	}

	public void render(GuiDraw graphics, Font font, int screenW, int screenH, int mouseX, int mouseY) {
		if (!this.open) {
			return;
		}
		MeltTapeConfig cfg = MeltTapeClientMod.configManager().config();

		// Backdrop dim
		graphics.fill(0, 0, screenW, screenH, 0x8804070E);

		int pw = Math.min(430, Math.max(300, screenW - 36));
		int ph = Math.min(276, Math.max(200, screenH - 36));
		int px = (screenW - pw) / 2;
		int py = (screenH - ph) / 2;
		this.panelRect = new Rect(px, py, pw, ph);

		graphics.fill(px + 3, py + 3, px + pw + 3, py + ph + 3, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, px, py, pw, ph, SlateTheme.PANEL_BG, SlateTheme.BORDER_SUBTLE);

		// Header
		int hx = px + 10;
		int hy = py + 8;
		this.closeBtn = new Rect(px + pw - 22, py + 6, 14, 14);
		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.advancement.title"), pw - 38),
				hx, hy + 1, SlateTheme.TEXT_PRIMARY);
		boolean hoverClose = this.closeBtn.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.closeBtn.x(), this.closeBtn.y(), this.closeBtn.width(), this.closeBtn.height(),
				hoverClose ? SlateTheme.SURFACE_HOVER : SlateTheme.SURFACE_BG,
				hoverClose ? SlateTheme.DANGER : SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font, "x",
				this.closeBtn.x() + this.closeBtn.width() / 2, this.closeBtn.y() + 3,
				hoverClose ? SlateTheme.DANGER : SlateTheme.TEXT_SECONDARY);

		// Preset pills row (sized proportionally to label width so longer labels don't truncate)
		int pyRow = py + 24;
		this.presetHits.clear();
		AdvancementTriggerPreset[] presets = AdvancementTriggerPreset.values();
		int gap = 4;
		int availW = pw - 20 - gap * (presets.length - 1);
		String[] presetLabels = new String[presets.length];
		int[] desiredW = new int[presets.length];
		int totalDesired = 0;
		for (int i = 0; i < presets.length; i++) {
			presetLabels[i] = Component.translatable(presets[i].translationKey()).getString();
			desiredW[i] = font.width(presetLabels[i]) + 12;
			totalDesired += desiredW[i];
		}
		int curX = hx;
		for (int i = 0; i < presets.length; i++) {
			AdvancementTriggerPreset preset = presets[i];
			int w = (i == presets.length - 1)
					? Math.max(36, (hx + pw - 20) - curX)
					: Math.max(36, (int) Math.round((double) desiredW[i] * availW / Math.max(1, totalDesired)));
			Rect r = new Rect(curX, pyRow, w, 16);
			curX += w + gap;
			this.presetHits.add(new PresetHit(r, preset));
			boolean active = cfg.advancementPreset == preset;
			boolean hover = r.contains(mouseX, mouseY);
			int bg = active ? SlateTheme.ACCENT_FILL : (hover ? SlateTheme.SURFACE_HOVER : SlateTheme.SURFACE_BG);
			int border = active ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE;
			SlateTheme.drawCard(graphics, r.x(), r.y(), r.width(), r.height(), bg, border);
			String lbl = SlateTheme.ellipsize(font, presetLabels[i], r.width() - 6);
			SlateTheme.drawCenteredText(graphics, font, lbl, r.x() + r.width() / 2, r.y() + 4,
					active ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY);
		}

		// Search input
		int searchY = pyRow + 21;
		this.searchRect = new Rect(hx, searchY, pw - 20, 16);
		SlateTheme.drawCard(graphics, this.searchRect.x(), this.searchRect.y(), this.searchRect.width(), this.searchRect.height(),
				SlateTheme.INPUT_BG, this.searchFocused ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		String displaySearch = this.searchQuery.isEmpty()
				? Component.translatable("melt_tape.advancement.search_hint").getString()
				: this.searchQuery + (this.searchFocused && ((System.currentTimeMillis() / 500L) % 2L == 0L) ? "_" : "");
		int searchColor = this.searchQuery.isEmpty() ? SlateTheme.TEXT_MUTED : SlateTheme.TEXT_PRIMARY;
		SlateTheme.drawText(graphics, font,
				SlateTheme.ellipsize(font, displaySearch, this.searchRect.width() - 10),
				this.searchRect.x() + 5, this.searchRect.y() + 4, searchColor);

		// Two-column body: Groups (left) | Advancements (right)
		int bodyY = searchY + 21;
		int footerH = 26;
		int bodyH = Math.max(70, (py + ph - footerH) - bodyY);
		int leftW = Math.min(138, Math.max(105, (pw - 26) / 3));
		int rightW = (pw - 20) - leftW - 6;
		this.groupListRect = new Rect(hx, bodyY, leftW, bodyH);
		this.itemListRect = new Rect(hx + leftW + 6, bodyY, rightW, bodyH);

		renderGroupList(graphics, font, cfg, mouseX, mouseY);
		renderItemList(graphics, font, cfg, mouseX, mouseY);

		// Footer buttons
		int fy = py + ph - 22;
		String resetLbl = Component.translatable("melt_tape.advancement.reset").getString();
		int resetW = Math.min(120, Math.max(68, font.width(resetLbl) + 12));
		this.resetBtn = new Rect(hx, fy, resetW, 16);
		boolean hoverReset = this.resetBtn.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.resetBtn.x(), this.resetBtn.y(), this.resetBtn.width(), this.resetBtn.height(),
				hoverReset ? SlateTheme.SURFACE_HOVER : SlateTheme.SURFACE_BG, SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawCenteredText(graphics, font, SlateTheme.ellipsize(font, resetLbl, resetW - 6),
				this.resetBtn.x() + resetW / 2, this.resetBtn.y() + 4, SlateTheme.TEXT_SECONDARY);

		String doneLbl = Component.translatable("melt_tape.advancement.done").getString();
		int doneW = Math.min(92, Math.max(58, font.width(doneLbl) + 16));
		this.doneBtn = new Rect(px + pw - 10 - doneW, fy, doneW, 16);
		boolean hoverDone = this.doneBtn.contains(mouseX, mouseY);
		SlateTheme.drawCard(graphics, this.doneBtn.x(), this.doneBtn.y(), this.doneBtn.width(), this.doneBtn.height(),
				hoverDone ? SlateTheme.SURFACE_HOVER : SlateTheme.ACCENT_FILL, SlateTheme.ACCENT_CYAN);
		SlateTheme.drawCenteredText(graphics, font, SlateTheme.ellipsize(font, doneLbl, doneW - 6),
				this.doneBtn.x() + doneW / 2, this.doneBtn.y() + 4, SlateTheme.TEXT_PRIMARY);
	}

	private void renderGroupList(GuiDraw graphics, Font font, MeltTapeConfig cfg, int mouseX, int mouseY) {
		Rect r = this.groupListRect;
		SlateTheme.drawCard(graphics, r.x(), r.y(), r.width(), r.height(), SlateTheme.SURFACE_BG, SlateTheme.BORDER_SUBTLE);
		this.groupHits.clear();

		int maxScroll = Math.max(0, this.groups.size() * GROUP_ROW_H - (r.height() - 4));
		this.groupScroll = Math.max(0, Math.min(this.groupScroll, maxScroll));

		graphics.enableScissor(r.x() + 1, r.y() + 1, r.right() - 1, r.bottom() - 1);
		int y = r.y() + 2 - this.groupScroll;
		for (GroupEntry group : this.groups) {
			if (y + GROUP_ROW_H >= r.y() && y <= r.bottom()) {
				Rect rowRect = new Rect(r.x() + 2, y, r.width() - 4, GROUP_ROW_H - 1);
				Rect checkRect = new Rect(rowRect.x() + 2, rowRect.y() + 2, 13, 13);
				this.groupHits.add(new GroupHit(rowRect, checkRect, group));

				boolean selected = group.groupId().equals(this.selectedGroupId) && this.searchQuery.isBlank();
				boolean hover = rowRect.contains(mouseX, mouseY);
				if (selected || hover) {
					graphics.fill(rowRect.x(), rowRect.y(), rowRect.right(), rowRect.bottom(),
							selected ? SlateTheme.ACCENT_FILL : SlateTheme.SURFACE_HOVER);
				}

				int enabledCount = countEnabled(group.items(), cfg);
				boolean anyEnabled = enabledCount > 0;
				String check = anyEnabled ? "[x]" : "[ ]";
				SlateTheme.drawText(graphics, font, check, checkRect.x(), rowRect.y() + 4,
						anyEnabled ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_MUTED);

				String countStr = enabledCount + "/" + group.items().size();
				int countW = font.width(countStr);
				int labelW = Math.max(20, rowRect.width() - 22 - countW - 6);
				SlateTheme.drawText(graphics, font,
						SlateTheme.ellipsize(font, group.title(), labelW),
						rowRect.x() + 19, rowRect.y() + 4,
						selected ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_PRIMARY);
				SlateTheme.drawText(graphics, font, countStr,
						rowRect.right() - countW - 3, rowRect.y() + 4, SlateTheme.TEXT_MUTED);
			}
			y += GROUP_ROW_H;
		}
		graphics.disableScissor();
	}

	private void renderItemList(GuiDraw graphics, Font font, MeltTapeConfig cfg, int mouseX, int mouseY) {
		Rect r = this.itemListRect;
		SlateTheme.drawCard(graphics, r.x(), r.y(), r.width(), r.height(), SlateTheme.SURFACE_BG, SlateTheme.BORDER_SUBTLE);
		this.itemHits.clear();

		List<AdvancementInfo> visible = visibleItems();
		int maxScroll = Math.max(0, visible.size() * ROW_H - (r.height() - 4));
		this.itemScroll = Math.max(0, Math.min(this.itemScroll, maxScroll));

		graphics.enableScissor(r.x() + 1, r.y() + 1, r.right() - 1, r.bottom() - 1);
		if (visible.isEmpty()) {
			SlateTheme.drawCenteredText(graphics, font,
					Component.translatable("melt_tape.advancement.empty").getString(),
					r.x() + r.width() / 2, r.y() + r.height() / 2 - 4, SlateTheme.TEXT_MUTED);
			graphics.disableScissor();
			return;
		}

		int y = r.y() + 2 - this.itemScroll;
		for (AdvancementInfo info : visible) {
			if (y + ROW_H >= r.y() && y <= r.bottom()) {
				Rect rowRect = new Rect(r.x() + 2, y, r.width() - 4, ROW_H - 1);
				this.itemHits.add(new ItemHit(rowRect, info));

				boolean enabled = AdvancementTriggerFilter.shouldTrigger(
						info, cfg.advancementPreset, cfg.disabledAdvancementGroups,
						cfg.includedAdvancements, cfg.excludedAdvancements);
				boolean hover = rowRect.contains(mouseX, mouseY);
				if (hover) {
					graphics.fill(rowRect.x(), rowRect.y(), rowRect.right(), rowRect.bottom(), SlateTheme.SURFACE_HOVER);
				}

				SlateTheme.drawText(graphics, font, enabled ? "[x]" : "[ ]",
						rowRect.x() + 3, rowRect.y() + 3,
						enabled ? SlateTheme.ACCENT_CYAN : SlateTheme.TEXT_MUTED);

				String badge = switch (info.kind()) {
					case CHALLENGE -> "CHALLENGE";
					case GOAL -> "GOAL";
					case TASK -> "TASK";
				};
				int badgeColor = switch (info.kind()) {
					case CHALLENGE -> 0xFFC084FC;
					case GOAL -> 0xFFF59E0B;
					case TASK -> SlateTheme.TEXT_MUTED;
				};
				int badgeW = font.width(badge);
				int titleW = Math.max(24, rowRect.width() - 24 - badgeW - 8);
				SlateTheme.drawText(graphics, font,
						SlateTheme.ellipsize(font, info.title(), titleW),
						rowRect.x() + 21, rowRect.y() + 3,
						enabled ? SlateTheme.TEXT_PRIMARY : SlateTheme.TEXT_MUTED);
				SlateTheme.drawText(graphics, font, badge,
						rowRect.right() - badgeW - 4, rowRect.y() + 3, badgeColor);
			}
			y += ROW_H;
		}
		graphics.disableScissor();
	}

	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (!this.open) {
			return false;
		}
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		if (!this.panelRect.contains(mouseX, mouseY)) {
			close();
			return true;
		}
		if (this.closeBtn.contains(mouseX, mouseY) || this.doneBtn.contains(mouseX, mouseY)) {
			JournalSounds.playClick();
			close();
			return true;
		}
		this.searchFocused = this.searchRect.contains(mouseX, mouseY);
		if (this.searchFocused) {
			return true;
		}

		ConfigManager cfgMgr = MeltTapeClientMod.configManager();
		MeltTapeConfig cfg = cfgMgr.config();

		for (PresetHit hit : this.presetHits) {
			if (hit.rect().contains(mouseX, mouseY)) {
				cfg.advancementPreset = hit.preset();
				cfgMgr.save();
				JournalSounds.playClick();
				return true;
			}
		}

		if (this.resetBtn.contains(mouseX, mouseY)) {
			cfg.disabledAdvancementGroups.clear();
			cfg.includedAdvancements.clear();
			cfg.excludedAdvancements.clear();
			cfg.advancementPreset = AdvancementTriggerPreset.KEY_MILESTONES;
			cfgMgr.save();
			JournalSounds.playClick();
			return true;
		}

		if (this.groupListRect.contains(mouseX, mouseY)) {
			for (GroupHit hit : this.groupHits) {
				if (hit.checkRect().contains(mouseX, mouseY)) {
					AdvancementTriggerFilter.toggleGroup(
							hit.group().groupId(),
							hit.group().items(),
							cfg.advancementPreset,
							cfg.disabledAdvancementGroups,
							cfg.includedAdvancements,
							cfg.excludedAdvancements);
					cfgMgr.save();
					JournalSounds.playClick();
					return true;
				}
				if (hit.rowRect().contains(mouseX, mouseY)) {
					this.selectedGroupId = hit.group().groupId();
					this.searchQuery = "";
					this.itemScroll = 0;
					JournalSounds.playClick();
					return true;
				}
			}
		}

		if (this.itemListRect.contains(mouseX, mouseY)) {
			for (ItemHit hit : this.itemHits) {
				if (hit.rowRect().contains(mouseX, mouseY)) {
					AdvancementTriggerFilter.toggleAdvancement(
							hit.info(),
							cfg.advancementPreset,
							cfg.disabledAdvancementGroups,
							cfg.includedAdvancements,
							cfg.excludedAdvancements);
					cfgMgr.save();
					JournalSounds.playClick();
					return true;
				}
			}
		}
		return true;
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
		if (!this.open) {
			return false;
		}
		int delta = (int) Math.round(-verticalAmount * 18.0);
		if (this.groupListRect.contains(mouseX, mouseY)) {
			this.groupScroll = Math.max(0, this.groupScroll + delta);
			return true;
		}
		if (this.itemListRect.contains(mouseX, mouseY)) {
			this.itemScroll = Math.max(0, this.itemScroll + delta);
			return true;
		}
		return true;
	}

	public boolean keyPressed(int key) {
		if (!this.open) {
			return false;
		}
		if (key == InputConstants.KEY_ESCAPE) {
			close();
			return true;
		}
		if (this.searchFocused && key == InputConstants.KEY_BACKSPACE) {
			if (!this.searchQuery.isEmpty()) {
				this.searchQuery = this.searchQuery.substring(0, this.searchQuery.length() - 1);
				this.itemScroll = 0;
			}
			return true;
		}
		return true;
	}

	public boolean charTyped(String chars) {
		if (!this.open) {
			return false;
		}
		if (this.searchFocused && chars != null && !chars.isEmpty() && this.searchQuery.length() < 40) {
			this.searchQuery += chars;
			this.itemScroll = 0;
			return true;
		}
		return true;
	}

	private List<AdvancementInfo> visibleItems() {
		String query = this.searchQuery.trim().toLowerCase(Locale.ROOT);
		List<AdvancementInfo> result = new ArrayList<>();
		if (!query.isEmpty()) {
			for (GroupEntry group : this.groups) {
				for (AdvancementInfo info : group.items()) {
					if (info.title().toLowerCase(Locale.ROOT).contains(query)
							|| info.id().toLowerCase(Locale.ROOT).contains(query)
							|| info.groupTitle().toLowerCase(Locale.ROOT).contains(query)) {
						result.add(info);
					}
				}
			}
			return result;
		}
		for (GroupEntry group : this.groups) {
			if (group.groupId().equals(this.selectedGroupId)) {
				return group.items();
			}
		}
		return result;
	}

	private static int countEnabled(List<AdvancementInfo> items, MeltTapeConfig cfg) {
		int count = 0;
		for (AdvancementInfo info : items) {
			if (AdvancementTriggerFilter.shouldTrigger(
					info, cfg.advancementPreset, cfg.disabledAdvancementGroups,
					cfg.includedAdvancements, cfg.excludedAdvancements)) {
				count++;
			}
		}
		return count;
	}

	private static void populateFallbackVanillaGroups(
			Map<String, List<AdvancementInfo>> byGroup,
			Map<String, String> groupTitles) {
		addFallback(byGroup, groupTitles, "minecraft:story/root", "Minecraft",
				"minecraft:story/mine_diamond", "Diamonds!", AdvancementKind.TASK);
		addFallback(byGroup, groupTitles, "minecraft:story/root", "Minecraft",
				"minecraft:story/enter_the_nether", "We Need to Go Deeper", AdvancementKind.TASK);
		addFallback(byGroup, groupTitles, "minecraft:story/root", "Minecraft",
				"minecraft:story/enter_the_end", "The End?", AdvancementKind.TASK);
		addFallback(byGroup, groupTitles, "minecraft:nether/root", "Nether",
				"minecraft:nether/find_fortress", "A Terrible Fortress", AdvancementKind.TASK);
		addFallback(byGroup, groupTitles, "minecraft:nether/root", "Nether",
				"minecraft:nether/summon_wither", "Withering Heights", AdvancementKind.TASK);
		addFallback(byGroup, groupTitles, "minecraft:nether/root", "Nether",
				"minecraft:nether/netherite_armor", "Cover Me in Debris", AdvancementKind.CHALLENGE);
		addFallback(byGroup, groupTitles, "minecraft:end/root", "The End",
				"minecraft:end/kill_dragon", "Free the End", AdvancementKind.TASK);
		addFallback(byGroup, groupTitles, "minecraft:end/root", "The End",
				"minecraft:end/elytra", "Sky's the Limit", AdvancementKind.GOAL);
		addFallback(byGroup, groupTitles, "minecraft:adventure/root", "Adventure",
				"minecraft:adventure/hero_of_the_village", "Hero of the Village", AdvancementKind.CHALLENGE);
		addFallback(byGroup, groupTitles, "minecraft:adventure/root", "Adventure",
				"minecraft:adventure/totem_of_undying", "Postmortal", AdvancementKind.GOAL);
	}

	private static void addFallback(
			Map<String, List<AdvancementInfo>> byGroup,
			Map<String, String> groupTitles,
			String groupId,
			String groupTitle,
			String id,
			String title,
			AdvancementKind kind) {
		groupTitles.putIfAbsent(groupId, groupTitle);
		byGroup.computeIfAbsent(groupId, k -> new ArrayList<>())
				.add(new AdvancementInfo(id, groupId, groupTitle, title, kind, true, false));
	}
}
