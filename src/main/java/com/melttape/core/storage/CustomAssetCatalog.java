package com.melttape.core.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.melttape.core.scrapbook.ItemBadgeStyle;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Pure-Java discovery utility for user-supplied PNG stickers, photo frames,
 * and folder/ZIP sticker packs inside {@code ~/MeltTape/assets/stickers/} and {@code ~/MeltTape/assets/frames/}.
 */
public final class CustomAssetCatalog {
	private static final Gson GSON = new Gson();
	private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final long BADGE_CACHE_TTL_MS = 2_000L;
	private static final ConcurrentHashMap<Path, CachedBadges> BADGE_CACHE = new ConcurrentHashMap<>();

	private record CachedBadges(long expiresAtMs, List<ItemBadgeStyle> styles) {
	}

	public static void invalidateCache() {
		BADGE_CACHE.clear();
	}

	public record CustomAsset(String id, String displayName, Path filePath) {
	}

	public enum StickerSourceKind {
		FILE,
		ZIP_ENTRY,
		RESOURCE_LOCATION
	}

	public record StickerAsset(
			String assetId,
			String displayName,
			StickerSourceKind sourceKind,
			Path fileOrZipPath,
			String zipEntryName,
			String resourceId) {
	}

	public record StickerPack(
			String id,
			String displayName,
			String author,
			List<StickerAsset> stickers) {
	}

	private static final class PackMeta {
		String name;
		String author;
		Map<String, String> labels;
	}

	private static final class BadgeStyleMeta {
		String name;
		Boolean usePaperColors;
		String bgColor;
		String borderColor;
		String accentColor;
		String textColor;
		Boolean textShadow;
		String decoration;
		Boolean iconSlotBg;
		String texture;
	}

	private CustomAssetCatalog() {
	}

	public static List<CustomAsset> listStickers(Path libraryRoot) {
		if (libraryRoot == null) {
			return List.of();
		}
		return listPngDirectory(libraryRoot.resolve("assets").resolve("stickers"));
	}

	public static List<CustomAsset> listFrames(Path libraryRoot) {
		if (libraryRoot == null) {
			return List.of();
		}
		return listPngDirectory(libraryRoot.resolve("assets").resolve("frames"));
	}

	public static List<ItemBadgeStyle> listCustomBadgeStyles(Path libraryRoot) {
		if (libraryRoot == null) {
			return List.of();
		}
		Path badgesDir = libraryRoot.resolve("assets").resolve("badges").toAbsolutePath().normalize();
		long now = System.currentTimeMillis();
		CachedBadges cached = BADGE_CACHE.get(badgesDir);
		if (cached != null && now < cached.expiresAtMs()) {
			return cached.styles();
		}
		if (!Files.isDirectory(badgesDir)) {
			BADGE_CACHE.put(badgesDir, new CachedBadges(now + BADGE_CACHE_TTL_MS, List.of()));
			return List.of();
		}

		List<Path> jsonFiles;
		try (Stream<Path> stream = Files.list(badgesDir)) {
			jsonFiles = stream
					.filter(Files::isRegularFile)
					.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
					.sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
					.toList();
		} catch (IOException ex) {
			return List.of();
		}

		List<ItemBadgeStyle> styles = new ArrayList<>();
		Set<String> referencedTextures = new HashSet<>();

		for (Path jsonPath : jsonFiles) {
			String fileName = jsonPath.getFileName().toString();
			String stem = fileName.substring(0, fileName.length() - 5);
			if (!isSafeAssetId(stem)) {
				continue;
			}
			BadgeStyleMeta meta = readBadgeStyleMeta(jsonPath);
			if (meta == null) {
				continue;
			}
			Path texturePath = null;
			if (meta.texture != null && !meta.texture.isBlank()) {
				String texName = meta.texture.trim();
				if (isSafeAssetId(texName) && texName.toLowerCase(Locale.ROOT).endsWith(".png")) {
					Path candidate = badgesDir.resolve(texName).normalize();
					if (candidate.startsWith(badgesDir) && Files.isRegularFile(candidate)) {
						texturePath = candidate;
						referencedTextures.add(texName.toLowerCase(Locale.ROOT));
					}
				}
			}
			String displayName = meta.name != null && !meta.name.isBlank()
					? meta.name.trim()
					: prettifyStem(stem);
			boolean usePaper = meta.usePaperColors != null && meta.usePaperColors;
			int bg = ItemBadgeStyle.parseArgbHex(meta.bgColor, 0xEE1E293B);
			int border = ItemBadgeStyle.parseArgbHex(meta.borderColor, 0xFF64748B);
			int accent = ItemBadgeStyle.parseArgbHex(meta.accentColor, 0xFF38BDF8);
			int defaultText = ItemBadgeStyle.isDarkColor(bg) ? 0xFFF8FAFC : 0xFF1E293B;
			int text = ItemBadgeStyle.parseArgbHex(meta.textColor, defaultText);
			boolean shadow = meta.textShadow != null ? meta.textShadow : ItemBadgeStyle.isDarkColor(bg);
			String decoration = ItemBadgeStyle.sanitizeDecoration(meta.decoration);
			boolean slotBg = meta.iconSlotBg != null && meta.iconSlotBg;

			styles.add(new ItemBadgeStyle(
					"custom:" + stem,
					displayName,
					"",
					usePaper,
					bg,
					border,
					accent,
					text,
					shadow,
					decoration,
					slotBg,
					texturePath));
		}

		// Standalone .png files inside badges/ not claimed by a .json descriptor
		for (CustomAsset png : listPngDirectory(badgesDir)) {
			String pngName = png.filePath().getFileName().toString().toLowerCase(Locale.ROOT);
			if (referencedTextures.contains(pngName)) {
				continue;
			}
			styles.add(new ItemBadgeStyle(
					"custom:" + png.id(),
					png.displayName(),
					"",
					true,
					0xFFFFFFFF,
					0xFFD8CCB0,
					0xFF38BDF8,
					0xFF2A241E,
					false,
					ItemBadgeStyle.DEC_NONE,
					false,
					png.filePath()));
		}
		List<ItemBadgeStyle> result = List.copyOf(styles);
		BADGE_CACHE.put(badgesDir, new CachedBadges(System.currentTimeMillis() + BADGE_CACHE_TTL_MS, result));
		return result;
	}

	public static ItemBadgeStyle saveCustomBadgeStyle(Path libraryRoot, ItemBadgeStyle style) throws IOException {
		if (libraryRoot == null || style == null) {
			throw new IllegalArgumentException("libraryRoot and style must not be null");
		}
		Path badgesDir = libraryRoot.resolve("assets").resolve("badges").toAbsolutePath().normalize();
		Files.createDirectories(badgesDir);

		String baseSlug = ItemBadgeStyle.slugify(style.displayName());
		String slug = baseSlug;
		int suffix = 2;
		while (Files.exists(badgesDir.resolve(slug + ".json"))) {
			slug = baseSlug + "_" + suffix;
			suffix++;
		}
		Path target = badgesDir.resolve(slug + ".json").normalize();
		if (!target.startsWith(badgesDir)) {
			throw new IOException("Badge style path escapes badges directory");
		}

		BadgeStyleMeta meta = new BadgeStyleMeta();
		meta.name = style.displayName();
		meta.usePaperColors = style.usePaperColors();
		meta.bgColor = ItemBadgeStyle.formatArgbHex(style.bgColor());
		meta.borderColor = ItemBadgeStyle.formatArgbHex(style.borderColor());
		meta.accentColor = ItemBadgeStyle.formatArgbHex(style.accentColor());
		meta.textColor = ItemBadgeStyle.formatArgbHex(style.textColor());
		meta.textShadow = style.textShadow();
		meta.decoration = style.decoration();
		meta.iconSlotBg = style.iconSlotBg();
		if (style.customTexturePath() != null && style.customTexturePath().getParent() != null
				&& style.customTexturePath().getParent().toAbsolutePath().normalize().equals(badgesDir)) {
			meta.texture = style.customTexturePath().getFileName().toString();
		}

		Path tmp = Files.createTempFile(badgesDir, slug + ".", ".tmp");
		try {
			Files.writeString(tmp, PRETTY_GSON.toJson(meta), StandardCharsets.UTF_8);
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(tmp);
		}
		BADGE_CACHE.remove(badgesDir);

		return new ItemBadgeStyle(
				"custom:" + slug,
				style.displayName(),
				"",
				style.usePaperColors(),
				style.bgColor(),
				style.borderColor(),
				style.accentColor(),
				style.textColor(),
				style.textShadow(),
				style.decoration(),
				style.iconSlotBg(),
				style.customTexturePath());
	}

	private static BadgeStyleMeta readBadgeStyleMeta(Path jsonPath) {
		try {
			String raw = Files.readString(jsonPath, StandardCharsets.UTF_8);
			if (raw == null || raw.isBlank()) {
				return null;
			}
			return GSON.fromJson(raw, BadgeStyleMeta.class);
		} catch (IOException | JsonParseException ex) {
			return null;
		}
	}

	public static List<StickerPack> listLocalStickerPacks(Path libraryRoot) {
		if (libraryRoot == null) {
			return List.of();
		}
		Path stickersDir = libraryRoot.resolve("assets").resolve("stickers");
		if (!Files.isDirectory(stickersDir)) {
			return List.of();
		}

		List<StickerPack> packs = new ArrayList<>();

		// 1. Loose PNGs directly in stickers/ -> backwards-compatible "custom" pack
		List<CustomAsset> loosePngs = listPngDirectory(stickersDir);
		if (!loosePngs.isEmpty()) {
			List<StickerAsset> looseAssets = loosePngs.stream()
					.map(a -> new StickerAsset(
							a.id(),
							a.displayName(),
							StickerSourceKind.FILE,
							a.filePath(),
							"",
							""))
					.toList();
			packs.add(new StickerPack("custom", "Custom", "", looseAssets));
		}

		// 2. Subfolder packs + .zip archives inside stickers/
		List<Path> children;
		try (Stream<Path> stream = Files.list(stickersDir)) {
			children = stream
					.sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
					.toList();
		} catch (IOException ex) {
			return packs;
		}

		for (Path child : children) {
			if (Files.isDirectory(child)) {
				loadDirectoryPack(child).ifPresent(packs::add);
			} else if (Files.isRegularFile(child)
					&& child.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
				loadZipPack(child).ifPresent(packs::add);
			}
		}
		return List.copyOf(packs);
	}

	public static Optional<StickerAsset> resolveLocalSticker(Path libraryRoot, String assetId) {
		if (libraryRoot == null || assetId == null || assetId.isBlank()) {
			return Optional.empty();
		}
		Path stickersDir = libraryRoot.resolve("assets").resolve("stickers").toAbsolutePath().normalize();
		String trimmed = assetId.trim();

		if (trimmed.startsWith("pack:")) {
			String rest = trimmed.substring("pack:".length());
			int slash = rest.indexOf('/');
			if (slash <= 0 || slash >= rest.length() - 1) {
				return Optional.empty();
			}
			String folder = rest.substring(0, slash);
			String stem = rest.substring(slash + 1);
			if (!isSafeAssetId(folder) || !isSafeAssetId(stem)) {
				return Optional.empty();
			}
			Path png = stickersDir.resolve(folder).resolve(stem + ".png").normalize();
			if (!png.startsWith(stickersDir) || !Files.isRegularFile(png)) {
				return Optional.empty();
			}
			return Optional.of(new StickerAsset(trimmed, prettifyStem(stem), StickerSourceKind.FILE, png, "", ""));
		}

		if (trimmed.startsWith("zip:")) {
			String rest = trimmed.substring("zip:".length());
			int slash = rest.indexOf('/');
			if (slash <= 0 || slash >= rest.length() - 1) {
				return Optional.empty();
			}
			String zipName = rest.substring(0, slash);
			String entryPath = rest.substring(slash + 1);
			if (!isSafeAssetId(zipName)
					|| !zipName.toLowerCase(Locale.ROOT).endsWith(".zip")
					|| !isSafeZipEntryName(entryPath)
					|| !entryPath.toLowerCase(Locale.ROOT).endsWith(".png")) {
				return Optional.empty();
			}
			Path zipPath = stickersDir.resolve(zipName).normalize();
			if (!zipPath.startsWith(stickersDir) || !Files.isRegularFile(zipPath)) {
				return Optional.empty();
			}
			return Optional.of(new StickerAsset(
					trimmed, prettifyPathStem(entryPath), StickerSourceKind.ZIP_ENTRY, zipPath, entryPath, ""));
		}

		if (!isSafeAssetId(trimmed)) {
			return Optional.empty();
		}
		Path loose = stickersDir.resolve(trimmed + ".png").normalize();
		if (!loose.startsWith(stickersDir) || !Files.isRegularFile(loose)) {
			return Optional.empty();
		}
		return Optional.of(new StickerAsset(trimmed, prettifyStem(trimmed), StickerSourceKind.FILE, loose, "", ""));
	}

	public static byte[] readStickerBytes(StickerAsset asset) throws IOException {
		if (asset == null || asset.fileOrZipPath() == null) {
			throw new IOException("Sticker asset has no readable file or archive");
		}
		return switch (asset.sourceKind()) {
			case FILE -> Files.readAllBytes(asset.fileOrZipPath());
			case ZIP_ENTRY -> {
				if (!isSafeZipEntryName(asset.zipEntryName())) {
					throw new IOException("Unsafe zip entry: " + asset.zipEntryName());
				}
				try (ZipFile zipFile = new ZipFile(asset.fileOrZipPath().toFile())) {
					ZipEntry entry = zipFile.getEntry(asset.zipEntryName());
					if (entry == null || entry.isDirectory()) {
						throw new IOException("Missing zip entry: " + asset.zipEntryName());
					}
					try (InputStream in = zipFile.getInputStream(entry)) {
						yield in.readAllBytes();
					}
				}
			}
			case RESOURCE_LOCATION -> throw new IOException("Resource location stickers must be loaded via ResourceManager");
		};
	}

	public static Optional<CustomAsset> findById(List<CustomAsset> assets, String id) {
		if (assets == null || id == null || id.isBlank()) {
			return Optional.empty();
		}
		String needle = id.trim();
		for (CustomAsset asset : assets) {
			if (asset.id().equals(needle)) {
				return Optional.of(asset);
			}
		}
		return Optional.empty();
	}

	public static boolean isSafeAssetId(String id) {
		return id != null
				&& !id.isBlank()
				&& !id.contains("..")
				&& !id.contains("/")
				&& !id.contains("\\");
	}

	private static Optional<StickerPack> loadDirectoryPack(Path dir) {
		String dirName = dir.getFileName().toString();
		if (!isSafeAssetId(dirName)) {
			return Optional.empty();
		}
		List<CustomAsset> pngs = listPngDirectory(dir);
		if (pngs.isEmpty()) {
			return Optional.empty();
		}
		PackMeta meta = readPackMetaFile(dir.resolve("pack.json"));
		String displayName = meta != null && meta.name != null && !meta.name.isBlank()
				? meta.name.trim()
				: prettifyStem(dirName);
		String author = meta != null && meta.author != null ? meta.author.trim() : "";

		Map<String, String> labels = meta != null ? meta.labels : null;
		List<StickerAsset> assets = pngs.stream()
				.map(a -> new StickerAsset(
						"pack:" + dirName + "/" + a.id(),
						resolveStickerLabel(a.id(), labels),
						StickerSourceKind.FILE,
						a.filePath(),
						"",
						""))
				.toList();
		return Optional.of(new StickerPack("pack:" + dirName, displayName, author, assets));
	}

	private static Optional<StickerPack> loadZipPack(Path zipPath) {
		String zipFileName = zipPath.getFileName().toString();
		if (!isSafeAssetId(zipFileName)) {
			return Optional.empty();
		}
		try (ZipFile zipFile = new ZipFile(zipPath.toFile())) {
			List<ZipEntry> pngEntries = new ArrayList<>();
			PackMeta packMeta = null;
			String rootMetaCandidate = null;

			Enumeration<? extends ZipEntry> entries = zipFile.entries();
			while (entries.hasMoreElements()) {
				ZipEntry entry = entries.nextElement();
				if (entry.isDirectory()) {
					continue;
				}
				String name = entry.getName();
				if (!isSafeZipEntryName(name)) {
					continue;
				}
				String lower = name.toLowerCase(Locale.ROOT);
				if (lower.equals("pack.json")) {
					packMeta = readPackMetaStream(zipFile, entry);
				} else if (lower.endsWith("/pack.json") && name.indexOf('/') == name.lastIndexOf('/') && rootMetaCandidate == null) {
					rootMetaCandidate = name;
				} else if (lower.endsWith(".png")) {
					pngEntries.add(entry);
				}
			}

			if (packMeta == null && rootMetaCandidate != null) {
				ZipEntry nestedMeta = zipFile.getEntry(rootMetaCandidate);
				if (nestedMeta != null && isSingleTopLevelRoot(pngEntries, rootMetaCandidate)) {
					packMeta = readPackMetaStream(zipFile, nestedMeta);
				}
			}

			if (pngEntries.isEmpty()) {
				return Optional.empty();
			}

			pngEntries.sort(Comparator.comparing(e -> e.getName().toLowerCase(Locale.ROOT)));
			String baseStem = zipFileName.substring(0, zipFileName.length() - 4);
			String displayName = packMeta != null && packMeta.name != null && !packMeta.name.isBlank()
					? packMeta.name.trim()
					: prettifyStem(baseStem);
			String author = packMeta != null && packMeta.author != null ? packMeta.author.trim() : "";

			Path normalizedZip = zipPath.toAbsolutePath().normalize();
			Map<String, String> labels = packMeta != null ? packMeta.labels : null;
			List<StickerAsset> assets = pngEntries.stream()
					.map(e -> new StickerAsset(
							"zip:" + zipFileName + "/" + e.getName(),
							resolveStickerLabel(extractPathStem(e.getName()), labels),
							StickerSourceKind.ZIP_ENTRY,
							normalizedZip,
							e.getName(),
							""))
					.toList();
			return Optional.of(new StickerPack("zip:" + zipFileName, displayName, author, assets));
		} catch (IOException ex) {
			return Optional.empty();
		}
	}

	private static boolean isSingleTopLevelRoot(List<ZipEntry> pngEntries, String metaPath) {
		int slash = metaPath.indexOf('/');
		if (slash <= 0) {
			return false;
		}
		String prefix = metaPath.substring(0, slash + 1);
		for (ZipEntry entry : pngEntries) {
			if (!entry.getName().startsWith(prefix)) {
				return false;
			}
		}
		return !pngEntries.isEmpty();
	}

	private static boolean isSafeZipEntryName(String name) {
		return name != null
				&& !name.isBlank()
				&& !name.startsWith("/")
				&& !name.contains("\\")
				&& !name.contains("..");
	}

	private static PackMeta readPackMetaFile(Path path) {
		if (path == null || !Files.isRegularFile(path)) {
			return null;
		}
		try {
			return parsePackMeta(Files.readString(path, StandardCharsets.UTF_8));
		} catch (IOException ex) {
			return null;
		}
	}

	private static PackMeta readPackMetaStream(ZipFile zipFile, ZipEntry entry) {
		try (InputStream in = zipFile.getInputStream(entry)) {
			String raw = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			return parsePackMeta(raw);
		} catch (IOException ex) {
			return null;
		}
	}

	private static PackMeta parsePackMeta(String json) {
		if (json == null || json.isBlank()) {
			return null;
		}
		try {
			return GSON.fromJson(json, PackMeta.class);
		} catch (JsonParseException ex) {
			return null;
		}
	}

	private static List<CustomAsset> listPngDirectory(Path dir) {
		if (dir == null || !Files.isDirectory(dir)) {
			return List.of();
		}
		try (Stream<Path> stream = Files.list(dir)) {
			return stream
					.filter(Files::isRegularFile)
					.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png"))
					.sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
					.map(p -> {
						String fileName = p.getFileName().toString();
						String id = fileName.substring(0, fileName.length() - 4);
						return new CustomAsset(id, prettifyStem(id), p.toAbsolutePath().normalize());
					})
					.toList();
		} catch (IOException ex) {
			return List.of();
		}
	}

	public static String resolveStickerLabel(String stem, Map<String, String> labels) {
		if (stem != null && labels != null) {
			String custom = labels.get(stem);
			if (custom != null && !custom.isBlank()) {
				return custom.trim();
			}
		}
		return prettifyStem(stem);
	}

	private static String extractPathStem(String entryPath) {
		int slash = entryPath.lastIndexOf('/');
		String fileName = slash >= 0 ? entryPath.substring(slash + 1) : entryPath;
		return fileName.toLowerCase(Locale.ROOT).endsWith(".png")
				? fileName.substring(0, fileName.length() - 4)
				: fileName;
	}

	private static String prettifyPathStem(String entryPath) {
		return prettifyStem(extractPathStem(entryPath));
	}

	public static String prettifyStem(String stem) {
		if (stem == null || stem.isBlank()) {
			return "";
		}
		String pretty = stem.replace('_', ' ').replace('-', ' ').trim();
		return pretty.isEmpty() ? stem : pretty;
	}
}
