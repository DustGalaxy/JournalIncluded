package com.melttape.core.media;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Discovers and installs an FFmpeg executable from user configuration, the Melt Tape managed bin folder, or system PATH.
 */
public final class FfmpegLocator {
	private static final long MAX_FFMPEG_BYTES = 256L * 1024L * 1024L;

	private FfmpegLocator() {
	}

	public record FfmpegDownloadInfo(String platform, String downloadUrl, String archiveFileName) {
	}

	public static String executableName() {
		return isWindows() ? "ffmpeg.exe" : "ffmpeg";
	}

	public static Path managedBinaryPath(Path libraryRoot) {
		if (libraryRoot == null) {
			return Path.of("bin", executableName()).toAbsolutePath();
		}
		return libraryRoot.resolve("bin").resolve(executableName());
	}

	public static Optional<Path> resolve(String configuredPath, Path libraryRoot) {
		if (configuredPath != null && !configuredPath.isBlank()) {
			Path candidate = Path.of(configuredPath.trim());
			if (isAvailable(candidate)) {
				return Optional.of(candidate);
			}
		}

		if (libraryRoot != null) {
			Path managed = managedBinaryPath(libraryRoot);
			if (isAvailable(managed)) {
				return Optional.of(managed);
			}
		}

		return findOnSystemPath(System.getenv("PATH"));
	}

	public static Optional<Path> findOnSystemPath(String pathEnv) {
		if (pathEnv == null || pathEnv.isBlank()) {
			return Optional.empty();
		}
		String exe = executableName();
		String[] entries = pathEnv.split(File.pathSeparator);
		for (String entry : entries) {
			if (entry == null || entry.isBlank()) {
				continue;
			}
			try {
				Path candidate = Path.of(entry.trim()).resolve(exe);
				if (isAvailable(candidate)) {
					return Optional.of(candidate);
				}
			} catch (RuntimeException ignored) {
				// Ignore malformed PATH segments.
			}
		}
		return Optional.empty();
	}

	public static boolean isAvailable(Path executable) {
		if (executable == null || !Files.isRegularFile(executable)) {
			return false;
		}
		return isWindows() || Files.isExecutable(executable);
	}

	public static FfmpegDownloadInfo recommendedDownloadForCurrentOs() {
		if (isWindows()) {
			return new FfmpegDownloadInfo(
					"windows-x64",
					"https://www.gyan.dev/ffmpeg/builds/ffmpeg-release-essentials.zip",
					"ffmpeg-release-essentials.zip");
		}
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		if (os.contains("mac")) {
			return new FfmpegDownloadInfo(
					"macos",
					"https://evermeet.cx/ffmpeg/getrelease/zip",
					"ffmpeg-macos.zip");
		}
		return new FfmpegDownloadInfo(
				"linux-x64",
				"https://johnvansickle.com/ffmpeg/releases/ffmpeg-release-amd64-static.tar.xz",
				"ffmpeg-release-amd64-static.tar.xz");
	}

	public static boolean isFfmpegDropCandidate(Path file) {
		if (file == null || !Files.isRegularFile(file)) {
			return false;
		}
		String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
		if (name.equals("ffmpeg.exe") || name.equals("ffmpeg")) {
			return true;
		}
		if (name.endsWith(".zip")) {
			if (name.contains("ffmpeg")) {
				return true;
			}
			return zipContainsFfmpegBinary(file);
		}
		return false;
	}

	/**
	 * Installs FFmpeg into {@code <libraryRoot>/bin/<ffmpeg>} from either a dropped executable
	 * or a downloaded FFmpeg release {@code .zip} archive (e.g. gyan.dev essentials zip).
	 */
	public static Path installFromDrop(Path droppedFile, Path libraryRoot) throws IOException {
		if (droppedFile == null || !Files.isRegularFile(droppedFile)) {
			throw new IOException("Dropped FFmpeg file does not exist: " + droppedFile);
		}
		Path target = managedBinaryPath(libraryRoot);
		Path parent = target.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}

		String name = droppedFile.getFileName().toString().toLowerCase(Locale.ROOT);
		Path temp = target.resolveSibling(target.getFileName().toString() + ".tmp");
		try {
			if (name.endsWith(".zip")) {
				extractFfmpegFromZip(droppedFile, temp);
			} else if (name.equals("ffmpeg.exe") || name.equals("ffmpeg")) {
				long size = Files.size(droppedFile);
				if (size <= 0 || size > MAX_FFMPEG_BYTES) {
					throw new IOException("Invalid FFmpeg executable size: " + size);
				}
				Files.copy(droppedFile, temp, StandardCopyOption.REPLACE_EXISTING);
			} else {
				throw new IOException("Unsupported FFmpeg drop file: " + droppedFile.getFileName());
			}
			Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
			if (!isWindows()) {
				target.toFile().setExecutable(true, false);
			}
			return target;
		} catch (IOException ex) {
			Files.deleteIfExists(temp);
			throw ex;
		}
	}

	private static boolean zipContainsFfmpegBinary(Path zipFile) {
		String expected = executableName().toLowerCase(Locale.ROOT);
		try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipFile))) {
			ZipEntry entry;
			while ((entry = zis.getNextEntry()) != null) {
				if (!entry.isDirectory() && isMatchingBinaryEntry(entry.getName(), expected)) {
					return true;
				}
			}
		} catch (IOException ignored) {
			// Not a readable zip archive
		}
		return false;
	}

	private static void extractFfmpegFromZip(Path zipFile, Path outputFile) throws IOException {
		String expected = executableName().toLowerCase(Locale.ROOT);
		try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipFile))) {
			ZipEntry entry;
			while ((entry = zis.getNextEntry()) != null) {
				if (entry.isDirectory()) {
					continue;
				}
				if (isMatchingBinaryEntry(entry.getName(), expected)) {
					long total = 0L;
					byte[] buffer = new byte[16384];
					try (OutputStream out = Files.newOutputStream(outputFile)) {
						int read;
						while ((read = zis.read(buffer)) != -1) {
							total += read;
							if (total > MAX_FFMPEG_BYTES) {
								throw new IOException("FFmpeg binary exceeds safety size limit");
							}
							out.write(buffer, 0, read);
						}
					}
					if (total <= 0L) {
						throw new IOException("FFmpeg binary inside archive is empty");
					}
					return;
				}
			}
		}
		throw new IOException("FFmpeg binary (" + expected + ") not found inside archive: " + zipFile.getFileName());
	}

	private static boolean isMatchingBinaryEntry(String entryName, String expectedFileName) {
		if (entryName == null || entryName.isBlank()) {
			return false;
		}
		String normalized = entryName.replace('\\', '/');
		int slash = normalized.lastIndexOf('/');
		String leaf = slash >= 0 ? normalized.substring(slash + 1) : normalized;
		return leaf.equalsIgnoreCase(expectedFileName);
	}

	private static boolean isWindows() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
	}
}
