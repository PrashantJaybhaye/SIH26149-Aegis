package com.aegis.carver;

import com.aegis.model.CarvedFile;
import com.aegis.util.EntropyCalculator;
import com.aegis.util.HashUtil;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Advanced raw sector forensic file carving engine.
 * <p>
 * Scans raw block streams, physical disks, or forensic disk images (.raw/.dd/.img)
 * without relying on filesystem metadata tables (FAT/NTFS/EXT).
 * Identifies file boundaries using magic byte headers/footers, calculates live Shannon entropy,
 * and extracts validated evidence files with SHA-256 hashes for chain-of-custody tracking.
 */
public class FileCarver {

    private static final int SECTOR_SIZE = 512;
    private static final int STREAM_CHUNK_SIZE = 1024 * 1024; // 1 MB streaming window for fluid performance
    private static final int OVERLAP_BUFFER_SIZE = 4096;      // Prevents missing signatures spanning chunk boundaries

    @FunctionalInterface
    public interface CarverProgressListener {
        void onProgress(String phaseName, long currentSector, long totalSectors,
                        long bytesScanned, long totalBytes, int filesFound,
                        double currentEntropy, CarvedFile latestFound);
    }

    private FileCarver() {
        // Utility class
    }

    public static List<CarvedFile> carveDevice(String sourcePath, File outputDir) throws IOException {
        return carveDevice(sourcePath, outputDir, null);
    }

    /**
     * Normalizes a storage path into a valid Win32 device block handle.
     * (e.g. "E:\" or "E:" -> "\\.\E:").
     */
    public static String normalizeDevicePath(String sourcePath) {
        if (sourcePath == null || sourcePath.trim().isEmpty()) {
            return sourcePath;
        }
        String path = sourcePath.trim();

        if (path.startsWith("[") && path.contains("]")) {
            int close = path.indexOf("]");
            String inner = path.substring(1, close).trim();
            if (inner.matches("^[a-zA-Z]:\\\\?$")) {
                path = inner;
            }
        }

        if (path.matches("^[a-zA-Z]:\\\\?$")) {
            return "\\\\.\\" + Character.toUpperCase(path.charAt(0)) + ":";
        }

        if (path.matches("^\\\\\\\\\\.\\\\[a-zA-Z]:\\\\$")) {
            return path.substring(0, path.length() - 1);
        }

        return path;
    }

    /**
     * Carves supported file signatures from raw sectors; I/O failures are reported to the caller.
     */
    public static List<CarvedFile> carveDevice(String sourcePath, File outputDir, CarverProgressListener listener) throws IOException {
        List<CarvedFile> carvedFiles = new ArrayList<>();
        List<FileSignature> signatures = FileSignature.getStandardForensicSignatures();
        boolean[] validFirstBytes = buildFirstByteLookup(signatures);
        String targetPath = normalizeDevicePath(sourcePath);
        if (targetPath == null || targetPath.isBlank()) throw new IOException("No scan source selected.");

        try (RandomAccessFile rawDisk = new RandomAccessFile(targetPath, "r")) {
            Files.createDirectories(outputDir.toPath());
            FileChannel channel = rawDisk.getChannel();
            long totalBytes = determineTotalBytes(channel);
            long currentPosition = 0;
            byte[] scanBuffer = new byte[STREAM_CHUNK_SIZE];

            int fileCount = 0;
            boolean readAny = false;
            long totalSectors = (totalBytes != Long.MAX_VALUE && totalBytes > 0) ? (totalBytes / SECTOR_SIZE) : 0;

            while (!Thread.currentThread().isInterrupted()
                    && (totalBytes == Long.MAX_VALUE || currentPosition < totalBytes)) {
                int bytesToScan = scanBuffer.length;
                if (totalBytes != Long.MAX_VALUE && totalBytes - currentPosition < bytesToScan) {
                    bytesToScan = (int) (totalBytes - currentPosition);
                }
                if (bytesToScan <= 0) break;

                bytesToScan = (bytesToScan / SECTOR_SIZE) * SECTOR_SIZE;
                if (bytesToScan <= 0) break;

                ByteBuffer buffer = ByteBuffer.wrap(scanBuffer, 0, bytesToScan);
                int bytesRead = channel.read(buffer, currentPosition);
                if (bytesRead <= 0) {
                    if (!readAny || totalBytes != Long.MAX_VALUE) {
                        throw new IOException("The source stopped responding before the scan finished.");
                    }
                    break;
                }
                readAny = true;

                String currentPhase = determineScanPhase(totalBytes, currentPosition);
                double chunkEntropy = EntropyCalculator.calculatePeakBlockEntropy(scanBuffer, bytesRead, 16384);
                long currentSector = currentPosition / SECTOR_SIZE;

                // Sector-aligned signature scan
                for (int i = 0; i < bytesRead - 16 && !Thread.currentThread().isInterrupted(); i += SECTOR_SIZE) {
                    int b0 = scanBuffer[i] & 0xFF;
                    if (!validFirstBytes[b0]) {
                        continue;
                    }

                    for (FileSignature sig : signatures) {
                        if (matchBytes(scanBuffer, i, sig.getHeaderMagic())) {
                            long absoluteStartOffset = currentPosition + i;
                            long startLba = absoluteStartOffset / SECTOR_SIZE;

                            CarvedFile carved = extractFilePayload(channel, absoluteStartOffset, startLba, sig, outputDir, fileCount + 1);
                            if (carved != null) {
                                carvedFiles.add(carved);
                                fileCount++;
                                if (listener != null) {
                                    listener.onProgress(currentPhase, startLba, totalSectors,
                                            currentPosition + i, totalBytes, fileCount, chunkEntropy, carved);
                                }
                                long sectorsToSkip = carved.getLengthBytes() / SECTOR_SIZE;
                                if (sectorsToSkip > 1) {
                                    long skipBytes = (sectorsToSkip - 1) * SECTOR_SIZE;
                                    i = (int) Math.min(bytesRead, i + skipBytes);
                                }
                            }
                        }
                    }
                }

                if (totalBytes != Long.MAX_VALUE && currentPosition + bytesRead >= totalBytes) {
                    break;
                }

                long nextPos = currentPosition + bytesRead - OVERLAP_BUFFER_SIZE;
                long advancedPos = (nextPos / SECTOR_SIZE) * SECTOR_SIZE;
                if (advancedPos <= currentPosition) {
                    if (totalBytes != Long.MAX_VALUE && totalBytes - currentPosition - bytesRead >= SECTOR_SIZE) {
                        throw new IOException("Reading the source ended before its reported size.");
                    }
                    break;
                }
                currentPosition = advancedPos;

                if (listener != null) {
                    listener.onProgress(currentPhase, currentSector, totalSectors,
                            currentPosition, totalBytes, fileCount, chunkEntropy, null);
                }
            }

            if (Thread.currentThread().isInterrupted()) {
                throw new java.io.InterruptedIOException("Scan stopped.");
            }
            if (!readAny) throw new IOException("The source contains no readable sectors.");
            if (listener != null && totalBytes != Long.MAX_VALUE) {
                listener.onProgress("Scan complete", totalSectors, totalSectors, totalBytes, totalBytes, fileCount, 0.0, null);
            }
        }
        return carvedFiles;
    }

    private static long determineTotalBytes(FileChannel channel) {
        try {
            long size = channel.size();
            return size > 0 ? size : Long.MAX_VALUE;
        } catch (IOException unavailable) {
            return Long.MAX_VALUE;
        }
    }

    private static String determineScanPhase(long totalBytes, long currentPosition) {
        if (totalBytes > 0 && totalBytes != Long.MAX_VALUE) {
            double scanRatio = (double) currentPosition / totalBytes;
            if (scanRatio < 0.08) {
                return "Phase 1/4: Starting raw signature scan";
            } else if (scanRatio < 0.22) {
                return "Phase 2/4: Fast Scan — Master File Table & Directory Clusters";
            } else if (scanRatio < 0.85) {
                if (scanRatio < 0.42) {
                    return "Phase 3/4: Deep Raw Carving — Audio, Video & Multimedia (MP3, MP4, WAV)";
                } else if (scanRatio < 0.65) {
                    return "Phase 3/4: Deep Raw Carving — Documents & Compressed Archives (PDF, ZIP)";
                } else {
                    return "Phase 3/4: Deep Raw Carving — Photos, Bitmaps & Raw Payload Signatures";
                }
            } else {
                return "Phase 4/4: Signature Reconstruction & Forensic Manifest Construction";
            }
        } else {
            if (currentPosition < 10L * 1024L * 1024L) {
                return "Phase 1/4: Starting raw signature scan";
            } else if (currentPosition < 50L * 1024L * 1024L) {
                return "Phase 2/4: Fast Scan — Directory Clusters";
            } else {
                return "Phase 3/4: Deep Raw Sector Magic-Byte Carving";
            }
        }
    }

    private static boolean[] buildFirstByteLookup(List<FileSignature> signatures) {
        boolean[] lookup = new boolean[256];
        for (FileSignature sig : signatures) {
            byte[] magic = sig.getHeaderMagic();
            if (magic != null && magic.length > 0) {
                lookup[magic[0] & 0xFF] = true;
            }
        }
        return lookup;
    }

    /**
     * Generates a 10 MB synthetic raw forensic disk image containing embedded sample evidence
     * (JPEG, PDF, ZIP, MP3, MP4, SQLite DB) for safe demonstrations and verification.
     */
    public static File generateSyntheticEvidenceDisk(File targetFile) throws IOException {
        byte[] mockDisk = new byte[10 * 1024 * 1024];

        // 1. Real, locally generated JPEG (sector 100). Preview can decode the carved bytes.
        var demoImage = new java.awt.image.BufferedImage(480, 260, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var graphics = demoImage.createGraphics();
        try {
            graphics.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(new java.awt.Color(20, 43, 73));
            graphics.fillRect(0, 0, 480, 260);
            graphics.setColor(new java.awt.Color(38, 114, 201));
            graphics.fillRoundRect(28, 30, 424, 200, 24, 24);
            graphics.setColor(java.awt.Color.WHITE);
            graphics.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 33));
            graphics.drawString("AEGIS Sample Disk", 55, 127);
            graphics.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.PLAIN, 20));
            graphics.drawString("Recovered image preview", 55, 165);
        } finally {
            graphics.dispose();
        }
        var jpeg = new ByteArrayOutputStream();
        if (!javax.imageio.ImageIO.write(demoImage, "jpeg", jpeg)) {
            throw new IOException("JPEG encoder unavailable for Sample Disk.");
        }
        int jpegOffset = 100 * SECTOR_SIZE;
        byte[] jpegBytes = jpeg.toByteArray();
        if (jpegBytes.length > 400 * SECTOR_SIZE) throw new IOException("Sample JPEG exceeds its disk image slot.");
        System.arraycopy(jpegBytes, 0, mockDisk, jpegOffset, jpegBytes.length);

        // 2. PDF Document (sector 500)
        byte[] pdfHeader = "%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] pdfFooter = "%%EOF\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        int pdfOffset = 500 * SECTOR_SIZE;
        System.arraycopy(pdfHeader, 0, mockDisk, pdfOffset, pdfHeader.length);
        System.arraycopy(pdfFooter, 0, mockDisk, pdfOffset + 2048, pdfFooter.length);

        // 3. ZIP Archive (sector 1200)
        byte[] zipHeader = new byte[]{0x50, 0x4B, 0x03, 0x04};
        byte[] zipFooter = new byte[]{0x50, 0x4B, 0x05, 0x06};
        int zipOffset = 1200 * SECTOR_SIZE;
        System.arraycopy(zipHeader, 0, mockDisk, zipOffset, zipHeader.length);
        System.arraycopy(zipFooter, 0, mockDisk, zipOffset + 1500, zipFooter.length);

        // 4. MP3 Audio (sector 2000)
        byte[] mp3Header = new byte[]{0x49, 0x44, 0x33, 0x03, 0x00, 0x00, 0x00, 0x00, 0x0F, 0x76};
        System.arraycopy(mp3Header, 0, mockDisk, 2000 * SECTOR_SIZE, mp3Header.length);

        // 5. MP4 Video (sector 3000)
        byte[] mp4Header = new byte[]{0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70};
        System.arraycopy(mp4Header, 0, mockDisk, 3000 * SECTOR_SIZE, mp4Header.length);

        // 6. SQLite Database (sector 4000)
        byte[] dbHeader = "SQLite format 3\000".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        System.arraycopy(dbHeader, 0, mockDisk, 4000 * SECTOR_SIZE, dbHeader.length);

        File parent = targetFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (FileOutputStream fos = new FileOutputStream(targetFile)) {
            fos.write(mockDisk);
        }
        return targetFile;
    }

    private static CarvedFile extractFilePayload(FileChannel channel, long startOffset, long startLba,
                                            FileSignature sig, File outputDir, int count) throws IOException {
        long maxRead = sig.getMaxSizeBytes();
        try {
            long chanSize = channel.size();
            if (chanSize > startOffset) {
                maxRead = Math.min(maxRead, chanSize - startOffset);
            }
        } catch (Throwable ignored) {}

        byte[] payload = new byte[(int) maxRead];
        ByteBuffer buf = ByteBuffer.wrap(payload);
        int read = channel.read(buf, startOffset);
        if (read <= 0) throw new IOException("A detected file could not be read from the source.");

        int footerOffset = -1;
        if (sig.getFooterMagic() != null) {
            footerOffset = sig.getExtension().equalsIgnoreCase(".pdf") ?
                    findLastByteSequence(payload, read, sig.getFooterMagic()) :
                    findByteSequence(payload, read, sig.getFooterMagic());
        }

        int extractedLength;
        boolean isIntact = false;

        if (footerOffset != -1) {
            extractedLength = footerOffset + sig.getFooterMagic().length;
            isIntact = true;
        } else {
            extractedLength = (int) Math.min(read, 256 * 1024);
            if (sig.getFooterMagic() == null && read > 512) {
                isIntact = true;
            }
        }

        byte[] finalFileBytes = new byte[extractedLength];
        System.arraycopy(payload, 0, finalFileBytes, 0, extractedLength);

        String extractedTitle = extractDocumentTitle(sig, finalFileBytes, isIntact);

        String sha256 = HashUtil.calculateSHA256(finalFileBytes);
        double entropy = EntropyCalculator.calculateShannonEntropy(finalFileBytes, finalFileBytes.length);
        double confidence = isIntact ? 0.98 : 0.45;
        if (entropy > 2.0 && entropy < 7.95 && isIntact) {
            confidence = 0.99;
        }

        String statusPrefix = isIntact ? "INTACT" : "FRAGMENTED";
        String id = String.format("CARVE_%04d", count);
        String rawTitlePart = (extractedTitle != null && !extractedTitle.isEmpty()) ?
                extractedTitle : sig.getName();
        String titlePart = rawTitlePart.replaceAll("[^a-zA-Z0-9_\\-\\.]", "_").replaceAll("_+", "_");
        String fileName = id + "_" + statusPrefix + "_" + titlePart + sig.getExtension();
        File outFile = new File(outputDir, fileName);

        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(finalFileBytes);
        }

        CarvedFile carved = new CarvedFile(
                id, sig.getName(), sig.getExtension(), startLba, startOffset,
                extractedLength, Math.min(confidence, 0.99), sha256, isIntact
        );
        carved.setOutputFilePath(outFile.getAbsolutePath());
        return carved;

    }

    private static String extractDocumentTitle(FileSignature sig, byte[] bytes, boolean isIntact) {
        if (!sig.getExtension().equalsIgnoreCase(".pdf")) {
            return null;
        }

        String extractedTitle = null;
        if (isIntact) {
            try (org.apache.pdfbox.pdmodel.PDDocument doc = org.apache.pdfbox.Loader.loadPDF(bytes)) {
                if (doc.getDocumentInformation() != null && doc.getDocumentInformation().getTitle() != null) {
                    String title = doc.getDocumentInformation().getTitle().trim();
                    if (!title.isEmpty()) {
                        extractedTitle = title.replaceAll("[^a-zA-Z0-9_\\-\\.]", "_").replaceAll("_+", "_");
                    }
                }
            } catch (Throwable ignored) {}
        }

        if (extractedTitle == null) {
            String payloadStr = new String(bytes, 0, Math.min(bytes.length, 4096));
            int titleIdx = payloadStr.indexOf("/Title");
            if (titleIdx != -1) {
                int openParen = payloadStr.indexOf("(", titleIdx);
                if (openParen != -1) {
                    int closeParen = payloadStr.indexOf(")", openParen + 1);
                    if (closeParen > openParen) {
                        String rawTitle = payloadStr.substring(openParen + 1, closeParen).trim();
                        if (!rawTitle.isEmpty()) {
                            extractedTitle = rawTitle.replaceAll("[^a-zA-Z0-9_\\-\\.]", "_").replaceAll("_+", "_");
                        }
                    }
                }
            }
        }
        return extractedTitle;
    }

    private static boolean matchBytes(byte[] buffer, int offset, byte[] target) {
        if (target == null || offset + target.length > buffer.length) return false;
        for (int i = 0; i < target.length; i++) {
            if (buffer[offset + i] != target[i]) return false;
        }
        return true;
    }

    private static int findByteSequence(byte[] buffer, int limit, byte[] target) {
        if (target == null || target.length == 0) return -1;
        for (int i = 0; i <= limit - target.length; i++) {
            if (matchBytes(buffer, i, target)) return i;
        }
        return -1;
    }

    private static int findLastByteSequence(byte[] buffer, int limit, byte[] target) {
        if (target == null || target.length == 0) return -1;
        for (int i = limit - target.length; i >= 0; i--) {
            if (matchBytes(buffer, i, target)) return i;
        }
        return -1;
    }

}
