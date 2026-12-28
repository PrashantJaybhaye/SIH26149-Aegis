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
    void testGenerateSanitizationCertificate(@TempDir Path tempDir) throws Exception {
        StorageDevice dev = new StorageDevice(
                "fixture.raw", "Synthetic Image – Ultra • Pro", "SN-12345",
                32_000_000_000L, 512, "USB", false
        );
        File pdf = ReportGenerator.generateSanitizationCertificate(
                dev, SanitizationStandard.NIST_800_88_CLEAR,
                "abcdef1234567890abcdef1234567890", tempDir.toFile(), 0.0
        );
        assertNotNull(pdf);
        assertTrue(pdf.exists());
        assertTrue(pdf.length() > 500, "Generated PDF should be non-empty");
        String text = readPdf(pdf);
        assertTrue(text.contains("DISK IMAGE OVERWRITE REPORT"));
        assertTrue(text.contains("0.0000 bits/byte (measured)"));
        assertTrue(text.contains("does not certify compliance"));
        File noReading = ReportGenerator.generateSanitizationCertificate(dev,
                SanitizationStandard.RANDOM_FILL, "operation-id", tempDir.toFile());
        assertTrue(readPdf(noReading).contains("Not recorded"));
    }

    @Test
    @DisplayName("Should generate valid PDF evidence recovery certificate")
    void testGenerateRecoveryCertificate(@TempDir Path tempDir) throws Exception {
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
        String text = readPdf(pdf);
        assertTrue(text.contains("FILE RECOVERY REPORT"));
        assertTrue(text.contains("Raw sector signature matching"));
        assertTrue(text.contains("do not prove a file was deleted or is complete"));
        assertFalse(text.contains("immutable"));
    }

    @Test
    void doesNotIssueImageReportForPhysicalDrive(@TempDir Path tempDir) {
        StorageDevice dev = new StorageDevice("\\\\.\\PhysicalDrive1", "Synthetic", null, 512, 512, "USB", false);
        assertNull(ReportGenerator.generateSanitizationCertificate(dev,
                SanitizationStandard.NIST_800_88_CLEAR, "operation", tempDir.toFile()));
    }

    private static String readPdf(File file) throws Exception {
        assertNotNull(file);
        try (var doc = org.apache.pdfbox.Loader.loadPDF(file)) {
            return new org.apache.pdfbox.text.PDFTextStripper().getText(doc);
        }
    }
}
