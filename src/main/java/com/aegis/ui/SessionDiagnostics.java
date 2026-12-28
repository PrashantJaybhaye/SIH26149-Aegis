package com.aegis.ui;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** Bounded, in-memory diagnostics. Not the persistent audit ledger. */
final class SessionDiagnostics {
    private static final int LIMIT = 200;
    private static final DateTimeFormatter UTC = new DateTimeFormatterBuilder().appendInstant(3).toFormatter();
    private final AtomicInteger sequence = new AtomicInteger();
    private final ArrayDeque<Event> entries = new ArrayDeque<>();

    record Event(Instant timestamp, String outcome, String operation, String code, String detail,
                 Map<String, String> facts) {
        Event {
            facts = Collections.unmodifiableMap(new LinkedHashMap<>(facts));
        }
        String utc() { return UTC.format(timestamp); }
    }

    String operation(String prefix) {
        return String.format(Locale.ROOT, "%s-%04d", prefix, sequence.incrementAndGet());
    }

    void add(Event event) {
        if (entries.size() >= LIMIT) entries.removeLast();
        entries.addFirst(event);
    }

    void clear() { entries.clear(); }

    List<Event> visible(String query, String outcome) {
        String needle = query.strip().toUpperCase(Locale.ROOT);
        List<Event> result = new ArrayList<>();
        for (Event event : entries) {
            if (!outcome.equals("All outcomes") && !event.outcome().equals(outcome)) continue;
            String text = event.operation() + " " + event.code() + " " + event.detail();
            if (text.toUpperCase(Locale.ROOT).contains(needle)) result.add(event);
        }
        return result;
    }

    static String copyText(List<Event> events) {
        var text = new StringBuilder("Aegis session diagnostics (temporary; not an audit record)\n");
        text.append("UTC\tSTATUS\tOPERATION\tEVENT CODE\tDETAIL\n");
        for (Event event : events) {
            text.append(event.utc()).append('\t').append(event.outcome()).append('\t')
                    .append(event.operation()).append('\t').append(event.code()).append('\t')
                    .append(oneLine(event.detail()));
            for (var fact : event.facts().entrySet()) {
                text.append(" | ").append(oneLine(fact.getKey())).append(": ").append(oneLine(fact.getValue()));
            }
            text.append('\n');
        }
        return text.toString();
    }

    private static String oneLine(String text) { return text.replaceAll("[\\p{Cntrl}]", " "); }
}
