package com.aegis.carver;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class EvidenceExport {
    private EvidenceExport() {}

    public static Path copySelected(List<Path> sources, Path destination) throws IOException {
        Path folder = Files.createDirectories(destination.toAbsolutePath().normalize());
        Map<Path, Path> copies = new LinkedHashMap<>();
        for (Path candidate : sources) {
            Path source = candidate.toAbsolutePath().normalize();
            if (!Files.isRegularFile(source)) throw new IOException("Recovered file not found: " + source);
            Path target = folder.resolve(source.getFileName());
            if (source.equals(target)) continue;
            if (Files.exists(target) || copies.putIfAbsent(target, source) != null) {
                throw new FileAlreadyExistsException(target.toString());
            }
        }
        for (var copy : copies.entrySet()) Files.copy(copy.getValue(), copy.getKey());
        return folder;
    }
}
