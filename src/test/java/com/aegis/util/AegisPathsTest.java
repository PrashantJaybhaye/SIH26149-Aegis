package com.aegis.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class AegisPathsTest {
    @TempDir Path tmp;

    @Test void developmentUsesWorkingDirectory() {
        assertEquals(tmp, AegisPaths.resolveRoot(null, false, null, null, tmp));
    }

    @Test void packagedUsesPerUserLocalAppDataWithoutCreatingFolders() {
        Path local = tmp.resolve("Local");
        Path root = AegisPaths.resolveRoot(null, true, local.toString(), tmp.toString(), tmp);
        assertEquals(local.resolve("Aegis").resolve("UserData"), root);
        assertFalse(Files.exists(root));
    }

    @Test void packagedFallsBackToUserHomeWhenLocalAppDataIsAbsent() {
        assertEquals(tmp.resolve("AppData").resolve("Local").resolve("Aegis").resolve("UserData"),
                AegisPaths.resolveRoot(null, true, null, tmp.toString(), tmp));
    }

    @Test void absoluteOverrideTakesPrecedence() {
        Path custom = tmp.resolve("custom");
        assertEquals(custom, AegisPaths.resolveRoot(custom.toString(), true, null, null, tmp));
    }

    @Test void rejectsBlankRelativeAndExistingFileOverrides() throws Exception {
        for (String value : new String[]{"", "relative", Files.createFile(tmp.resolve("file")).toString()}) {
            assertThrows(IllegalArgumentException.class,
                    () -> AegisPaths.resolveRoot(value, false, null, null, tmp));
        }
    }
}
