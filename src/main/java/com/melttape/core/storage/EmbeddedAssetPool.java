package com.melttape.core.storage;

import com.melttape.core.scrapbook.CanvasBook;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.ScrapbookPage;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

/**
 * Shared content-addressed embedded asset pool ({@code ~/MeltTape/embedded/<sha256>.png}).
 * Deduplicates assets across all stories, enforces resolution caps (256px stickers / 512px frames-badges),
 * uses lossless 8-bit indexed PNG for pixel art (&le; 256 unique colors), supports 3-tier fallback + auto-heal,
 * and garbage-collects unreferenced hashes when stories are deleted.
 */
public final class EmbeddedAssetPool {
	public static final int MAX_STICKER_DIM = 256;
	public static final int MAX_FRAME_BADGE_DIM = 512;

	private final Path embeddedDir;

	public EmbeddedAssetPool(Path embeddedDir) {
		this.embeddedDir = embeddedDir.toAbsolutePath().normalize();
	}

	public Path embeddedDir() {
		return this.embeddedDir;
	}

	public static boolean isValidHash(String hash) {
		if (hash == null || hash.length() != 64) {
			return false;
		}
		for (int i = 0; i < hash.length(); i++) {
			char c = hash.charAt(i);
			boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
			if (!hex) {
				return false;
			}
		}
		return true;
	}

	public Path pathForHash(String hash) {
		if (!isValidHash(hash)) {
			throw new IllegalArgumentException("Invalid SHA-256 hash: " + hash);
		}
		return this.embeddedDir.resolve(hash + ".png");
	}

	/**
	 * Optimizes (caps dimensions + 8-bit indexed PNG when &le; 256 colors) and stores image bytes
	 * into {@code embedded/<sha256>.png}. Returns the lowercase 64-char SHA-256 hash.
	 */
	public String storeImageBytes(byte[] rawPngBytes, int maxDim) throws IOException {
		if (rawPngBytes == null || rawPngBytes.length == 0) {
			throw new IOException("Empty image bytes");
		}
		BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(rawPngBytes));
		if (decoded == null) {
			throw new IOException("Unsupported or corrupt image data");
		}
		return storeBufferedImage(decoded, maxDim);
	}

	public String storeImageFile(Path sourceFile, int maxDim) throws IOException {
		return storeImageBytes(Files.readAllBytes(sourceFile), maxDim);
	}

	public String storeBufferedImage(BufferedImage source, int maxDim) throws IOException {
		BufferedImage resized = scaleDownIfNeeded(source, Math.max(16, maxDim));
		byte[] optimizedPng = encodeOptimizedPng(resized);
		String hash = sha256Hex(optimizedPng);
		Path target = pathForHash(hash);
		if (!Files.isRegularFile(target)) {
			Files.createDirectories(this.embeddedDir);
			Path tmp = Files.createTempFile(this.embeddedDir, hash.substring(0, 12) + ".", ".tmp");
			try {
				Files.write(tmp, optimizedPng);
				Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
			} finally {
				Files.deleteIfExists(tmp);
			}
		}
		return hash;
	}

	/**
	 * 3-tier resolution with auto-heal:
	 * <ol>
	 *   <li>Read {@code embedded/<sha256>.png} if present.</li>
	 *   <li>If missing, try {@code fallbackSourceBytes} (catalog/ZIP/resource pack) and auto-heal into {@code embedded/}.</li>
	 *   <li>Otherwise return {@link Optional#empty()} so caller renders a safe placeholder.</li>
	 * </ol>
	 */
	public Optional<Path> resolveOrHeal(
			String embeddedHash,
			Supplier<byte[]> fallbackSourceBytes,
			int maxDim) {
		if (isValidHash(embeddedHash)) {
			Path direct = pathForHash(embeddedHash);
			if (Files.isRegularFile(direct)) {
				return Optional.of(direct);
			}
		}
		if (fallbackSourceBytes != null) {
			try {
				byte[] bytes = fallbackSourceBytes.get();
				if (bytes != null && bytes.length > 0) {
					String healedHash = storeImageBytes(bytes, maxDim);
					return Optional.of(pathForHash(healedHash));
				}
			} catch (IOException | RuntimeException ignored) {
				// Fall through to safe placeholder
			}
		}
		return Optional.empty();
	}

	/**
	 * Removes all {@code embedded/*.png} files not referenced by any remaining Story Book or Entry Book.
	 */
	public int garbageCollect(CrossInstanceLibrary library) throws IOException {
		if (!Files.isDirectory(this.embeddedDir)) {
			return 0;
		}
		Set<String> referenced = collectReferencedHashes(library);
		int deleted = 0;
		try (Stream<Path> files = Files.list(this.embeddedDir)) {
			for (Path file : files.toList()) {
				String name = file.getFileName().toString();
				if (!name.endsWith(".png")) {
					continue;
				}
				String hash = name.substring(0, name.length() - 4);
				if (!referenced.contains(hash)) {
					if (Files.deleteIfExists(file)) {
						deleted++;
					}
				}
			}
		}
		return deleted;
	}

	public static Set<String> collectReferencedHashes(CrossInstanceLibrary library) {
		Set<String> refs = new HashSet<>();
		if (library == null) {
			return refs;
		}
		try {
			for (StoryCollection story : library.loadStories()) {
				if (story != null && story.id != null && !story.id.isBlank()) {
					try {
						extractBookHashes(library.loadStoryBook(story), refs);
					} catch (IOException | RuntimeException ignored) {
						// Skip unreadable story
					}
				}
			}
		} catch (IOException | RuntimeException ignored) {
			// Skip if stories file missing
		}
		try {
			for (ScrapbookEntryMetadata entry : library.listAllEntries()) {
				if (entry != null && entry.id != null && !entry.id.isBlank()) {
					try {
						extractBookHashes(library.loadBook(entry.id), refs);
					} catch (IOException | RuntimeException ignored) {
						// Skip unreadable entry book
					}
				}
			}
		} catch (IOException | RuntimeException ignored) {
			// Skip if entries dir missing
		}
		return refs;
	}

	private static void extractBookHashes(CanvasBook book, Set<String> out) {
		if (book == null || book.pages == null) {
			return;
		}
		for (ScrapbookPage page : book.pages) {
			if (page == null || page.widgets == null) {
				continue;
			}
			for (CanvasWidget w : page.widgets) {
				if (w == null || w.properties == null) {
					continue;
				}
				addIfHash(w.properties.get("embeddedHash"), out);
				addIfHash(w.properties.get("frameEmbeddedHash"), out);
				addIfHash(w.properties.get("badgeEmbeddedHash"), out);
			}
		}
	}

	private static void addIfHash(String candidate, Set<String> out) {
		if (isValidHash(candidate)) {
			out.add(candidate);
		}
	}

	static BufferedImage scaleDownIfNeeded(BufferedImage src, int maxDim) {
		int w = src.getWidth();
		int h = src.getHeight();
		if (w <= maxDim && h <= maxDim) {
			return toArgb(src);
		}
		double scale = Math.min((double) maxDim / w, (double) maxDim / h);
		int nw = Math.max(1, (int) Math.round(w * scale));
		int nh = Math.max(1, (int) Math.round(h * scale));
		BufferedImage dst = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = dst.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
				(w <= 128 && h <= 128)
						? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
						: RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(src, 0, 0, nw, nh, null);
		g.dispose();
		return dst;
	}

	/**
	 * Encodes as lossless 8-bit indexed PNG when the image has &le; 256 unique RGBA colors (pixel art),
	 * otherwise encodes as standard 32-bit RGBA PNG.
	 */
	static byte[] encodeOptimizedPng(BufferedImage argbImage) throws IOException {
		int w = argbImage.getWidth();
		int h = argbImage.getHeight();
		int[] pixels = argbImage.getRGB(0, 0, w, h, null, 0, w);

		Map<Integer, Integer> palette = new LinkedHashMap<>();
		boolean fitsIndexed = true;
		for (int px : pixels) {
			int normalized = ((px >>> 24) == 0) ? 0x00000000 : px;
			if (!palette.containsKey(normalized)) {
				if (palette.size() >= 256) {
					fitsIndexed = false;
					break;
				}
				palette.put(normalized, palette.size());
			}
		}

		BufferedImage toWrite = argbImage;
		if (fitsIndexed && !palette.isEmpty()) {
			int size = palette.size();
			byte[] r = new byte[size];
			byte[] g = new byte[size];
			byte[] b = new byte[size];
			byte[] a = new byte[size];
			int idx = 0;
			for (int argb : palette.keySet()) {
				a[idx] = (byte) ((argb >>> 24) & 0xFF);
				r[idx] = (byte) ((argb >>> 16) & 0xFF);
				g[idx] = (byte) ((argb >>> 8) & 0xFF);
				b[idx] = (byte) (argb & 0xFF);
				idx++;
			}
			IndexColorModel cm = new IndexColorModel(8, size, r, g, b, a);
			BufferedImage indexed = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_INDEXED, cm);
			byte[] rasterData = new byte[pixels.length];
			for (int i = 0; i < pixels.length; i++) {
				int normalized = ((pixels[i] >>> 24) == 0) ? 0x00000000 : pixels[i];
				rasterData[i] = (byte) (int) palette.get(normalized);
			}
			indexed.getRaster().setDataElements(0, 0, w, h, rasterData);
			toWrite = indexed;
		}

		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		if (!ImageIO.write(toWrite, "png", baos)) {
			throw new IOException("No PNG ImageIO writer available");
		}
		return baos.toByteArray();
	}

	private static BufferedImage toArgb(BufferedImage src) {
		if (src.getType() == BufferedImage.TYPE_INT_ARGB) {
			return src;
		}
		BufferedImage copy = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = copy.createGraphics();
		g.drawImage(src, 0, 0, null);
		g.dispose();
		return copy;
	}

	private static String sha256Hex(byte[] bytes) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] digest = md.digest(bytes);
			StringBuilder sb = new StringBuilder(64);
			for (byte b : digest) {
				sb.append(String.format("%02x", b));
			}
			return sb.toString();
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 not available", ex);
		}
	}
}
