package dev.pandasystems.pandalib.hotreload.agent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/**
 * Finds files that appeared or changed under some directories since the last look. It compares modification times
 * rather than using a watch service, which loses track when a build deletes and recreates a directory.
 */
final class FileWatcher {
	private record Stamp(long modified, long size) {
	}

	private final List<Path> roots;
	private final String suffix;
	private final Map<Path, Stamp> seen = new HashMap<>();
	private final Map<Path, Path> initial;

	FileWatcher(List<Path> roots, String suffix) {
		this.roots = roots;
		this.suffix = suffix;
		initial = poll();
	}

	/** The files that were there when watching began, each mapped to its root. */
	Map<Path, Path> initialFiles() {
		return initial;
	}

	/** Changed files, each mapped to the root it is under. */
	Map<Path, Path> poll() {
		Map<Path, Path> changed = new LinkedHashMap<>();
		for (Path root : roots) {
			if (!Files.isDirectory(root)) continue;
			try {
				Files.walkFileTree(root, new SimpleFileVisitor<>() {
					@Override
					public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
						if (file.toString().endsWith(suffix)) {
							Stamp stamp = new Stamp(attributes.lastModifiedTime().toMillis(), attributes.size());
							if (!stamp.equals(seen.put(file, stamp))) changed.put(file, root);
						}
						return FileVisitResult.CONTINUE;
					}

					@Override
					public FileVisitResult visitFileFailed(Path file, IOException error) {
						return FileVisitResult.CONTINUE; // the build is writing
					}
				});
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		return changed;
	}
}
