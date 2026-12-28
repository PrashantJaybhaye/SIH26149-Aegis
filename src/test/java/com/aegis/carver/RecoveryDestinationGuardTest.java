package com.aegis.carver;

import com.aegis.model.StorageDevice;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RecoveryDestinationGuardTest {
    private static StorageDevice storage(String path, String parent) {
        return new StorageDevice(path, "Fixture", "TEST", 0, 512, "Synthetic", false, parent);
    }

    private static final String INTERNAL = "\\\\.\\PhysicalDrive0";
    private static final String USB = "\\\\.\\PhysicalDrive1";
    private static final StorageDevice OS = storage("\\\\.\\C:", INTERNAL);
    private static final StorageDevice DATA = storage("\\\\.\\D:", INTERNAL);
    private static final StorageDevice REMOVABLE = storage("\\\\.\\F:", USB);
    private static final List<StorageDevice> INVENTORY = List.of(OS, DATA, REMOVABLE);

    @Test void matchesSameLetterEvenWithoutInventory() {
        assertTrue(RecoveryDestinationGuard.matchesSource(storage("\\\\.\\c:", null), "C:", List.of()));
    }

    @Test void matchesDifferentPartitionsOnOneDisk() {
        assertTrue(RecoveryDestinationGuard.matchesSource(DATA, "C:", INVENTORY));
    }

    @Test void matchesPhysicalDiskAndItsMountedVolume() {
        assertTrue(RecoveryDestinationGuard.matchesSource(storage(INTERNAL, null), "D:", INVENTORY));
    }

    @Test void matchesTechnicalPartitionThroughItsParent() {
        assertTrue(RecoveryDestinationGuard.matchesSource(storage(INTERNAL + "_Part1", INTERNAL), "C:", INVENTORY));
    }

    @Test void doesNotWarnForSeparateDisk() {
        assertFalse(RecoveryDestinationGuard.matchesSource(DATA, "F:", INVENTORY));
    }

    @Test void imageFileDoesNotMakeItsHostVolumeTheSource() {
        assertFalse(RecoveryDestinationGuard.matchesSource(storage("C:\\sample.raw", null), "C:", INVENTORY));
    }

    @Test void cannotClaimThatUnknownDestinationMatches() {
        assertFalse(RecoveryDestinationGuard.matchesSource(DATA, null, INVENTORY));
        assertFalse(RecoveryDestinationGuard.matchesSource(DATA, "Z:", INVENTORY));
    }

    @Test void resolvesDriveOfNewFolderWithoutCreatingIt() throws Exception {
        Path root = Path.of("").toAbsolutePath().getRoot();
        org.junit.jupiter.api.Assumptions.assumeTrue(root != null && root.toString().matches("[A-Za-z]:\\\\"));
        var temp = java.nio.file.Files.createTempDirectory("aegis-drive-guard-");
        try {
            String tempDrive = temp.toRealPath().getRoot().toString().substring(0, 2);
            var target = temp.resolve("not-created").resolve("nested");
            assertTrue(RecoveryDestinationGuard.isOnSourceDisk(storage(tempDrive, null), target, List.of()));
            assertFalse(java.nio.file.Files.exists(target));
        } finally {
            java.nio.file.Files.delete(temp);
        }
    }

    @Test void prescanRejectsAnotherPartitionOfSourceDisk() {
        assertEquals(RecoveryDestinationGuard.ScanLocation.SAME_DISK,
                RecoveryDestinationGuard.classifyScanDrive(DATA, "C:", INVENTORY));
    }

    @Test void prescanAcceptsVerifiedSeparatePhysicalDisk() {
        assertEquals(RecoveryDestinationGuard.ScanLocation.DIFFERENT_DISK,
                RecoveryDestinationGuard.classifyScanDrive(DATA, "F:", INVENTORY));
    }

    @Test void prescanLeavesUnknownOrConflictingMappingsUnverified() {
        assertEquals(RecoveryDestinationGuard.ScanLocation.UNKNOWN,
                RecoveryDestinationGuard.classifyScanDrive(DATA, "Z:", INVENTORY));
        assertEquals(RecoveryDestinationGuard.ScanLocation.UNKNOWN,
                RecoveryDestinationGuard.classifyScanDrive(DATA, "F:", List.of(DATA, REMOVABLE, storage("F:", INTERNAL))));
        assertEquals(RecoveryDestinationGuard.ScanLocation.UNKNOWN,
                RecoveryDestinationGuard.classifyScanDrive(DATA, "F:", List.of(REMOVABLE)));
    }

    @Test void prescanRejectsPhysicalDiskNotPresentInInventory() {
        assertEquals(RecoveryDestinationGuard.ScanLocation.UNKNOWN,
                RecoveryDestinationGuard.classifyScanDrive(
                        storage("\\\\.\\" + "PhysicalDrive999", null), "C:", INVENTORY));
        assertEquals(RecoveryDestinationGuard.ScanLocation.DIFFERENT_DISK,
                RecoveryDestinationGuard.classifyScanDrive(storage(USB, null), "C:", INVENTORY));
    }

    @Test void prescanResolvesWorkingFolderWithoutWriting(@org.junit.jupiter.api.io.TempDir Path temp) throws Exception {
        Path root = temp.toRealPath().getRoot();
        org.junit.jupiter.api.Assumptions.assumeTrue(root != null && root.toString().matches("[A-Za-z]:\\\\"));
        String drive = root.toString().substring(0, 2);
        Path target = temp.resolve("output-not-created");
        assertEquals(RecoveryDestinationGuard.ScanLocation.SAME_DISK,
                RecoveryDestinationGuard.classifyScanLocation(storage(drive, null), target, List.of()));
        assertFalse(java.nio.file.Files.exists(target));
    }

    @Test void onlyExistingRegularDiskImagesGetFileSourceTreatment(
            @org.junit.jupiter.api.io.TempDir Path temp) throws Exception {
        Path image = java.nio.file.Files.createFile(temp.resolve("sample.dd"));
        assertTrue(RecoveryDestinationGuard.isFileImage(storage(image.toString(), null)));
        assertFalse(RecoveryDestinationGuard.isFileImage(storage(temp.toString(), null)));
        assertFalse(RecoveryDestinationGuard.isFileImage(storage(temp.resolve("missing.raw").toString(), null)));
        assertFalse(RecoveryDestinationGuard.isFileImage(REMOVABLE));
    }
}
