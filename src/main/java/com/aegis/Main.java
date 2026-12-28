package com.aegis;

import com.aegis.util.AegisPaths;

import com.aegis.audit.ReportGenerator;
import com.aegis.blockchain.AuditBlockchain;
import com.aegis.carver.FileCarver;
import com.aegis.carver.RecoveryDestinationGuard;
import com.aegis.eraser.DriveEraser;
import com.aegis.eraser.FileEraser;
import com.aegis.model.CarvedFile;
import com.aegis.model.SanitizationStandard;
import com.aegis.model.StorageDevice;
import com.aegis.nativeio.StorageDetector;
import com.aegis.ui.GuiLauncher;
import com.aegis.util.FormatUtil;
import com.aegis.util.HashUtil;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;

/**
 * Main application entry point for AEGIS.
 * <p>
 * Supports both modern JavaFX Desktop GUI (default) and robust Command-Line Interface (CLI)
 * with the {@code --cli} switch or as an automatic fallback when running in headless environments.
 */
public class Main {

    public static void main(String[] args) {
        // Suppress PDFBox & FontBox verbose parser warning logs
        java.util.logging.Logger.getLogger("org.apache.pdfbox").setLevel(java.util.logging.Level.OFF);
        java.util.logging.Logger.getLogger("org.apache.fontbox").setLevel(java.util.logging.Level.OFF);

        boolean forceCli = false;
        for (String arg : args) {
            if (arg.equalsIgnoreCase("--cli") || arg.equalsIgnoreCase("-cli")) {
                forceCli = true;
                break;
            }
        }

        if (forceCli) {
            runCli();
        } else {
            try {
                // Launch modern JavaFX Desktop GUI by default
                GuiLauncher.main(args);
            } catch (Throwable t) {
                System.out.println("[INFO] Desktop GUI initialization deferred (" + t.getMessage() + "). Starting CLI mode...");
                runCli();
            }
        }
    }

    public static void runCli() {
        System.out.println("=========================================================================================");
        System.out.println("    AEGIS: Active Erasure & Guarded Information Suite                             ");
        System.out.println("    Automated Digital Forensics & Data Sanitization Platform                             ");
        System.out.println("=========================================================================================");

        Scanner scanner = new Scanner(System.in);

        while (true) {
            System.out.println("\n--- MAIN MENU ---");
            System.out.println("1. Detect & List Connected Storage Drives (Block Level)");
            System.out.println("2. Overwrite a disposable disk image");
            System.out.println("3. Overwrite one selected file");
            System.out.println("4. Run Advanced File Carving & Recovery (Raw Sector Scanner)");
            System.out.println("5. Run End-to-End System Demonstration (Mock Disk Image Test)");
            System.out.println("6. Launch Graphical Desktop App (JavaFX GUI)");
            System.out.println("7. Exit");
            System.out.print("Select Option [1-7]: ");

            if (!scanner.hasNextLine()) return;
            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1":
                    runDetectDrives();
                    break;
                case "2":
                    runDriveEraser(scanner);
                    break;
                case "3":
                    runFileEraser(scanner);
                    break;
                case "4":
                    runFileCarving(scanner);
                    break;
                case "5":
                    runFullDemo();
                    break;
                case "6":
                    new Thread(() -> {
                        try {
                            GuiLauncher.main(new String[0]);
                        } catch (Exception e) {
                            System.err.println("Could not launch GUI: " + e.getMessage());
                        }
                    }).start();
                    break;
                case "7":
                    System.out.println("Exiting AEGIS Platform. Stay Secure!");
                    return;
                default:
                    System.out.println("Invalid choice. Please enter a number between 1 and 7.");
            }
        }
    }

    private static void runDetectDrives() {
        System.out.println("\n[MODULE 1] Querying OS Kernel for Physical Storage Devices...");
        List<StorageDevice> devices = StorageDetector.detectDevices();
        if (devices.isEmpty()) {
            System.out.println("No physical storage devices found or privileges restricted.");
        } else {
            System.out.println("Detected " + devices.size() + " Storage Device(s):");
            for (int i = 0; i < devices.size(); i++) {
                System.out.printf(" %d. %s%n", i + 1, devices.get(i));
            }
        }
    }

    private static void runDriveEraser(Scanner scanner) {
        System.out.print("Enter path to a disposable disk image (.img or .raw): ");
        if (!scanner.hasNextLine()) return;
        try {
            Path image = DriveEraser.requireDiskImage(scanner.nextLine().trim()).toAbsolutePath();
            long size = Files.size(image);
            if (size == 0) {
                System.err.println("Select a nonempty disk image.");
                return;
            }
            StorageDevice dev = new StorageDevice(image.toString(), image.getFileName().toString(),
                    "IMG-" + size, size, 512, "Forensic Disk Image", false);

            System.out.print("Select Standard (1: NIST 800-88 Clear, 2: DoD 5220.22-M 3-Pass, 3: Zero Fill): ");
            String stdChoice = scanner.nextLine().trim();
            SanitizationStandard std;
            if ("2".equals(stdChoice)) {
                std = SanitizationStandard.DOD_5220_22_M;
            } else if ("3".equals(stdChoice)) {
                std = SanitizationStandard.ZERO_FILL;
            } else {
                std = SanitizationStandard.NIST_800_88_CLEAR;
            }

            System.out.printf("CONFIRMATION: Are you sure you want to PERMANENTLY WIPE %s using %s? (type 'WIPE' to proceed): ",
                    dev.getDevicePath(), std.getDisplayName());
            String confirm = scanner.nextLine().trim();
            if (confirm.equalsIgnoreCase("WIPE")) {
                final double[] lastEntropy = new double[]{-1.0};
                boolean success = DriveEraser.sanitizeDrive(dev, std, (pass, totalPasses, bytes, total, entropy, pattern) -> {
                    double pct = total > 0 ? (double) bytes / total * 100 : 0.0;
                    lastEntropy[0] = entropy;
                    System.out.printf("\r[PROGRESS] %s | Pass %d/%d: %.1f%% | Entropy: %.4f bits/byte",
                            pattern, pass, totalPasses, pct, entropy);
                });

                System.out.println("\nErasure status: " + (success ? "SUCCESSFUL" : "FAILED"));

                if (success) {
                    String verifyHash = HashUtil.calculateSHA256(dev.getDevicePath() + "|" + std.name() + "|" + System.currentTimeMillis());
                    AuditBlockchain.Block entry = terminalAudit(
                            "DATA_SANITIZATION",
                            dev.getModel(),
                            std.getDisplayName(),
                            verifyHash,
                            "Sanitized " + dev.getFormattedSize() + " (last entropy: " + String.format("%.4f", Math.max(0.0, lastEntropy[0])) + " bits/byte)"
                    );
                    File certDir = AegisPaths.reports().toFile();
                    if (entry != null && ReportGenerator.generateSanitizationCertificate(
                            dev, std, entry.getHash(), certDir, lastEntropy[0]) == null) {
                        System.err.println("Image overwritten and audit entry saved, but the PDF was not saved.");
                    }
                }
            } else {
                System.out.println("\n[ABORTED] Wipe operation cancelled. Confirmation text did not match 'WIPE'.");
            }
        } catch (Exception e) {
            System.err.println("Disk image operation failed: " + e.getMessage());
        }
    }

    private static void runFileEraser(Scanner scanner) {
        System.out.print("\nEnter the path to one disposable file: ");
        if (!scanner.hasNextLine()) return;
        String input = scanner.nextLine().trim();
        if (input.isBlank()) return;
        try {
            Path target = Path.of(input).toAbsolutePath().normalize();
            System.out.println("Selected file: " + target);
            System.out.print("Type ERASE to overwrite and delete this file: ");
            if (!scanner.hasNextLine() || !"ERASE".equals(scanner.nextLine().trim())) {
                System.out.println("File erase cancelled. No changes made.");
                return;
            }
            boolean erased = FileEraser.wipeFile(target.toFile(), SanitizationStandard.DOD_5220_22_M);
            System.out.println(erased ? "File overwritten and deleted." : "File erase did not complete. Check the file before retrying.");
            if (erased) terminalAudit("FILE_ERASE", target.getFileName().toString(),
                    SanitizationStandard.DOD_5220_22_M.getDisplayName(), "Not recorded",
                    "One selected file overwritten and deleted; other copies were not verified.");
        } catch (IllegalArgumentException | SecurityException invalid) {
            System.err.println("File erase not started: select a valid regular file.");
        }
    }

    private static AuditBlockchain.Block terminalAudit(String action, String target, String method,
                                                       String evidence, String detail) {
        try {
            return AuditBlockchain.getInstance().recordAuditBlock(action, target, method, evidence, detail);
        } catch (AuditBlockchain.AuditPersistenceException unavailable) {
            System.err.println("Operation succeeded, but the audit was not saved. No audit PDF was created.");
            return null;
        }
    }

    private static void runFileCarving(Scanner scanner) {
        System.out.print("\nEnter a disk-image file, Windows drive letter, or physical drive: ");
        if (!scanner.hasNextLine()) return;
        String input = scanner.nextLine().trim();
        if (input.isBlank()) {
            System.err.println("Scan not started: no source selected.");
            return;
        }
        String normalized = FileCarver.normalizeDevicePath(input);
        StorageDevice source = new StorageDevice(normalized, "Scan source", null, 0, 512, "Unknown", false);
        File output = AegisPaths.cliRecovery().toFile();
        try {
            if (normalized.startsWith("\\\\.\\")) {
                String device = normalized.substring(4);
                if (!device.matches("(?i:PhysicalDrive[0-9]+|[A-Z]:)")) {
                    System.err.println("Scan not started: unsupported Windows device path.");
                    return;
                }
                var result = RecoveryDestinationGuard.classifyScanLocation(
                        source, output.toPath(), StorageDetector.detectDevices(true));
                if (result != RecoveryDestinationGuard.ScanLocation.DIFFERENT_DISK) {
                    String reason = result == RecoveryDestinationGuard.ScanLocation.SAME_DISK
                            ? "Output is on the same physical disk as the source."
                            : "Couldn't verify that the output is on a different physical disk.";
                    System.err.println("Scan not started: " + reason
                            + "\nUse an Aegis data folder on another physical drive (set -Daegis.dataDir to an absolute path).\nOutput: "
                            + output.getAbsolutePath());
                    return;
                }
            } else {
                Path image = Path.of(input).toAbsolutePath().normalize();
                source = new StorageDevice(image.toString(), "Disk image", null, 0, 512, "Image", false);
                if (!RecoveryDestinationGuard.isFileImage(source)) {
                    System.err.println("Scan not started: choose an existing disk-image file, not a folder.");
                    return;
                }
            }

            System.out.println("\nScanning raw sectors...");
            List<CarvedFile> carved = FileCarver.carveDevice(source.getDevicePath(), output,
                    (phase, current, sectors, bytes, total, count, entropy, latest) -> {
                        if (latest != null) {
                            System.out.printf("  Found %s%s after scanning %s%n",
                                    latest.getId(), latest.getExtension(), FormatUtil.formatBytes(bytes));
                        }
                    });
            System.out.printf("Scan complete. %d file(s) found.%n", carved.size());
            if (carved.isEmpty()) {
                System.out.println("No supported file signatures found.");
            } else {
                for (CarvedFile file : carved) System.out.println(" - " + file);
            }
        } catch (IOException | IllegalArgumentException | SecurityException e) {
            System.err.println("Scan failed: " + e.getMessage()
                    + "\nAny files already written to " + output.getAbsolutePath() + " are partial results.");
        }
    }

    private static void runFullDemo() {
        System.out.println("\n=========================================================================");
        System.out.println("  RUNNING AEGIS INTEGRATED DEMONSTRATION & BENCHMARK SUITE            ");
        System.out.println("=========================================================================");

        try {
            // 1. Create a 10MB Mock RAW Disk Image with Embedded Evidence
            File mockImage = java.nio.file.Files.createTempFile("aegis-cli-demo-", ".raw").toFile();
            mockImage.deleteOnExit();
            System.out.println("[STEP 1] Generating 10 MB Mock Forensic Raw Disk Image: " + mockImage.getAbsolutePath());
            FileCarver.generateSyntheticEvidenceDisk(mockImage);

            // 2. Perform File Carving on Raw Evidence
            System.out.println("\n[STEP 2] Running Advanced File Carving on Raw Disk Image...");
            File outputDir = AegisPaths.evidence().toFile();
            List<CarvedFile> carved = FileCarver.carveDevice(mockImage.getAbsolutePath(), outputDir);

            System.out.println("\nExtracted Evidence Results:");
            for (CarvedFile cf : carved) {
                System.out.println("  [FOUND EVIDENCE] " + cf);
            }

            // 3. Perform Sanitization Wiping of Evidence Image (NIST SP 800-88 Clear)
            System.out.println("\n[STEP 3] Wiping Mock Disk Image using NIST SP 800-88 Rev 1 (Clear)...");
            StorageDevice mockDev = new StorageDevice(mockImage.getAbsolutePath(), "Mock Synthetic Evidence Disk", "AEGIS-DEMO-001", mockImage.length(), 512, "Synthetic", false);
            final double[] demoEntropy = new double[]{-1.0};
            boolean wiped = DriveEraser.sanitizeDrive(mockDev, SanitizationStandard.NIST_800_88_CLEAR, (pass, total, bytes, totalB, entropy, pattern) -> {
                demoEntropy[0] = entropy;
                System.out.printf("\r  [WIPE PROGRESS] Pass %d/%d | Written: %s | Buffer Entropy: %.4f bits/byte",
                        pass, total, FormatUtil.formatBytes(bytes), entropy);
            });

            if (!wiped) {
                System.err.println("\nDemo stopped: the sample image overwrite could not be verified. No report was created.");
                return;
            }

            // 4. Generate a local demonstration report
            System.out.println("\n\n[STEP 4] Saving the local audit entry and PDF report...");
            String verifyHash = HashUtil.calculateSHA256(mockDev.getDevicePath() + "|" + wiped + "|" + System.currentTimeMillis());
            AuditBlockchain.Block block = terminalAudit(
                    "DEMO_BENCHMARK",
                    mockDev.getModel(),
                    SanitizationStandard.NIST_800_88_CLEAR.getDisplayName(),
                    verifyHash,
                    "Carved " + carved.size() + " file(s) and sanitized synthetic image (status: " + (wiped ? "VERIFIED" : "FAILED") + ")"
            );
            if (block == null) return;
            File reportsDir = AegisPaths.reports().toFile();
            File pdfCert = ReportGenerator.generateSanitizationCertificate(mockDev, SanitizationStandard.NIST_800_88_CLEAR,
                    block.getHash(), reportsDir, demoEntropy[0]);
            if (pdfCert == null) {
                System.err.println("Demo recovery and image overwrite succeeded, but the PDF was not saved.");
                return;
            }
            System.out.println("  [REPORT SAVED] " + pdfCert.getName() + " | Local audit entry #" + block.getIndex());

            System.out.println("\n=========================================================================");
            System.out.println("  DEMONSTRATION COMPLETED SUCCESSFULLY! ALL MODULES FUNCTIONAL!          ");
            System.out.println("=========================================================================");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
