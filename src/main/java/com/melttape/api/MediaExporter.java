package com.melttape.api;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Exports a Melt Tape {@code .sbclip} file into an external media format such as MP4 or GIF.
 */
public interface MediaExporter {
	String formatId();

	String fileExtension();

	boolean isAvailable();

	void export(Path sourceSbClip, Path targetFile) throws IOException;
}
