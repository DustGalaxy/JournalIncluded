package com.melttape.client.ui.media;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.melttape.MeltTapeClientMod;
import com.melttape.api.StickerPackDescriptor;
import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.TexId;
import com.melttape.core.storage.CustomAssetCatalog;
import com.melttape.core.storage.CustomAssetCatalog.StickerAsset;
import com.melttape.core.storage.CustomAssetCatalog.StickerPack;
import com.melttape.core.storage.CustomAssetCatalog.StickerSourceKind;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
//? if >=1.21.11 {
import net.minecraft.resources.Identifier;
//? } else {
/*import net.minecraft.resources.ResourceLocation;*/
//? }
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Unifies sticker packs discovered from:
 * 1. Local folders &amp; {@code .zip} packs under {@code ~/MeltTape/assets/stickers/}
 * 2. Minecraft Resource Packs ({@code assets/<namespace>/melt_tape/stickers/<pack>/*.png})
 * 3. Fabric Addon API packs registered via {@link MeltTapeClientMod#addonRegistry()}
 */
public final class ClientStickerPackCatalog {
	private static final Logger LOGGER = LoggerFactory.getLogger(MeltTapeClientMod.MOD_ID);
	private static final Gson GSON = new Gson();
	private static final String RESOURCE_PREFIX = "journal_included/stickers/";

	private static final class ResourcePackMeta {
		String name;
		String author;
		Map<String, String> labels;
	}

	private List<StickerPack> packs = List.of();
	private Map<String, StickerAsset> byAssetId = Map.of();
	private boolean loaded = false;

	public void ensureLoaded(Path libraryRoot) {
		if (!this.loaded) {
			refresh(libraryRoot);
		}
	}

	public void refresh(Path libraryRoot) {
		List<StickerPack> merged = new ArrayList<>();
		merged.addAll(CustomAssetCatalog.listLocalStickerPacks(libraryRoot));
		merged.addAll(discoverResourcePacks());
		merged.addAll(discoverAddonPacks());

		Map<String, StickerAsset> index = new HashMap<>();
		for (StickerPack pack : merged) {
			for (StickerAsset asset : pack.stickers()) {
				index.putIfAbsent(asset.assetId(), asset);
			}
		}
		this.packs = List.copyOf(merged);
		this.byAssetId = Map.copyOf(index);
		this.loaded = true;
	}

	public List<StickerPack> packs(Path libraryRoot) {
		ensureLoaded(libraryRoot);
		return this.packs;
	}

	public TexId resolveTextureByAssetId(Path libraryRoot, String assetId, SbClipTexturePlayer player) {
		if (assetId == null || assetId.isBlank()) {
			return null;
		}
		String trimmed = assetId.trim();
		if (trimmed.startsWith("res:")) {
			return McCompat.tryParseTexId(trimmed.substring("res:".length()));
		}
		ensureLoaded(libraryRoot);
		StickerAsset asset = this.byAssetId.get(trimmed);
		if (asset == null) {
			asset = CustomAssetCatalog.resolveLocalSticker(libraryRoot, trimmed).orElse(null);
		}
		return asset != null && player != null ? player.customAssetTextureId(asset) : null;
	}

	public byte[] readAssetBytes(Path libraryRoot, String assetId) {
		if (assetId == null || assetId.isBlank()) {
			return null;
		}
		String trimmed = assetId.trim();
		if (trimmed.startsWith("res:")) {
			TexId id = McCompat.tryParseTexId(trimmed.substring("res:".length()));
			Minecraft mc = Minecraft.getInstance();
			if (id != null && mc != null && mc.getResourceManager() != null) {
				Optional<Resource> res = McCompat.getResource(mc.getResourceManager(), id);
				if (res.isPresent()) {
					try (InputStream in = res.get().open()) {
						return in.readAllBytes();
					} catch (IOException ignored) {
						return null;
					}
				}
			}
			return null;
		}
		ensureLoaded(libraryRoot);
		StickerAsset asset = this.byAssetId.get(trimmed);
		if (asset == null) {
			asset = CustomAssetCatalog.resolveLocalSticker(libraryRoot, trimmed).orElse(null);
		}
		if (asset == null) {
			return null;
		}
		try {
			return CustomAssetCatalog.readStickerBytes(asset);
		} catch (IOException ignored) {
			return null;
		}
	}

	private static List<StickerPack> discoverResourcePacks() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getResourceManager() == null) {
			return List.of();
		}
		ResourceManager rm = mc.getResourceManager();
		//? if >=1.21.11 {
		Map<Identifier, Resource> resources = rm.listResources(
				"journal_included/stickers",
				id -> id.getPath().toLowerCase(Locale.ROOT).endsWith(".png"));
		//? } else {
		/*Map<ResourceLocation, Resource> resources = rm.listResources(
				"journal_included/stickers",
				id -> id.getPath().toLowerCase(Locale.ROOT).endsWith(".png"));*/
		//? }
		if (resources.isEmpty()) {
			return List.of();
		}

		Map<String, List<StickerAsset>> grouped = new LinkedHashMap<>();
		Map<String, ResourcePackMeta> metas = new HashMap<>();

		List<TexId> sortedIds = resources.keySet().stream()
				.map(TexId::new)
				.sorted(Comparator.comparing(TexId::toString))
				.toList();

		for (TexId texId : sortedIds) {
			String path = texId.raw().getPath();
			if (!path.startsWith(RESOURCE_PREFIX)) {
				continue;
			}
			String rel = path.substring(RESOURCE_PREFIX.length());
			int slash = rel.indexOf('/');
			String ns = texId.raw().getNamespace();
			String groupKey;
			String filePart;
			if (slash > 0 && slash < rel.length() - 1) {
				String packSlug = rel.substring(0, slash);
				groupKey = "res:" + ns + ":" + packSlug;
				filePart = rel.substring(slash + 1);
				if (!metas.containsKey(groupKey)) {
					TexId metaId = McCompat.texId(ns, RESOURCE_PREFIX + packSlug + "/pack.json");
					metas.put(groupKey, readResourcePackMeta(rm, metaId));
				}
			} else {
				groupKey = "res:" + ns;
				filePart = rel;
			}

			String stem = filePart;
			int dot = stem.lastIndexOf('.');
			if (dot > 0) {
				stem = stem.substring(0, dot);
			}
			int lastSlash = stem.lastIndexOf('/');
			if (lastSlash >= 0) {
				stem = stem.substring(lastSlash + 1);
			}
			ResourcePackMeta groupMeta = metas.get(groupKey);
			String displayLabel = CustomAssetCatalog.resolveStickerLabel(stem, groupMeta != null ? groupMeta.labels : null);
			StickerAsset asset = new StickerAsset(
					"res:" + texId.toString(),
					displayLabel,
					StickerSourceKind.RESOURCE_LOCATION,
					null,
					"",
					texId.toString());
			grouped.computeIfAbsent(groupKey, k -> new ArrayList<>()).add(asset);
		}

		List<StickerPack> result = new ArrayList<>();
		for (Map.Entry<String, List<StickerAsset>> entry : grouped.entrySet()) {
			if (entry.getValue().isEmpty()) {
				continue;
			}
			String key = entry.getKey();
			ResourcePackMeta meta = metas.get(key);
			String fallbackName;
			String[] parts = key.split(":");
			if (parts.length >= 3) {
				fallbackName = CustomAssetCatalog.prettifyStem(parts[2]);
			} else {
				fallbackName = CustomAssetCatalog.prettifyStem(parts.length >= 2 ? parts[1] : key);
			}
			String displayName = meta != null && meta.name != null && !meta.name.isBlank()
					? meta.name.trim()
					: fallbackName;
			String author = meta != null && meta.author != null ? meta.author.trim() : "";
			result.add(new StickerPack(key, displayName, author, List.copyOf(entry.getValue())));
		}
		return result;
	}

	private static ResourcePackMeta readResourcePackMeta(ResourceManager rm, TexId metaId) {
		Optional<Resource> res = McCompat.getResource(rm, metaId);
		if (res.isEmpty()) {
			return null;
		}
		try (InputStream in = res.get().open()) {
			String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			return GSON.fromJson(json, ResourcePackMeta.class);
		} catch (IOException | JsonParseException ex) {
			LOGGER.warn("Failed to read resource sticker pack metadata {}", metaId, ex);
			return null;
		}
	}

	private static List<StickerPack> discoverAddonPacks() {
		List<StickerPack> out = new ArrayList<>();
		for (StickerPackDescriptor desc : MeltTapeClientMod.addonRegistry().stickerPacks()) {
			if (desc.stickers().isEmpty()) {
				continue;
			}
			List<StickerAsset> assets = new ArrayList<>();
			for (StickerPackDescriptor.StickerEntry entry : desc.stickers()) {
				if (!entry.textureResourceId().isBlank()) {
					assets.add(new StickerAsset(
							"res:" + entry.textureResourceId(),
							entry.displayName(),
							StickerSourceKind.RESOURCE_LOCATION,
							null,
							"",
							entry.textureResourceId()));
				} else if (entry.filePath() != null) {
					assets.add(new StickerAsset(
							"addon:" + desc.packId() + "/" + entry.id(),
							entry.displayName(),
							StickerSourceKind.FILE,
							entry.filePath(),
							"",
							""));
				}
			}
			if (!assets.isEmpty()) {
				out.add(new StickerPack("addon:" + desc.packId(), desc.displayName(), desc.author(), List.copyOf(assets)));
			}
		}
		return out;
	}
}
