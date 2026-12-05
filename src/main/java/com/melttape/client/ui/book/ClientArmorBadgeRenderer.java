package com.melttape.client.ui.book;

import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.PaperStyle;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
//? if >=1.21.11 {
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.item.ItemDisplayContext;
//? } else {
/*import net.minecraft.client.gui.screens.inventory.InventoryScreen;*/
//? }

/**
 * Captures the player's worn armor, trims, and held items at capture time and renders
 * an unobtrusive corner micro-badge on the scrapbook page that reveals a live rotating
 * 3D character figure wearing that moment's exact loadout on hover or click.
 */
public final class ClientArmorBadgeRenderer {
	private static final int MAX_CACHED_ITEMS = 256;
	private static final Map<String, ItemStack> DECODED_ITEM_CACHE = new LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, ItemStack> eldest) {
			return size() > MAX_CACHED_ITEMS;
		}
	};

	private boolean pinned = false;
	private Rect badgeRect = new Rect(0, 0, 0, 0);

	public Rect badgeRect() {
		return this.badgeRect;
	}

	public boolean isPinned() {
		return this.pinned;
	}

	public void togglePinned() {
		this.pinned = !this.pinned;
	}

	public void unpin() {
		this.pinned = false;
	}

	public static Map<String, String> capturePlayerArmorSnapshot(Minecraft client) {
		Map<String, String> snap = new LinkedHashMap<>();
		if (client == null || client.player == null) {
			return snap;
		}
		putSlot(client, snap, "head", client.player.getItemBySlot(EquipmentSlot.HEAD));
		putSlot(client, snap, "chest", client.player.getItemBySlot(EquipmentSlot.CHEST));
		putSlot(client, snap, "legs", client.player.getItemBySlot(EquipmentSlot.LEGS));
		putSlot(client, snap, "feet", client.player.getItemBySlot(EquipmentSlot.FEET));
		putSlot(client, snap, "mainhand", client.player.getMainHandItem());
		putSlot(client, snap, "offhand", client.player.getOffhandItem());
		return snap;
	}

	private static void putSlot(Minecraft client, Map<String, String> map, String key, ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return;
		}
		String json = ClientItemBadgeRenderer.encodeItemStackJson(client, stack);
		if (json != null && !json.isBlank()) {
			map.put(key, json);
		}
	}

	/**
	 * Renders the subtle micro-badge in the bottom-left corner of {@code leftPage} and, when
	 * hovered or pinned, renders the floating 3D figure wearing the moment's armor snapshot.
	 */
	public void renderCornerBadgeAndPopover(
			GuiDraw graphics,
			Font font,
			Rect leftPage,
			ScrapbookEntryMetadata entry,
			PaperStyle paper,
			boolean hasPrevSpread,
			boolean allowPopover,
			int mouseX,
			int mouseY) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null) {
			this.badgeRect = new Rect(0, 0, 0, 0);
			return;
		}

		String name = (entry != null && entry.playerName != null && !entry.playerName.isBlank())
				? entry.playerName
				: mc.player.getName().getString();
		Map<String, String> snapshot = (entry != null && entry.armorSnapshot != null && !entry.armorSnapshot.isEmpty())
				? entry.armorSnapshot
				: Map.of();

		String label = SlateTheme.ellipsize(font, name, 54);
		int bw = 16 + font.width(label) + 4;
		int bh = 13;
		int bx = leftPage.x() + (hasPrevSpread ? 22 : 6);
		int by = leftPage.bottom() - bh - 5;
		this.badgeRect = new Rect(bx, by, bw, bh);

		boolean hover = this.badgeRect.contains(mouseX, mouseY);
		int accent = paper.isLight() ? 0xFF0284C7 : SlateTheme.ACCENT_CYAN;
		int border = (hover || this.pinned) ? accent : SlateTheme.withAlpha(paper.borderColor(), 0xAA);
		int bg = (hover || this.pinned) ? SlateTheme.withAlpha(accent, 0x1E) : SlateTheme.withAlpha(paper.cardBg(), 0xCC);
		SlateTheme.drawCard(graphics, bx, by, bw, bh, bg, border);

		// Tiny shield/armor icon
		graphics.fill(bx + 3, by + 3, bx + 11, by + 9, accent);
		graphics.fill(bx + 4, by + 9, bx + 10, by + 10, accent);
		graphics.fill(bx + 5, by + 4, bx + 9, by + 8, paper.cardBg());

		SlateTheme.drawPaperText(graphics, font, label, bx + 14, by + 3,
				(hover || this.pinned) ? accent : paper.textMuted(), paper);

		if (allowPopover && (hover || this.pinned)) {
			render3dPopover(graphics, font, mc, bx, by - 118, name, snapshot);
		}
	}

	private static void render3dPopover(
			GuiDraw graphics,
			Font font,
			Minecraft mc,
			int px,
			int py,
			String playerName,
			Map<String, String> snapshot) {
		int pw = 88;
		int ph = 114;
		int clampedY = Math.max(8, py);
		graphics.fill(px + 3, clampedY + 3, px + pw + 3, clampedY + ph + 3, SlateTheme.DROPDOWN_SHADOW);
		SlateTheme.drawCard(graphics, px, clampedY, pw, ph, SlateTheme.PANEL_BG, SlateTheme.ACCENT_CYAN);

		SlateTheme.drawCenteredText(graphics, font,
				SlateTheme.ellipsize(font, Component.translatable("melt_tape.armor_badge.title").getString(), pw - 8),
				px + pw / 2, clampedY + 5, SlateTheme.TEXT_MUTED);

		AbstractClientPlayer player = mc.player;
		if (player != null) {
			float angleDeg = (float) ((System.currentTimeMillis() / 22.0) % 360.0);
			Quaternionf rotation = new Quaternionf()
					.rotateZ((float) Math.PI)
					.rotateX((float) Math.toRadians(-6.0))
					.rotateY((float) Math.toRadians(angleDeg));
			//? if >=1.21.11 {
			AvatarRenderState avatar = extractNeutralPlayerState(mc, player);
			if (avatar != null) {
				applySnapshotOrLiveEquipment(mc, avatar, snapshot);
				float halfHeight = avatar.boundingBoxHeight / 2.0f + 0.0625f;
				Vector3f translation = new Vector3f(0.0f, halfHeight, 0.0f);
				//? if >=26.1 {
				graphics.raw().entity(avatar, 28.0f, translation, rotation, null,
						px + 6, clampedY + 16, px + pw - 6, clampedY + ph - 16);
				//? } else {
				/*graphics.raw().submitEntityRenderState(avatar, 28.0f, translation, rotation, null,
						px + 6, clampedY + 16, px + pw - 6, clampedY + ph - 16);*/
				//? }
			}
			//? } else {
			/*float centerX = px + pw / 2.0f;
			float centerY = clampedY + ph / 2.0f;
			Vector3f translation = new Vector3f(0.0f, player.getBbHeight() / 2.0f + 0.0625f, 0.0f);
			float savedBodyRot = player.yBodyRot;
			float savedBodyRotO = player.yBodyRotO;
			float savedYRot = player.getYRot();
			float savedYRotO = player.yRotO;
			float savedXRot = player.getXRot();
			float savedXRotO = player.xRotO;
			float savedHeadRot = player.yHeadRot;
			float savedHeadRotO = player.yHeadRotO;
			boolean applySnap = snapshot != null && !snapshot.isEmpty();
			ItemStack savedHead = applySnap ? player.getItemBySlot(EquipmentSlot.HEAD) : ItemStack.EMPTY;
			ItemStack savedChest = applySnap ? player.getItemBySlot(EquipmentSlot.CHEST) : ItemStack.EMPTY;
			ItemStack savedLegs = applySnap ? player.getItemBySlot(EquipmentSlot.LEGS) : ItemStack.EMPTY;
			ItemStack savedFeet = applySnap ? player.getItemBySlot(EquipmentSlot.FEET) : ItemStack.EMPTY;
			ItemStack savedMain = applySnap ? player.getItemBySlot(EquipmentSlot.MAINHAND) : ItemStack.EMPTY;
			ItemStack savedOff = applySnap ? player.getItemBySlot(EquipmentSlot.OFFHAND) : ItemStack.EMPTY;
			graphics.enableScissor(px + 4, clampedY + 15, px + pw - 4, clampedY + ph - 15);
			try {
				player.yBodyRot = 180.0f;
				player.yBodyRotO = 180.0f;
				player.setYRot(180.0f);
				player.yRotO = 180.0f;
				player.setXRot(0.0f);
				player.xRotO = 0.0f;
				player.yHeadRot = 180.0f;
				player.yHeadRotO = 180.0f;
				if (applySnap) {
					player.setItemSlot(EquipmentSlot.HEAD, deserializeOrEmpty(mc, snapshot.get("head")));
					player.setItemSlot(EquipmentSlot.CHEST, deserializeOrEmpty(mc, snapshot.get("chest")));
					player.setItemSlot(EquipmentSlot.LEGS, deserializeOrEmpty(mc, snapshot.get("legs")));
					player.setItemSlot(EquipmentSlot.FEET, deserializeOrEmpty(mc, snapshot.get("feet")));
					player.setItemSlot(EquipmentSlot.MAINHAND, deserializeOrEmpty(mc, snapshot.get("mainhand")));
					player.setItemSlot(EquipmentSlot.OFFHAND, deserializeOrEmpty(mc, snapshot.get("offhand")));
				}
				InventoryScreen.renderEntityInInventory(
						graphics.raw(), centerX, centerY, 28.0f, translation, rotation, null, player);
			} finally {
				graphics.disableScissor();
				player.yBodyRot = savedBodyRot;
				player.yBodyRotO = savedBodyRotO;
				player.setYRot(savedYRot);
				player.yRotO = savedYRotO;
				player.setXRot(savedXRot);
				player.xRotO = savedXRotO;
				player.yHeadRot = savedHeadRot;
				player.yHeadRotO = savedHeadRotO;
				if (applySnap) {
					player.setItemSlot(EquipmentSlot.HEAD, savedHead);
					player.setItemSlot(EquipmentSlot.CHEST, savedChest);
					player.setItemSlot(EquipmentSlot.LEGS, savedLegs);
					player.setItemSlot(EquipmentSlot.FEET, savedFeet);
					player.setItemSlot(EquipmentSlot.MAINHAND, savedMain);
					player.setItemSlot(EquipmentSlot.OFFHAND, savedOff);
				}
			}*/
			//? }
		}

		SlateTheme.drawCenteredText(graphics, font,
				SlateTheme.ellipsize(font, playerName, pw - 8),
				px + pw / 2, clampedY + ph - 12, SlateTheme.TEXT_PRIMARY);
	}

	private static ItemStack deserializeOrEmpty(Minecraft mc, String json) {
		if (json == null || json.isBlank()) {
			return ItemStack.EMPTY;
		}
		ItemStack cached = DECODED_ITEM_CACHE.get(json);
		if (cached != null) {
			return cached;
		}
		ItemStack decoded = ClientItemBadgeRenderer.decodeItemStackJson(mc, json).orElse(ItemStack.EMPTY);
		if (!decoded.isEmpty()) {
			DECODED_ITEM_CACHE.put(json, decoded);
		}
		return decoded;
	}

	//? if >=1.21.11 {
	private static void applySnapshotOrLiveEquipment(
			Minecraft mc,
			AvatarRenderState avatar,
			Map<String, String> snapshot) {
		if (snapshot == null || snapshot.isEmpty()) {
			return;
		}
		avatar.headEquipment = ItemStack.EMPTY;
		avatar.headItem.clear();
		avatar.heldOnHead.clear();
		avatar.chestEquipment = ItemStack.EMPTY;
		avatar.legsEquipment = ItemStack.EMPTY;
		avatar.feetEquipment = ItemStack.EMPTY;
		avatar.rightHandItemStack = ItemStack.EMPTY;
		avatar.rightHandItemState.clear();
		avatar.leftHandItemStack = ItemStack.EMPTY;
		avatar.leftHandItemState.clear();

		ItemStack head = deserializeOrEmpty(mc, snapshot.get("head"));
		if (!head.isEmpty() && HumanoidArmorLayer.shouldRender(head, EquipmentSlot.HEAD)) {
			avatar.headEquipment = head;
		}
		avatar.chestEquipment = deserializeOrEmpty(mc, snapshot.get("chest"));
		avatar.legsEquipment = deserializeOrEmpty(mc, snapshot.get("legs"));
		avatar.feetEquipment = deserializeOrEmpty(mc, snapshot.get("feet"));

		ItemStack main = deserializeOrEmpty(mc, snapshot.get("mainhand"));
		if (!main.isEmpty()) {
			avatar.rightHandItemStack = main;
			mc.getItemModelResolver().updateForTopItem(
					avatar.rightHandItemState, main, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, mc.level, null, 0);
		}
		ItemStack off = deserializeOrEmpty(mc, snapshot.get("offhand"));
		if (!off.isEmpty()) {
			avatar.leftHandItemStack = off;
			mc.getItemModelResolver().updateForTopItem(
					avatar.leftHandItemState, off, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, mc.level, null, 0);
		}
	}

	private static AvatarRenderState extractNeutralPlayerState(Minecraft minecraft, AbstractClientPlayer player) {
		EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
		EntityRenderer<? super AbstractClientPlayer, ?> renderer = dispatcher.getRenderer(player);
		EntityRenderState state = renderer.createRenderState(player, 1.0f);
		state.shadowPieces.clear();
		state.outlineColor = 0;
		if (!(state instanceof AvatarRenderState avatar)) {
			return null;
		}
		avatar.bodyRot = 180.0f;
		avatar.yRot = 0.0f;
		avatar.xRot = 0.0f;
		avatar.isCrouching = false;
		avatar.isFallFlying = false;
		avatar.isVisuallySwimming = false;
		avatar.isPassenger = false;
		avatar.isUsingItem = false;
		avatar.swimAmount = 0.0f;
		avatar.walkAnimationPos = 0.0f;
		avatar.walkAnimationSpeed = 0.0f;
		avatar.capeFlap = 0.0f;
		avatar.capeLean = 0.0f;
		avatar.capeLean2 = 0.0f;
		avatar.boundingBoxWidth /= avatar.scale;
		avatar.boundingBoxHeight /= avatar.scale;
		avatar.scale = 1.0f;
		return avatar;
	}
	//? }
}
