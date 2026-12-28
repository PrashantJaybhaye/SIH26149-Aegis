package com.aegis.eraser;

import com.aegis.model.SanitizationStandard;
import com.aegis.model.StorageDevice;
import com.aegis.util.EntropyCalculator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class EraserTest {

    @Test
    @DisplayName("DriveEraser should sanitize synthetic disk image with NIST Clear to zero entropy")
    void testDriveEraserZeroFill(@TempDir Path tempDir) throws IOException {
        File img = tempDir.resolve("wipe_test.raw").toFile();
        byte[] randomData = new byte[128 * 1024];
        new SecureRandom().nextBytes(randomData);
        Files.write(img.toPath(), randomData);

        StorageDevice dev = new StorageDevice(
                img.getAbsolutePath(), "Synthetic Test Disk", "SN-WIPE-01",
                img.length(), 512, "Synthetic", false
        );

        boolean ok = DriveEraser.sanitizeDrive(dev, SanitizationStandard.NIST_800_88_CLEAR, null);
        assertTrue(ok, "Sanitization must succeed on synthetic file");

        byte[] after = Files.readAllBytes(img.toPath());
        assertEquals(0.0, EntropyCalculator.calculateShannonEntropy(after, after.length), 0.0001);
    }

    @Test
    @DisplayName("DriveEraser should refuse to wipe OS protected drives")
    void testDriveEraserBlocksSystemDrive() {
        StorageDevice sysDev = new StorageDevice(
                "\\\\.\\C:", "OS (C:)", "SYS-0", 500_000_000_000L, 512, "NTFS", false
        );
        assertThrows(IllegalArgumentException.class,
                () -> DriveEraser.sanitizeDrive(sysDev, SanitizationStandard.ZERO_FILL, null));
    }

    @Test
    @DisplayName("DriveEraser should reject null device, null standard, and zero-byte device")
    void testDriveEraserEdgeCases() {
        assertThrows(IllegalArgumentException.class,
                () -> DriveEraser.sanitizeDrive(null, SanitizationStandard.ZERO_FILL, null));

        StorageDevice dev = new StorageDevice("fake.raw", "Empty", "SN-0", 0, 512, "Synthetic", false);
        assertThrows(IllegalArgumentException.class,
                () -> DriveEraser.sanitizeDrive(dev, null, null));
        assertFalse(DriveEraser.sanitizeDrive(dev, SanitizationStandard.ZERO_FILL, null));
    }

    @Test
    @DisplayName("DriveEraser fillPatternBuffer should produce expected patterns for DoD and Purge")
    void testFillPatternBuffer() {
        byte[] buf = new byte[1024];
        SecureRandom rng = new SecureRandom();

        DriveEraser.fillPatternBuffer(buf, buf.length, SanitizationStandard.DOD_5220_22_M, 1, rng);
        assertEquals(0.0, EntropyCalculator.calculateShannonEntropy(buf, buf.length), 0.0001);
        assertEquals((byte) 0x00, buf[0]);

        DriveEraser.fillPatternBuffer(buf, buf.length, SanitizationStandard.DOD_5220_22_M, 2, rng);
        assertEquals((byte) 0xFF, buf[0]);

        DriveEraser.fillPatternBuffer(buf, buf.length, SanitizationStandard.NIST_800_88_PURGE, 1, rng);
        assertEquals((byte) 0xAA, buf[0]);

        DriveEraser.fillPatternBuffer(buf, buf.length, SanitizationStandard.NIST_800_88_PURGE, 2, rng);
        assertEquals((byte) 0x55, buf[0]);

        byte[] randBuf = new byte[16384];
        Arrays.fill(randBuf, (byte) 0x00);
        DriveEraser.fillPatternBuffer(randBuf, randBuf.length, SanitizationStandard.DOD_5220_22_M, 3, rng);
        assertTrue(EntropyCalculator.calculateShannonEntropy(randBuf, randBuf.length) > 7.5);
    }

    @Test
    @DisplayName("FileEraser should overwrite, scrub slack space, and delete target file")
    void testFileEraser(@TempDir Path tempDir) throws IOException {
        File secret = tempDir.resolve("secret_payload.txt").toFile();
        Files.writeString(secret.toPath(), "TOP SECRET FORENSIC TEST DATA 1234567890");
        assertTrue(secret.exists());

        boolean ok = FileEraser.wipeFile(secret, SanitizationStandard.DOD_5220_22_M, true);
        assertTrue(ok, "FileEraser must successfully shred and delete the file");
        assertFalse(secret.exists(), "Shredded file must no longer exist");

        // Missing or null file returns false cleanly
        assertFalse(FileEraser.wipeFile(null, SanitizationStandard.ZERO_FILL, true));
        assertFalse(FileEraser.wipeFile(secret, SanitizationStandard.ZERO_FILL, true));
    }
}
