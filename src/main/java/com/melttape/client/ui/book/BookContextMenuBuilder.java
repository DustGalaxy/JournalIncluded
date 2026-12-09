package com.melttape.client.ui.book;

import com.melttape.MeltTapeClientMod;
import com.melttape.api.WidgetContextActionContributor;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.capture.GhostOverlayHud;
import com.melttape.client.capture.SpreadPngExporter;
import com.melttape.client.capture.VanillaNoteBridge;
import com.melttape.client.compat.McCompat;
import com.melttape.client.ui.context.ContextMenuOverlay;
import com.melttape.client.ui.context.ContextMenuOverlay.MenuIcon;
import com.melttape.client.ui.context.ContextMenuOverlay.MenuItem;
import com.melttape.client.ui.media.JournalSounds;
import com.melttape.client.ui.media.SbClipTexturePlayer;
import com.melttape.client.ui.slate.ConfirmDialogOverlay;
import com.melttape.client.ui.slate.InlineTextEditor;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.capture.ChatQuoteBuffer;
import com.melttape.core.capture.ChatQuoteBuffer.ChatLine;
import com.melttape.core.media.TimelapseBuilder;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.BeforeAfterSlider;
import com.melttape.core.scrapbook.BookLayoutCalculator;
import com.melttape.core.scrapbook.BookLayoutCalculator.DraftCLayout;
import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.CardFlipAnimator;
import com.melttape.core.scrapbook.InkStampCatalog;
import com.melttape.core.scrapbook.InkStampCatalog.StampKind;
import com.melttape.core.scrapbook.MediaZoomCrop;
import com.melttape.core.scrapbook.PipNoteData;
import com.melttape.core.scrapbook.WashiTapeCatalog;
import com.melttape.core.scrapbook.WashiTapeCatalog.TapeCorner;
import com.melttape.core.scrapbook.WashiTapeCatalog.TapePlacement;
import com.melttape.core.storage.EntryKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import com.melttape.core.storage.StoryBundleArchive;
import com.melttape.core.storage.StoryCollection;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Builds and opens all journal book context menus (widget actions, page canvas actions,
 * washi tape corner menu, ink stamps, chat quotes, before/after picker, and paste-to-story).
 */
public final class BookContextMenuBuilder {
	private static final Logger LOGGER = LoggerFactory.getLogger("melt_tape");
	private static final DateTimeFormatter MOMENT_DATE_FMT = DateTimeFormatter.ofPattern("MMM dd HH:mm")
			.withZone(ZoneId.systemDefault());

	public record MenuCallbacks(
			FrameStylePicker frameStylePicker,
			StickerPickerOverlay stickerPicker,
			ItemBadgeStylePicker badgeStylePicker,
			DeskNotesPileWidget deskNotesPileWidget,
			CardFlipAnimator cardFlipAnimator,
			Rect entryTitleRect,
			boolean hasLightbox,
			BiConsumer<Integer, String> openLightbox,
			BiConsumer<AlbumSessionController, String> exportClip) {}

	private BookContextMenuBuilder() {}

	public static void openWidgetContextMenu(
			int pageIndex,
			Rect box,
			CanvasWidget widget,
			int x,
			int y,
			Screen owner,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			InlineTextEditor inlineEditor,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH,
			MenuCallbacks cb) {
		controller.setSelectedWidgetId(widget.id);
		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.menu.widget_header")));

		for (WidgetContextActionContributor action : MeltTapeClientMod.addonRegistry().widgetContextActions()) {
			if (action.isAvailable(controller, pageIndex, widget)) {
				Component label = Component.translatable(action.labelTranslationKey());
				Runnable run = () -> action.execute(controller, pageIndex, widget);
				int color = action.accentColor() != 0 ? action.accentColor() : SlateTheme.TEXT_PRIMARY;
				items.add(MenuItem.iconColored(MenuIcon.ADDON, label, color, run));
			}
		}

		if ("photo".equals(widget.typeId) || "clip".equals(widget.typeId)) {
			if (cb.hasLightbox()) {
				items.add(MenuItem.iconColored(
						MenuIcon.EXPAND,
						Component.translatable("melt_tape.menu.open_lightbox"),
						SlateTheme.ACCENT_CYAN,
						() -> cb.openLightbox().accept(pageIndex, widget.id)));
			}
			boolean flipped = cb.cardFlipAnimator().isTargetFlipped(widget.id);
			items.add(MenuItem.iconColored(
					MenuIcon.FLIP,
					Component.translatable(flipped ? "melt_tape.menu.flip_card_front" : "melt_tape.menu.flip_card"),
					SlateTheme.ACCENT_CYAN,
					() -> {
						cb.cardFlipAnimator().toggle(widget.id);
						JournalSounds.playPageTurn();
					}));
			if (inlineEditor != null) {
				items.add(MenuItem.icon(MenuIcon.EDIT, Component.translatable("melt_tape.menu.edit_caption"), () -> {
					ScrapbookEntryMetadata entry = BookWidgetRenderer.findWidgetEntry(
							controller, widget, controller.selectedEntry().orElse(null));
					Rect capRect = new Rect(box.x() + 4, box.bottom() - 13, box.width() - 8, 14);
					inlineEditor.openInPlace(
							owner,
							capRect,
							controller.activePaperStyle(),
							BookWidgetRenderer.resolveMediaCaption(widget, entry),
							60,
							false,
							nextCap -> controller.updateWidgetCaption(pageIndex, widget.id, nextCap));
				}));
			}

			List<MenuItem> styleItems = new ArrayList<>();
			styleItems.add(MenuItem.icon(MenuIcon.IMAGE, Component.translatable("melt_tape.menu.frame_style"), () ->
					cb.frameStylePicker().open(pageIndex, widget.id, widget.frameId, controller.library().rootDir())));
			styleItems.add(MenuItem.iconColored(
					MenuIcon.STICKER,
					Component.translatable("melt_tape.menu.tape_corner"),
					SlateTheme.ACCENT_CYAN,
					() -> openTapeCornerMenu(
							pageIndex, box, widget, x, y, controller, contextMenu, font, screenW, screenH, cb)));
			ScrapbookEntryMetadata momentEntry = BookWidgetRenderer.findWidgetEntry(
					controller, widget, controller.selectedEntry().orElse(null));
			if (momentEntry != null && ((momentEntry.extraFields != null
					&& (momentEntry.extraFields.containsKey("journal:day")
							|| momentEntry.extraFields.containsKey("journal:weather")))
					|| (momentEntry.biome != null && !momentEntry.biome.isBlank()))) {
				styleItems.add(MenuItem.icon(MenuIcon.STAMP, Component.translatable("melt_tape.menu.stamp_from_moment"), () -> {
					long day = parseLongOr(momentEntry.extraFields != null ? momentEntry.extraFields.get("journal:day") : null, 1L);
					long ticks = parseLongOr(momentEntry.extraFields != null ? momentEntry.extraFields.get("journal:time_ticks") : null, 6000L);
					String weather = momentEntry.extraFields != null
							? momentEntry.extraFields.getOrDefault("journal:weather", "clear_day")
							: "clear_day";
					int moon = (int) parseLongOr(momentEntry.extraFields != null ? momentEntry.extraFields.get("journal:moon") : null, 0L);
					double sx = Math.min(0.68, widget.x + Math.max(0.04, widget.width - 0.16));
					double sy = Math.max(0.02, widget.y - 0.03);
					controller.addWidget(pageIndex, new CanvasWidget(
							controller.nextWidgetId("stamp"), "stamp",
							sx, sy, 0.28, 0.11, -7.0f, widget.zIndex + 1, "",
							InkStampCatalog.buildContextStampProps(
									StampKind.CONTEXT, day, ticks, weather, moon, momentEntry.biome, InkStampCatalog.DEFAULT_INK_COLOR)));
					JournalSounds.playStamp();
				}));
			}
			if (momentEntry != null && momentEntry.extraFields != null
					&& momentEntry.extraFields.containsKey("journal:chat")) {
				List<ChatLine> momentChat = ChatQuoteBuffer.decodeLines(momentEntry.extraFields.get("journal:chat"));
				if (!momentChat.isEmpty()) {
					styleItems.add(MenuItem.iconColored(
							MenuIcon.QUOTE,
							Component.translatable("melt_tape.menu.quote_from_moment"),
							SlateTheme.ACCENT_CYAN,
							() -> {
								double qx = Math.min(0.62, Math.max(0.04, widget.x + 0.02));
								double qy = Math.min(0.84, widget.y + widget.height + 0.015);
								double qw = Math.max(0.34, Math.min(0.70, widget.width));
								openChatQuoteMenu(
										pageIndex, qx, qy, qw, widget.zIndex + 1, x, y,
										momentChat, false, owner, controller, inlineEditor, contextMenu, font, screenW, screenH);
							}));
				}
			}
			List<MenuItem> photoTools = new ArrayList<>();
			if (MediaZoomCrop.fromProperties(widget.properties).isZoomed()) {
				photoTools.add(MenuItem.icon(MenuIcon.IMAGE, Component.translatable("melt_tape.menu.reset_zoom"), () -> {
					controller.updateWidgetZoom(pageIndex, widget.id, MediaZoomCrop.IDENTITY);
					JournalSounds.playClick();
				}));
			}
			if ("photo".equals(widget.typeId)) {
				ScrapbookEntryMetadata baseEntry = BookWidgetRenderer.findWidgetEntry(
						controller, widget, controller.selectedEntry().orElse(null));
				if (BeforeAfterSlider.hasCompare(widget.properties)) {
					photoTools.add(MenuItem.icon(MenuIcon.FLIP, Component.translatable("melt_tape.menu.compare_swap"), () -> {
						String oldEntryId = widget.properties.getOrDefault("entryId",
								baseEntry != null ? baseEntry.id : "");
						String oldMedia = widget.properties.getOrDefault("media",
								baseEntry != null ? baseEntry.mediaFileName : "");
						String newEntryId = BeforeAfterSlider.compareEntryId(widget.properties);
						String newMedia = BeforeAfterSlider.compareMedia(widget.properties);
						controller.updateWidgetProperty(pageIndex, widget.id, "entryId", newEntryId);
						controller.updateWidgetProperty(pageIndex, widget.id, "media", newMedia);
						controller.updateWidgetProperty(pageIndex, widget.id, BeforeAfterSlider.KEY_COMPARE_ENTRY_ID, oldEntryId);
						controller.updateWidgetProperty(pageIndex, widget.id, BeforeAfterSlider.KEY_COMPARE_MEDIA, oldMedia);
						JournalSounds.playClick();
					}));
					photoTools.add(MenuItem.icon(MenuIcon.TRASH, Component.translatable("melt_tape.menu.compare_clear"), () -> {
						controller.updateWidgetProperty(pageIndex, widget.id, BeforeAfterSlider.KEY_COMPARE_ENTRY_ID, "");
						controller.updateWidgetProperty(pageIndex, widget.id, BeforeAfterSlider.KEY_COMPARE_MEDIA, "");
						controller.updateWidgetProperty(pageIndex, widget.id, BeforeAfterSlider.KEY_COMPARE_SPLIT, "");
						JournalSounds.playClick();
					}));
				} else {
					photoTools.add(MenuItem.icon(MenuIcon.IMAGE, Component.translatable("melt_tape.menu.compare_before_after"), () ->
							openComparePickerMenu(pageIndex, widget, baseEntry, x, y, controller, player, contextMenu, font, screenW, screenH)));
				}
				if (baseEntry != null) {
					String mediaName = !widget.properties.getOrDefault("media", "").isBlank()
							? widget.properties.get("media") : baseEntry.mediaFileName;
					Path photoPath = !mediaName.isBlank()
							? controller.library().entryDirectory(baseEntry.id).resolve(mediaName) : null;
					if (photoPath != null && Files.isRegularFile(photoPath)) {
						String pinTitle = !BookWidgetRenderer.resolveMediaCaption(widget, baseEntry).isBlank()
								? BookWidgetRenderer.resolveMediaCaption(widget, baseEntry) : baseEntry.title;
						photoTools.add(MenuItem.icon(MenuIcon.IMAGE, Component.translatable("melt_tape.menu.ghost_pin"), () -> {
							GhostOverlayHud.pinPhoto(photoPath, pinTitle);
							JournalSounds.playClick();
						}));
					}
				}
				if (GhostOverlayHud.isActive()) {
					photoTools.add(MenuItem.icon(MenuIcon.TRASH, Component.translatable("melt_tape.menu.ghost_clear"), () -> {
						GhostOverlayHud.clear();
						JournalSounds.playClick();
					}));
				}
			}
			if (!photoTools.isEmpty()) {
				styleItems.add(MenuItem.separator());
				styleItems.addAll(photoTools);
			}
			items.add(MenuItem.submenu(
					MenuIcon.STICKER,
					Component.translatable("melt_tape.menu.style_decorate_sub"),
					SlateTheme.TEXT_PRIMARY,
					styleItems));

			List<MenuItem> exportItems = new ArrayList<>();
			exportItems.add(MenuItem.iconColored(MenuIcon.EXPORT, Component.translatable("melt_tape.menu.export_card_png"),
					SlateTheme.ACCENT_CYAN,
					() -> SpreadPngExporter.exportRegion(
							Minecraft.getInstance(), box, controller.library(),
							widget.properties.getOrDefault("caption", "card"))));
			if ("clip".equals(widget.typeId)) {
				exportItems.add(MenuItem.iconColored(MenuIcon.EXPORT, Component.translatable("melt_tape.menu.export_mp4"), SlateTheme.ACCENT_CYAN,
						() -> cb.exportClip().accept(controller, "mp4")));
				exportItems.add(MenuItem.iconColored(MenuIcon.EXPORT, Component.translatable("melt_tape.menu.export_gif"), SlateTheme.ACCENT_CYAN,
						() -> cb.exportClip().accept(controller, "gif")));
			}
			items.add(MenuItem.submenu(
					MenuIcon.EXPORT,
					Component.translatable("melt_tape.menu.export_sub"),
					SlateTheme.ACCENT_CYAN,
					exportItems));
		}
		if ("chat_quote".equals(widget.typeId)) {
			if (inlineEditor != null) {
				items.add(MenuItem.icon(MenuIcon.EDIT, Component.translatable("melt_tape.menu.quote_edit_text"), () ->
						inlineEditor.openInPlace(
								owner,
								box,
								controller.activePaperStyle(),
								widget.properties.getOrDefault("text", ""),
								140,
								true,
								nextText -> controller.updateWidgetText(pageIndex, widget.id, nextText))));
			}
			items.add(MenuItem.icon(MenuIcon.QUOTE, Component.translatable("melt_tape.menu.quote_cycle_color"), () -> {
				int cur = InkStampCatalog.parseInkColor(
						widget.properties.get("accentColor"), ChatQuoteBuffer.DEFAULT_ACCENT_COLOR);
				int next = ChatQuoteBuffer.nextAccentColor(cur);
				controller.updateWidgetProperty(pageIndex, widget.id, "accentColor", InkStampCatalog.formatHexRgb(next));
				JournalSounds.playClick();
			}));
			items.add(MenuItem.iconColored(
					MenuIcon.STICKER,
					Component.translatable("melt_tape.menu.tape_corner"),
					SlateTheme.ACCENT_CYAN,
					() -> openTapeCornerMenu(
							pageIndex, box, widget, x, y, controller, contextMenu, font, screenW, screenH, cb)));
		}
		if ("stamp".equals(widget.typeId)) {
			if (inlineEditor != null
					&& "seal".equals(widget.properties.getOrDefault("stampKind", "seal"))) {
				items.add(MenuItem.icon(MenuIcon.EDIT, Component.translatable("melt_tape.menu.stamp_edit_text"), () ->
						inlineEditor.openInPlace(
								owner,
								box,
								controller.activePaperStyle(),
								widget.properties.getOrDefault("text", ""),
								32,
								false,
								nextText -> controller.updateWidgetText(pageIndex, widget.id, nextText))));
			}
			items.add(MenuItem.icon(MenuIcon.STAMP, Component.translatable("melt_tape.menu.stamp_cycle_ink"), () -> {
				int cur = InkStampCatalog.parseInkColor(
						widget.properties.get("inkColor"), InkStampCatalog.DEFAULT_INK_COLOR);
				int next = InkStampCatalog.nextInkColor(cur);
				controller.updateWidgetProperty(pageIndex, widget.id, "inkColor", InkStampCatalog.formatHexRgb(next));
				JournalSounds.playClick();
			}));
		}
		boolean textOnlySticker = "sticker".equals(widget.typeId)
				&& widget.properties.getOrDefault("assetId", "").isBlank()
				&& widget.properties.getOrDefault("embeddedHash", "").isBlank();
		if (("text".equals(widget.typeId) || textOnlySticker)
				&& inlineEditor != null) {
			items.add(MenuItem.icon(MenuIcon.EDIT, Component.translatable("melt_tape.menu.edit_text"), () ->
					inlineEditor.openInPlace(
							owner,
							box,
							controller.activePaperStyle(),
							widget.properties.getOrDefault("text", ""),
							"sticker".equals(widget.typeId) ? 64 : 600,
							!"sticker".equals(widget.typeId),
							nextText -> controller.updateWidgetText(pageIndex, widget.id, nextText))));
			if ("text".equals(widget.typeId)) {
				items.add(MenuItem.iconColored(
						MenuIcon.STICKER,
						Component.translatable("melt_tape.menu.tape_corner"),
						SlateTheme.ACCENT_CYAN,
						() -> openTapeCornerMenu(
								pageIndex, box, widget, x, y, controller, contextMenu, font, screenW, screenH, cb)));
			}
		}
		if ("pip_note".equals(widget.typeId)) {
			PipNoteData pip = PipNoteData.fromProperties(widget.properties);
			if (inlineEditor != null) {
				items.add(MenuItem.icon(MenuIcon.EDIT, Component.translatable(pip.isSign()
						? "melt_tape.menu.edit_sign_text" : "melt_tape.menu.edit_page_text"), () -> {
					String initial = pip.isSign()
							? String.join("\n", pip.activeSignLines())
							: pip.currentPageText();
					inlineEditor.openInPlace(
							owner,
							box,
							controller.activePaperStyle(),
							initial,
							256,
							true,
							nextText -> {
								PipNoteData updated = pip.isSign()
										? pip.withActiveSignText(nextText)
										: pip.withCurrentPageText(nextText);
								controller.updatePipNoteData(pageIndex, widget.id, updated);
							});
				}));
			}
			List<MenuItem> noteActions = new ArrayList<>();
			if (inlineEditor != null) {
				noteActions.add(MenuItem.icon(MenuIcon.EDIT, Component.translatable("melt_tape.menu.edit_title"), () ->
						inlineEditor.openInPlace(
								owner,
								new Rect(box.x(), box.y(), box.width(), 16),
								controller.activePaperStyle(),
								pip.title(),
								64,
								false,
								nextTitle -> controller.updatePipNoteData(pageIndex, widget.id, pip.withTitle(nextTitle)))));
			}
			if (pip.isBook()) {
				noteActions.add(MenuItem.icon(MenuIcon.ADD, Component.translatable("melt_tape.menu.pip_add_page"), () -> {
					controller.updatePipNoteData(pageIndex, widget.id, pip.withAddedPage());
					JournalSounds.playPageTurn();
				}));
				if (pip.pageCount() > 1) {
					noteActions.add(MenuItem.icon(MenuIcon.TRASH, Component.translatable("melt_tape.menu.pip_remove_page"), () -> {
						controller.updatePipNoteData(pageIndex, widget.id, pip.withRemovedCurrentPage());
						JournalSounds.playClick();
					}));
				}
			} else {
				noteActions.add(MenuItem.icon(MenuIcon.FLIP, Component.translatable("melt_tape.menu.pip_flip_sign"), () -> {
					controller.updatePipNoteData(pageIndex, widget.id, pip.withToggledSignSide());
					JournalSounds.playClick();
				}));
			}
			noteActions.add(MenuItem.icon(MenuIcon.FLIP, Component.translatable("melt_tape.menu.toggle_pip_kind"),
					() -> controller.togglePipKind(pageIndex, widget.id)));
			noteActions.add(MenuItem.icon(MenuIcon.EXPAND, Component.translatable(pip.collapsed()
					? "melt_tape.menu.pip_expand" : "melt_tape.menu.pip_collapse"), () -> {
				controller.updatePipNoteData(pageIndex, widget.id, pip.withCollapsed(!pip.collapsed()));
				JournalSounds.playPageTurn();
			}));
			noteActions.add(MenuItem.separator());
			noteActions.add(MenuItem.iconColored(
					MenuIcon.STICKER,
					Component.translatable("melt_tape.menu.tape_corner"),
					SlateTheme.ACCENT_CYAN,
					() -> openTapeCornerMenu(
							pageIndex, box, widget, x, y, controller, contextMenu, font, screenW, screenH, cb)));
			items.add(MenuItem.submenu(
					MenuIcon.BOOK,
					Component.translatable("melt_tape.menu.note_actions_sub"),
					SlateTheme.TEXT_PRIMARY,
					noteActions));

			if (pip.isBook()) {
				List<MenuItem> bookExport = List.of(
						MenuItem.iconColored(MenuIcon.EXPORT, Component.translatable("melt_tape.menu.export_writable_book"),
								SlateTheme.ACCENT_CYAN,
								() -> VanillaNoteBridge.exportBookToHand(Minecraft.getInstance(), pip, false)),
						MenuItem.icon(MenuIcon.EXPORT, Component.translatable("melt_tape.menu.export_signed_book"),
								() -> VanillaNoteBridge.exportBookToHand(Minecraft.getInstance(), pip, true)));
				items.add(MenuItem.submenu(
						MenuIcon.EXPORT,
						Component.translatable("melt_tape.menu.export_sub"),
						SlateTheme.ACCENT_CYAN,
						bookExport));
			}
		}

		if ("sticker".equals(widget.typeId)
				&& WashiTapeCatalog.isWashiAssetId(widget.properties.get("assetId"))) {
			items.add(MenuItem.icon(MenuIcon.STICKER, Component.translatable("melt_tape.menu.washi_cycle"), () -> {
				String nextAssetId = WashiTapeCatalog.nextWashiAssetId(widget.properties.get("assetId"));
				controller.updateWidgetProperty(pageIndex, widget.id, "assetId", nextAssetId);
				JournalSounds.playClick();
			}));
		}

		if ("item_chip".equals(widget.typeId)) {
			boolean iconOnly = ClientItemBadgeRenderer.isIconOnly(widget);
			List<MenuItem> chipItems = new ArrayList<>();
			chipItems.add(MenuItem.icon(
					MenuIcon.FLIP,
					Component.translatable(iconOnly
							? "melt_tape.menu.item_mode_badge"
							: "melt_tape.menu.item_mode_icon_only"),
					() -> {
						controller.toggleItemChipDisplayMode(pageIndex, widget.id);
						JournalSounds.playClick();
					}));
			chipItems.add(MenuItem.icon(MenuIcon.STICKER, Component.translatable("melt_tape.menu.item_badge_style"), () ->
					cb.badgeStylePicker().open(pageIndex, widget.id, widget, x, y, controller.library().rootDir())));
			if (inlineEditor != null) {
				chipItems.add(MenuItem.icon(MenuIcon.EDIT, Component.translatable("melt_tape.menu.edit_description"), () ->
						inlineEditor.open(
								owner,
								Component.translatable("melt_tape.editor.edit_description"),
								widget.properties.getOrDefault("description", ""),
								200,
								nextDesc -> controller.updateItemChipDescription(pageIndex, widget.id, nextDesc))));
			}
			chipItems.add(MenuItem.icon(MenuIcon.ITEM, Component.translatable("melt_tape.menu.replace_held_item"), () ->
					replaceWithHeldItem(pageIndex, widget.id, controller)));
			items.add(MenuItem.submenu(
					MenuIcon.ITEM,
					Component.translatable("melt_tape.menu.item_badge_sub"),
					SlateTheme.TEXT_PRIMARY,
					chipItems));
		}

		List<MenuItem> arrangeItems = new ArrayList<>();
		int otherPage = pageIndex == controller.leftPageIndex()
				? controller.rightPageIndex() : controller.leftPageIndex();
		if (otherPage >= 0 && otherPage < controller.activeBook().pageCount()) {
			arrangeItems.add(MenuItem.icon(MenuIcon.FLIP, Component.translatable("melt_tape.menu.move_other_page"), () -> {
				if (controller.transferWidgetToPage(pageIndex, otherPage, widget.id, widget.x, widget.y)) {
					controller.commitCurrentGesture();
					JournalSounds.playPlaceWidget();
				}
			}));
		}
		arrangeItems.add(MenuItem.icon(MenuIcon.ADD, Component.translatable("melt_tape.menu.duplicate_widget"), () -> {
			if (controller.duplicateWidget(pageIndex, widget.id).isPresent()) {
				JournalSounds.playDuplicate();
			}
		}));
		arrangeItems.add(MenuItem.icon(MenuIcon.LAYERS, Component.translatable("melt_tape.menu.bring_front"),
				() -> controller.bringWidgetToFront(pageIndex, widget.id)));
		arrangeItems.add(MenuItem.icon(MenuIcon.LAYERS, Component.translatable("melt_tape.menu.send_back"),
				() -> controller.sendWidgetToBack(pageIndex, widget.id)));
		arrangeItems.add(MenuItem.icon(MenuIcon.EDIT, Component.translatable("melt_tape.menu.reset_rotation"), () -> {
			controller.setWidgetRotation(pageIndex, widget.id, 0.0f);
			controller.commitCurrentGesture();
		}));

		items.add(MenuItem.separator());
		items.add(MenuItem.submenu(
				MenuIcon.LAYERS,
				Component.translatable("melt_tape.menu.arrange_sub"),
				SlateTheme.TEXT_PRIMARY,
				arrangeItems));
		items.add(MenuItem.separator());
		items.add(MenuItem.iconColored(MenuIcon.TRASH, Component.translatable("melt_tape.menu.delete_widget"), SlateTheme.DANGER, () -> {
			controller.setSelectedWidgetId(widget.id);
			controller.deleteSelectedWidget();
			JournalSounds.playDelete();
		}));
		contextMenu.open(x, y, items, font, screenW, screenH);
	}

	private static void openTapeCornerMenu(
			int pageIndex,
			Rect box,
			CanvasWidget widget,
			int x,
			int y,
			AlbumSessionController controller,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH,
			MenuCallbacks cb) {
		double pageW = box.width() / Math.max(0.01, widget.width);
		double pageH = box.height() / Math.max(0.01, widget.height);
		double pageAspect = pageW / Math.max(1.0, pageH);
		List<MenuItem> tapeItems = new ArrayList<>();
		tapeItems.add(MenuItem.header(Component.translatable("melt_tape.menu.tape_header")));
		tapeItems.add(MenuItem.icon(MenuIcon.STICKER, Component.translatable("melt_tape.menu.tape_both_top"), () -> {
			addTapeStrip(pageIndex, widget, TapeCorner.TOP_LEFT, pageAspect, controller);
			addTapeStrip(pageIndex, widget, TapeCorner.TOP_RIGHT, pageAspect, controller);
			JournalSounds.playTape();
		}));
		tapeItems.add(MenuItem.icon(MenuIcon.STICKER, Component.translatable("melt_tape.menu.tape_top_left"), () -> {
			addTapeStrip(pageIndex, widget, TapeCorner.TOP_LEFT, pageAspect, controller);
			JournalSounds.playTape();
		}));
		tapeItems.add(MenuItem.icon(MenuIcon.STICKER, Component.translatable("melt_tape.menu.tape_top_right"), () -> {
			addTapeStrip(pageIndex, widget, TapeCorner.TOP_RIGHT, pageAspect, controller);
			JournalSounds.playTape();
		}));
		tapeItems.add(MenuItem.icon(MenuIcon.STICKER, Component.translatable("melt_tape.menu.tape_top_center"), () -> {
			addTapeStrip(pageIndex, widget, TapeCorner.TOP_CENTER, pageAspect, controller);
			JournalSounds.playTape();
		}));
		tapeItems.add(MenuItem.separator());
		tapeItems.add(MenuItem.iconColored(
				MenuIcon.ADD,
				Component.translatable("melt_tape.menu.tape_open_pack"),
				SlateTheme.ACCENT_CYAN,
				() -> cb.stickerPicker().openPackBySuffix(
						pageIndex,
						Math.clamp(widget.x + widget.width * 0.5, 0.05, 0.78),
						Math.max(0.02, widget.y - 0.02),
						x,
						y,
						controller.library().rootDir(),
						":washi_tape")));
		contextMenu.open(x, y, tapeItems, font, screenW, screenH);
	}

	private static void addTapeStrip(
			int pageIndex,
			CanvasWidget target,
			TapeCorner corner,
			double pageAspect,
			AlbumSessionController controller) {
		TapePlacement placement = WashiTapeCatalog.computeCornerPlacement(target, corner, pageAspect);
		controller.addWidget(pageIndex, new CanvasWidget(
				controller.nextWidgetId("sticker"),
				"sticker",
				placement.nx(),
				placement.ny(),
				placement.width(),
				placement.height(),
				placement.rotationDeg(),
				target.zIndex + 1,
				"",
				Map.of("assetId", WashiTapeCatalog.DEFAULT_ASSET_ID)));
	}

	public static void openPageContextMenu(
			int pageIndex,
			Rect pageRect,
			int x,
			int y,
			Screen owner,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			InlineTextEditor inlineEditor,
			ContextMenuOverlay contextMenu,
			ConfirmDialogOverlay confirmDialog,
			Font font,
			int screenW,
			int screenH,
			MenuCallbacks cb) {
		double nx = Math.min(0.65, BookLayoutCalculator.screenToPageX(pageRect, x));
		double ny = Math.min(0.75, BookLayoutCalculator.screenToPageY(pageRect, y));

		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.menu.page_header")));

		List<ScrapbookEntryMetadata> candidates = controller.filteredEntries().isEmpty()
				? controller.allEntries() : controller.filteredEntries();
		if (!candidates.isEmpty()) {
			List<MenuItem> momentItems = new ArrayList<>();
			for (int i = 0; i < Math.min(6, candidates.size()); i++) {
				ScrapbookEntryMetadata cand = candidates.get(i);
				String label = cand.title.isBlank() ? cand.id : cand.title;
				momentItems.add(MenuItem.withThumbnail(
						Component.literal("+ " + label),
						SlateTheme.TEXT_PRIMARY,
						player != null ? () -> player.thumbTextureIdFor(controller.library(), cand) : null,
						() -> {
							if (controller.pasteMomentIntoActiveStory(cand.id, pageIndex, nx, ny)) {
								JournalSounds.playPlaceWidget();
							}
						}));
			}
			items.add(MenuItem.submenu(
					MenuIcon.IMAGE,
					Component.translatable("melt_tape.menu.paste_moment_sub", candidates.size()),
					SlateTheme.TEXT_PRIMARY,
					momentItems));
		}

		List<MenuItem> addItems = new ArrayList<>();
		if (inlineEditor != null) {
			addItems.add(MenuItem.icon(MenuIcon.TEXT, Component.translatable("melt_tape.menu.insert_text_note"), () ->
					inlineEditor.openInPlace(
							owner,
							new Rect(x, y, 130, 52),
							controller.activePaperStyle(),
							"",
							600,
							true,
							text -> {
								if (!text.isBlank()) {
									controller.addWidget(pageIndex, new CanvasWidget(
											controller.nextWidgetId("text"), "text", nx, ny, 0.56, 0.22, 0.0f, 4, "",
											Map.of("text", text)));
									JournalSounds.playPlaceWidget();
								}
							})));
		}
		addItems.add(MenuItem.icon(MenuIcon.STICKER, Component.translatable("melt_tape.menu.insert_sticker"),
				() -> cb.stickerPicker().open(pageIndex, nx, ny, x, y)));
		addItems.add(MenuItem.icon(MenuIcon.STAMP, Component.translatable("melt_tape.menu.insert_stamp"), () ->
				openStampContextMenu(pageIndex, nx, ny, x, y, controller, contextMenu, font, screenW, screenH, cb)));
		addItems.add(MenuItem.icon(MenuIcon.QUOTE, Component.translatable("melt_tape.menu.insert_chat_quote"), () -> {
			ClientCaptureController cap = ClientCaptureController.instance();
			List<ChatLine> live = cap != null
					? cap.chatQuoteBuffer().recentSnapshot(System.currentTimeMillis(), ChatQuoteBuffer.MAX_SNAPSHOT_LINES)
					: List.of();
			openChatQuoteMenu(
					pageIndex, nx, ny, 0.50, 5, x, y,
					live, true, owner, controller, inlineEditor, contextMenu, font, screenW, screenH);
		}));
		addItems.add(MenuItem.icon(MenuIcon.BOOK, Component.translatable("melt_tape.menu.insert_blank_note"), () -> {
			PipNoteData blank = PipNoteData.forBook("Note", "", List.of(""), false);
			controller.addWidget(pageIndex, new CanvasWidget(
					controller.nextWidgetId("pip"), "pip_note",
					nx, ny, 0.74, 0.36, 0.0f, 4, "", blank.toProperties()));
			JournalSounds.playPlaceWidget();
		}));
		addItems.add(MenuItem.separator());
		Optional<ItemStack> heldOpt = ClientItemBadgeRenderer.findHeldItem(Minecraft.getInstance());
		if (heldOpt.isPresent()) {
			addItems.add(MenuItem.icon(
					MenuIcon.ITEM,
					Component.translatable("melt_tape.menu.insert_held_item_named",
							heldOpt.get().getHoverName().getString()),
					() -> {
						if (insertHeldItemChip(pageIndex, nx, ny, controller)) {
							JournalSounds.playPlaceWidget();
						}
					}));
		} else {
			addItems.add(MenuItem.iconColored(
					MenuIcon.ITEM,
					Component.translatable("melt_tape.menu.insert_held_item_empty"),
					SlateTheme.TEXT_MUTED,
					() -> insertHeldItemChip(pageIndex, nx, ny, controller)));
		}
		Optional<PipNoteData> heldBook = VanillaNoteBridge.extractHeldBook(Minecraft.getInstance());
		if (heldBook.isPresent()) {
			PipNoteData bookData = heldBook.get();
			addItems.add(MenuItem.iconColored(
					MenuIcon.BOOK,
					Component.translatable("melt_tape.menu.paste_held_book",
							bookData.displayTitle(), bookData.pageCount()),
					SlateTheme.ACCENT_CYAN,
					() -> {
						controller.addWidget(pageIndex, new CanvasWidget(
								controller.nextWidgetId("pip"), "pip_note",
								nx, ny, 0.76, 0.42, 0.0f, 4, "", bookData.toProperties()));
						JournalSounds.playPlaceWidget();
					}));
		}
		Optional<PipNoteData> targetSign = VanillaNoteBridge.extractTargetedSign(Minecraft.getInstance());
		if (targetSign.isPresent()) {
			PipNoteData signData = targetSign.get();
			addItems.add(MenuItem.iconColored(
					MenuIcon.TEXT,
					Component.translatable("melt_tape.menu.paste_targeted_sign", signData.displayTitle()),
					SlateTheme.ACCENT_CYAN,
					() -> {
						controller.addWidget(pageIndex, new CanvasWidget(
								controller.nextWidgetId("pip"), "pip_note",
								nx, ny, 0.74, 0.28, 0.0f, 4, "", signData.toProperties()));
						JournalSounds.playPlaceWidget();
					}));
		}
		ClientCaptureController capture = ClientCaptureController.instance();
		int pileCount = capture != null && capture.deskNotesPile() != null ? capture.deskNotesPile().size() : 0;
		if (pileCount > 0) {
			addItems.add(MenuItem.icon(
					MenuIcon.BOOK,
					Component.translatable("melt_tape.menu.from_desk_pile", pileCount),
					() -> cb.deskNotesPileWidget().open()));
		}
		items.add(MenuItem.submenu(
				MenuIcon.ADD,
				Component.translatable("melt_tape.menu.add_element_sub"),
				SlateTheme.TEXT_PRIMARY,
				addItems));

		List<MenuItem> addonItems = new ArrayList<>();
		for (var action : MeltTapeClientMod.addonRegistry().pageContextActions()) {
			try {
				if (action.isAvailable(controller, pageIndex)) {
					Component label = Component.translatable(action.labelTranslationKey());
					Runnable run = () -> action.execute(controller, pageIndex, nx, ny);
					int color = action.accentColor() != 0 ? action.accentColor() : SlateTheme.TEXT_PRIMARY;
					addonItems.add(MenuItem.iconColored(MenuIcon.ADDON, label, color, run));
				}
			} catch (RuntimeException ex) {
				LOGGER.warn("PageContextActionContributor {} failed", action.actionId(), ex);
			}
		}
		if (addonItems.size() == 1) {
			items.add(addonItems.get(0));
		} else if (addonItems.size() >= 2) {
			items.add(MenuItem.submenu(
					MenuIcon.ADDON,
					Component.translatable("melt_tape.menu.addons_sub", addonItems.size()),
					SlateTheme.ACCENT_CYAN,
					addonItems));
		}

		List<MenuItem> pageExportItems = new ArrayList<>();
		if (inlineEditor != null) {
			ScrapbookEntryMetadata entry = controller.selectedEntry().orElse(null);
			if (entry != null) {
				pageExportItems.add(MenuItem.icon(MenuIcon.EDIT, Component.translatable("melt_tape.menu.rename_entry"), () ->
						inlineEditor.open(
								owner,
								Component.translatable("melt_tape.menu.rename_entry"),
								entry.title,
								80,
								controller::renameSelectedEntry)));
			}
		}
		List<String> spreadPhotoIds = collectSpreadPhotoEntryIds(controller);
		if (spreadPhotoIds.size() >= 2) {
			pageExportItems.add(MenuItem.iconColored(
					MenuIcon.TIMELAPSE,
					Component.translatable("melt_tape.menu.build_timelapse", spreadPhotoIds.size()),
					SlateTheme.ACCENT_CYAN,
					() -> controller.createTimelapseFromPhotos(
							spreadPhotoIds,
							TimelapseBuilder.DEFAULT_FPS,
							"Timelapse (" + spreadPhotoIds.size() + ")").ifPresent(created -> {
						controller.pasteMomentIntoActiveStory(created.id, pageIndex, nx, ny);
						JournalSounds.playPlaceWidget();
					})));
		}
		pageExportItems.add(MenuItem.iconColored(MenuIcon.EXPORT, Component.translatable("melt_tape.menu.export_spread_png"),
				SlateTheme.ACCENT_CYAN,
				() -> {
					DraftCLayout curLayout = BookLayoutCalculator.calculate(screenW, screenH);
					String base = controller.activeStoryBookId().isBlank() ? "spread" : controller.activeStoryBookId();
					SpreadPngExporter.exportRegion(Minecraft.getInstance(), curLayout.bookCover(), controller.library(), base);
				}));
		if (controller.viewMode() == AlbumSessionController.ViewMode.STORY_BOOK) {
			controller.stories().stream()
					.filter(s -> s.id.equals(controller.activeStoryBookId()))
					.findFirst()
					.ifPresent(activeStory -> pageExportItems.add(MenuItem.iconColored(
							MenuIcon.EXPORT,
							Component.translatable("melt_tape.menu.export_story_bundle"),
							SlateTheme.ACCENT_CYAN,
							() -> exportStoryBundle(controller, activeStory))));
		}
		items.add(MenuItem.separator());
		items.add(MenuItem.submenu(
				MenuIcon.EXPORT,
				Component.translatable("melt_tape.menu.page_export_sub"),
				SlateTheme.ACCENT_CYAN,
				pageExportItems));

		if (controller.activeBook().spreadCount() > 1) {
			items.add(MenuItem.separator());
			items.add(MenuItem.iconColored(MenuIcon.TRASH, Component.translatable("melt_tape.menu.remove_spread"), SlateTheme.DANGER, () -> {
				if (controller.isCurrentSpreadEmpty() || confirmDialog == null) {
					if (controller.removeCurrentSpread()) {
						JournalSounds.playClick();
					}
				} else {
					int leftNum = controller.leftPageIndex() + 1;
					int rightNum = controller.rightPageIndex() + 1;
					int widgets = controller.currentSpreadWidgetCount();
					int strokes = controller.currentSpreadStrokeCount();
					confirmDialog.open(
							Component.translatable("melt_tape.confirm.delete_spread_title"),
							Component.translatable("melt_tape.confirm.delete_spread_body",
									leftNum, rightNum, widgets, strokes),
							Component.translatable("melt_tape.confirm.delete"),
							Component.translatable("melt_tape.confirm.cancel"),
							true,
							() -> {
								if (controller.removeCurrentSpread()) {
									JournalSounds.playClick();
								}
							});
				}
			}));
		}

		contextMenu.open(x, y, items, font, screenW, screenH);
	}

	public static void openPasteIntoStoryMenu(
			String entryId,
			int x,
			int y,
			Screen owner,
			AlbumSessionController controller,
			InlineTextEditor inlineEditor,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.moment.paste_into_story")));
		for (StoryCollection story : controller.stories()) {
			items.add(MenuItem.item(Component.literal("📖 " + story.title), () -> {
				if (controller.pasteMomentIntoStory(entryId, story.id)) {
					controller.openStoryBook(story.id);
					JournalSounds.playPlaceWidget();
				}
			}));
		}
		items.add(MenuItem.colored(Component.translatable("melt_tape.editor.new_story"), SlateTheme.ACCENT_CYAN, () -> {
			String defaultName = "Story " + (controller.stories().size() + 1);
			if (inlineEditor != null) {
				inlineEditor.open(
						owner,
						Component.translatable("melt_tape.editor.new_story"),
						defaultName,
						48,
						name -> {
							if (!name.isBlank()) {
								StoryCollection created = controller.createStory(name);
								controller.pasteMomentIntoStory(entryId, created.id);
								JournalSounds.playPlaceWidget();
							}
						});
			} else {
				StoryCollection created = controller.createStory(defaultName);
				controller.pasteMomentIntoStory(entryId, created.id);
			}
		}));
		contextMenu.open(x, y, items, font, screenW, screenH);
	}

	private static void openComparePickerMenu(
			int pageIndex,
			CanvasWidget widget,
			ScrapbookEntryMetadata baseEntry,
			int x,
			int y,
			AlbumSessionController controller,
			SbClipTexturePlayer player,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		String selfId = baseEntry != null ? baseEntry.id : widget.properties.getOrDefault("entryId", "");
		List<MenuItem> cmpItems = new ArrayList<>();
		cmpItems.add(MenuItem.header(Component.translatable("melt_tape.menu.compare_header")));
		int count = 0;
		for (ScrapbookEntryMetadata candidate : controller.allEntries()) {
			if (candidate.kind != EntryKind.PHOTO || Objects.equals(candidate.id, selfId)) {
				continue;
			}
			String baseTitle = candidate.title != null && !candidate.title.isBlank() ? candidate.title : candidate.id;
			String dateStr = candidate.createdEpochMs > 0L
					? MOMENT_DATE_FMT.format(Instant.ofEpochMilli(candidate.createdEpochMs)) : "";
			String label = dateStr.isEmpty() ? baseTitle : baseTitle + " · " + dateStr;
			cmpItems.add(MenuItem.withThumbnail(
					Component.literal(label),
					SlateTheme.TEXT_PRIMARY,
					player != null ? () -> player.thumbTextureIdFor(controller.library(), candidate) : null,
					() -> {
						controller.updateWidgetProperty(pageIndex, widget.id, BeforeAfterSlider.KEY_COMPARE_ENTRY_ID, candidate.id);
						controller.updateWidgetProperty(pageIndex, widget.id, BeforeAfterSlider.KEY_COMPARE_MEDIA,
								candidate.mediaFileName != null ? candidate.mediaFileName : "");
						controller.updateWidgetProperty(pageIndex, widget.id, BeforeAfterSlider.KEY_COMPARE_SPLIT,
								BeforeAfterSlider.formatSplit(BeforeAfterSlider.DEFAULT_SPLIT));
						JournalSounds.playPlaceWidget();
					}));
			if (++count >= 12) {
				break;
			}
		}
		if (cmpItems.size() > 1) {
			contextMenu.open(x, y, cmpItems, font, screenW, screenH);
		}
	}

	private static void openStampContextMenu(
			int pageIndex,
			double nx,
			double ny,
			int x,
			int y,
			AlbumSessionController controller,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH,
			MenuCallbacks cb) {
		Minecraft mc = Minecraft.getInstance();
		long totalTicks = McCompat.totalWorldDayTicks(mc);
		long day = (totalTicks / 24000L) + 1L;
		long timeTicks = Math.floorMod(totalTicks, 24000L);
		int moon = (int) Math.floorMod(totalTicks / 24000L, 8L);
		String weather = McCompat.weatherConditionId(mc);
		String biome = McCompat.biomeId(mc);
		String weatherLabel = Component.translatable(InkStampCatalog.weatherTranslationKey(weather)).getString();

		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.stamp.header")));
		items.add(MenuItem.iconColored(
				MenuIcon.STAMP,
				Component.translatable("melt_tape.stamp.context_now", day, weatherLabel),
				SlateTheme.ACCENT_CYAN,
				() -> {
					controller.addWidget(pageIndex, new CanvasWidget(
							controller.nextWidgetId("stamp"), "stamp",
							nx, ny, 0.34, 0.13, -5.0f, 5, "",
							InkStampCatalog.buildContextStampProps(
									StampKind.CONTEXT, day, timeTicks, weather, moon, biome, InkStampCatalog.DEFAULT_INK_COLOR)));
					JournalSounds.playStamp();
				}));
		items.add(MenuItem.icon(
				MenuIcon.STAMP,
				Component.translatable("melt_tape.stamp.day_now", day),
				() -> {
					controller.addWidget(pageIndex, new CanvasWidget(
							controller.nextWidgetId("stamp"), "stamp",
							nx, ny, 0.28, 0.10, -4.0f, 5, "",
							InkStampCatalog.buildContextStampProps(
									StampKind.DAY, day, timeTicks, weather, moon, biome, 0xFF1E40AF)));
					JournalSounds.playStamp();
				}));
		items.add(MenuItem.icon(
				MenuIcon.STAMP,
				Component.translatable("melt_tape.stamp.weather_now", weatherLabel),
				() -> {
					controller.addWidget(pageIndex, new CanvasWidget(
							controller.nextWidgetId("stamp"), "stamp",
							nx, ny, 0.30, 0.10, 4.0f, 5, "",
							InkStampCatalog.buildContextStampProps(
									StampKind.WEATHER, day, timeTicks, weather, moon, biome, 0xFF15803D)));
					JournalSounds.playStamp();
				}));

		items.add(MenuItem.separator());
		items.add(MenuItem.iconColored(
				MenuIcon.STICKER,
				Component.translatable("melt_tape.stamp.open_pack"),
				0xFFF59E0B,
				() -> cb.stickerPicker().openPackBySuffix(pageIndex, nx, ny, x, y, controller.library().rootDir(), ":stamps")));

		contextMenu.open(x, y, items, font, screenW, screenH);
	}

	private static void openChatQuoteMenu(
			int pageIndex,
			double nx,
			double ny,
			double width,
			int zIndex,
			int x,
			int y,
			List<ChatLine> lines,
			boolean allowCustom,
			Screen owner,
			AlbumSessionController controller,
			InlineTextEditor inlineEditor,
			ContextMenuOverlay contextMenu,
			Font font,
			int screenW,
			int screenH) {
		List<MenuItem> items = new ArrayList<>();
		items.add(MenuItem.header(Component.translatable("melt_tape.menu.quote_header")));
		if (lines == null || lines.isEmpty()) {
			items.add(MenuItem.colored(
					Component.translatable("melt_tape.menu.quote_empty"),
					SlateTheme.TEXT_DISABLED,
					() -> {}));
		} else {
			for (int i = lines.size() - 1; i >= 0; i--) {
				ChatLine line = lines.get(i);
				String preview = SlateTheme.ellipsize(font, line.displayCompact(), 165);
				items.add(MenuItem.item(Component.literal("\u201C" + preview + "\u201D"), () -> {
					controller.addWidget(pageIndex, new CanvasWidget(
							controller.nextWidgetId("quote"), "chat_quote",
							nx, ny, width, 0.13, -2.0f, zIndex, "",
							ChatQuoteBuffer.buildQuoteWidgetProps(
									line.sender(), line.text(), ChatQuoteBuffer.DEFAULT_ACCENT_COLOR)));
					JournalSounds.playPlaceWidget();
				}));
			}
		}
		if (allowCustom && inlineEditor != null) {
			items.add(MenuItem.colored(
					Component.translatable("melt_tape.menu.quote_custom"),
					SlateTheme.ACCENT_CYAN,
					() -> inlineEditor.openInPlace(
							owner,
							new Rect(x, y, 136, 38),
							controller.activePaperStyle(),
							"",
							140,
							true,
							custom -> {
								if (!custom.isBlank()) {
									controller.addWidget(pageIndex, new CanvasWidget(
											controller.nextWidgetId("quote"), "chat_quote",
											nx, ny, width, 0.13, -2.0f, zIndex, "",
											ChatQuoteBuffer.buildQuoteWidgetProps(
													"", custom, ChatQuoteBuffer.DEFAULT_ACCENT_COLOR)));
									JournalSounds.playPlaceWidget();
								}
							})));
		}
		contextMenu.open(x, y, items, font, screenW, screenH);
	}

	private static List<String> collectSpreadPhotoEntryIds(AlbumSessionController controller) {
		if (controller.activeBook() == null) {
			return List.of();
		}
		List<String> ids = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		int[] spreadPages = {controller.leftPageIndex(), controller.rightPageIndex()};
		for (int pIdx : spreadPages) {
			if (pIdx < 0 || pIdx >= controller.activeBook().pageCount()) {
				continue;
			}
			for (CanvasWidget w : controller.activeBook().page(pIdx).widgets) {
				if (!"photo".equals(w.typeId)) {
					continue;
				}
				ScrapbookEntryMetadata entry = BookWidgetRenderer.findWidgetEntry(
						controller, w, controller.selectedEntry().orElse(null));
				if (entry != null && entry.kind == EntryKind.PHOTO && seen.add(entry.id)) {
					ids.add(entry.id);
				}
			}
		}
		return ids;
	}

	private static void exportStoryBundle(AlbumSessionController controller, StoryCollection story) {
		try {
			String safe = story.title == null || story.title.isBlank() ? story.id : story.title.replaceAll("[^a-zA-Z0-9_-]", "_");
			Path out = controller.library().exportsDir().resolve(safe + ".journal");
			StoryBundleArchive.ExportResult res = StoryBundleArchive.exportStory(controller.library(), story, out);
			JournalSounds.playPlaceWidget();
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.player != null) {
				McCompat.sendOverlayMessage(mc.player, Component.translatable(
						"melt_tape.toast.story_exported", res.archiveFile().getFileName().toString()));
			}
		} catch (IOException ex) {
			LOGGER.warn("Failed to export .melttape story bundle", ex);
		}
	}

	private static boolean insertHeldItemChip(int pageIndex, double nx, double ny, AlbumSessionController controller) {
		Minecraft mc = Minecraft.getInstance();
		Optional<ItemStack> heldOpt = ClientItemBadgeRenderer.findHeldItem(mc);
		if (heldOpt.isEmpty()) {
			if (mc != null && mc.player != null) {
				McCompat.sendOverlayMessage(mc.player, Component.translatable("melt_tape.toast.no_held_item"));
			}
			return false;
		}
		Map<String, String> props = ClientItemBadgeRenderer.serializeItemStack(mc, heldOpt.get());
		props.put("displayMode", AlbumSessionController.ITEM_MODE_BADGE);
		controller.addWidget(pageIndex, new CanvasWidget(
				controller.nextWidgetId("chip"), "item_chip", nx, ny, 0.48, 0.12, 0.0f, 3, "classic",
				props));
		return true;
	}

	private static void replaceWithHeldItem(int pageIndex, String widgetId, AlbumSessionController controller) {
		Minecraft mc = Minecraft.getInstance();
		Optional<ItemStack> heldOpt = ClientItemBadgeRenderer.findHeldItem(mc);
		if (heldOpt.isEmpty()) {
			if (mc != null && mc.player != null) {
				McCompat.sendOverlayMessage(mc.player, Component.translatable("melt_tape.toast.no_held_item"));
			}
			return;
		}
		controller.replaceItemChipData(pageIndex, widgetId, ClientItemBadgeRenderer.serializeItemStack(mc, heldOpt.get()));
		JournalSounds.playPlaceWidget();
	}

	private static long parseLongOr(String raw, long fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		try {
			return Long.parseLong(raw.trim());
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}
}
