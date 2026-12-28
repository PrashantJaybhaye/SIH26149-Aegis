package com.aegis.eraser;

import com.aegis.model.SanitizationStandard;
import com.aegis.model.StorageDevice;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class DriveEraserTest {
    @TempDir
    Path tmp;

    @Test
    void refusesDriveLetterOrRawDeviceWithoutRunningNativeCommands() {
        for (String path : new String[]{"R:", "R:\\", "\\\\.\\PhysicalDrive99", "/dev/not-a-real-device"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> DriveEraser.sanitizeDrive(device(path, 4), SanitizationStandard.ZERO_FILL, null));
        }
    }

    @Test
    void rejectsMissingImageWithoutCreatingIt() {
        Path missing = tmp.resolve("missing.img");
        assertThrows(IllegalArgumentException.class,
                () -> DriveEraser.sanitizeDrive(device(missing.toString(), 4), SanitizationStandard.ZERO_FILL, null));
        assertFalse(Files.exists(missing));
    }

    @Test
    void mismatchedSizeLeavesImageUntouched() throws Exception {
        byte[] input = {1, 2, 3, 4};
        Path image = Files.write(tmp.resolve("demo.raw"), input);
        assertFalse(DriveEraser.sanitizeDrive(device(image.toString(), 3), SanitizationStandard.ZERO_FILL, null));
        assertArrayEquals(input, Files.readAllBytes(image));
    }

    @Test
    void overwritesOnlyTheDisposableImage() throws Exception {
        Path image = Files.write(tmp.resolve("demo.raw"), new byte[]{1, 2, 3, 4});
        Path neighbor = Files.write(tmp.resolve("neighbor.raw"), new byte[]{5, 6});
        assertTrue(DriveEraser.sanitizeDrive(device(image.toString(), 4), SanitizationStandard.ZERO_FILL, null));
        assertArrayEquals(new byte[4], Files.readAllBytes(image));
        assertArrayEquals(new byte[]{5, 6}, Files.readAllBytes(neighbor));
    }

    private static StorageDevice device(String path, long size) {
        return new StorageDevice(path, "Synthetic fixture", "TEST", size, 512, "Synthetic", false);
    }
}
