package com.aeglen.aio.core;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Session-scoped failure counter keyed by intent ({@code "obtain:1351"}, {@code "walk:3087,3235"}).
 * Survives breaks and epoch changes on purpose: an item that could not be gathered before a
 * break will not become gatherable after it. This is the circuit breaker that turns
 * "retry forever" into a {@link TaskResult.BlockReason#UNOBTAINABLE} block.
 */
public final class FailureLedger {

    /** Immutable view of one key's history. */
    public record Entry(int consecutiveFailures, int totalFailures, long lastFailureTick, ActionFailure lastCause, String lastDetail) {
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    /** Records a failure and returns the new consecutive count. */
    public int recordFailure(String key, ActionFailure cause, String detail, long tick) {
        requireKey(key);
        Entry updated = entries.merge(key,
                new Entry(1, 1, tick, cause, detail),
                (old, fresh) -> new Entry(old.consecutiveFailures + 1, old.totalFailures + 1, tick, cause, detail));
        return updated.consecutiveFailures();
    }

    /** Resets the consecutive count for a key (total is preserved for diagnostics). */
    public void recordSuccess(String key) {
        requireKey(key);
        entries.computeIfPresent(key, (k, old) -> new Entry(0, old.totalFailures, old.lastFailureTick, old.lastCause, old.lastDetail));
    }

    public boolean exhausted(String key, int maxConsecutive) {
        requireKey(key);
        Entry e = entries.get(key);
        return e != null && e.consecutiveFailures() >= maxConsecutive;
    }

    public int consecutiveFailures(String key) {
        Entry e = entries.get(key);
        return e == null ? 0 : e.consecutiveFailures();
    }

    public Set<String> exhaustedKeys(int maxConsecutive) {
        return entries.entrySet().stream()
                .filter(e -> e.getValue().consecutiveFailures() >= maxConsecutive)
                .map(Map.Entry::getKey)
                .collect(Collectors.toUnmodifiableSet());
    }

    public Map<String, Entry> snapshot() {
        return Map.copyOf(entries);
    }

    private static void requireKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("ledger key required");
        }
    }
}
