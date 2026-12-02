package com.melttape.core.media;

import com.melttape.api.MediaExporter;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Exports {@code .sbclip} recordings into MP4 or GIF by piping MJPEG frames into FFmpeg stdin.
 */
public final class FfmpegMediaExporter implements MediaExporter {
	private static final Logger LOGGER = LoggerFactory.getLogger("melt_tape");
	private static final long EXPORT_TIMEOUT_SECONDS = 180L;

	public enum Format {
		MP4("mp4", "mp4"),
		GIF("gif", "gif");

		private final String formatId;
		private final String fileExtension;

		Format(String formatId, String fileExtension) {
			this.formatId = formatId;
			this.fileExtension = fileExtension;
		}

		public String formatId() {
			return this.formatId;
		}

		public String fileExtension() {
			return this.fileExtension;
		}
	}

	@FunctionalInterface
	public interface StdinWriter {
		void writeTo(OutputStream out) throws IOException;
	}

	@FunctionalInterface
	public interface ProcessRunner {
		int run(List<String> command, StdinWriter stdinWriter) throws IOException, InterruptedException;
	}

	private final Format format;
	private final Supplier<Optional<Path>> ffmpegSupplier;
	private final ProcessRunner processRunner;

	public FfmpegMediaExporter(Format format, Supplier<Optional<Path>> ffmpegSupplier) {
		this(format, ffmpegSupplier, FfmpegMediaExporter::runSystemProcess);
	}

	public FfmpegMediaExporter(
			Format format,
			Supplier<Optional<Path>> ffmpegSupplier,
			ProcessRunner processRunner) {
		this.format = Objects.requireNonNull(format, "format must not be null");
		this.ffmpegSupplier = Objects.requireNonNull(ffmpegSupplier, "ffmpegSupplier must not be null");
		this.processRunner = Objects.requireNonNull(processRunner, "processRunner must not be null");
	}

	@Override
	public String formatId() {
		return this.format.formatId();
	}

	@Override
	public String fileExtension() {
		return this.format.fileExtension();
	}

	@Override
	public boolean isAvailable() {
		return this.ffmpegSupplier.get().isPresent();
	}

	@Override
	public void export(Path sourceSbClip, Path targetFile) throws IOException {
		Objects.requireNonNull(sourceSbClip, "sourceSbClip must not be null");
		Objects.requireNonNull(targetFile, "targetFile must not be null");

		Path ffmpegPath = this.ffmpegSupplier.get()
				.orElseThrow(() -> new IOException("FFmpeg executable not found"));

		Path parent = targetFile.toAbsolutePath().normalize().getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}

		try (SbClipCodec.SbClipReader reader = new SbClipCodec.SbClipReader(sourceSbClip)) {
			int frameCount = reader.frameCount();
			if (frameCount <= 0) {
				throw new IOException("Cannot export empty .sbclip: " + sourceSbClip);
			}
			int fps = Math.max(1, reader.header().fps());
			List<String> command = buildCommand(ffmpegPath, this.format, fps, targetFile);

			int exitCode;
			try {
				exitCode = this.processRunner.run(command, out -> {
					for (int i = 0; i < frameCount; i++) {
						VideoFrame frame = reader.readFrame(i);
						out.write(frame.jpegBytes());
					}
					out.flush();
				});
			} catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				throw new IOException("FFmpeg export interrupted", ex);
			}

			if (exitCode != 0) {
				throw new IOException("FFmpeg exited with code " + exitCode + " while exporting " + formatId());
			}
		}
	}

	public static List<String> buildCommand(Path ffmpegPath, Format format, int fps, Path targetFile) {
		List<String> cmd = new ArrayList<>();
		cmd.add(ffmpegPath.toString());
		cmd.add("-y");
		cmd.add("-f");
		cmd.add("image2pipe");
		cmd.add("-vcodec");
		cmd.add("mjpeg");
		cmd.add("-framerate");
		cmd.add(Integer.toString(Math.max(1, fps)));
		cmd.add("-i");
		cmd.add("pipe:0");

		if (format == Format.MP4) {
			cmd.add("-c:v");
			cmd.add("libx264");
			cmd.add("-pix_fmt");
			cmd.add("yuv420p");
			cmd.add("-movflags");
			cmd.add("+faststart");
		} else {
			int gifFps = Math.min(15, Math.max(1, fps));
			cmd.add("-vf");
			cmd.add("fps=" + gifFps + ",scale=720:-1:flags=lanczos,split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse");
		}

		cmd.add(targetFile.toAbsolutePath().normalize().toString());
		return cmd;
	}

	private static int runSystemProcess(List<String> command, StdinWriter stdinWriter)
			throws IOException, InterruptedException {
		ProcessBuilder pb = new ProcessBuilder(command);
		pb.redirectErrorStream(true);
		Process process = pb.start();

		Thread drainThread = Thread.ofVirtual().start(() -> {
			try (InputStream in = process.getInputStream()) {
				byte[] buffer = new byte[4096];
				while (in.read(buffer) >= 0) {
					// Drain ffmpeg stdout/stderr to prevent pipe deadlock.
				}
			} catch (IOException ex) {
				LOGGER.debug("Error draining FFmpeg output", ex);
			}
		});

		try (OutputStream stdin = new BufferedOutputStream(process.getOutputStream())) {
			stdinWriter.writeTo(stdin);
		}

		boolean finished = process.waitFor(EXPORT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
		if (!finished) {
			process.destroyForcibly();
			throw new IOException("FFmpeg export timed out after " + EXPORT_TIMEOUT_SECONDS + "s");
		}
		drainThread.join(2000L);
		return process.exitValue();
	}
}
