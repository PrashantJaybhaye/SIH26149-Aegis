package com.aegis.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * High-performance cryptographic hashing utility for forensic evidence verification.
 * Provides SHA-256 computation for byte buffers, strings, and files.
 */
public final class HashUtil {

    private static final String SHA_256 = "SHA-256";
    private static final int BUFFER_SIZE = 65536; // 64 KB read buffer
    private static final char[] HEX_DIGITS = "0123456789abcdef".toCharArray();

    private HashUtil() {
        // Prevent instantiation of utility class
    }

    /**
     * Calculates SHA-256 hash for a UTF-8 string.
     */
    public static String calculateSHA256(String text) {
        if (text == null) {
            return "UNKNOWN";
        }
        return calculateSHA256(text.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Calculates SHA-256 hash for an entire byte array.
     */
    public static String calculateSHA256(byte[] data) {
        if (data == null) {
            return "UNKNOWN";
        }
        return calculateSHA256(data, data.length);
    }

    /**
     * Calculates SHA-256 hash for a slice of a byte array up to the specified length.
     */
    public static String calculateSHA256(byte[] data, int length) {
        if (data == null || length <= 0) {
            return "UNKNOWN";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance(SHA_256);
            digest.update(data, 0, Math.min(length, data.length));
            return bytesToHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            return "UNKNOWN";
        }
    }

    /**
     * Calculates SHA-256 hash for a file stream.
     */
    public static String calculateSHA256(File file) {
        if (file == null || !file.exists() || !file.isFile()) {
            return "UNKNOWN";
        }
        try (InputStream fis = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance(SHA_256);
            byte[] buffer = new byte[BUFFER_SIZE];
            int bytesRead;
            while ((bytesRead = fis.read(buffer)) > 0) {
                digest.update(buffer, 0, bytesRead);
            }
            return bytesToHex(digest.digest());
        } catch (Exception e) {
            return "UNKNOWN";
        }
    }

    /**
     * Converts a raw byte array into a lowercase hexadecimal string.
     */
    public static String bytesToHex(byte[] bytes) {
        if (bytes == null) {
            return "";
        }
        char[] hexChars = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            hexChars[i * 2] = HEX_DIGITS[v >>> 4];
            hexChars[i * 2 + 1] = HEX_DIGITS[v & 0x0F];
        }
        return new String(hexChars);
    }
}
