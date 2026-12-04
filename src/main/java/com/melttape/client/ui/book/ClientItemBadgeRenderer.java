package com.melttape.client.ui.book;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.melttape.MeltTapeClientMod;
import com.melttape.client.ui.book.WidgetHandleRenderer.HandleHit;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.ItemBadgeStyle;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.storage.CustomAssetCatalog;
import com.mojang.serialization.JsonOps;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

/**
 * Client-side held-item serialization, DataComponent-aware {@link ItemStack} reconstruction,
 * extensible badge-style rendering, and icon-only hover tooltips for {@code item_chip} widgets.
 */
public final class ClientItemBadgeRenderer {
	private static final int MAX_STACK_CACHE = 128;

	private static final Map<String, ItemStack> STACK_CACHE = new LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, ItemStack> eldest) {
			return size() > MAX_STACK_CACHE;
		}
	};
	private static int lastRegistryIdentity = 0;

	private ClientItemBadgeRenderer() {
	}

	public static Optional<ItemStack> findHeldItem(Minecraft mc) {
		if (mc == null || mc.player == null) {
			return Optional.empty();
		}
		ItemStack main = mc.player.getMainHandItem();
		if (!main.isEmpty()) {
			return Optional.of(main.copy());
		}
		ItemStack off = mc.player.getOffhandItem();
		if (!off.isEmpty()) {
			return Optional.of(off.copy());
		}
		return Optional.empty();
	}

	public static Map<String, String> serializeItemStack(Minecraft mc, ItemStack stack) {
		Map<String, String> props = new LinkedHashMap<>();
		if (stack == null || stack.isEmpty()) {
			return props;
		}
		String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		String itemName = stack.getHoverName().getString();
		props.put("itemId", itemId);
		props.put("itemName", itemName);
		props.put("itemCount", Integer.toString(Math.max(1, stack.getCount())));

		if (mc != null && mc.level != null) {
			RegistryOps<JsonElement> ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
			ItemStack.CODEC.encodeStart(ops, stack).result().ifPresent(encoded ->
					props.put("itemStackJson", encoded.toString()));

			StringBuilder tipBuilder = new StringBuilder();
			List<Component> lines = stack.getTooltipLines(
					Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
			for (Component line : lines) {
				if (!tipBuilder.isEmpty()) {
					tipBuilder.append('\n');
				}
				tipBuilder.append(line.getString());
			}
			if (!tipBuilder.isEmpty()) {
				props.put("tooltipLines", tipBuilder.toString());
			}
		} else {
			props.put("tooltipLines", itemName);
		}
		return props;
	}

	public static String encodeItemStackJson(Minecraft mc, ItemStack stack) {
		if (mc == null || mc.level == null || stack == null || stack.isEmpty()) {
			return "";
		}
		RegistryOps<JsonElement> ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
		return ItemStack.CODEC.encodeStart(ops, stack).result()
				.map(JsonElement::toString)
				.orElse("");
	}

	public static Optional<ItemStack> decodeItemStackJson(Minecraft mc, String json) {
		if (mc == null || mc.level == null || json == null || json.isBlank()) {
			return Optional.empty();
		}
		try {
			JsonElement el = JsonParser.parseString(json);
			RegistryOps<JsonElement> ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
			return ItemStack.CODEC.parse(ops, el).result();
		} catch (RuntimeException ignored) {
			return Optional.empty();
		}
	}

	public static boolean isIconOnly(CanvasWidget widget) {
		return widget != null
				&& widget.properties != null
				&& "icon_only".equalsIgnoreCase(widget.properties.get("displayMode"));
	}

	public static List<ItemBadgeStyle> allStyles(Path libraryRoot) {
		List<ItemBadgeStyle> styles = new ArrayList<>(ItemBadgeStyle.builtInStyles());
		styles.addAll(CustomAssetCatalog.listCustomBadgeStyles(libraryRoot));
		styles.addAll(MeltTapeClientMod.addonRegistry().itemBadgeStyles());
		return List.copyOf(styles);
	}

	public static Component styleDisplayName(ItemBadgeStyle style) {
		if (style == null) {
			return Component.translatable(ItemBadgeStyle.CLASSIC.translationKey());
		}
		if (!style.translationKey().isEmpty()) {
			return Component.translatable(style.translationKey());
		}
		return Component.literal(style.displayName());
	}

	public static ItemStack resolveStack(CanvasWidget widget) {
		if (widget == null || widget.properties == null) {
			return ItemStack.EMPTY;
		}
		String json = widget.properties.getOrDefault("itemStackJson", "");
		String itemId = widget.properties.getOrDefault("itemId", "");
		String countRaw = widget.properties.getOrDefault("itemCount", "1");

		Minecraft mc = Minecraft.getInstance();
		int registryIdentity = mc != null && mc.level != null ? System.identityHashCode(mc.level.registryAccess()) : 0;
		if (registryIdentity != lastRegistryIdentity) {
			STACK_CACHE.clear();
			lastRegistryIdentity = registryIdentity;
		}

		String cacheKey = json + "|" + itemId + "|" + countRaw;
		ItemStack cached = STACK_CACHE.get(cacheKey);
		if (cached != null) {
			return cached;
		}

		ItemStack resolved = decodeStack(mc, json, itemId, countRaw);
		STACK_CACHE.put(cacheKey, resolved);
		return resolved;
	}

	private static ItemStack decodeStack(Minecraft mc, String json, String itemId, String countRaw) {
		if (!json.isBlank() && mc != null && mc.level != null) {
			try {
				JsonElement parsed = JsonParser.parseString(json);
				RegistryOps<JsonElement> ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
				Optional<ItemStack> decoded = ItemStack.CODEC.parse(ops, parsed).result();
				if (decoded.isPresent() && !decoded.get().isEmpty()) {
					return decoded.get();
				}
			} catch (RuntimeException ignored) {
				// Fall through to registry ID lookup
			}
		}

		if (!itemId.isBlank()) {
			Identifier id = Identifier.tryParse(itemId.trim());
			if (id != null) {
				Optional<Item> itemOpt = BuiltInRegistries.ITEM.getOptional(id);
				if (itemOpt.isPresent() && itemOpt.get() != Items.AIR) {
					int count = parsePositiveCount(countRaw, 1);
					return new ItemStack(itemOpt.get(), Math.min(99, count));
				}
			}
		}
		return ItemStack.EMPTY;
	}

	private static int parsePositiveCount(String raw, int fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		try {
			int parsed = Integer.parseInt(raw.trim());
			return Math.max(1, parsed);
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}

	public static void renderItemChip(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			PaperStyle paper,
			Path libraryRoot,
			SbClipTexturePlayer player,
			boolean editMode,
			boolean allowTooltips,
			int mouseX,
			int mouseY) {
		ItemStack stack = resolveStack(widget);
		boolean iconOnly = isIconOnly(widget);

		if (iconOnly) {
			renderIconOnly(graphics, font, box, stack);
		} else {
			ItemBadgeStyle style = ItemBadgeStyle.resolve(widget.frameId, allStyles(libraryRoot));
			renderStyledBadge(graphics, font, box, widget, stack, style, paper, player);
		}

		if (allowTooltips && !editMode
				&& WidgetHandleRenderer.hitTest(box, widget.rotationDeg, mouseX, mouseY, false) != HandleHit.NONE) {
			renderItemTooltip(graphics, font, widget, stack, mouseX, mouseY);
		}
	}

	private static void renderIconOnly(GuiGraphicsExtractor graphics, Font font, Rect box, ItemStack stack) {
		if (stack.isEmpty()) {
			SlateTheme.drawCenteredText(graphics, font, "[?]",
					box.x() + box.width() / 2, box.y() + Math.max(2, (box.height() - font.lineHeight) / 2),
					SlateTheme.TEXT_MUTED);
			return;
		}
		int scale = Math.max(1, Math.min(3, Math.min(box.width(), box.height()) / 18));
		if (scale == 1) {
			int ix = box.x() + Math.max(0, (box.width() - 16) / 2);
			int iy = box.y() + Math.max(0, (box.height() - 16) / 2);
			graphics.item(stack, ix, iy);
			graphics.itemDecorations(font, stack, ix, iy);
		} else {
			float cx = box.x() + box.width() / 2.0f;
			float cy = box.y() + box.height() / 2.0f;
			graphics.pose().pushMatrix();
			graphics.pose().translate(cx, cy);
			graphics.pose().scale((float) scale, (float) scale);
			graphics.item(stack, -8, -8);
			graphics.itemDecorations(font, stack, -8, -8);
			graphics.pose().popMatrix();
		}
	}

	private static void renderStyledBadge(
			GuiGraphicsExtractor graphics,
			Font font,
			Rect box,
			CanvasWidget widget,
			ItemStack stack,
			ItemBadgeStyle style,
			PaperStyle paper,
			SbClipTexturePlayer player) {
		drawBadgeFrame(graphics, box, style, paper, player);

		int iconX = box.x() + 6;
		int iconY = box.y() + Math.max(2, (box.height() - 16) / 2);

		drawIconSlotWell(graphics, iconX, iconY, box.width(), box.height(), style, paper);

		if (!stack.isEmpty()) {
			graphics.item(stack, iconX, iconY);
			graphics.itemDecorations(font, stack, iconX, iconY);
		} else {
			SlateTheme.drawCenteredText(graphics, font, "?", iconX + 8, iconY + 4, SlateTheme.TEXT_MUTED);
		}

		String fallbackName = widget.properties.getOrDefault("itemName", "?");
		String label = !stack.isEmpty() ? stack.getHoverName().getString() : fallbackName;
		int textX = iconX + 20;
		int rightReserve = ItemBadgeStyle.DEC_TAG.equals(style.decoration()) ? 12 : 6;
		int maxTextW = Math.max(10, box.right() - textX - rightReserve);
		String ell = SlateTheme.ellipsize(font, label, maxTextW);
		int textY = box.y() + Math.max(2, (box.height() - font.lineHeight) / 2);

		if (style.usePaperColors()) {
			SlateTheme.drawPaperText(graphics, font, ell, textX, textY, paper.textPrimary(), paper);
		} else {
			graphics.text(font, ell, textX, textY, style.textColor(), style.textShadow());
		}
	}

	public static void drawIconSlotWell(
			GuiGraphicsExtractor graphics,
			int iconX,
			int iconY,
			int boxW,
			int boxH,
			ItemBadgeStyle style,
			PaperStyle paper) {
		if (!style.iconSlotBg() || boxW < 24 || boxH < 20) {
			return;
		}
		if (ItemBadgeStyle.DEC_INVENTORY_SLOT.equals(style.decoration())) {
			// Authentic recessed Minecraft inventory slot (dark top-left, bright bottom-right, #8B8B8B fill)
			graphics.fill(iconX - 1, iconY - 1, iconX + 17, iconY + 17, 0xFF8B8B8B);
			graphics.fill(iconX - 1, iconY - 1, iconX + 16, iconY, 0xFF373737);
			graphics.fill(iconX - 1, iconY - 1, iconX, iconY + 16, 0xFF373737);
			graphics.fill(iconX, iconY + 16, iconX + 17, iconY + 17, 0xFFFFFFFF);
			graphics.fill(iconX + 16, iconY, iconX + 17, iconY + 17, 0xFFFFFFFF);
			return;
		}
		int wellBg = style.usePaperColors()
				? SlateTheme.withAlpha(paper.borderColor(), paper.isLight() ? 0x26 : 0x38)
				: (ItemBadgeStyle.isDarkColor(style.bgColor()) ? 0x66000000 : 0x33000000);
		int wellBorder = style.usePaperColors() ? paper.borderColor() : style.borderColor();
		graphics.fill(iconX - 1, iconY - 1, iconX + 17, iconY + 17, wellBg);
		graphics.outline(iconX - 1, iconY - 1, 18, 18, SlateTheme.withAlpha(wellBorder, 0x99));
	}

	public static void drawBadgeFrame(
			GuiGraphicsExtractor graphics,
			Rect box,
			ItemBadgeStyle style,
			PaperStyle paper,
			SbClipTexturePlayer player) {
		if (style.customTexturePath() != null && player != null) {
			Identifier tex = player.customAssetTextureId(style.customTexturePath());
			if (tex != null) {
				graphics.blit(RenderPipelines.GUI_TEXTURED, tex,
						box.x(), box.y(), 0.0f, 0.0f, box.width(), box.height(), box.width(), box.height());
				return;
			}
		}

		int bg = style.usePaperColors() ? paper.cardBg() : style.bgColor();
		int border = style.usePaperColors() ? paper.borderColor() : style.borderColor();
		int accent = style.accentColor();

		switch (style.decoration()) {
			case ItemBadgeStyle.DEC_INVENTORY_SLOT -> {
				// Authentic raised Minecraft stone UI panel with dark outer frame & bright top-left bevel
				graphics.fill(box.x(), box.y(), box.right(), box.bottom(), bg);
				graphics.outline(box.x(), box.y(), box.width(), box.height(), 0xFF2B2B2B);
				if (box.width() > 4 && box.height() > 4) {
					graphics.fill(box.x() + 1, box.y() + 1, box.right() - 2, box.y() + 2, accent);
					graphics.fill(box.x() + 1, box.y() + 1, box.x() + 2, box.bottom() - 2, accent);
					graphics.fill(box.x() + 2, box.bottom() - 2, box.right() - 1, box.bottom() - 1, border);
					graphics.fill(box.right() - 2, box.y() + 2, box.right() - 1, box.bottom() - 1, border);
				}
			}
			case ItemBadgeStyle.DEC_DOUBLE_BORDER -> {
				SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), bg, border);
				if (box.width() > 6 && box.height() > 6) {
					// Subtle top sheen
					graphics.fill(box.x() + 2, box.y() + 2, box.right() - 2, box.y() + 3, 0x1EFFFFFF);
					graphics.outline(box.x() + 2, box.y() + 2, box.width() - 4, box.height() - 4,
							SlateTheme.withAlpha(accent, 0xCC));
					// 4 crisp corner studs
					graphics.fill(box.x() + 1, box.y() + 1, box.x() + 3, box.y() + 3, accent);
					graphics.fill(box.right() - 3, box.y() + 1, box.right() - 1, box.y() + 3, accent);
					graphics.fill(box.x() + 1, box.bottom() - 3, box.x() + 3, box.bottom() - 1, accent);
					graphics.fill(box.right() - 3, box.bottom() - 3, box.right() - 1, box.bottom() - 1, accent);
				}
			}
			case ItemBadgeStyle.DEC_TAG -> {
				SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), bg, border);
				if (box.width() > 18 && box.height() > 10) {
					for (int sx = box.x() + 4; sx < box.right() - 12; sx += 4) {
						graphics.fill(sx, box.y() + 2, sx + 2, box.y() + 3, SlateTheme.withAlpha(accent, 0x99));
						graphics.fill(sx, box.bottom() - 3, sx + 2, box.bottom() - 2, SlateTheme.withAlpha(accent, 0x99));
					}
					// Subtle divider between icon & museum label
					graphics.fill(box.x() + 24, box.y() + 4, box.x() + 25, box.bottom() - 4, SlateTheme.withAlpha(border, 0x88));
					// Punched eyelet ring on the right
					int holeX = box.right() - 8;
					int holeY = box.y() + box.height() / 2 - 2;
					graphics.fill(holeX + 1, holeY + 1, holeX + 3, holeY + 3, SlateTheme.withAlpha(border, 0xAA));
					graphics.outline(holeX, holeY, 4, 4, accent);
				}
			}
			case ItemBadgeStyle.DEC_MINIMAL -> {
				int wash = style.usePaperColors()
						? SlateTheme.withAlpha(paper.edge1(), paper.isLight() ? 0x55 : 0x44)
						: SlateTheme.withAlpha(bg, 0x44);
				graphics.fill(box.x(), box.y(), box.right(), box.bottom(), wash);
				graphics.fill(box.x() + 2, box.bottom() - 1, box.right() - 2, box.bottom(),
						SlateTheme.withAlpha(border, 0xCC));
				graphics.fill(box.x(), box.y() + 3, box.x() + 2, box.bottom() - 3, accent);
			}
			case ItemBadgeStyle.DEC_NONE -> SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), bg, border);
			default -> {
				// DEC_STRIPE: Warm collector card with subtle inner bevel & refined accent stripe
				int cardBg = style.usePaperColors()
						? (paper.isLight() ? 0xFFFBF7EE : paper.cardBg())
						: bg;
				SlateTheme.drawCard(graphics, box.x(), box.y(), box.width(), box.height(), cardBg, border);
				if (box.width() > 8 && box.height() > 6) {
					graphics.fill(box.x() + 1, box.y() + 1, box.x() + 3, box.bottom() - 1, accent);
					graphics.outline(box.x() + 3, box.y() + 1, box.width() - 4, box.height() - 2,
							SlateTheme.withAlpha(border, 0x44));
					// Tiny decorative corner dots on the right edge
					graphics.fill(box.right() - 4, box.y() + 3, box.right() - 3, box.y() + 4, SlateTheme.withAlpha(accent, 0xAA));
					graphics.fill(box.right() - 4, box.bottom() - 4, box.right() - 3, box.bottom() - 3, SlateTheme.withAlpha(accent, 0xAA));
				}
			}
		}
	}

	private static void renderItemTooltip(
			GuiGraphicsExtractor graphics,
			Font font,
			CanvasWidget widget,
			ItemStack stack,
			int mouseX,
			int mouseY) {
		Minecraft mc = Minecraft.getInstance();
		List<Component> tip = new ArrayList<>();
		boolean hasLiveStack = !stack.isEmpty() && mc != null && mc.level != null;

		if (hasLiveStack) {
			tip.addAll(stack.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL));
		} else {
			String fallbackName = widget.properties.getOrDefault("itemName", "");
			String rawLines = widget.properties.getOrDefault("tooltipLines", fallbackName);
			for (String line : rawLines.split("\n")) {
				if (!line.isBlank()) {
					tip.add(Component.literal(line));
				}
			}
			if (tip.isEmpty() && !fallbackName.isBlank()) {
				tip.add(Component.literal(fallbackName));
			}
		}

		String customDesc = widget.properties.getOrDefault("description", "").trim();
		if (!customDesc.isEmpty()) {
			if (!tip.isEmpty()) {
				tip.add(Component.empty());
			}
			for (String line : customDesc.split("\n")) {
				if (!line.isBlank()) {
					tip.add(Component.literal(line).withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
				}
			}
		}

		if (tip.isEmpty()) {
			return;
		}
		if (hasLiveStack) {
			graphics.setTooltipForNextFrame(font, tip, stack.getTooltipImage(), mouseX, mouseY);
		} else {
			graphics.setComponentTooltipForNextFrame(font, tip, mouseX, mouseY);
		}
	}
}
