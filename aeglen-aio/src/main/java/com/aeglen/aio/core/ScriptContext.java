package com.aeglen.aio.core;

import com.aeglen.aio.ai.AdvisorRegistry;
import com.aeglen.aio.config.ProfileConfig;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Everything a task or advisor may touch, in one thread-safe object. Owns the
 * <em>decision epoch</em>: a counter that changes whenever previously computed decisions
 * must be discarded (login/logout detected via {@link BotAPI#epoch()}, break start/end,
 * explicit invalidation). {@link #stamp()} is the only way to obtain a {@link TickStamp}.
 */
public final class ScriptContext {

    private final BotAPI api;
    private final ProfileConfig profile;
    private final AdvisorRegistry advisors;
    private final Clock clock;
    private final Random random;
    private final long seed;
    private final Blackboard blackboard = new Blackboard();
    private final FailureLedger failures = new FailureLedger();
    private final SessionMetrics metrics;
    private final AtomicLong decisionEpoch = new AtomicLong();
    private final AtomicLong lastSeenApiEpoch;
    private final AtomicReference<Optional<String>> stopReason = new AtomicReference<>(Optional.empty());
    private final AtomicReference<ActivityStatus> activity = new AtomicReference<>(ActivityStatus.IDLE);
    private final Object epochLock = new Object();

    private ScriptContext(BotAPI api, ProfileConfig profile, AdvisorRegistry advisors, Clock clock, long seed) {
        this.api = Objects.requireNonNull(api, "api");
        this.profile = Objects.requireNonNull(profile, "profile");
        this.advisors = Objects.requireNonNull(advisors, "advisors");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.seed = seed;
        this.random = new Random(seed);
        this.metrics = new SessionMetrics(api, clock);
        this.lastSeenApiEpoch = new AtomicLong(api.epoch());
    }

    /**
     * @param seed RNG seed; identical seed + identical simulated world = identical run
     */
    public static ScriptContext create(BotAPI api, ProfileConfig profile, AdvisorRegistry advisors, Clock clock, long seed) {
        return new ScriptContext(api, profile, advisors, clock, seed);
    }

    public BotAPI api() {
        return api;
    }

    public ProfileConfig profile() {
        return profile;
    }

    public AdvisorRegistry advisors() {
        return advisors;
    }

    public Clock clock() {
        return clock;
    }

    /** Shared seeded RNG ({@link Random} is thread-safe). */
    public Random random() {
        return random;
    }

    public long seed() {
        return seed;
    }

    public Blackboard blackboard() {
        return blackboard;
    }

    public FailureLedger failures() {
        return failures;
    }

    public SessionMetrics metrics() {
        return metrics;
    }

    /**
     * Current stamp. Detects adapter epoch changes (login/logout) and, if one happened,
     * advances the decision epoch and clears epoch-scoped blackboard entries before
     * returning, so the returned stamp is always consistent with the cleared state.
     */
    public TickStamp stamp() {
        synchronized (epochLock) {
            long apiEpoch = api.epoch();
            if (apiEpoch != lastSeenApiEpoch.get()) {
                lastSeenApiEpoch.set(apiEpoch);
                advanceEpochLocked();
            }
            return new TickStamp(decisionEpoch.get(), api.currentTick(), System.nanoTime());
        }
    }

    /** Invalidates all outstanding decisions (call on break start/end and task switch). */
    public long invalidateDecisions() {
        synchronized (epochLock) {
            return advanceEpochLocked();
        }
    }

    private long advanceEpochLocked() {
        blackboard.clearEpochScoped();
        return decisionEpoch.incrementAndGet();
    }

    public long decisionEpoch() {
        return decisionEpoch.get();
    }

    /** True when a decision stamped {@code stamp} may still be acted on. */
    public boolean isFresh(TickStamp stamp, int maxAgeTicks) {
        return !stamp.staleRelativeTo(stamp(), maxAgeTicks);
    }

    public void requestStop(String reason) {
        Objects.requireNonNull(reason, "reason");
        stopReason.compareAndSet(Optional.empty(), Optional.of(reason));
    }

    public Optional<String> stopReason() {
        return stopReason.get();
    }

    public boolean stopRequested() {
        return stopReason.get().isPresent();
    }

    public ActivityStatus activity() {
        return activity.get();
    }

    public void updateActivity(java.util.function.UnaryOperator<ActivityStatus> change) {
        activity.updateAndGet(change);
    }
}
