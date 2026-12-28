package com.aegis.blockchain;

import com.aegis.util.AegisPaths;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.aegis.util.FormatUtil;
import com.aegis.util.HashUtil;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.channels.FileChannel;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Local hash-linked audit ledger. Successful entries are saved before being returned. */
public class AuditBlockchain {

    private static final String ZERO_HASH = "0000000000000000000000000000000000000000000000000000000000000000";

    private static AuditBlockchain instance;

    private List<Block> chain;
    private final ObjectMapper mapper;
    private final Path ledgerPath;
    private byte[] savedBytes;

    public static final class AuditPersistenceException extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        public AuditPersistenceException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * An individual block within the forensic audit ledger.
     */
    public static class Block {
        private int index;
        private String timestamp;
        private String action;          // e.g. "DATA_SANITIZATION", "EVIDENCE_CARVING", "FILE_SHREDDING"
        private String targetDevice;    // e.g. "SanDisk 3.2Gen1 (\\.\PhysicalDrive1)"
        private String standardOrMethod;// e.g. "NIST SP 800-88 Rev 1 (Clear)", "Raw Sector Carving"
        private String evidenceHash;    // SHA-256 hash of extracted evidence or post-wipe verification
        private String details;         // Descriptive metadata (e.g. "14 files recovered (32.00 MB)")
        private String previousHash;
        private String hash;
        private long nonce;

        public Block() {
            // Default constructor required for Jackson JSON deserialization
        }

        public Block(int index, String timestamp, String action, String targetDevice,
                     String standardOrMethod, String evidenceHash, String details, String previousHash) {
            this.index = index;
            this.timestamp = timestamp;
            this.action = action;
            this.targetDevice = targetDevice;
            this.standardOrMethod = standardOrMethod;
            this.evidenceHash = evidenceHash;
            this.details = details;
            this.previousHash = previousHash;
            this.nonce = 0;
            this.hash = calculateHash();
        }

        /**
         * Computes the SHA-256 hash over block contents.
         */
        public String calculateHash() {
            String payload = index + timestamp + action + targetDevice + standardOrMethod +
                    evidenceHash + details + previousHash + nonce;
            return HashUtil.calculateSHA256(payload);
        }

        public int getIndex() { return index; }
        public void setIndex(int index) { this.index = index; }

        public String getTimestamp() { return timestamp; }
        public void setTimestamp(String timestamp) { this.timestamp = timestamp; }

        public String getAction() { return action; }
        public void setAction(String action) { this.action = action; }

        public String getTargetDevice() { return targetDevice; }
        public void setTargetDevice(String targetDevice) { this.targetDevice = targetDevice; }

        public String getStandardOrMethod() { return standardOrMethod; }
        public void setStandardOrMethod(String standardOrMethod) { this.standardOrMethod = standardOrMethod; }

        public String getEvidenceHash() { return evidenceHash; }
        public void setEvidenceHash(String evidenceHash) { this.evidenceHash = evidenceHash; }

        public String getDetails() { return details; }
        public void setDetails(String details) { this.details = details; }

        public String getPreviousHash() { return previousHash; }
        public void setPreviousHash(String previousHash) { this.previousHash = previousHash; }

        public String getHash() { return hash; }
        public void setHash(String hash) { this.hash = hash; }

        public long getNonce() { return nonce; }
        public void setNonce(long nonce) { this.nonce = nonce; }

        @Override
        public String toString() {
            return String.format("Block #%d [%s] %s -> %s (Hash: %s)",
                    index, timestamp, action, targetDevice, FormatUtil.truncateHash(hash, 16));
        }
    }

    private AuditBlockchain(File ledgerFile) {
        this.mapper = new ObjectMapper();
        this.mapper.enable(SerializationFeature.INDENT_OUTPUT);
        this.mapper.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        this.ledgerPath = (ledgerFile != null ? ledgerFile.toPath() : AegisPaths.ledger()).toAbsolutePath().normalize();
        this.chain = new ArrayList<>();
        loadChainFromDisk();
    }

    /**
     * Creates an isolated ledger instance backed by a custom file (useful for automated tests).
     */
    public static AuditBlockchain createIsolatedInstance(File ledgerFile) {
        return new AuditBlockchain(ledgerFile);
    }

    public static synchronized AuditBlockchain getInstance() {
        if (instance == null) {
            instance = new AuditBlockchain(AegisPaths.ledger().toFile());
        }
        return instance;
    }

    /**
     * Loads the blockchain from disk or creates the genesis block.
     */
    private void loadChainFromDisk() {
        try {
            if (Files.notExists(ledgerPath, LinkOption.NOFOLLOW_LINKS)) {
                createGenesisBlock();
                return;
            }
            if (!Files.isRegularFile(ledgerPath, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Ledger path is not a regular file.");
            }
            byte[] existing = Files.readAllBytes(ledgerPath);
            List<Block> loaded = mapper.readValue(existing, new TypeReference<List<Block>>() {});
            if (loaded == null || loaded.isEmpty() || loaded.stream().anyMatch(block -> block == null)) {
                throw new IOException("Ledger does not contain readable audit entries.");
            }
            this.chain = loaded;
            if (!isChainValid()) throw new IOException("Existing ledger validation failed.");
            this.savedBytes = existing;
        } catch (IOException | SecurityException ex) {
            throw new AuditPersistenceException("Existing audit ledger could not be read. It was not replaced.", ex);
        }
    }

    /**
     * Initializes the root Genesis block anchoring the forensic chain.
     */
    private void createGenesisBlock() {
        String time = FormatUtil.currentTimestamp();
        Block genesis = new Block(
                0,
                time,
                "GENESIS_INITIALIZATION",
                "AEGIS Platform Root",
                "SHA-256 Chained Merkle Ledger",
                ZERO_HASH,
                "AEGIS Forensic Audit Blockchain Initialized",
                ZERO_HASH
        );
        persist(List.of(genesis));
        chain = new ArrayList<>(List.of(genesis));
    }

    /**
     * Appends a new audit block to the ledger and persists it to disk.
     */
    public synchronized Block recordAuditBlock(String action, String targetDevice, String standardOrMethod,
                                               String evidenceHash, String details) {
        Block lastBlock = getLatestBlock();
        int newIndex = lastBlock.getIndex() + 1;
        String time = FormatUtil.currentTimestamp();
        String prevHash = lastBlock.getHash();

        Block newBlock = new Block(newIndex, time, action, targetDevice, standardOrMethod, evidenceHash, details, prevHash);
        List<Block> proposed = new ArrayList<>(chain);
        proposed.add(newBlock);
        persist(proposed);
        chain = proposed;
        return newBlock;
    }

    /**
     * Retrieves the latest block on the chain.
     */
    public synchronized Block getLatestBlock() {
        return chain.get(chain.size() - 1);
    }

    /**
     * Returns an unmodifiable snapshot of all blocks in the ledger.
     */
    public synchronized List<Block> getBlocks() {
        return Collections.unmodifiableList(new ArrayList<>(chain));
    }

    /**
     * Verifies the cryptographic integrity of the entire blockchain.
     * Validates both internal SHA-256 recalculation and previous-hash link pointers.
     *
     * @return true if all blocks are valid and unmodified; false if tampering is detected
     */
    public synchronized boolean isChainValid() {
        if (chain == null || chain.isEmpty()) {
            return false;
        }

        // Verify genesis block integrity as well
        Block genesis = chain.get(0);
        if (genesis.getHash() == null || !genesis.getHash().equals(genesis.calculateHash())) {
            return false;
        }
        if (!ZERO_HASH.equals(genesis.getPreviousHash())) {
            return false;
        }

        for (int i = 1; i < chain.size(); i++) {
            Block current = chain.get(i);
            Block previous = chain.get(i - 1);

            if (current.getHash() == null || current.getPreviousHash() == null) {
                return false;
            }
            if (!current.getHash().equals(current.calculateHash())) {
                return false;
            }
            if (!current.getPreviousHash().equals(previous.getHash())) {
                return false;
            }
        }
        return true;
    }

    /**
     * Persists the block chain to disk as formatted JSON.
     */
    private void persist(List<Block> proposed) {
        Path temp = null;
        try {
            if (savedBytes == null) {
                if (!Files.notExists(ledgerPath, LinkOption.NOFOLLOW_LINKS)) {
                    throw new IOException("A ledger already exists at the target path.");
                }
            } else if (!Files.isRegularFile(ledgerPath, LinkOption.NOFOLLOW_LINKS)
                    || !Arrays.equals(savedBytes, Files.readAllBytes(ledgerPath))) {
                throw new IOException("The audit ledger changed on disk; preserving the current file.");
            }

            byte[] encoded = mapper.writeValueAsBytes(proposed);
            Path folder = ledgerPath.getParent();
            Files.createDirectories(folder);
            temp = Files.createTempFile(folder, ".aegis-ledger-", ".tmp");
            Files.write(temp, encoded);
            try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            Files.move(temp, ledgerPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            savedBytes = encoded;
        } catch (IOException | SecurityException ex) {
            throw new AuditPersistenceException("Audit entry was not saved: " + ex.getMessage(), ex);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException | SecurityException ignored) {
                    // Cleanup failure must not mask the original write failure.
                }
            }
        }
    }
}
