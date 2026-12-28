package com.aegis.nativeio;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DriveReviewInventoryTest {
    @Test void windowsProtectsAllPartitionsOnOneDisk() throws Exception {
        var d = DriveReviewInventory.parse("""
                {"windowsDrive":"C:","disks":[{"number":0,"size":1200,"boot":true,"system":false,"complete":true,
                "parts":[{"number":1,"offset":100,"size":400,"letter":"C","fs":"NTFS"},
                         {"number":2,"offset":500,"size":600,"letter":"D","fs":"NTFS"}]}]}
                """).get(0);
        assertEquals(DriveReviewInventory.Protection.WINDOWS, d.protection());
        assertTrue(d.complete());
        assertEquals("System disk", d.status());
        assertTrue(d.partitions().stream().anyMatch(p -> p.name().contains("(D:)")));
    }

    @Test void keepsLetterlessPartitionsAndAccountsForGaps() throws Exception {
        var d = DriveReviewInventory.parse("""
                {"windowsDrive":"C:","disks":[{"number":2,"size":1000,"suffix":"DEMO1234","boot":false,"system":false,"complete":true,
                "parts":[{"number":2,"offset":500,"size":200,"type":"Basic"},
                         {"number":1,"offset":100,"size":400,"letter":"F","label":"USB","fs":"exFAT"}]}]}
                """).get(0);
        assertEquals("1234", d.idSuffix());
        assertEquals("Review only", d.status());
        assertEquals(1000, d.partitions().stream().mapToLong(DriveReviewInventory.Partition::size).sum());
        assertEquals(400, d.partitions().stream().filter(DriveReviewInventory.Partition::gap)
                .mapToLong(DriveReviewInventory.Partition::size).sum());
        assertTrue(d.partitions().stream().anyMatch(p -> p.name().contains("(no letter)")));
    }

    @Test void doesNotInventFreeSpaceOnIncompleteOrOverlappingLayout() throws Exception {
        var d = DriveReviewInventory.parse("""
                {"disks":[{"number":4,"size":1000,"complete":true,
                "parts":[{"number":1,"offset":100,"size":400},{"number":2,"offset":450,"size":200}]}]}
                """).get(0);
        assertFalse(d.complete());
        assertEquals(DriveReviewInventory.Protection.UNKNOWN,d.protection());
        assertEquals("Not fully verified", d.status());
        assertFalse(d.partitions().stream().anyMatch(DriveReviewInventory.Partition::gap));
    }

    @Test void systemDriveLetterIsAdditionalProtectionSignal() throws Exception {
        var d = DriveReviewInventory.parse("""
                {"windowsDrive":"C:","disks":[{"number":2,"size":1000,"boot":false,"system":false,
                "parts":[{"number":1,"offset":0,"size":1000,"letter":"C"}]}]}
                """).get(0);
        assertEquals(DriveReviewInventory.Protection.WINDOWS, d.protection());
    }

    @Test void offlineDiskDoesNotClaimCompleteLayout() throws Exception {
        var d = DriveReviewInventory.parse("""
                {"disks":[{"number":4,"size":1000,"offline":true,"complete":true,"parts":[]}]}
                """).get(0);
        assertFalse(d.complete());
        assertEquals("Offline",d.status());
        assertTrue(d.partitions().isEmpty());
    }
}
