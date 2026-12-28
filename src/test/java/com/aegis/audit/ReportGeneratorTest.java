package com.aegis.audit;

import com.aegis.model.CarvedFile;
import com.aegis.model.SanitizationStandard;
import com.aegis.model.StorageDevice;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ReportGeneratorTest {

    @Test
    @DisplayName("Should generate valid PDF sanitization certificate even with Unicode text")
    void testGenerateSanitizationCertificate(@TempDir Path tempDir) {
        StorageDevice dev = new StorageDevice(
                "\\\\.\\PhysicalDrive1", "SanDisk – Ultra • Pro", "SN-12345",
                32_000_000_000L, 512, "USB", false
        );
        File pdf = ReportGenerator.generateSanitizationCertificate(
                dev, SanitizationStandard.NIST_800_88_CLEAR,
                "abcdef1234567890abcdef1234567890", tempDir.toFile(), 0.0
        );
        assertNotNull(pdf);
        assertTrue(pdf.exists());
        assertTrue(pdf.length() > 500, "Generated PDF certificate should be non-empty");
    }

    @Test
    @DisplayName("Should generate valid PDF evidence recovery certificate")
    void testGenerateRecoveryCertificate(@TempDir Path tempDir) {
        StorageDevice dev = new StorageDevice(
                "evidence.raw", "Mock Disk", "SN-999", 10_485_760L, 512, "Synthetic", false
        );
        List<CarvedFile> files = List.of(
                new CarvedFile("CARVE_0001", "JPEG Image", ".jpg", 100L, 51200L, 1024L, 0.99, "deadbeef12345678", true),
                new CarvedFile("CARVE_0002", "PDF Document", ".pdf", 500L, 256000L, 2048L, 0.98, "cafebabe87654321", true)
        );
        File pdf = ReportGenerator.generateRecoveryCertificate(
                dev, files, "0123456789abcdef0123456789abcdef", tempDir.toFile()
        );
        assertNotNull(pdf);
        assertTrue(pdf.exists());
        assertTrue(pdf.length() > 500);
    }
}
