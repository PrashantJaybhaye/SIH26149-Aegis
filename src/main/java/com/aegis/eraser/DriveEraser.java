package com.aegis.eraser;

import com.aegis.model.SanitizationStandard;
import com.aegis.model.StorageDevice;
import com.aegis.util.EntropyCalculator;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;

/**
 * Low-level storage media sanitization engine.
 * <p>
 * Overwrites existing regular disk-image files. Direct device access and
 * volume-wide fallback are deliberately unavailable in this build.
 */
public class DriveEraser {

    private static final int DEFAULT_BUFFER_SIZE = 4 * 1024 * 1024; // 4 MB high-throughput buffer

    @FunctionalInterface
    public interface WipeProgressListener {
        void onProgress(int passNumber, int totalPasses, long bytesWritten, long totalBytes, double entropy, String currentPattern);
    }

    private DriveEraser() {
        // Utility class
    }

    /**
     * Overwrites an existing disk-image file, never a raw device.
     *
     * @param device storage device target
     * @param standard sanitization standard and pass profile
     * @param listener progress callback listener
     * @return true if sanitization completed and passed verification; false otherwise
     */
    public static boolean sanitizeDrive(StorageDevice device, SanitizationStandard standard, WipeProgressListener listener) {
        if (device == null) {
            throw new IllegalArgumentException("Target storage device cannot be null.");
        }
        if (device.isProtectedSystemDrive()) {
            throw new IllegalArgumentException("CRITICAL PROTECTION ERROR: Cannot wipe OS System Drive (" + device.getDevicePath() + ")!");
        }

        long totalBytes = device.getTotalBytes();
        if (standard == null) {
            throw new IllegalArgumentException("A wipe profile and a nonempty image are required.");
        }
        if (totalBytes <= 0 || Thread.currentThread().isInterrupted()) return false;
        Path imagePath = requireDiskImage(device.getDevicePath());
        int bufferSize = DEFAULT_BUFFER_SIZE;
        byte[] buffer = new byte[bufferSize];
        SecureRandom random = new SecureRandom();
        int totalPasses = standard.getTotalPasses();

        try (FileChannel channel = FileChannel.open(imagePath,
                StandardOpenOption.READ, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
            if (channel.size() != totalBytes) {
                throw new IOException("Image size differs from the selected target size.");
            }
            MessageDigest expected = MessageDigest.getInstance("SHA-256");
            for (int pass = 1; pass <= totalPasses; pass++) {
                String patternName = getPatternDescription(standard, pass);
                channel.position(0);
                long bytesWritten = 0;

                while (bytesWritten < totalBytes) {
                    int chunkSize = (int) Math.min(bufferSize, totalBytes - bytesWritten);

                    if (Thread.currentThread().isInterrupted()) return false;
                    fillPatternBuffer(buffer, chunkSize, standard, pass, random);

                    ByteBuffer byteBuffer = ByteBuffer.wrap(buffer, 0, chunkSize);
                    int written = channel.write(byteBuffer);
                    if (written <= 0) throw new IOException("Image write made no progress.");
                    if (pass == totalPasses) expected.update(buffer, 0, written);
                    bytesWritten += written;

                    double entropy = EntropyCalculator.calculateShannonEntropy(buffer, chunkSize);

                    if (listener != null) {
                        listener.onProgress(pass, totalPasses, bytesWritten, totalBytes, entropy, patternName);
                    }
                }

                // Force hardware storage controller cache flush
                channel.force(true);
            }

            return verifySanitization(channel, totalBytes, bufferSize, expected.digest());

        } catch (Exception e) {
            System.err.println("Image overwrite failed: " + e.getMessage());
            return false;
        }
    }

    public static Path requireDiskImage(String value) {
        if (value == null || value.isBlank() || value.startsWith("\\") || value.startsWith("//")) {
            throw new IllegalArgumentException("Select a local .img or .raw disk-image file.");
        }
        Path path = Path.of(value);
        String name = path.getFileName() == null ? "" : path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!(name.endsWith(".img") || name.endsWith(".raw"))
                || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IllegalArgumentException("Select an existing .img or .raw image, not a drive, volume, or link.");
        }
        return path;
    }

    /**
     * Shared method to fill a buffer according to standard sanitization pass profiles.
     */
    public static void fillPatternBuffer(byte[] buffer, int chunkSize, SanitizationStandard standard, int pass, SecureRandom random) {
        switch (standard) {
            case ZERO_FILL:
            case NIST_800_88_CLEAR:
                Arrays.fill(buffer, 0, chunkSize, (byte) 0x00);
                break;
            case RANDOM_FILL:
                fillRandom(buffer, chunkSize, random);
                break;
            case DOD_5220_22_M:
                if (pass == 1) {
                    Arrays.fill(buffer, 0, chunkSize, (byte) 0x00);
                } else if (pass == 2) {
                    Arrays.fill(buffer, 0, chunkSize, (byte) 0xFF);
                } else {
                    fillRandom(buffer, chunkSize, random);
                }
                break;
            case GUTMANN_LITE:
                if (pass % 2 == 1) {
                    fillRandom(buffer, chunkSize, random);
                } else {
                    Arrays.fill(buffer, 0, chunkSize, (byte) (pass * 0x22));
                }
                break;
            case NIST_800_88_PURGE:
                if (pass == 1) {
                    Arrays.fill(buffer, 0, chunkSize, (byte) 0xAA);
                } else if (pass == 2) {
                    Arrays.fill(buffer, 0, chunkSize, (byte) 0x55);
                } else {
                    fillRandom(buffer, chunkSize, random);
                }
                break;
            default:
                Arrays.fill(buffer, 0, chunkSize, (byte) 0x00);
                break;
        }
    }

    private static void fillRandom(byte[] buffer, int length, SecureRandom random) {
        if (length == buffer.length) {
            random.nextBytes(buffer);
        } else {
            byte[] rand = new byte[length];
            random.nextBytes(rand);
            System.arraycopy(rand, 0, buffer, 0, length);
        }
    }

    private static String getPatternDescription(SanitizationStandard standard, int pass) {
        if (standard == SanitizationStandard.DOD_5220_22_M) {
            if (pass == 1) return "Pass 1/3 (Zero Fill 0x00)";
            if (pass == 2) return "Pass 2/3 (One Fill 0xFF)";
            return "Pass 3/3 (Pseudo-Random Noise)";
        }
        return "Pass " + pass + "/" + standard.getTotalPasses() + " (" + standard.getDisplayName() + ")";
    }

    private static boolean verifySanitization(FileChannel channel, long totalBytes, int bufferSize, byte[] expectedDigest) {
        try {
            channel.position(0);
            MessageDigest actual = MessageDigest.getInstance("SHA-256");
            byte[] checkBuffer = new byte[bufferSize];
            long bytesChecked = 0;
            double maxEntropySeen = 0.0;

            while (bytesChecked < totalBytes) {
                int chunkSize = (int) Math.min(bufferSize, totalBytes - bytesChecked);
                ByteBuffer buf = ByteBuffer.wrap(checkBuffer, 0, chunkSize);
                while (buf.hasRemaining()) {
                    if (channel.read(buf) <= 0) throw new IOException("Image readback was incomplete.");
                }
                actual.update(checkBuffer, 0, chunkSize);
                bytesChecked += chunkSize;

                double entropy = EntropyCalculator.calculateShannonEntropy(checkBuffer, chunkSize);
                if (entropy > maxEntropySeen) {
                    maxEntropySeen = entropy;
                }
            }

            if (channel.size() != totalBytes || !MessageDigest.isEqual(expectedDigest, actual.digest())) return false;
            System.out.printf("[READBACK COMPLETE] Maximum image entropy: %.4f bits/byte.%n", maxEntropySeen);
            return true;
        } catch (Exception e) {
            System.err.println("Verification Failed: " + e.getMessage());
            return false;
        }
    }
}
