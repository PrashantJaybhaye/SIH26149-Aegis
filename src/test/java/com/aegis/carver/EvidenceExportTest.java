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
}
