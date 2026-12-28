package com.aegis.util;

import java.nio.file.Files;
import java.nio.file.Path;

/** Default locations for application-owned data. Does not create directories. */
public final class AegisPaths {
    private AegisPaths() {}

    public static Path root() {
        return resolveRoot(System.getProperty("aegis.dataDir"),
                Boolean.getBoolean("aegis.packaged"), System.getenv("LOCALAPPDATA"),
                System.getProperty("user.home"), Path.of("").toAbsolutePath());
    }

    static Path resolveRoot(String override, boolean packaged, String localAppData, String home, Path working) {
        Path root;
        if (override != null) {
            root = absolute(override, "aegis.dataDir");
        } else if (packaged) {
            Path local = localAppData == null || localAppData.isBlank()
                    ? absolute(home, "user.home").resolve("AppData").resolve("Local")
                    : absolute(localAppData, "LOCALAPPDATA");
            root = local.resolve("Aegis").resolve("UserData");
        } else {
            root = working;
        }
        root = root.normalize();
        if (Files.exists(root) && !Files.isDirectory(root)) {
            throw new IllegalArgumentException("Aegis data directory is not a directory: " + root);
        }
        return root;
    }

    private static Path absolute(String raw, String setting) {
        if (raw == null || raw.isBlank() || !Path.of(raw).isAbsolute()) {
            throw new IllegalArgumentException(setting + " must be a nonblank absolute directory path.");
        }
        return Path.of(raw);
    }

    public static Path evidence() { return root().resolve("carved_evidence"); }
    public static Path cliRecovery() { return root().resolve("carved_output"); }
    public static Path reports() { return root().resolve("reports"); }
    public static Path ledger() { return reports().resolve("AEGIS_audit_blockchain.json"); }
}
