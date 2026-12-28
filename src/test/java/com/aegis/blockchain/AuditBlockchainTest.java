package com.aegis.blockchain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AuditBlockchainTest {

    @Test
    @DisplayName("Isolated blockchain ledger should initialize genesis block and append chained audit records")
    void testBlockchainAppendAndIntegrity(@TempDir Path tempDir) {
        File ledgerFile = tempDir.resolve("test_ledger.json").toFile();
        AuditBlockchain ledger = AuditBlockchain.createIsolatedInstance(ledgerFile);
        assertNotNull(ledger);

        List<AuditBlockchain.Block> initialBlocks = ledger.getBlocks();
        assertEquals(1, initialBlocks.size(), "Fresh chain must contain only the genesis block");

        AuditBlockchain.Block genesis = initialBlocks.get(0);
        assertEquals(0, genesis.getIndex());
        assertNotNull(genesis.getHash());
        assertTrue(ledger.isChainValid());

        AuditBlockchain.Block newBlock = ledger.recordAuditBlock(
                "DATA_SANITIZATION",
                "\\\\.\\PhysicalDrive1",
                "NIST SP 800-88 Rev 1 (Clear)",
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                "Verified zero entropy state on 32GB volume"
        );

        assertNotNull(newBlock);
        assertEquals(1, newBlock.getIndex());
        assertEquals(genesis.getHash(), newBlock.getPreviousHash());
        assertTrue(ledger.isChainValid(), "Cryptographic audit chain must be fully intact and valid");
        assertTrue(ledgerFile.exists(), "Ledger JSON should persist to disk");
    }

    @Test
    @DisplayName("Tampering with a block or genesis block should invalidate the chain")
    void testTamperDetection(@TempDir Path tempDir) {
        File ledgerFile = tempDir.resolve("tamper_ledger.json").toFile();
        AuditBlockchain ledger = AuditBlockchain.createIsolatedInstance(ledgerFile);
        AuditBlockchain.Block b1 = ledger.recordAuditBlock(
                "EVIDENCE_CARVING", "\\\\.\\PhysicalDrive2", "Raw Carving", "abc123", "Recovered 2 files"
        );
        assertTrue(ledger.isChainValid());

        // Tamper with payload of block 1 without recalculating hash
        b1.setDetails("TAMPERED DETAILS");
        assertFalse(ledger.isChainValid(), "Tampered block details must fail validation");

        // Restore block 1 and tamper with genesis block
        b1.setDetails("Recovered 2 files");
        assertTrue(ledger.isChainValid());

        ledger.getBlocks().get(0).setDetails("TAMPERED GENESIS");
        assertFalse(ledger.isChainValid(), "Tampered genesis block must fail validation");
    }

    @Test
    @DisplayName("Individual block hash recalculation should match stored hash")
    void testBlockCalculateHash() {
        AuditBlockchain.Block block = new AuditBlockchain.Block(
                1, "2026-11-08 12:00:00", "EVIDENCE_CARVING", "\\\\.\\PhysicalDrive2",
                "Raw Sector Carving", "hash123", "4 files recovered", "prevHash123"
        );

        assertEquals(block.getHash(), block.calculateHash());
    }
}
