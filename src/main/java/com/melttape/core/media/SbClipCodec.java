package com.melttape.core.media;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Binary {@code .sbclip} v1 container codec supporting atomic writes and O(1) indexed random-access seeks.
 *
 * <p>Layout:
 * <ul>
 *   <li>Header (36 bytes): magic {@code 0x4D54434C} ("MTCL"), version(2), flags(2),
 *       width(4), height(4), fps(4), frameCount(4), totalDurationMs(4), indexOffset(8)</li>
 *   <li>Frame stream: repeated {@code [long relativeTimestampMs][int payloadLength][byte[payloadLength]]}</li>
 *   <li>Seek index table at {@code indexOffset}: repeated {@code [long fileOffset][long relativeTimestampMs][int payloadLength]}</li>
 * </ul>
 */
public final class SbClipCodec {
	public static final int MAGIC = 0x4D54434C; // "MTCL"
	public static final short VERSION = 1;
	public static final int HEADER_BYTES = 36;
	public static final int FRAME_HEADER_BYTES = 12; // long relativeTimestampMs + int payloadLength
	public static final int INDEX_ENTRY_BYTES = 20; // long fileOffset + long relativeTimestampMs + int payloadLength

	private SbClipCodec() {
	}

	public record SbClipHeader(
			short version,
			short flags,
			int width,
			int height,
			int fps,
			int frameCount,
			int totalDurationMs,
			long indexOffset) {
	}

	public record SbClipFrameIndexEntry(
			long fileOffset,
			long relativeTimestampMs,
			int payloadLength) {
	}

	public static void write(Path target, int width, int height, int fps, List<VideoFrame> frames)
			throws IOException {
		Objects.requireNonNull(target, "target must not be null");
		Objects.requireNonNull(frames, "frames must not be null");
		if (width <= 0 || height <= 0 || fps <= 0) {
			throw new IllegalArgumentException("width, height, and fps must be positive");
		}

		Path parent = target.toAbsolutePath().normalize().getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		Path tmp = Files.createTempFile(parent, target.getFileName().toString() + ".", ".tmp");

		try {
			int frameCount = frames.size();
			long baseTimestamp = frameCount == 0 ? 0L : frames.get(0).timestampMs();
			List<SbClipFrameIndexEntry> index = new ArrayList<>(frameCount);

			long cursor = HEADER_BYTES;
			long maxRelativeTs = 0L;

			try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
				// Reserve header; we will patch indexOffset and totalDurationMs after writing frames.
				writeHeaderToBuffer(out, (short) 0, width, height, fps, frameCount, 0, HEADER_BYTES);

				for (VideoFrame frame : frames) {
					Objects.requireNonNull(frame, "frame entry must not be null");
					byte[] payload = frame.jpegBytes();
					long relTs = Math.max(0L, frame.timestampMs() - baseTimestamp);
					if (relTs > maxRelativeTs) {
						maxRelativeTs = relTs;
					}
					index.add(new SbClipFrameIndexEntry(cursor, relTs, payload.length));
					out.writeLong(relTs);
					out.writeInt(payload.length);
					out.write(payload);
					cursor += FRAME_HEADER_BYTES + (long) payload.length;
				}

				long indexOffset = cursor;
				for (SbClipFrameIndexEntry entry : index) {
					out.writeLong(entry.fileOffset());
					out.writeLong(entry.relativeTimestampMs());
					out.writeInt(entry.payloadLength());
				}
				out.flush();

				int clampedDuration = maxRelativeTs > Integer.MAX_VALUE
						? Integer.MAX_VALUE
						: (int) maxRelativeTs;

				// Patch header in place with final duration and index offset.
				try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
					ByteBuffer headerBuf = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.BIG_ENDIAN);
					headerBuf.putInt(MAGIC);
					headerBuf.putShort(VERSION);
					headerBuf.putShort((short) 0);
					headerBuf.putInt(width);
					headerBuf.putInt(height);
					headerBuf.putInt(fps);
					headerBuf.putInt(frameCount);
					headerBuf.putInt(clampedDuration);
					headerBuf.putLong(indexOffset);
					headerBuf.flip();
					writeFully(channel, headerBuf, 0L);
				}
			}

			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(tmp);
		}
	}

	public static SbClipHeader readHeader(Path source) throws IOException {
		Objects.requireNonNull(source, "source must not be null");
		try (FileChannel channel = FileChannel.open(source, StandardOpenOption.READ)) {
			return readAndValidateHeader(channel);
		}
	}

	public static List<VideoFrame> readAllFrames(Path source) throws IOException {
		try (SbClipReader reader = new SbClipReader(source)) {
			int count = reader.frameCount();
			List<VideoFrame> frames = new ArrayList<>(count);
			for (int i = 0; i < count; i++) {
				frames.add(reader.readFrame(i));
			}
			return frames;
		}
	}

	private static SbClipHeader readAndValidateHeader(FileChannel channel) throws IOException {
		long fileSize = channel.size();
		if (fileSize < HEADER_BYTES) {
			throw new IOException("Truncated .sbclip header: size=" + fileSize);
		}
		ByteBuffer buf = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.BIG_ENDIAN);
		readFully(channel, buf, 0L);
		buf.flip();

		int magic = buf.getInt();
		if (magic != MAGIC) {
			throw new IOException(String.format("Invalid .sbclip magic: 0x%08X", magic));
		}
		short version = buf.getShort();
		if (version != VERSION) {
			throw new IOException("Unsupported .sbclip version: " + version);
		}
		short flags = buf.getShort();
		int width = buf.getInt();
		int height = buf.getInt();
		int fps = buf.getInt();
		int frameCount = buf.getInt();
		int totalDurationMs = buf.getInt();
		long indexOffset = buf.getLong();

		if (width <= 0 || height <= 0 || fps <= 0 || frameCount < 0 || totalDurationMs < 0) {
			throw new IOException("Invalid .sbclip header values");
		}
		long requiredIndexEnd = indexOffset + (long) frameCount * INDEX_ENTRY_BYTES;
		if (indexOffset < HEADER_BYTES || requiredIndexEnd > fileSize) {
			throw new IOException("Corrupt .sbclip indexOffset/fileSize: indexOffset=" + indexOffset
					+ ", frameCount=" + frameCount + ", fileSize=" + fileSize);
		}

		return new SbClipHeader(version, flags, width, height, fps, frameCount, totalDurationMs, indexOffset);
	}

	private static void writeHeaderToBuffer(
			DataOutputStream out,
			short flags,
			int width,
			int height,
			int fps,
			int frameCount,
			int totalDurationMs,
			long indexOffset) throws IOException {
		out.writeInt(MAGIC);
		out.writeShort(VERSION);
		out.writeShort(flags);
		out.writeInt(width);
		out.writeInt(height);
		out.writeInt(fps);
		out.writeInt(frameCount);
		out.writeInt(totalDurationMs);
		out.writeLong(indexOffset);
	}

	private static void readFully(FileChannel channel, ByteBuffer target, long position) throws IOException {
		long cursor = position;
		while (target.hasRemaining()) {
			int read = channel.read(target, cursor);
			if (read < 0) {
				throw new EOFException("Unexpected EOF while reading .sbclip at offset " + cursor);
			}
			cursor += read;
		}
	}

	private static void writeFully(FileChannel channel, ByteBuffer src, long position) throws IOException {
		long cursor = position;
		while (src.hasRemaining()) {
			int written = channel.write(src, cursor);
			cursor += written;
		}
	}

	/**
	 * Random-access reader for {@code .sbclip} files using the trailing seek index table.
	 */
	public static final class SbClipReader implements AutoCloseable {
		private final FileChannel channel;
		private final SbClipHeader header;
		private final List<SbClipFrameIndexEntry> index;

		public SbClipReader(Path source) throws IOException {
			Objects.requireNonNull(source, "source must not be null");
			FileChannel opened = FileChannel.open(source, StandardOpenOption.READ);
			try {
				this.header = readAndValidateHeader(opened);
				this.index = loadAndValidateIndex(opened, this.header);
				this.channel = opened;
			} catch (IOException | RuntimeException ex) {
				opened.close();
				throw ex;
			}
		}

		private static List<SbClipFrameIndexEntry> loadAndValidateIndex(
				FileChannel channel,
				SbClipHeader header) throws IOException {
			int count = header.frameCount();
			List<SbClipFrameIndexEntry> entries = new ArrayList<>(count);
			if (count == 0) {
				return entries;
			}

			ByteBuffer indexBuf = ByteBuffer.allocate(count * INDEX_ENTRY_BYTES).order(ByteOrder.BIG_ENDIAN);
			readFully(channel, indexBuf, header.indexOffset());
			indexBuf.flip();

			for (int i = 0; i < count; i++) {
				long fileOffset = indexBuf.getLong();
				long relTs = indexBuf.getLong();
				int payloadLen = indexBuf.getInt();
				if (fileOffset < HEADER_BYTES
						|| relTs < 0L
						|| payloadLen <= 0
						|| fileOffset + FRAME_HEADER_BYTES + (long) payloadLen > header.indexOffset()) {
					throw new IOException("Corrupt .sbclip index entry at slot " + i);
				}
				entries.add(new SbClipFrameIndexEntry(fileOffset, relTs, payloadLen));
			}
			return entries;
		}

		public SbClipHeader header() {
			return this.header;
		}

		public int frameCount() {
			return this.index.size();
		}

		public SbClipFrameIndexEntry indexEntry(int frameIndex) {
			return this.index.get(frameIndex);
		}

		public VideoFrame readFrame(int frameIndex) throws IOException {
			if (frameIndex < 0 || frameIndex >= this.index.size()) {
				throw new IndexOutOfBoundsException("frameIndex=" + frameIndex + ", count=" + this.index.size());
			}
			SbClipFrameIndexEntry entry = this.index.get(frameIndex);
			ByteBuffer frameBuf = ByteBuffer.allocate(FRAME_HEADER_BYTES + entry.payloadLength())
					.order(ByteOrder.BIG_ENDIAN);
			readFully(this.channel, frameBuf, entry.fileOffset());
			frameBuf.flip();

			long storedTs = frameBuf.getLong();
			int storedLen = frameBuf.getInt();
			if (storedLen != entry.payloadLength()) {
				throw new IOException("Frame length mismatch at frame " + frameIndex);
			}
			byte[] payload = new byte[storedLen];
			frameBuf.get(payload);
			return new VideoFrame(storedTs, this.header.width(), this.header.height(), payload);
		}

		/**
		 * Binary-searches the seek index for the latest frame with {@code relativeTimestampMs <= targetMs}.
		 * Returns {@code -1} if the clip has zero frames.
		 */
		public int findFrameIndexAtTime(long targetMs) {
			if (this.index.isEmpty()) {
				return -1;
			}
			if (targetMs <= 0L) {
				return 0;
			}
			int lo = 0;
			int hi = this.index.size() - 1;
			int best = 0;
			while (lo <= hi) {
				int mid = (lo + hi) >>> 1;
				long midTs = this.index.get(mid).relativeTimestampMs();
				if (midTs <= targetMs) {
					best = mid;
					lo = mid + 1;
				} else {
					hi = mid - 1;
				}
			}
			return best;
		}

		@Override
		public void close() throws IOException {
			this.channel.close();
		}
	}
}
