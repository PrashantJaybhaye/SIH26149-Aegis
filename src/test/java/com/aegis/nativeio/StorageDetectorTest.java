package com.aegis.nativeio;

import com.aegis.model.StorageDevice;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StorageDetectorTest {

    @Test void drainsBothProcessStreamsWithoutDeadlock() throws Exception {
        assertEquals("{\"inventory\":true}",
                StorageDetector.runInventoryProcess(command("output"), Duration.ofSeconds(5)));
    }

    @Test void processWithOpenPipesIsBoundedByDeadline() {
        long started = System.nanoTime();
        IOException failure = assertThrows(IOException.class,
                () -> StorageDetector.runInventoryProcess(command("stalled"), Duration.ofMillis(650)));
        assertTrue(failure.getMessage().contains("timed out"));
        assertTrue(Duration.ofNanos(System.nanoTime() - started).compareTo(Duration.ofSeconds(4)) < 0);
    }

    @Test void rejectsUnsuccessfulProcessEvenWhenItEmitsValidJson() {
        assertThrows(IOException.class,
                () -> StorageDetector.runInventoryProcess(command("failed"), Duration.ofSeconds(5)));
    }

    @Test void usesReportedInterfaceAndSystemDriveInsteadOfModelOrCHeuristic() {
        String fixture = """
                {"disks":[{"Index":873,"Model":"Fast SSD","InterfaceType":"USB","Size":10000}],
                 "parts":[{"DiskIndex":873,"DeviceID":"sample","Index":0,"Size":8000}],
                 "maps":[{"Partition":"sample","Logical":"T:"}],
                 "vols":[{"DeviceID":"T:","FileSystem":"exFAT","Size":8000}]}
                """;
        List<StorageDevice> devices = StorageDetector.parseCimJson(fixture, "T");
        StorageDevice disk = devices.stream().filter(d -> d.getModel().equals("Fast SSD")).findFirst().orElseThrow();
        assertEquals("USB", disk.getInterfaceType());
        assertTrue(disk.isSystemDrive());
        assertTrue(devices.stream().anyMatch(d -> d.getDevicePath().endsWith("T:")
                && d.isSystemDrive() && d.getInterfaceType().equals("exFAT")));
    }

    private static List<String> command(String mode) {
        String binary = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        return List.of(Path.of(System.getProperty("java.home"), "bin", binary).toString(),
                "-cp", System.getProperty("java.class.path"), Child.class.getName(), mode);
    }

    public static final class Child {
        public static void main(String[] args) throws InterruptedException {
            if ("stalled".equals(args[0])) {
                Thread.sleep(20_000);
                return;
            }
            if ("output".equals(args[0])) System.err.print("x".repeat(48 * 1024));
            System.out.print("{\"inventory\":true}");
            if ("failed".equals(args[0])) System.exit(4);
        }
    }
}
