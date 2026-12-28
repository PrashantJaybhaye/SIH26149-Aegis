package com.aegis.carver;

import com.aegis.model.StorageDevice;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Locale;
import java.util.Objects;

/** Best-effort Windows source disk comparison, using the mounted-device inventory. */
public final class RecoveryDestinationGuard {
    private RecoveryDestinationGuard() {}

    public static boolean isOnSourceDisk(StorageDevice source, Path destination,
                                         Collection<StorageDevice> devices) {
        return matchesSource(source, resolvedDrive(destination), devices);
    }

    static boolean matchesSource(StorageDevice source, String destinationDrive,
                                 Collection<StorageDevice> devices) {
        if (source == null || destinationDrive == null) return false;
        String sourceDrive = volumeLetter(source.getDevicePath());
        if (destinationDrive.equals(sourceDrive)) return true;

        String sourceDisk = physicalDisk(source);
        if (sourceDisk == null && sourceDrive != null) {
            sourceDisk = diskForVolume(sourceDrive, devices);
        }
        return sourceDisk != null && sourceDisk.equals(diskForVolume(destinationDrive, devices));
    }

    public enum ScanLocation { SAME_DISK, DIFFERENT_DISK, UNKNOWN }

    /** Classifies paths for live-media scanning. Unknown is not permission to write. */
    public static ScanLocation classifyScanLocation(StorageDevice source, Path destination,
                                                    Collection<StorageDevice> devices) {
        try {
            Path existing = destination.toAbsolutePath().normalize();
            while (existing != null && Files.notExists(existing, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                existing = existing.getParent();
            }
            if (existing == null) return ScanLocation.UNKNOWN;
            Path resolved = existing.toRealPath();
            Path root = resolved.getRoot();
            if (root == null || !Files.getFileStore(resolved).equals(Files.getFileStore(root))) {
                return ScanLocation.UNKNOWN;
            }
            return classifyScanDrive(source, volumeLetter(root.toString()), devices);
        } catch (IOException | SecurityException e) {
            return ScanLocation.UNKNOWN;
        }
    }

    static ScanLocation classifyScanDrive(StorageDevice source, String destinationDrive,
                                         Collection<StorageDevice> devices) {
        if (source == null || destinationDrive == null) return ScanLocation.UNKNOWN;
        String sourceDrive = volumeLetter(source.getDevicePath());
        if (destinationDrive.equals(sourceDrive)) return ScanLocation.SAME_DISK;
        String sourceDisk = physicalDisk(source);
        if (sourceDrive != null) {
            String mapped = diskForVolume(sourceDrive, devices);
            if (mapped == null || (sourceDisk != null && !sourceDisk.equals(mapped))) return ScanLocation.UNKNOWN;
            sourceDisk = mapped;
        }
        String destinationDisk = diskForVolume(destinationDrive, devices);
        if (sourceDisk == null || destinationDisk == null) return ScanLocation.UNKNOWN;
        if (sourceDrive == null) {
            String identifiedDisk = sourceDisk;
            if (devices.stream().noneMatch(device -> identifiedDisk.equals(physicalDisk(device)))) {
                return ScanLocation.UNKNOWN;
            }
        }
        return sourceDisk.equals(destinationDisk) ? ScanLocation.SAME_DISK : ScanLocation.DIFFERENT_DISK;
    }

    /** Existing regular file, not a Windows device path. A copied image is not a live disk. */
    public static boolean isFileImage(StorageDevice source) {
        if (source == null || source.isPhysical() || source.getParentDevicePath() != null
                || source.getDevicePath() == null || source.getDevicePath().startsWith("\\\\.\\")) return false;
        try {
            Path path = Path.of(source.getDevicePath());
            return path.isAbsolute() && Files.isRegularFile(path);
        } catch (IllegalArgumentException | SecurityException e) {
            return false;
        }
    }

    private static String resolvedDrive(Path destination) {
        Path absolute = destination.toAbsolutePath().normalize();
        Path existing = absolute;
        while (existing != null && Files.notExists(existing)) {
            existing = existing.getParent();
        }
        if (existing != null) {
            try {
                Path root = existing.toRealPath().getRoot();
                return root == null ? null : volumeLetter(root.toString());
            } catch (IOException ignored) { /* Fall back to the requested drive for the warning. */ }
        }
        return absolute.getRoot() == null ? null : volumeLetter(absolute.getRoot().toString());
    }

    private static String diskForVolume(String volume, Collection<StorageDevice> devices) {
        String found = null;
        for (StorageDevice device : devices) {
            if (volume.equals(volumeLetter(device.getDevicePath()))) {
                String disk = physicalDisk(device);
                if (disk == null) continue;
                if (found != null && !found.equals(disk)) return null;
                found = disk;
            }
        }
        return found;
    }

    private static String physicalDisk(StorageDevice device) {
        String id = stripDevicePrefix(Objects.toString(device.getParentDevicePath(),
                Objects.toString(device.getDevicePath(), ""))).toUpperCase(Locale.ROOT);
        return id.matches("PHYSICALDRIVE[0-9]+") ? id : null;
    }

    private static String volumeLetter(String text) {
        String volume = stripDevicePrefix(Objects.toString(text, ""));
        if (volume.endsWith("\\")) volume = volume.substring(0, volume.length() - 1);
        return volume.matches("[A-Za-z]:") ? volume.toUpperCase(Locale.ROOT) : null;
    }

    private static String stripDevicePrefix(String value) {
        return value.startsWith("\\\\.\\") ? value.substring(4) : value;
    }
}