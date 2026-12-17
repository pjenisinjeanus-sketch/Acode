package com.aeglen.aio.core;

import com.aeglen.aio.data.SkillType;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Session statistics for stop conditions and the overlay. Rates use the injected
 * {@link Clock} so tests and simulations can be fully deterministic.
 */
public final class SessionMetrics {

    private final BotAPI api;
    private final Clock clock;
    private final Instant startedAt;
    private final long startTick;
    private final Map<SkillType, Long> startXp;
    private final AtomicLong actions = new AtomicLong();

    public SessionMetrics(BotAPI api, Clock clock) {
        this.api = api;
        this.clock = clock;
        this.startedAt = clock.instant();
        this.startTick = api.currentTick();
        this.startXp = new EnumMap<>(api.allXp());
    }

    public void recordAction() {
        actions.incrementAndGet();
    }

    public long actions() {
        return actions.get();
    }

    public Instant startedAt() {
        return startedAt;
    }

    public Duration elapsed() {
        return Duration.between(startedAt, clock.instant());
    }

    public long elapsedTicks() {
        return api.currentTick() - startTick;
    }

    public long xpGained(SkillType skill) {
        return api.xp(skill) - startXp.getOrDefault(skill, 0L);
    }

    public long totalXpGained() {
        long total = 0;
        for (SkillType s : SkillType.values()) {
            total += xpGained(s);
        }
        return total;
    }

    public long profit() {
        return api.sessionProfit();
    }

    /** Extrapolates an amount gained over the session to a per-hour rate; 0 before 1 s elapsed. */
    public long perHour(long amount) {
        long millis = elapsed().toMillis();
        if (millis < 1000) {
            return 0;
        }
        return Math.round(amount * (3_600_000.0 / millis));
    }

    public long xpPerHour() {
        return perHour(totalXpGained());
    }

    public long actionsPerHour() {
        return perHour(actions());
    }

    public long gpPerHour() {
        return perHour(profit());
    }
}
