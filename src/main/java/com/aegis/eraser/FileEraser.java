package com.aegis.eraser;

import com.aegis.model.SanitizationStandard;
import com.sun.jna.Memory;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinBase;
import com.sun.jna.platform.win32.WinDef.DWORD;
import com.sun.jna.platform.win32.WinNT;
import java.util.HexFormat;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.SecureRandom;

/** Overwrites and unlinks one explicitly selected disposable regular file. */
public final class FileEraser {
    private static final int BUFFER_SIZE = 8192;

    private FileEraser() {}

    public static boolean wipeFile(File file, SanitizationStandard standard) {
        return wipeFile(file, standard, false);
    }

    public static boolean wipeFile(File file, SanitizationStandard standard, boolean quiet) {
        if (file == null || Thread.currentThread().isInterrupted()) return false;
        SanitizationStandard effective = standard == null ? SanitizationStandard.DOD_5220_22_M : standard;
        try {
            Path path = file.toPath().toAbsolutePath().normalize();
            if (path.getFileName() == null || path.getRoot() == null || path.toString().startsWith("\\")
                    || path.getFileName().toString().contains(":")) return false;
            Path real = path.toRealPath();
            if (!path.equals(real)) return false;

            Target original = targetAttributes(path);
            long size = original.size();
            byte[] bytes = new byte[BUFFER_SIZE];
            SecureRandom random = new SecureRandom();

            try (FileChannel channel = FileChannel.open(path, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
                requireSameTarget(path, original);
                if (channel.size() != size) return false;
                for (int pass = 1; pass <= effective.getTotalPasses(); pass++) {
                    if (Thread.currentThread().isInterrupted()) return false;
                    channel.position(0);
                    long remaining = size;
                    while (remaining > 0) {
                        if (Thread.currentThread().isInterrupted()) return false;
                        int count = (int) Math.min(bytes.length, remaining);
                        DriveEraser.fillPatternBuffer(bytes, count, effective, pass, random);
                        ByteBuffer buffer = ByteBuffer.wrap(bytes, 0, count);
                        while (buffer.hasRemaining()) {
                            int written = channel.write(buffer);
                            if (written <= 0) throw new IOException("File write made no progress.");
                            remaining -= written;
                        }
                    }
                    if (channel.size() != size) return false;
                    channel.force(true);
                }
            }

            if (Thread.currentThread().isInterrupted()) return false;
            requireSameTarget(path, original);
            Files.delete(path);
            if (!quiet) System.out.printf("[FILE ERASED] %s (Size: %d bytes)%n", file.getName(), size);
            return true;
        } catch (Exception e) {
            if (!quiet) System.err.println("File overwrite and deletion did not finish: " + e.getMessage());
            return false;
        }
    }

    private record Target(Object key, long size) {}

    private static Target targetAttributes(Path path) throws IOException {
        BasicFileAttributes attrs = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!attrs.isRegularFile() || !path.equals(path.toRealPath())) {
            throw new IOException("Select a local regular file, not a link.");
        }
        if (java.io.File.separatorChar == '\\') {
            return new Target(windowsIdentity(path), attrs.size());
        }
        if (attrs.fileKey() == null || !path.getFileSystem().supportedFileAttributeViews().contains("unix")
                || ((Number) Files.getAttribute(path, "unix:nlink", LinkOption.NOFOLLOW_LINKS)).longValue() != 1) {
            throw new IOException("Select a file with a verifiable identity and one link.");
        }
        return new Target(attrs.fileKey(), attrs.size());
    }

    private static String windowsIdentity(Path path) throws IOException {
        final int readAttributes = 0x80, shareAll = 7, openReparsePoint = 0x00200000;
        final int fileIdInfo = 18, fileStandardInfo = 1;
        WinNT.HANDLE handle = Kernel32.INSTANCE.CreateFile(path.toString(), readAttributes, shareAll,
                null, WinNT.OPEN_EXISTING, openReparsePoint, null);
        if (handle == null || WinBase.INVALID_HANDLE_VALUE.equals(handle)) {
            throw new IOException("Could not open file metadata.");
        }
        try (Memory id = new Memory(24); Memory standard = new Memory(24)) {
            // FILE_ID_INFO: 64-bit volume serial + 128-bit file identifier.
            // FILE_STANDARD_INFO: two 64-bit sizes, then DWORD hard-link count.
            if (!Kernel32.INSTANCE.GetFileInformationByHandleEx(handle, fileIdInfo, id, new DWORD(24))
                    || !Kernel32.INSTANCE.GetFileInformationByHandleEx(handle, fileStandardInfo, standard, new DWORD(24))
                    || standard.getInt(16) != 1) {
                throw new IOException("Could not verify a single-link local file.");
            }
            return HexFormat.of().formatHex(id.getByteArray(0, 24));
        } finally {
            Kernel32.INSTANCE.CloseHandle(handle);
        }
    }

    private static void requireSameTarget(Path path, Target original) throws IOException {
        if (!original.equals(targetAttributes(path))) {
            throw new IOException("Selected file changed during the operation.");
        }
    }
}