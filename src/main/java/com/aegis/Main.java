package com.aegis;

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
        List<StorageDevice> devices = StorageDetector.detectDevices();
        if (devices.isEmpty()) {
            System.out.println("No devices detected.");
            return;
        }

        System.out.println("\n--- SECURE DRIVE ERASER ---");
        for (int i = 0; i < devices.size(); i++) {
            System.out.printf(" %d. %s%n", i + 1, devices.get(i));
        }
        System.out.print("Select drive number to wipe: ");
        try {
            int idx = Integer.parseInt(scanner.nextLine().trim()) - 1;
            if (idx >= 0 && idx < devices.size()) {
                StorageDevice dev = devices.get(idx);
                if (dev.isProtectedSystemDrive()) {
                    System.err.println("SAFETY LOCK: Refusing to wipe OS System Drive (" + dev.getDevicePath() + ")");
                    return;
                }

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
                        AuditBlockchain.getInstance().recordAuditBlock(
                                "DATA_SANITIZATION",
                                dev.getModel(),
                                std.getDisplayName(),
                                verifyHash,
                                "Sanitized " + dev.getFormattedSize() + " (last entropy: " + String.format("%.4f", Math.max(0.0, lastEntropy[0])) + " bits/byte)"
                        );
                        File certDir = new File("reports");
                        ReportGenerator.generateSanitizationCertificate(dev, std, verifyHash, certDir, lastEntropy[0]);
                    }
                } else {
                    System.out.println("\n[ABORTED] Wipe operation cancelled. Confirmation text did not match 'WIPE'.");
                }
            }
        } catch (Exception e) {
            System.err.println("Invalid selection.");
        }
    }

    private static void runFileEraser(Scanner scanner) {
        System.out.print("\nEnter path to file to securely delete: ");
        String filePath = scanner.nextLine().trim();
        File file = new File(filePath);
        if (file.exists()) {
            boolean wiped = FileEraser.wipeFile(file, SanitizationStandard.DOD_5220_22_M);
            System.out.println("Selective File Erasure: " + (wiped ? "SUCCESSFUL" : "FAILED"));
        } else {
            System.err.println("File not found: " + filePath);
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
        File output = new File("carved_output");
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
                            + "\nRun Aegis from a working folder on another physical drive.\nOutput: "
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
            File outputDir = new File("carved_evidence");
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
            System.out.println("\n\n[STEP 4] Generating Tamper-Evident Forensic Audit Certificate PDF...");
            String verifyHash = HashUtil.calculateSHA256(mockDev.getDevicePath() + "|" + wiped + "|" + System.currentTimeMillis());
            AuditBlockchain.Block block = AuditBlockchain.getInstance().recordAuditBlock(
                    "DEMO_BENCHMARK",
                    mockDev.getModel(),
                    SanitizationStandard.NIST_800_88_CLEAR.getDisplayName(),
                    verifyHash,
                    "Carved " + carved.size() + " file(s) and sanitized synthetic image (status: " + (wiped ? "VERIFIED" : "FAILED") + ")"
            );
            File reportsDir = new File("reports");
            File pdfCert = ReportGenerator.generateSanitizationCertificate(mockDev, SanitizationStandard.NIST_800_88_CLEAR,
                    verifyHash, reportsDir, demoEntropy[0]);
            if (pdfCert != null) {
                System.out.println("  [CERTIFICATE CREATED] " + pdfCert.getName() + " | Blockchain Block #" + block.getIndex());
            }

            System.out.println("\n=========================================================================");
            System.out.println("  DEMONSTRATION COMPLETED SUCCESSFULLY! ALL MODULES FUNCTIONAL!          ");
            System.out.println("=========================================================================");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
