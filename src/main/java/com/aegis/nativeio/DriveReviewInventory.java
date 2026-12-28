package com.aegis.nativeio;

import com.aegis.model.StorageDevice;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

/** Windows inventory for inspection only. This class has no disk write operation. */
public final class DriveReviewInventory {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String QUERY = """
            $ErrorActionPreference = 'Stop'
            $ProgressPreference = 'SilentlyContinue'
            [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)
            $disks = @(Get-Disk)
            $volumes = @{}
            try {
              foreach ($v in @(Get-CimInstance Win32_LogicalDisk)) {
                $letter = ([string]$v.DeviceID).TrimEnd(':')
                if ($letter -match '^[A-Z]$') { $volumes[$letter] = $v }
              }
            } catch {}
            $rows = @(foreach ($d in $disks) {
              $number = [int]$d.Number
              $parts = @()
              $complete = $false
              if ($null -ne $d.NumberOfPartitions -and [int]$d.NumberOfPartitions -eq 0) {
                $complete = $true
              } else {
                try {
                  $parts = @(foreach ($p in @(Get-Partition -DiskNumber $number)) {
                    $letter = [string]$p.DriveLetter
                    if ($letter -notmatch '^[A-Z]$') { $letter = '' }
                    $vol = if ($letter) { $volumes[$letter] } else { $null }
                    [pscustomobject]@{
                      number=[int]$p.PartitionNumber; offset=[long]$p.Offset; size=[long]$p.Size
                      letter=$letter; type=[string]$p.Type; label=[string]$vol.VolumeName
                      fs=[string]$vol.FileSystem; boot=$p.IsBoot; system=$p.IsSystem
                    }
                  })
                  $complete = $null -ne $d.NumberOfPartitions -and $parts.Count -eq [int]$d.NumberOfPartitions
                } catch {}
              }
              $id = ([string]$d.SerialNumber).Trim()
              if ($id.Length -gt 4) { $id = $id.Substring($id.Length - 4) } else { $id = '' }
              [pscustomobject]@{
                number=$number; model=[string]$d.FriendlyName; bus=[string]$d.BusType; size=[long]$d.Size
                style=[string]$d.PartitionStyle; suffix=$id; boot=$d.IsBoot; system=$d.IsSystem
                offline=$d.IsOffline; readOnly=$d.IsReadOnly; complete=$complete; parts=$parts
              }
            })
            [pscustomobject]@{ disks=$rows; windowsDrive=$env:SystemDrive } | ConvertTo-Json -Depth 6 -Compress
            """;

    private DriveReviewInventory() {}

    public enum Protection { WINDOWS, NOT_REPORTED, UNKNOWN }
    public record Partition(String number, String name, String fileSystem, long offset, long size, boolean gap) {}
    public record Drive(int number, String model, String bus, long bytes, String style, String idSuffix,
                        Protection protection, Boolean offline, Boolean readOnly,
                        boolean complete, List<Partition> partitions) {
        public Drive {
            partitions = List.copyOf(partitions);
        }

        public String status() {
            if (protection == Protection.WINDOWS) return "System disk";
            if (Boolean.TRUE.equals(offline)) return "Offline";
            if (!complete || protection == Protection.UNKNOWN) return "Not fully verified";
            return "Review only";
        }
    }

    public static List<Drive> load() {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) return List.of();
        try {
            List<Drive> drives = parse(queryWindows());
            if (!drives.isEmpty()) return drives;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return List.of();
        } catch (IOException | RuntimeException unavailable) {
            // Lower-privilege WMI fallback. It does not claim it knows the full layout.
        }
        return summarize(StorageDetector.detectDevices());
    }

    private static String queryWindows() throws IOException, InterruptedException {
        String root = System.getenv("SystemRoot");
        if (root == null || root.isBlank()) throw new IOException("Windows directory unavailable");
        String ps = Path.of(root,"System32","WindowsPowerShell","v1.0","powershell.exe").toString();
        Process process = new ProcessBuilder(ps,"-NoLogo","-NoProfile","-NonInteractive","-EncodedCommand",
                Base64.getEncoder().encodeToString(QUERY.getBytes(StandardCharsets.UTF_16LE)))
                .redirectErrorStream(true).start();
        FutureTask<byte[]> read = new FutureTask<>(() -> process.getInputStream().readNBytes(4 * 1024 * 1024));
        Thread reader = new Thread(read, "aegis-drive-metadata-reader");
        reader.setDaemon(true);
        reader.start();
        try {
            if (!process.waitFor(24, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new IOException("Storage metadata unavailable");
            return new String(read.get(2, TimeUnit.SECONDS), StandardCharsets.UTF_8).trim();
        } catch (ExecutionException | TimeoutException ex) {
            throw new IOException("Storage metadata unavailable", ex);
        } finally {
            if (process.isAlive()) process.destroyForcibly();
            read.cancel(true);
        }
    }

    static List<Drive> parse(String json) throws IOException {
        JsonNode root = JSON.readTree(json);
        if (root == null || !root.path("disks").isArray()) throw new IOException("Invalid drive inventory");
        String windows = root.path("windowsDrive").asText("");
        List<Drive> drives = new ArrayList<>();
        for (JsonNode disk : root.path("disks")) {
            int number = disk.path("number").asInt(-1);
            if (number < 0) continue;
            long capacity = Math.max(0, disk.path("size").asLong());
            boolean system = disk.path("boot").asBoolean(false) || disk.path("system").asBoolean(false);
            boolean flagsReported = disk.path("boot").isBoolean() && disk.path("system").isBoolean();
            List<Partition> parts = new ArrayList<>();
            for (JsonNode p : disk.path("parts")) {
                String letter = p.path("letter").asText("").trim();
                String type = or(p.path("type").asText(""), "Partition");
                String label = p.path("label").asText("").trim();
                String name = or(label, type) + (letter.matches("[A-Za-z]") ? " (" + letter + ":)" : " (no letter)");
                if (p.path("boot").asBoolean(false) || p.path("system").asBoolean(false)
                        || (letter.matches("[A-Za-z]") && (letter + ":").equalsIgnoreCase(windows))) system = true;
                parts.add(new Partition(p.path("number").asText("?"), name, or(p.path("fs").asText(""), "Unknown"),
                        p.path("offset").asLong(-1), p.path("size").asLong(-1), false));
            }
            parts.sort(Comparator.comparingLong(Partition::offset));
            boolean complete = disk.path("complete").asBoolean(false) && capacity > 0
                    && !disk.path("offline").asBoolean(false) && rangesValid(parts, capacity);
            if (complete) parts = addGaps(parts, capacity);
            String suffix = disk.path("suffix").asText("");
            if (suffix.length() > 4) suffix = suffix.substring(suffix.length() - 4);
            drives.add(new Drive(number, or(disk.path("model").asText(""), "Disk " + number),
                    or(disk.path("bus").asText(""), "Unknown"), capacity, or(disk.path("style").asText(""), "Unknown"),
                    or(suffix, "Unavailable"), system ? Protection.WINDOWS
                    : flagsReported ? Protection.NOT_REPORTED : Protection.UNKNOWN, bool(disk.path("offline")),
                    bool(disk.path("readOnly")), complete, parts));
        }
        drives.sort(Comparator.comparingInt(Drive::number));
        return List.copyOf(drives);
    }

    private static boolean rangesValid(List<Partition> parts, long bytes) {
        long end = 0;
        for (Partition part : parts) {
            if (part.offset() < end || part.size() <= 0 || part.offset() > bytes || part.size() > bytes - part.offset())
                return false;
            end = part.offset() + part.size();
        }
        return true;
    }

    private static List<Partition> addGaps(List<Partition> parts, long capacity) {
        var map = new ArrayList<Partition>();
        long end = 0;
        for (Partition part : parts) {
            if (part.offset() > end) map.add(new Partition("--","Outside listed partitions","--",end,part.offset()-end,true));
            map.add(part);
            end = part.offset() + part.size();
        }
        if (capacity > end) map.add(new Partition("--","Outside listed partitions","--",end,capacity-end,true));
        return map;
    }

    /** Convert the existing Home inventory without making another Windows request. */
    public static List<Drive> summarize(List<StorageDevice> entries) {
        var drives = new ArrayList<Drive>();
        for (StorageDevice disk : entries) {
            if (!disk.isPhysical()) continue;
            String path = disk.getDevicePath();
            String num = path.substring(path.toLowerCase(Locale.ROOT).lastIndexOf("physicaldrive") + "physicaldrive".length());
            int number;
            try { number = Integer.parseInt(num); }
            catch (NumberFormatException ex) { continue; }
            var parts = new ArrayList<Partition>();
            boolean system = disk.isProtectedSystemDrive();
            for (StorageDevice p : entries) {
                if (!path.equalsIgnoreCase(p.getParentDevicePath())) continue;
                system |= p.isProtectedSystemDrive();
                parts.add(new Partition("--",p.getModel(),p.isLetteredVolume() ? p.getInterfaceType() : "Unknown",
                        -1,p.getTotalBytes(),false));
            }
            drives.add(new Drive(number, disk.getModel(), disk.getInterfaceType(), disk.getTotalBytes(), "Unknown",
                    "Unavailable", system ? Protection.WINDOWS : Protection.UNKNOWN, null, null, false, parts));
        }
        drives.sort(Comparator.comparingInt(Drive::number));
        return List.copyOf(drives);
    }

    private static Boolean bool(JsonNode node) { return node.isBoolean() ? node.asBoolean() : null; }
    private static String or(String value, String fallback) { return value.isBlank() ? fallback : value; }
}
