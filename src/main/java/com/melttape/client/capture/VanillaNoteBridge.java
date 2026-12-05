package com.melttape.client.capture;

import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.PipNoteData;
import com.melttape.core.storage.DeskNotesPile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundEditBookPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
//? if >=26.1 {
import net.minecraft.world.level.block.entity.SignTextSlot;
//? }
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Bridges vanilla Minecraft Books ({@code WRITTEN_BOOK} / {@code WRITABLE_BOOK}) and Signs
 * ({@link SignBlockEntity}) into Melt Tape's {@link PipNoteData}, {@link DeskNotesPile},
 * sign dwell-look HUD prompt, and 100% client-side hand export.
 */
public final class VanillaNoteBridge {
	private static final long SIGN_DWELL_THRESHOLD_MS = 1_100L;

	private static BlockPos dwellSignPos = null;
	private static long dwellStartedMs = 0L;
	private static PipNoteData dwellReadySign = null;

	private VanillaNoteBridge() {
	}

	public static Optional<PipNoteData> extractHeldBook(Minecraft client) {
		if (client == null || client.player == null) {
			return Optional.empty();
		}
		Optional<PipNoteData> main = extractFromBookStack(client.player.getMainHandItem());
		if (main.isPresent()) {
			return main;
		}
		return extractFromBookStack(client.player.getOffhandItem());
	}

	public static Optional<PipNoteData> extractFromBookStack(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return Optional.empty();
		}
		WrittenBookContent written = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
		if (written != null) {
			String title = written.title().raw();
			if (title == null || title.isBlank()) {
				title = stack.getHoverName().getString();
			}
			List<String> pages = new ArrayList<>();
			for (Component page : written.getPages(false)) {
				pages.add(page != null ? page.getString() : "");
			}
			return Optional.of(PipNoteData.forBook(title, written.author(), pages, false));
		}
		WritableBookContent writable = stack.get(DataComponents.WRITABLE_BOOK_CONTENT);
		if (writable != null) {
			String title = stack.getHoverName().getString();
			List<String> pages = writable.getPages(false).toList();
			return Optional.of(PipNoteData.forBook(title, "", pages, false));
		}
		return Optional.empty();
	}

	public static Optional<PipNoteData> extractTargetedSign(Minecraft client) {
		if (client == null || client.level == null || client.player == null) {
			return Optional.empty();
		}
		if (!(client.hitResult instanceof BlockHitResult blockHit)) {
			return Optional.empty();
		}
		if (!(client.level.getBlockEntity(blockHit.getBlockPos()) instanceof SignBlockEntity sign)) {
			return Optional.empty();
		}
		return extractFromSignBlockEntity(sign, client.player);
	}

	public static Optional<PipNoteData> extractFromSignBlockEntity(SignBlockEntity sign, Player player) {
		if (sign == null) {
			return Optional.empty();
		}
		//? if >=26.1 {
		List<String> front = readSignText(sign.getText(SignTextSlot.FRONT));
		List<String> back = readSignText(sign.getText(SignTextSlot.BACK));
		//? } else {
		/*List<String> front = readSignText(sign.getText(true));
		List<String> back = readSignText(sign.getText(false));*/
		//? }
		if (isAllBlank(front) && isAllBlank(back)) {
			return Optional.empty();
		}
		WoodType wood = SignBlock.getWoodType(sign.getBlockState().getBlock());
		String woodName = wood != null ? wood.name() : "oak";
		//? if >=26.1 {
		boolean facingFront = player == null || sign.getSlotPlayerIsFacing(player) == SignTextSlot.FRONT;
		//? } else {
		/*boolean facingFront = player == null || sign.isFacingFrontText(player);*/
		//? }
		String activeSide = facingFront ? PipNoteData.SIDE_FRONT : PipNoteData.SIDE_BACK;
		if (PipNoteData.SIDE_BACK.equals(activeSide) && isAllBlank(back) && !isAllBlank(front)) {
			activeSide = PipNoteData.SIDE_FRONT;
		}
		BlockPos pos = sign.getBlockPos();
		String coords = pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
		return Optional.of(PipNoteData.forSign("", woodName, front, back, activeSide, coords, false));
	}

	public static void captureFromBookView(BookViewScreen.BookAccess access, Minecraft client) {
		if (client == null) {
			return;
		}
		PipNoteData data = extractHeldBook(client).orElseGet(() -> {
			List<String> pages = new ArrayList<>();
			if (access != null) {
				int count = access.getPageCount();
				for (int i = 0; i < count; i++) {
					var page = access.getPage(i);
					pages.add(page != null ? page.getString() : "");
				}
			}
			return PipNoteData.forBook("Book", "", pages, false);
		});
		saveToDeskPile(client, data);
	}

	public static void captureFromBookEdit(List<String> livePages, ItemStack bookStack, Minecraft client) {
		if (client == null) {
			return;
		}
		String title = (bookStack != null && !bookStack.isEmpty()) ? bookStack.getHoverName().getString() : "Book & Quill";
		List<String> pages = livePages != null && !livePages.isEmpty() ? new ArrayList<>(livePages) : List.of("");
		saveToDeskPile(client, PipNoteData.forBook(title, "", pages, false));
	}

	public static void captureFromSignEdit(
			SignBlockEntity sign,
			String[] liveMessages,
			boolean isFront,
			WoodType woodType,
			Minecraft client) {
		if (client == null) {
			return;
		}
		List<String> liveLines = new ArrayList<>(4);
		for (int i = 0; i < 4; i++) {
			liveLines.add((liveMessages != null && i < liveMessages.length && liveMessages[i] != null)
					? liveMessages[i] : "");
		}
		//? if >=26.1 {
		List<String> front = isFront
				? liveLines
				: (sign != null ? readSignText(sign.getText(SignTextSlot.FRONT)) : List.of("", "", "", ""));
		List<String> back = !isFront
				? liveLines
				: (sign != null ? readSignText(sign.getText(SignTextSlot.BACK)) : List.of("", "", "", ""));
		//? } else {
		/*List<String> front = isFront
				? liveLines
				: (sign != null ? readSignText(sign.getText(true)) : List.of("", "", "", ""));
		List<String> back = !isFront
				? liveLines
				: (sign != null ? readSignText(sign.getText(false)) : List.of("", "", "", ""));*/
		//? }
		String woodName = woodType != null ? woodType.name() : "oak";
		String side = isFront ? PipNoteData.SIDE_FRONT : PipNoteData.SIDE_BACK;
		String coords = sign != null
				? sign.getBlockPos().getX() + ", " + sign.getBlockPos().getY() + ", " + sign.getBlockPos().getZ()
				: "";
		saveToDeskPile(client, PipNoteData.forSign("", woodName, front, back, side, coords, false));
	}

	public static void saveToDeskPile(Minecraft client, PipNoteData data) {
		ClientCaptureController capture = ClientCaptureController.instance();
		if (capture == null || data == null) {
			return;
		}
		DeskNotesPile pile = capture.deskNotesPile();
		String worldName = client != null && client.getSingleplayerServer() != null
				? client.getSingleplayerServer().getWorldData().getLevelName()
				: (client != null && client.getCurrentServer() != null ? client.getCurrentServer().name : "");
		pile.addNote(data, worldName, System.currentTimeMillis());
		JournalSounds.playPageTurn();
		if (client != null && client.player != null) {
			McCompat.sendOverlayMessage(client.player, Component.translatable(
					"melt_tape.toast.saved_to_desk_pile", data.displayTitle()));
		}
	}

	/**
	 * Exports a {@link PipNoteData} book back into the player's hand.
	 * Defaults to an unsigned editable {@code WRITABLE_BOOK} in both Survival and Creative;
	 * only signs into {@code WRITTEN_BOOK} when {@code signAndLock == true}.
	 */
	public static boolean exportBookToHand(Minecraft client, PipNoteData data, boolean signAndLock) {
		if (client == null || client.player == null || client.getConnection() == null || data == null) {
			return false;
		}
		List<String> pages = new ArrayList<>();
		for (String p : data.pages()) {
			String safe = p == null ? "" : p;
			if (safe.length() > WritableBookContent.PAGE_EDIT_LENGTH) {
				safe = safe.substring(0, WritableBookContent.PAGE_EDIT_LENGTH);
			}
			pages.add(safe);
		}
		if (pages.isEmpty()) {
			pages.add("");
		}
		String safeTitle = data.displayTitle();
		if (safeTitle.length() > WrittenBookContent.TITLE_MAX_LENGTH) {
			safeTitle = safeTitle.substring(0, WrittenBookContent.TITLE_MAX_LENGTH);
		}
		if (safeTitle.isBlank()) {
			safeTitle = "Melt Tape Note";
		}

		Player player = client.player;
		boolean creative = player.hasInfiniteMaterials();

		if (!creative) {
			int slot = resolveWritableBookSlot(player);
			if (slot < 0) {
				McCompat.sendOverlayMessage(player, Component.translatable("melt_tape.toast.hold_writable_book"));
				return false;
			}
			Optional<String> titleOpt = signAndLock ? Optional.of(safeTitle) : Optional.empty();
			client.getConnection().send(new ServerboundEditBookPacket(slot, pages, titleOpt));
			JournalSounds.playPlaceWidget();
			McCompat.sendOverlayMessage(player, Component.translatable(signAndLock
					? "melt_tape.toast.exported_signed_book"
					: "melt_tape.toast.exported_writable_book", safeTitle));
			return true;
		}

		// Creative mode: place unsigned WRITABLE_BOOK (default) or signed WRITTEN_BOOK in hotbar
		ItemStack result;
		if (signAndLock) {
			result = new ItemStack(Items.WRITTEN_BOOK);
			List<Filterable<Component>> compPages = pages.stream()
					.map(s -> Filterable.<Component>passThrough(Component.literal(s)))
					.toList();
			String author = McCompat.playerProfileName(player);
			result.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
					Filterable.passThrough(safeTitle), author, 0, compPages, true));
		} else {
			result = new ItemStack(Items.WRITABLE_BOOK);
			List<Filterable<String>> strPages = pages.stream()
					.map(Filterable::passThrough)
					.toList();
			result.set(DataComponents.WRITABLE_BOOK_CONTENT, new WritableBookContent(strPages));
			if (!data.title().isBlank()) {
				result.set(DataComponents.CUSTOM_NAME, Component.literal(safeTitle));
			}
		}

		Inventory inv = player.getInventory();
		int hotbarSlot = McCompat.selectedHotbarSlot(inv);
		ItemStack current = inv.getItem(hotbarSlot);
		if (!current.isEmpty() && !current.is(Items.WRITABLE_BOOK)) {
			for (int i = 0; i < 9; i++) {
				if (inv.getItem(i).isEmpty()) {
					hotbarSlot = i;
					break;
				}
			}
		}
		inv.setItem(hotbarSlot, result);
		client.getConnection().send(new ServerboundSetCreativeModeSlotPacket(36 + hotbarSlot, result));
		JournalSounds.playPlaceWidget();
		McCompat.sendOverlayMessage(player, Component.translatable(signAndLock
				? "melt_tape.toast.exported_signed_book"
				: "melt_tape.toast.exported_writable_book", safeTitle));
		return true;
	}

	public static void tickSignDwell(Minecraft client, boolean enabled) {
		if (!enabled || client == null || client.level == null || client.player == null || McCompat.currentScreen(client) != null) {
			resetSignDwell();
			return;
		}
		if (!(client.hitResult instanceof BlockHitResult blockHit)) {
			resetSignDwell();
			return;
		}
		BlockPos pos = blockHit.getBlockPos();
		if (!(client.level.getBlockEntity(pos) instanceof SignBlockEntity sign)) {
			resetSignDwell();
			return;
		}
		Optional<PipNoteData> extracted = extractFromSignBlockEntity(sign, client.player);
		if (extracted.isEmpty()) {
			resetSignDwell();
			return;
		}
		long now = System.currentTimeMillis();
		if (!pos.equals(dwellSignPos)) {
			dwellSignPos = pos.immutable();
			dwellStartedMs = now;
			dwellReadySign = null;
		} else if (now - dwellStartedMs >= SIGN_DWELL_THRESHOLD_MS) {
			dwellReadySign = extracted.get();
		}
	}

	public static void captureDwellOrTargetedSign(Minecraft client) {
		PipNoteData target = dwellReadySign != null
				? dwellReadySign
				: extractTargetedSign(client).orElse(null);
		if (target == null) {
			return;
		}
		saveToDeskPile(client, target);
		resetSignDwell();
	}

	public static void renderSignDwellHud(GuiDraw graphics, KeyMapping captureSignKey) {
		PipNoteData ready = dwellReadySign;
		Minecraft mc = Minecraft.getInstance();
		if (ready == null || mc == null || mc.font == null || McCompat.currentScreen(mc) != null) {
			return;
		}
		Font font = mc.font;
		String keyName = captureSignKey != null ? captureSignKey.getTranslatedKeyMessage().getString() : "K";
		String label = Component.translatable("melt_tape.hud.sign_dwell_prompt", keyName).getString();
		int textW = font.width(label);
		int pillW = textW + 14;
		int pillH = 16;
		int x = (graphics.guiWidth() - pillW) / 2;
		int y = (graphics.guiHeight() / 2) + 18;
		SlateTheme.drawCard(graphics, x, y, pillW, pillH, 0xCC0F172A, SlateTheme.ACCENT_CYAN);
		graphics.text(font, label, x + 7, y + 4, 0xFFF8FAFC, true);
	}

	public static void resetSignDwell() {
		dwellSignPos = null;
		dwellStartedMs = 0L;
		dwellReadySign = null;
	}

	private static int resolveWritableBookSlot(Player player) {
		if (player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.WRITABLE_BOOK)) {
			return McCompat.selectedHotbarSlot(player.getInventory());
		}
		if (player.getItemInHand(InteractionHand.OFF_HAND).is(Items.WRITABLE_BOOK)) {
			return Inventory.SLOT_OFFHAND;
		}
		return -1;
	}

	private static List<String> readSignText(SignText signText) {
		List<String> lines = new ArrayList<>(4);
		if (signText != null) {
			//? if >=26.1 {
			List<Component> msgs = signText.getMessages(false);
			for (int i = 0; i < 4; i++) {
				lines.add(i < msgs.size() && msgs.get(i) != null ? msgs.get(i).getString() : "");
			}
			//? } else {
			/*Component[] msgs = signText.getMessages(false);
			for (int i = 0; i < 4; i++) {
				lines.add(i < msgs.length && msgs[i] != null ? msgs[i].getString() : "");
			}*/
			//? }
		} else {
			lines.addAll(List.of("", "", "", ""));
		}
		return lines;
	}

	private static boolean isAllBlank(List<String> lines) {
		for (String l : lines) {
			if (l != null && !l.isBlank()) {
				return false;
			}
		}
		return true;
	}
}
