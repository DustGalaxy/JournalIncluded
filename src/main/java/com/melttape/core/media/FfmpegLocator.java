package com.melttape.core.media;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

/**
 * Discovers an FFmpeg executable from user configuration, the Melt Tape managed bin folder, or system PATH.
 */
public final class FfmpegLocator {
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

	private static boolean isWindows() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
	}
}
