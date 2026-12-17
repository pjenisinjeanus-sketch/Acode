package com.aeglen.aio.ai;

import com.aeglen.aio.core.TickStamp;

import java.time.Duration;
import java.util.Optional;

/**
 * Registry-level outcome of a tool call. Only {@link Answered} carries a usable
 * recommendation; every other variant says precisely why there is none, so callers fall back
 * to deterministic rules instead of acting on nothing.
 */
public sealed interface ToolCallResult<R extends Recommendation>
        permits ToolCallResult.Answered, ToolCallResult.Declined, ToolCallResult.TimedOut,
        ToolCallResult.Stale, ToolCallResult.Errored, ToolCallResult.Unavailable {

    String callId();

    Duration latency();

    default Optional<R> recommendation() {
        return Optional.empty();
    }

    record Answered<R extends Recommendation>(String callId, String agentId, R value, double confidence, String rationale, Duration latency) implements ToolCallResult<R> {
        @Override
        public Optional<R> recommendation() {
            return Optional.of(value);
        }
    }

    record Declined<R extends Recommendation>(String callId, String agentId, String reason, Duration latency) implements ToolCallResult<R> {
    }

    /** Answer arrived after the deadline and was discarded unread. */
    record TimedOut<R extends Recommendation>(String callId, String agentId, Duration budget, Duration latency) implements ToolCallResult<R> {
    }

    /** The observation (or the answer's arrival) is from an older epoch or too many ticks ago. */
    record Stale<R extends Recommendation>(String callId, TickStamp issuedAt, TickStamp observedAt, Duration latency) implements ToolCallResult<R> {
    }

    record Errored<R extends Recommendation>(String callId, String agentId, String errorType, String message, Duration latency) implements ToolCallResult<R> {
    }

    /** No advisor registered or enabled for the kind, or the async rate limit was hit. */
    record Unavailable<R extends Recommendation>(String callId, AdvisorKind kind, String reason, Duration latency) implements ToolCallResult<R> {
    }
}
