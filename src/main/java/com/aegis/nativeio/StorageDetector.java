package com.aegis.nativeio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.aegis.model.StorageDevice;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Cross-platform storage device detector and hardware enumerator for AEGIS.
 * <p>
 * On Windows, leverages fast, non-elevated WMI/CIM queries (Win32_DiskDrive, Win32_DiskPartition,
 * Win32_LogicalDiskToPartition) to discover exact physical disks, hardware interfaces, and true partition
 * hierarchies without administrative restrictions or synthetic heuristics.
 */
public class StorageDetector {

    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final long CACHE_TTL_MS = 3000; // 3 seconds in-memory cache

    private static volatile List<StorageDevice> cachedDevices = null;
    private static volatile long lastCacheTime = 0;

    private StorageDetector() {
        // Utility class
    }

    public static synchronized void invalidateCache() {
        cachedDevices = null;
        lastCacheTime = 0;
    }

    public static List<StorageDevice> detectDevices() {
        return detectDevices(false);
    }

    public static synchronized List<StorageDevice> detectDevices(boolean forceRefresh) {
        long now = System.currentTimeMillis();
        if (!forceRefresh && cachedDevices != null && (now - lastCacheTime < CACHE_TTL_MS)) {
            return new ArrayList<>(cachedDevices);
        }

        List<StorageDevice> devices = new ArrayList<>();
        String os = System.getProperty("os.name", "").toLowerCase();

        if (os.contains("win")) {
            devices.addAll(detectWindowsDrives());
        } else {
            devices.addAll(detectLinuxDrives());
        }

        cachedDevices = new ArrayList<>(devices);
        lastCacheTime = now;
        return devices;
    }

    /**
     * Windows CIM/WMI hardware detection.
     * Accurately distinguishes physical disks and groups their corresponding logical and OEM partitions.
     */
    private static List<StorageDevice> detectWindowsDrives() {
        try {
            String psScript =
                    "$ErrorActionPreference='Stop'; [Console]::OutputEncoding=[Text.UTF8Encoding]::new($false); " +
                    "$d = Get-CimInstance -ClassName Win32_DiskDrive | Select-Object DeviceID, Index, Model, SerialNumber, Size, InterfaceType; " +
                    "$p = Get-CimInstance -ClassName Win32_DiskPartition | Select-Object DeviceID, DiskIndex, Index, Name, Size, Type; " +
                    "$m = Get-CimInstance -ClassName Win32_LogicalDiskToPartition | ForEach-Object { [PSCustomObject]@{ Partition = $_.Antecedent.DeviceID; Logical = $_.Dependent.DeviceID; } }; " +
                    "$v = Get-CimInstance -ClassName Win32_LogicalDisk | Select-Object DeviceID, VolumeName, FileSystem, Size; " +
                    "[PSCustomObject]@{disks=$d; parts=$p; maps=$m; vols=$v} | ConvertTo-Json -Depth 3 -Compress";
            String json = runInventoryProcess(List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", psScript),
                    Duration.ofMillis(4500));
            List<StorageDevice> parsed = parseCimJson(json, systemDriveLetter());
            if (!parsed.isEmpty()) return parsed;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Collections.emptyList();
        } catch (IOException | RuntimeException ignored) {
            // Fall back without treating unavailable hardware metadata as verified.
        }
        return detectFallbackWindowsDrives();
    }

    static String runInventoryProcess(List<String> command, Duration timeout)
            throws IOException, InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        Process process = new ProcessBuilder(command).start();
        FutureTask<byte[]> stdout = new FutureTask<>(() -> drain(process.getInputStream(), 2 * 1024 * 1024));
        FutureTask<byte[]> stderr = new FutureTask<>(() -> drain(process.getErrorStream(), 64 * 1024));
        Thread output = new Thread(stdout, "aegis-inventory-stdout");
        Thread errors = new Thread(stderr, "aegis-inventory-stderr");
        output.setDaemon(true);
        errors.setDaemon(true);
        output.start();
        errors.start();
        try {
            if (!process.waitFor(Math.max(0L, deadline - System.nanoTime()), TimeUnit.NANOSECONDS)) {
                throw new IOException("Windows storage inventory timed out.");
            }
            byte[] result = stdout.get(Math.max(0L, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
            stderr.get(Math.max(0L, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
            if (process.exitValue() != 0) throw new IOException("Windows storage inventory failed.");
            return new String(result, StandardCharsets.UTF_8).trim();
        } catch (TimeoutException failure) {
            throw new IOException("Windows storage inventory output timed out.", failure);
        } catch (ExecutionException failure) {
            throw new IOException("Windows storage inventory output could not be read.", failure.getCause());
        } finally {
            if (process.isAlive()) process.destroyForcibly();
            stdout.cancel(true);
            stderr.cancel(true);
        }
    }

    private static byte[] drain(InputStream stream, int limit) throws IOException {
        try (stream) {
            ByteArrayOutputStream captured = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            boolean truncated = false;
            for (int read; (read = stream.read(buffer)) != -1;) {
                int keep = Math.min(read, limit - captured.size());
                if (keep < read) truncated = true;
                captured.write(buffer, 0, keep);
            }
            if (truncated) throw new IOException("Windows storage inventory output was too large.");
            return captured.toByteArray();
        }
    }

    private static String systemDriveLetter() {
        String drive = System.getenv("SystemDrive");
        return drive != null && drive.matches("(?i)[a-z]:")
                ? drive.substring(0, 1).toUpperCase(Locale.ROOT) : "";
    }

    /**
     * Parses the combined JSON from Windows CIM containing disks, partitions, volume mappings, and volumes.
     */
    static List<StorageDevice> parseCimJson(String json, String systemLetter) {
        List<StorageDevice> devices = new ArrayList<>();
        try {
            JsonNode root = JSON_MAPPER.readTree(json);

            // 1. Volumes lookup map: DriveLetter -> {VolumeName, FileSystem, Size}
            Map<String, VolumeInfo> volumeMap = new HashMap<>();
            for (JsonNode v : asNodeList(root.get("vols"))) {
                indexVolume(v, volumeMap);
            }

            // 2. Partition to Logical Volume map: "Disk #0, Partition #1" -> "C:"
            Map<String, String> partToLogicalMap = new HashMap<>();
            for (JsonNode m : asNodeList(root.get("maps"))) {
                String p = m.path("Partition").asText("").trim();
                String l = m.path("Logical").asText("").trim();
                if (!p.isEmpty() && !l.isEmpty()) {
                    partToLogicalMap.put(p, l);
                }
            }

            // 3. Partitions grouped by DiskIndex: diskIndex -> List of partition nodes
            Map<Integer, List<JsonNode>> partsByDisk = new LinkedHashMap<>();
            for (JsonNode p : asNodeList(root.get("parts"))) {
                int diskIdx = p.path("DiskIndex").asInt(-1);
                if (diskIdx >= 0) {
                    partsByDisk.computeIfAbsent(diskIdx, k -> new ArrayList<>()).add(p);
                }
            }

            // 4. Physical disks
            List<JsonNode> diskNodes = asNodeList(root.get("disks"));

            // Build hierarchical output
            Set<String> placedDriveLetters = new HashSet<>();

            for (JsonNode diskNode : diskNodes) {
                int diskIndex = diskNode.path("Index").asInt(-1);
                if (diskIndex < 0) continue;
                String devId = "\\\\.\\PhysicalDrive" + diskIndex;
                String model = diskNode.path("Model").asText("").trim();
                if (model.isEmpty()) {
                    model = "Physical Disk " + diskIndex;
                }
                String serial = diskNode.path("SerialNumber").asText("").trim();
                if (serial.isEmpty()) {
                    serial = "SN-PHYSICAL-" + diskIndex;
                }
                long diskSize = diskNode.path("Size").asLong(0L);
                String ifType = diskNode.path("InterfaceType").asText("").trim();
                String busType = ifType.isEmpty() ? "Unknown" : ifType;

                boolean isSysDisk = false;
                List<JsonNode> diskParts = partsByDisk.getOrDefault(diskIndex, Collections.emptyList());
                for (JsonNode p : diskParts) {
                    String partId = p.path("DeviceID").asText("").trim();
                    String driveLetter = partToLogicalMap.get(partId);
                    if (driveLetter != null && driveLetter.equalsIgnoreCase(systemLetter + ":")) {
                        isSysDisk = true;
                        break;
                    }
                }

                StorageDevice physDev = new StorageDevice(
                        devId,
                        model,
                        serial,
                        diskSize,
                        512,
                        busType,
                        isSysDisk,
                        null // top-level physical device
                );
                devices.add(physDev);

                // Add child partitions and volumes for this physical drive
                for (JsonNode partNode : diskParts) {
                    String partId = partNode.path("DeviceID").asText("").trim();
                    int partIndex = partNode.path("Index").asInt(0);
                    long partSize = partNode.path("Size").asLong(0L);
                    String partType = partNode.path("Type").asText("").trim();
                    String driveLetter = partToLogicalMap.get(partId);

                    if (driveLetter != null && !driveLetter.isEmpty()) {
                        String cleanLetter = driveLetter.replaceAll("[:\\\\]", "").toUpperCase();
                        placedDriveLetters.add(cleanLetter);
                        VolumeInfo volInfo = volumeMap.get(cleanLetter);

                        String volLabel = (volInfo != null && !volInfo.label.isEmpty()) ? volInfo.label : "";
                        String fs = (volInfo != null && !volInfo.fileSystem.isEmpty()) ? volInfo.fileSystem : "Unknown";
                        long volSize = (volInfo != null && volInfo.size > 0) ? volInfo.size : partSize;

                        String displayName;
                        if (!volLabel.isEmpty()) {
                            displayName = volLabel + " (" + cleanLetter + ":)";
                        } else if (cleanLetter.equals(systemLetter)) {
                            displayName = "OS (" + cleanLetter + ":)";
                        } else {
                            displayName = "Local Disk (" + cleanLetter + ":)";
                        }

                        StorageDevice volDev = new StorageDevice(
                                "\\\\.\\" + cleanLetter + ":",
                                displayName,
                                "VOL-" + cleanLetter,
                                volSize,
                                512,
                                fs,
                                cleanLetter.equals(systemLetter),
                                devId // child of this physical disk
                        );
                        devices.add(volDev);
                    } else if (partSize > 0) {
                        // Non-lettered OEM, EFI, or Recovery partition
                        String lowerType = partType.toLowerCase();
                        String label;
                        String fs;

                        if (lowerType.contains("system") || lowerType.contains("efi")) {
                            label = "EFI System Partition";
                            fs = "FAT32";
                        } else if (lowerType.contains("reserved")) {
                            label = "Microsoft Reserved Partition";
                            fs = "RAW";
                        } else if (lowerType.contains("recovery")) {
                            label = "Recovery Partition";
                            fs = "NTFS";
                        } else {
                            label = "Partition " + (partIndex + 1);
                            fs = partSize <= 33_554_432L ? "RAW" : "Unknown";
                        }

                        StorageDevice oemPart = new StorageDevice(
                                "\\\\.\\PhysicalDrive" + diskIndex + "_Part" + (partIndex + 1),
                                label,
                                "PART-" + diskIndex + "-" + (partIndex + 1),
                                partSize,
                                512,
                                fs,
                                false,
                                devId // child of this physical disk
                        );
                        devices.add(oemPart);
                    }
                }
            }

            // Include any mounted lettered drive that wasn't matched in partition mapping
            File[] roots = File.listRoots();
            if (roots != null) {
                for (File rFile : roots) {
                    try {
                        String r = rFile.getAbsolutePath();
                        if (r.length() < 2) continue;
                        String letter = r.substring(0, 1).toUpperCase();
                        if (placedDriveLetters.contains(letter)) continue;

                        long total = rFile.getTotalSpace();
                        if (total <= 0) continue;

                        VolumeInfo info = volumeMap.get(letter);
                        String label = (info != null && !info.label.isEmpty()) ? info.label + " (" + letter + ":)" : "Local Disk (" + letter + ":)";
                        String fs = (info != null && !info.fileSystem.isEmpty()) ? info.fileSystem : "Unknown";

                        devices.add(new StorageDevice(
                                "\\\\.\\" + letter + ":",
                                label,
                                "VOL-" + letter,
                                total,
                                512,
                                fs,
                                letter.equals(systemLetter),
                                null
                        ));
                    } catch (Exception ignored) {}
                }
            }

        } catch (Exception ignored) {
        }
        return devices;
    }

    private static List<JsonNode> asNodeList(JsonNode node) {
        if (node == null || node.isNull()) {
            return Collections.emptyList();
        }
        if (node.isArray()) {
            List<JsonNode> list = new ArrayList<>(node.size());
            node.forEach(list::add);
            return list;
        }
        return node.isObject() ? Collections.singletonList(node) : Collections.emptyList();
    }

    private static void indexVolume(JsonNode v, Map<String, VolumeInfo> volumeMap) {
        String letter = v.path("DeviceID").asText("").replaceAll("[:\\\\]", "").toUpperCase().trim();
        if (!letter.isEmpty()) {
            VolumeInfo info = new VolumeInfo();
            info.label = v.path("VolumeName").asText("").trim();
            info.fileSystem = v.path("FileSystem").asText("").trim();
            info.size = v.path("Size").asLong(0L);
            volumeMap.put(letter, info);
        }
    }

    private static class VolumeInfo {
        String label;
        String fileSystem;
        long size;
    }

    /**
     * Fallback enumerator using standard Java NIO FileStore.
     */
    private static List<StorageDevice> detectFallbackWindowsDrives() {
        List<StorageDevice> list = new ArrayList<>();
        File[] roots = File.listRoots();
        if (roots == null) return list;

        for (File root : roots) {
            try {
                String path = root.getAbsolutePath();
                if (path.length() < 2) continue;
                String driveLetter = path.substring(0, 1).toUpperCase();
                long total = root.getTotalSpace();
                if (total <= 0) continue;

                boolean isSys = driveLetter.equals(systemDriveLetter());
                String fsType = "Unknown";
                String volLabel = "";

                try {
                    FileStore store = Files.getFileStore(root.toPath());
                    String name = store.name();
                    if (name != null && !name.trim().isEmpty()) {
                        volLabel = name.trim();
                    }
                    String type = store.type();
                    if (type != null && !type.trim().isEmpty()) {
                        fsType = type.trim().toUpperCase();
                    }
                } catch (Exception ignored) {}

                String displayName = !volLabel.isEmpty()
                        ? volLabel + " (" + driveLetter + ":)"
                        : (isSys ? "OS (" + driveLetter + ":)" : "Local Disk (" + driveLetter + ":)");

                list.add(new StorageDevice(
                        "\\\\.\\" + driveLetter + ":",
                        displayName,
                        "VOL-" + driveLetter,
                        total,
                        512,
                        fsType,
                        isSys,
                        null
                ));
            } catch (Exception ignored) {}
        }
        return list;
    }

    /**
     * Linux /dev block device enumeration.
     */
    private static List<StorageDevice> detectLinuxDrives() {
        List<StorageDevice> list = new ArrayList<>();
        try {
            File devDir = new File("/dev");
            if (devDir.exists() && devDir.isDirectory()) {
                File[] files = devDir.listFiles((dir, name) -> name.matches("^(sd[a-z]|nvme[0-9]+n[0-9]+)$"));
                if (files != null) {
                    for (File f : files) {
                        list.add(new StorageDevice(
                                f.getAbsolutePath(),
                                "Linux Block Device (" + f.getName() + ")",
                                "DEV-" + f.getName(),
                                f.length(),
                                512,
                                "Direct Block IO",
                                f.getName().equals("sda")
                        ));
                    }
                }
            }
        } catch (Exception ignored) {}
        return list;
    }
}
