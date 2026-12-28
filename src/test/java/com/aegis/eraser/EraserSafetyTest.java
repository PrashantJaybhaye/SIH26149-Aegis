package com.aegis.eraser;

import com.aegis.model.SanitizationStandard;
import com.aegis.model.StorageDevice;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class EraserSafetyTest {
    @TempDir Path tmp;

    @Test
    void overwritesAndUnlinksOnlyTheSelectedDisposableFile() throws IOException {
        Path target = Files.writeString(tmp.resolve("target.txt"), "sample");
        Path adjacent = Files.writeString(tmp.resolve("adjacent.txt"), "untouched");
        assertTrue(FileEraser.wipeFile(target.toFile(), SanitizationStandard.ZERO_FILL, true));
        assertFalse(Files.exists(target));
        assertEquals("untouched", Files.readString(adjacent));
    }

    @Test
    void rejectsHardLinksWithoutChangingEitherPath() throws IOException {
        Path target = Files.writeString(tmp.resolve("target.txt"), "sample");
        Path alias = Files.createLink(tmp.resolve("alias.txt"), target);
        assertFalse(FileEraser.wipeFile(alias.toFile(), SanitizationStandard.ZERO_FILL, true));
        assertEquals("sample", Files.readString(target));
        assertEquals("sample", Files.readString(alias));
    }

    @Test
    void everyImageProfileVerifiesItsOwnFinalPass() throws IOException {
        Path target = Files.write(tmp.resolve("sample.img"), new byte[8193]);
        StorageDevice image = image(target);
        for (var profile : SanitizationStandard.values()) {
            assertTrue(DriveEraser.sanitizeDrive(image, profile, null), profile.name());
        }
    }

    @Test
    void readableButWrongFinalBytesDoNotVerify() throws IOException {
        Path target = Files.write(tmp.resolve("sample.img"), new byte[8193]);
        assertFalse(DriveEraser.sanitizeDrive(image(target), SanitizationStandard.ZERO_FILL,
                (pass, passes, written, total, entropy, pattern) -> {
                    try (RandomAccessFile file = new RandomAccessFile(target.toFile(), "rw")) {
                        file.write(1);
                    } catch (IOException e) {
                        throw new AssertionError("Synthetic test could not change the fixture", e);
                    }
                }));
        assertEquals(1, Files.readAllBytes(target)[0]);
    }

    private static StorageDevice image(Path path) {
        return new StorageDevice(path.toString(), "Synthetic fixture", "TEST", 8193, 512, "Synthetic", false);
    }
}
