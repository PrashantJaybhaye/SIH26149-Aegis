package com.aegis.audit;

import com.aegis.util.AegisPaths;

import com.aegis.model.CarvedFile;
import com.aegis.model.SanitizationStandard;
import com.aegis.model.StorageDevice;
import com.aegis.util.FormatUtil;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Generates local PDF operation reports. These are not compliance certificates. */
public class ReportGenerator {

    private static final String APP_NAME = "AEGIS - Active Erasure & Guarded Information Suite";
    private static final int LEFT_MARGIN = 50;

    private ReportGenerator() {
        // Utility class
    }

    /**
     * Generates a PDF report for an overwrite of a disposable image file.
     *
     * @param device sanitized storage media
     * @param standard standard and pass count applied
     * @param verificationHash verification SHA-256 hash
     * @param outputDir directory to save certificate PDF
     * @return generated certificate file or null on failure
     */
    public static File generateSanitizationCertificate(StorageDevice device, SanitizationStandard standard,
                                                       String verificationHash, File outputDir) {
        return generateSanitizationCertificate(device, standard, verificationHash, outputDir, -1.0);
    }

    /**
     * Generates a PDF image overwrite report with optional measured readback entropy.
     */
    public static File generateSanitizationCertificate(StorageDevice device, SanitizationStandard standard,
                                                       String verificationHash, File outputDir,
                                                       double measuredEntropy) {
        if (device == null || device.getDevicePath() == null || device.isPhysical()
                || device.getDevicePath().startsWith("\\\\.\\")
                || !device.getDevicePath().toLowerCase(java.util.Locale.ROOT).matches(".*\\.(img|raw)")) {
            return null;
        }
        if (outputDir == null) {
            outputDir = AegisPaths.reports().toFile();
        }
        if (!outputDir.exists()) {
            outputDir.mkdirs();
        }
        SanitizationStandard effectiveStd = standard != null ? standard : SanitizationStandard.NIST_800_88_CLEAR;
        File certFile = new File(outputDir, "Sanitization_Certificate_" + System.currentTimeMillis() + ".pdf");

        String entropySummary = Double.isFinite(measuredEntropy) && measuredEntropy >= 0.0 && measuredEntropy <= 8.0
                ? String.format(java.util.Locale.ROOT, "%.4f bits/byte (measured)", measuredEntropy)
                : "Not recorded";

        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);

            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                writeReportHeader(cs, "DISK IMAGE OVERWRITE REPORT", APP_NAME);

                int y = 690;
                y = writeProperty(cs, "Date & Timestamp:", FormatUtil.currentTimestamp(), y);
                y = writeProperty(cs, "Target Image Path:", device != null ? device.getDevicePath() : "N/A", y);
                y = writeProperty(cs, "Model / Friendly Name:", device != null ? device.getModel() : "Disk Image", y);
                y = writeProperty(cs, "Image Identifier:", (device != null && device.getSerialNumber() != null) ? device.getSerialNumber() : "N/A", y);
                y = writeProperty(cs, "Source Type:", device != null ? device.getInterfaceType() : "Direct Block IO", y);
                y = writeProperty(cs, "Image Size:", device != null ? (device.getFormattedSize() + " (" + device.getTotalBytes() + " bytes)") : "N/A", y);

                y -= 10;
                y = writeProperty(cs, "Selected Overwrite Profile:", effectiveStd.getDisplayName(), y);
                y = writeProperty(cs, "Profile Pass Count:", effectiveStd.getTotalPasses() + (effectiveStd.getTotalPasses() == 1 ? " Pass" : " Passes"), y);
                y = writeProperty(cs, "Readback Entropy:", entropySummary, y);
                y = writeProperty(cs, "Operation Reference:", FormatUtil.truncateHash(verificationHash, 32), y);

                y -= 20;
                writeSectionHeader(cs, "SCOPE AND LIMITS", y);
                y -= 20;

                writeParagraph(cs, y, 9, 12,
                        "This report describes an overwrite operation on a disk image file, not on physical media.",
                        "Entropy is a readback measurement, not proof of erasure.",
                        "This report does not certify compliance or hardware sanitization.");
            }

            document.save(certFile);
            System.out.println("[REPORT GENERATED] Forensic Certificate saved to: " + certFile.getAbsolutePath());
            return certFile;

        } catch (Exception e) {
            System.err.println("Error generating PDF sanitization certificate: " + e.getMessage());
            return null;
        }
    }

    /**
     * Generates a PDF report of files extracted by signature-based recovery.
     *
     * @param device source storage media
     * @param files list of carved evidence files
     * @param blockchainBlockHash audit blockchain block hash anchor
     * @param outputDir directory to save report PDF
     * @return generated certificate file or null on failure
     */
    public static File generateRecoveryCertificate(StorageDevice device, List<CarvedFile> files,
                                                   String blockchainBlockHash, File outputDir) {
        if (outputDir == null) {
            outputDir = AegisPaths.reports().toFile();
        }
        if (!outputDir.exists()) {
            outputDir.mkdirs();
        }
        List<CarvedFile> safeFiles = files != null ? files : List.of();
        File certFile = new File(outputDir, "Evidence_Recovery_Certificate_" + System.currentTimeMillis() + ".pdf");

        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);

            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                writeReportHeader(cs, "FILE RECOVERY REPORT", APP_NAME);

                int y = 690;
                y = writeProperty(cs, "Recovery Timestamp:", FormatUtil.currentTimestamp(), y);
                y = writeProperty(cs, "Source Disk Image:", device != null ? device.getModel() : "Raw Forensic Image", y);
                y = writeProperty(cs, "Source Device Path:", device != null ? device.getDevicePath() : "Direct Block IO", y);
                y = writeProperty(cs, "Serial / Hardware ID:", (device != null && device.getSerialNumber() != null) ? device.getSerialNumber() : "N/A", y);
                y = writeProperty(cs, "Carved File Count:", safeFiles.size() + " forensic evidence file(s)", y);

                long totalBytes = 0;
                for (CarvedFile cf : safeFiles) {
                    if (cf != null) totalBytes += cf.getLengthBytes();
                }
                y = writeProperty(cs, "Total Recovered Volume:", String.format("%s (%d bytes)", FormatUtil.formatBytes(totalBytes), totalBytes), y);

                y -= 5;
                y = writeProperty(cs, "Carving Methodology:", "Raw sector signature matching", y);
                y = writeProperty(cs, "Local Audit Entry (partial ID):", FormatUtil.truncateHash(blockchainBlockHash, 32), y);

                y -= 15;
                writeSectionHeader(cs, "EXTRACTED EVIDENCE MANIFEST SAMPLE (FIRST 8 ITEMS)", y);
                y -= 20;

                int count = 0;
                for (CarvedFile cf : safeFiles) {
                    if (cf == null) continue;
                    if (count >= 8) break;
                    String itemLine = String.format("#%03d | %s%s | %s | LBA %d | SHA: %s",
                            count + 1, cf.getId(), cf.getExtension(), cf.getFormattedSize(),
                            cf.getStartLba(), FormatUtil.truncateHash(cf.getSha256Hash(), 16));

                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.COURIER), 8);
                    cs.newLineAtOffset(LEFT_MARGIN, y);
                    cs.showText(sanitizePdfText(itemLine));
                    cs.endText();
                    y -= 14;
                    count++;
                }

                y -= 15;
                writeSectionHeader(cs, "RECOVERY LIMITS", y);
                y -= 14;

                writeParagraph(cs, y, 8, 10,
                        "File signatures identify possible data; they do not prove a file was deleted or is complete.",
                        "Hashes identify extracted bytes. This report is not a chain-of-custody certification.");
            }

            document.save(certFile);
            System.out.println("[REPORT GENERATED] Recovery Certificate saved to: " + certFile.getAbsolutePath());
            return certFile;

        } catch (Exception e) {
            System.err.println("Error generating recovery PDF certificate: " + e.getMessage());
            return null;
        }
    }

    private static void writeReportHeader(PDPageContentStream cs, String title, String subtitle) throws IOException {
        cs.beginText();
        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 18);
        cs.newLineAtOffset(LEFT_MARGIN, 750);
        cs.showText(sanitizePdfText(title));
        cs.endText();

        cs.beginText();
        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE), 10);
        cs.newLineAtOffset(LEFT_MARGIN, 735);
        cs.showText(sanitizePdfText(subtitle));
        cs.endText();
    }

    private static int writeProperty(PDPageContentStream cs, String label, String value, int y) throws IOException {
        cs.beginText();
        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 10);
        cs.newLineAtOffset(LEFT_MARGIN, y);
        cs.showText(sanitizePdfText(label));
        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
        cs.newLineAtOffset(160, 0);
        cs.showText(sanitizePdfText(value != null ? value : "N/A"));
        cs.endText();
        return y - 20;
    }

    private static void writeSectionHeader(PDPageContentStream cs, String title, int y) throws IOException {
        cs.beginText();
        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 12);
        cs.newLineAtOffset(LEFT_MARGIN, y);
        cs.showText(sanitizePdfText(title));
        cs.endText();
    }

    private static void writeParagraph(PDPageContentStream cs, int y, float fontSize, float lineStep, String... lines) throws IOException {
        cs.beginText();
        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), fontSize);
        cs.newLineAtOffset(LEFT_MARGIN, y);
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                cs.newLineAtOffset(0, -lineStep);
            }
            cs.showText(sanitizePdfText(lines[i]));
        }
        cs.endText();
    }

    /**
     * Replaces characters outside WinAnsi / printable ASCII range so PDFBox Standard14 fonts never throw.
     */
    private static String sanitizePdfText(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x20 && c <= 0x7E) {
                sb.append(c);
            } else if (c == '\u2013' || c == '\u2014') {
                sb.append('-');
            } else if (c == '\u2022') {
                sb.append('*');
            } else if (c == '\u2018' || c == '\u2019') {
                sb.append('\'');
            } else if (c == '\u201C' || c == '\u201D') {
                sb.append('"');
            } else if (c == '\t' || c == '\r' || c == '\n') {
                sb.append(' ');
            } else {
                sb.append('?');
            }
        }
        return sb.toString();
    }
}
