package com.aegis.carver;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class EvidenceExportTest {
    @TempDir Path temp;

    @Test void selectedFileIsCopiedToChosenFolder() throws Exception {
        Path source = Files.writeString(temp.resolve("sample.txt"), "sample");
        Path chosen = temp.resolve("chosen");
        assertEquals(chosen, EvidenceExport.copySelected(List.of(source), chosen));
        assertEquals("sample", Files.readString(chosen.resolve("sample.txt")));
        assertEquals("sample", Files.readString(source));
        assertEquals(temp, EvidenceExport.copySelected(List.of(source), temp));
    }

    @Test void collisionDoesNotOverwriteOrStartBatch() throws Exception {
        Path first = Files.writeString(temp.resolve("first.txt"), "first");
        Path second = Files.writeString(temp.resolve("second.txt"), "second");
        Path chosen = Files.createDirectory(temp.resolve("chosen"));
        Path existing = Files.writeString(chosen.resolve("second.txt"), "keep");
        assertThrows(FileAlreadyExistsException.class,
                () -> EvidenceExport.copySelected(List.of(first, second), chosen));
        assertFalse(Files.exists(chosen.resolve("first.txt")));
        assertEquals("keep", Files.readString(existing));
    }
    @Test void midBatchCollisionReportsCompletedCopiesAndKeepsExistingData() throws Exception {
        Path first = Files.writeString(temp.resolve("first.txt"), "first");
        Path second = Files.writeString(temp.resolve("second.txt"), "second");
        Path chosen = Files.createDirectory(temp.resolve("chosen"));
        var failure = assertThrows(EvidenceExport.PartialExportException.class,
                () -> EvidenceExport.copySelected(List.of(first, second), chosen, (working, target) -> {
                    if (target.getFileName().equals(second.getFileName())) Files.writeString(target, "keep");
                    Files.move(working, target);
                }));
        assertEquals(1, failure.getCopiedCount());
        assertEquals(List.of(chosen.resolve("first.txt")), failure.getCopiedPaths());
        assertEquals("first", Files.readString(chosen.resolve("first.txt")));
        assertEquals("keep", Files.readString(chosen.resolve("second.txt")));
        try (var files = Files.list(chosen)) {
            assertEquals(2, files.count());
        }
    }
}
