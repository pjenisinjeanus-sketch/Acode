package com.aeglen.aio.ai;

import com.aeglen.aio.core.TickStamp;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Dispatches tool calls to registered advisors and enforces the runtime contract:
 * staleness before and after the call, hard deadlines (late answers are discarded, not
 * used), exception containment (an advisor bug becomes {@link ToolCallResult.Errored}, never
 * a crashed loop), and rate limits for async advisors.
 */
public final class AdvisorRegistry {

    private final Map<AdvisorKind, DecisionAgent<?, ?>> syncAgents = new EnumMap<>(AdvisorKind.class);
    private final Map<AdvisorKind, AsyncAdvisor<?, ?>> asyncAgents = new EnumMap<>(AdvisorKind.class);
    private final Map<AdvisorKind, Integer> asyncHourlyLimit = new EnumMap<>(AdvisorKind.class);
    private final Map<AdvisorKind, Deque<Long>> asyncCallTimes = new EnumMap<>(AdvisorKind.class);
    private final AtomicReference<Optional<AdvisorTrace>> lastTrace = new AtomicReference<>(Optional.empty());
    private final LongSupplier nanoClock;

    /** @param nanoClock monotonic nanosecond source ({@code System::nanoTime} in production) */
    public AdvisorRegistry(LongSupplier nanoClock) {
        this.nanoClock = nanoClock;
    }

    public static AdvisorRegistry systemClock() {
        return new AdvisorRegistry(System::nanoTime);
    }

    public synchronized void register(DecisionAgent<?, ?> agent) {
        if (agent.kind().async()) {
            throw new IllegalArgumentException(agent.kind() + " is an async kind; register an AsyncAdvisor");
        }
        if (syncAgents.containsKey(agent.kind())) {
            throw new IllegalStateException("advisor already registered for " + agent.kind());
        }
        syncAgents.put(agent.kind(), agent);
    }

    public synchronized void registerAsync(AsyncAdvisor<?, ?> advisor, int maxCallsPerHour) {
        if (!advisor.kind().async()) {
            throw new IllegalArgumentException(advisor.kind() + " is a synchronous kind");
        }
        if (maxCallsPerHour <= 0) {
            throw new IllegalArgumentException("maxCallsPerHour must be > 0");
        }
        if (asyncAgents.containsKey(advisor.kind())) {
            throw new IllegalStateException("async advisor already registered for " + advisor.kind());
        }
        asyncAgents.put(advisor.kind(), advisor);
        asyncHourlyLimit.put(advisor.kind(), maxCallsPerHour);
        asyncCallTimes.put(advisor.kind(), new ArrayDeque<>());
    }

    public synchronized boolean has(AdvisorKind kind) {
        return syncAgents.containsKey(kind) || asyncAgents.containsKey(kind);
    }

    public Optional<AdvisorTrace> lastTrace() {
        return lastTrace.get();
    }

    /**
     * Synchronous call on the tick thread.
     *
     * @param now supplier of the current stamp (normally {@code ScriptContext::stamp})
     */
    public <A extends ToolArguments, R extends Recommendation> ToolCallResult<R> call(ToolCall<A> call, Class<R> type, Supplier<TickStamp> now) {
        DecisionAgent<A, R> agent;
        synchronized (this) {
            Optional<DecisionAgent<A, R>> found = typedSync(call, type);
            if (found.isEmpty()) {
                return trace(call.kind(), "none", now.get().tick(),
                        new ToolCallResult.Unavailable<>(call.callId(), call.kind(), "no advisor registered", Duration.ZERO));
            }
            agent = found.get();
        }
        TickStamp before = now.get();
        if (call.observation().stamp().staleRelativeTo(before, call.maxStaleTicks())) {
            return trace(call.kind(), agent.id(), before.tick(),
                    new ToolCallResult.Stale<>(call.callId(), call.observation().stamp(), before, Duration.ZERO));
        }
        Duration deadline = min(call.budget(), agent.budget());
        long start = nanoClock.getAsLong();
        AgentAnswer<R> answer;
        try {
            answer = agent.decide(call);
        } catch (RuntimeException e) {
            Duration latency = Duration.ofNanos(nanoClock.getAsLong() - start);
            return trace(call.kind(), agent.id(), before.tick(),
                    new ToolCallResult.Errored<>(call.callId(), agent.id(), e.getClass().getName(), String.valueOf(e.getMessage()), latency));
        }
        Duration latency = Duration.ofNanos(nanoClock.getAsLong() - start);
        if (answer == null) {
            return trace(call.kind(), agent.id(), before.tick(),
                    new ToolCallResult.Errored<>(call.callId(), agent.id(), "NullAnswer", "advisor returned null", latency));
        }
        if (latency.compareTo(deadline) > 0) {
            return trace(call.kind(), agent.id(), before.tick(),
                    new ToolCallResult.TimedOut<>(call.callId(), agent.id(), deadline, latency));
        }
        TickStamp after = now.get();
        if (call.observation().stamp().staleRelativeTo(after, call.maxStaleTicks())) {
            return trace(call.kind(), agent.id(), after.tick(),
                    new ToolCallResult.Stale<>(call.callId(), call.observation().stamp(), after, latency));
        }
        return trace(call.kind(), agent.id(), after.tick(), toResult(call.callId(), agent.id(), answer, latency));
    }

    /**
     * Asynchronous call. Returns immediately; the future always completes normally with a
     * {@link ToolCallResult} (timeouts and exceptions are mapped, never thrown). Staleness is
     * evaluated when the answer arrives, so an answer that outlives a logout is {@code Stale}.
     */
    public <A extends ToolArguments, R extends Recommendation> CompletableFuture<ToolCallResult<R>> callAsync(ToolCall<A> call, Class<R> type, Supplier<TickStamp> now) {
        AsyncAdvisor<A, R> advisor;
        synchronized (this) {
            Optional<AsyncAdvisor<A, R>> found = typedAsync(call, type);
            if (found.isEmpty()) {
                return CompletableFuture.completedFuture(trace(call.kind(), "none", now.get().tick(),
                        new ToolCallResult.Unavailable<>(call.callId(), call.kind(), "no async advisor registered", Duration.ZERO)));
            }
            advisor = found.get();
            if (!acquireRateSlot(call.kind())) {
                return CompletableFuture.completedFuture(trace(call.kind(), advisor.id(), now.get().tick(),
                        new ToolCallResult.Unavailable<>(call.callId(), call.kind(), "hourly rate limit reached", Duration.ZERO)));
            }
        }
        Duration deadline = min(call.budget(), advisor.budget());
        long start = nanoClock.getAsLong();
        CompletableFuture<AgentAnswer<R>> future;
        try {
            future = advisor.submit(call);
        } catch (RuntimeException e) {
            return CompletableFuture.completedFuture(trace(call.kind(), advisor.id(), now.get().tick(),
                    new ToolCallResult.Errored<>(call.callId(), advisor.id(), e.getClass().getName(), String.valueOf(e.getMessage()), Duration.ZERO)));
        }
        return future.orTimeout(deadline.toNanos(), TimeUnit.NANOSECONDS).handle((answer, error) -> {
            Duration latency = Duration.ofNanos(nanoClock.getAsLong() - start);
            TickStamp arrived = now.get();
            ToolCallResult<R> result;
            if (error != null) {
                Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
                result = cause instanceof TimeoutException
                        ? new ToolCallResult.TimedOut<>(call.callId(), advisor.id(), deadline, latency)
                        : new ToolCallResult.Errored<>(call.callId(), advisor.id(), cause.getClass().getName(), String.valueOf(cause.getMessage()), latency);
            } else if (answer == null) {
                result = new ToolCallResult.Errored<>(call.callId(), advisor.id(), "NullAnswer", "advisor returned null", latency);
            } else if (call.observation().stamp().staleRelativeTo(arrived, call.maxStaleTicks())) {
                result = new ToolCallResult.Stale<>(call.callId(), call.observation().stamp(), arrived, latency);
            } else {
                result = toResult(call.callId(), advisor.id(), answer, latency);
            }
            return trace(call.kind(), advisor.id(), arrived.tick(), result);
        });
    }

    private boolean acquireRateSlot(AdvisorKind kind) {
        Deque<Long> times = asyncCallTimes.get(kind);
        long nowNanos = nanoClock.getAsLong();
        long hour = TimeUnit.HOURS.toNanos(1);
        while (!times.isEmpty() && nowNanos - times.peekFirst() >= hour) {
            times.pollFirst();
        }
        if (times.size() >= asyncHourlyLimit.get(kind)) {
            return false;
        }
        times.addLast(nowNanos);
        return true;
    }

    // Generic casts below are checked against the advisor's declared Class tokens first.
    @SuppressWarnings("unchecked")
    private <A extends ToolArguments, R extends Recommendation> Optional<DecisionAgent<A, R>> typedSync(ToolCall<A> call, Class<R> type) {
        DecisionAgent<?, ?> raw = syncAgents.get(call.kind());
        if (raw == null) {
            return Optional.empty();
        }
        checkTypes(raw.argumentType(), raw.recommendationType(), call, type, raw.id());
        return Optional.of((DecisionAgent<A, R>) raw);
    }

    @SuppressWarnings("unchecked")
    private <A extends ToolArguments, R extends Recommendation> Optional<AsyncAdvisor<A, R>> typedAsync(ToolCall<A> call, Class<R> type) {
        AsyncAdvisor<?, ?> raw = asyncAgents.get(call.kind());
        if (raw == null) {
            return Optional.empty();
        }
        checkTypes(raw.argumentType(), raw.recommendationType(), call, type, raw.id());
        return Optional.of((AsyncAdvisor<A, R>) raw);
    }

    private static void checkTypes(Class<?> argType, Class<?> recType, ToolCall<?> call, Class<?> wanted, String id) {
        if (!argType.isInstance(call.arguments())) {
            throw new IllegalArgumentException("advisor " + id + " expects " + argType.getSimpleName()
                    + " but call carried " + call.arguments().getClass().getSimpleName());
        }
        if (!wanted.equals(recType)) {
            throw new IllegalArgumentException("advisor " + id + " returns " + recType.getSimpleName() + ", caller wants " + wanted.getSimpleName());
        }
    }

    private static <R extends Recommendation> ToolCallResult<R> toResult(String callId, String agentId, AgentAnswer<R> answer, Duration latency) {
        if (answer instanceof AgentAnswer.Answer<R> a) {
            return new ToolCallResult.Answered<>(callId, agentId, a.recommendation(), a.confidence(), a.rationale(), latency);
        }
        AgentAnswer.Decline<R> d = (AgentAnswer.Decline<R>) answer;
        return new ToolCallResult.Declined<>(callId, agentId, d.reason(), latency);
    }

    private <R extends Recommendation> ToolCallResult<R> trace(AdvisorKind kind, String agentId, long tick, ToolCallResult<R> result) {
        String outcome = result.recommendation().map(Recommendation::summary).orElse(result.getClass().getSimpleName());
        lastTrace.set(Optional.of(new AdvisorTrace(kind, agentId, outcome, result.latency(), tick)));
        return result;
    }

    private static Duration min(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }
}
