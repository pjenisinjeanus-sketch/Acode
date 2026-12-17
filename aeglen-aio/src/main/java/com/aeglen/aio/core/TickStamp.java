package com.aeglen.aio.core;

/**
 * Identifies the exact state generation a decision was made against. {@code epoch} is the
 * {@link ScriptContext} decision epoch: it changes on login/logout, break start/end and on
 * explicit invalidation, so a stamp from a previous epoch is stale regardless of tick age.
 */
public record TickStamp(long epoch, long tick, long monotonicNanos) {

    /**
     * True when this stamp can no longer be trusted relative to {@code now}: different
     * epoch, or older than {@code maxAgeTicks} ticks.
     */
    public boolean staleRelativeTo(TickStamp now, int maxAgeTicks) {
        if (maxAgeTicks < 0) {
            throw new IllegalArgumentException("maxAgeTicks must be >= 0");
        }
        return epoch != now.epoch || now.tick - tick > maxAgeTicks || tick > now.tick;
    }

    public long ageTicks(TickStamp now) {
        return now.tick - tick;
    }
}
