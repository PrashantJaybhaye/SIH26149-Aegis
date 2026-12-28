package com.aegis.carver;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class EvidenceExport {
    private EvidenceExport() {}

    public static final class PartialExportException extends IOException {
        private final List<Path> copiedPaths;

        private PartialExportException(List<Path> copiedPaths, IOException cause) {
            super("Export stopped after copying " + copiedPaths.size() + " file(s).", cause);
            this.copiedPaths = List.copyOf(copiedPaths);
        }

        public int getCopiedCount() {
            return copiedPaths.size();
        }

        public List<Path> getCopiedPaths() {
            return copiedPaths;
        }
    }

    @FunctionalInterface
    interface PublishCopy {
        void publish(Path temporaryCopy, Path target) throws IOException;
    }

    public static Path copySelected(List<Path> sources, Path destination) throws IOException {
        // No REPLACE_EXISTING or ATOMIC_MOVE: the latter may replace an existing target.
        return copySelected(sources, destination, Files::move);
    }

    static Path copySelected(List<Path> sources, Path destination, PublishCopy publisher) throws IOException {
        Path folder = Files.createDirectories(destination.toAbsolutePath().normalize());
        Map<Path, Path> copies = new LinkedHashMap<>();
        for (Path candidate : sources) {
            Path source = candidate.toAbsolutePath().normalize();
            if (!Files.isRegularFile(source)) throw new IOException("Recovered file not found: " + source);
            Path target = folder.resolve(source.getFileName());
            if (source.equals(target)) continue;
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS) || copies.putIfAbsent(target, source) != null) {
                throw new FileAlreadyExistsException(target.toString());
            }
        }
        List<Path> completed = new ArrayList<>();
        for (var copy : copies.entrySet()) {
            Path temporary = null;
            try {
                temporary = Files.createTempFile(folder, ".aegis-export-", ".part");
                try (var output = Files.newOutputStream(temporary)) {
                    Files.copy(copy.getValue(), output);
                }
                publisher.publish(temporary, copy.getKey());
                completed.add(copy.getKey());
            } catch (IOException error) {
                if (temporary != null) {
                    try {
                        Files.deleteIfExists(temporary);
                    } catch (IOException cleanup) {
                        error.addSuppressed(cleanup);
                    }
                }
                if (!completed.isEmpty()) throw new PartialExportException(completed, error);
                throw error;
            }
        }
        return folder;
    }
}
