package com.aegis.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SessionDiagnosticsTest {
    private static SessionDiagnostics.Event entry(String state, String operation, String code) {
        return new SessionDiagnostics.Event(Instant.parse("2026-12-28T19:57:28.198Z"),
                state, operation, code, "Synthetic event", Map.of("Ledger", "Not saved"));
    }

    @Test void filtersAnOperationAndKeepsDistinctOutcomes() {
        var log = new SessionDiagnostics();
        String op = log.operation("REC");
        assertNotEquals(op, log.operation("REC"));
        log.add(entry("COMPLETE", op, "SCAN.COMPLETE"));
        log.add(entry("COMPLETE", op, "EXPORT.COMPLETE"));
        log.add(entry("FAILED", op, "AUDIT.WRITE_FAILED"));
        log.add(entry("SKIPPED", op, "REPORT.SKIPPED"));
        assertEquals(4, log.visible(op.toLowerCase(java.util.Locale.ROOT), "All outcomes").size());
        var failed = log.visible("audit.write", "FAILED");
        assertEquals(1, failed.size());
        assertEquals(op, failed.get(0).operation());
        assertEquals("REPORT.SKIPPED", log.visible("", "All outcomes").get(0).code());
    }

    @Test void copyUsesUnambiguousUtcAndIncludesStructuredFacts() {
        String copied = SessionDiagnostics.copyText(java.util.List.of(entry("FAILED", "REC-0042", "AUDIT.WRITE_FAILED")));
        assertTrue(copied.contains("2026-12-28T19:57:28.198Z\tFAILED\tREC-0042\tAUDIT.WRITE_FAILED"));
        assertTrue(copied.contains("Ledger: Not saved"));
        assertTrue(copied.contains("not an audit record"));
    }

    @Test void historyIsBoundedAndClearDoesNotReuseOperationIds() {
        var log = new SessionDiagnostics();
        String first = log.operation("REC");
        for (int i=0;i<215;i++) log.add(entry("INFO", "SESSION", "EVENT." + i));
        var stored = log.visible("", "All outcomes");
        assertEquals(200, stored.size());
        assertEquals("EVENT.214", stored.get(0).code());
        assertEquals("EVENT.15", stored.get(199).code());
        log.clear();
        assertTrue(log.visible("", "All outcomes").isEmpty());
        assertNotEquals(first, log.operation("REC"));
    }
}
