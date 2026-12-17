package com.aeglen.aio.ai;

import com.aeglen.aio.adapter.SimulatedServerBotAPI;
import com.aeglen.aio.adapter.SimulatedWorlds;
import com.aeglen.aio.config.ProfileConfig;
import com.aeglen.aio.config.ProfileLoader;
import com.aeglen.aio.core.ActionFailure;
import com.aeglen.aio.core.Blackboard;
import com.aeglen.aio.core.ScriptContext;
import com.aeglen.aio.core.TickStamp;
import com.aeglen.aio.data.AccountMode;
import com.aeglen.aio.data.EscapeAction;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdvisorContractsTest {

    private final AtomicLong nanos = new AtomicLong();

    /** Risk advisor whose "work" advances the fake clock by a configurable amount. */
    private RiskEvaluator risk(long workNanos, boolean explode) {
        return new RiskEvaluator() {
            @Override
            public String id() {
                return "test-risk";
            }

            @Override
            public Duration budget() {
                return Duration.ofNanos(100_000);
            }

            @Override
            public AgentAnswer<Recommendation.RiskAssessment> decide(ToolCall<ToolArguments.RiskArgs> call) {
                nanos.addAndGet(workNanos);
                if (explode) {
                    throw new IllegalStateException("boom");
                }
                double hp = call.observation().numberOr(ObservationKeys.HP_RATIO, 1.0);
                double score = Math.max(0, Math.min(1, 1 - hp));
                EscapeAction action = score >= call.arguments().escapeThreshold() ? EscapeAction.TELEPORT : EscapeAction.NONE;
                return AgentAnswer.answer(new Recommendation.RiskAssessment(RiskLevel.fromScore(score), score, List.of(), action), 0.9, "hp-based");
            }
        };
    }

    private static ToolCall<ToolArguments.RiskArgs> riskCall(TickStamp stamp, double hp) {
        Observation obs = Observation.builder(stamp).number(ObservationKeys.HP_RATIO, hp).build();
        return new ToolCall<>("c1", AdvisorKind.RISK, obs, new ToolArguments.RiskArgs(0.7, 0.2, false), Duration.ofMillis(1), 1);
    }

    @Test
    void answeredWithinBudget() {
        AdvisorRegistry reg = new AdvisorRegistry(nanos::get);
        reg.register(risk(10_000, false));
        TickStamp now = new TickStamp(0, 10, 0);
        ToolCallResult<Recommendation.RiskAssessment> r = reg.call(riskCall(now, 0.2), Recommendation.RiskAssessment.class, () -> now);
        assertInstanceOf(ToolCallResult.Answered.class, r);
        assertEquals(EscapeAction.TELEPORT, r.recommendation().orElseThrow().recommendedAction());
        assertEquals(RiskLevel.HIGH, r.recommendation().orElseThrow().level());
        assertTrue(reg.lastTrace().isPresent());
    }

    @Test
    void lateAnswerIsDiscarded() {
        AdvisorRegistry reg = new AdvisorRegistry(nanos::get);
        reg.register(risk(500_000, false));
        TickStamp now = new TickStamp(0, 10, 0);
        ToolCallResult<Recommendation.RiskAssessment> r = reg.call(riskCall(now, 0.2), Recommendation.RiskAssessment.class, () -> now);
        assertInstanceOf(ToolCallResult.TimedOut.class, r);
        assertTrue(r.recommendation().isEmpty());
    }

    @Test
    void staleObservationIsNeverEvaluated() {
        AdvisorRegistry reg = new AdvisorRegistry(nanos::get);
        reg.register(risk(0, true)); // would throw if invoked
        TickStamp issued = new TickStamp(0, 10, 0);
        assertInstanceOf(ToolCallResult.Stale.class,
                reg.call(riskCall(issued, 0.5), Recommendation.RiskAssessment.class, () -> new TickStamp(0, 12, 0)));
        assertInstanceOf(ToolCallResult.Stale.class,
                reg.call(riskCall(issued, 0.5), Recommendation.RiskAssessment.class, () -> new TickStamp(1, 10, 0)),
                "a new epoch invalidates even a same-tick observation");
    }

    @Test
    void advisorExceptionIsContained() {
        AdvisorRegistry reg = new AdvisorRegistry(nanos::get);
        reg.register(risk(0, true));
        TickStamp now = new TickStamp(0, 1, 0);
        ToolCallResult<Recommendation.RiskAssessment> r = reg.call(riskCall(now, 0.5), Recommendation.RiskAssessment.class, () -> now);
        ToolCallResult.Errored<?> e = assertInstanceOf(ToolCallResult.Errored.class, r);
        assertEquals(IllegalStateException.class.getName(), e.errorType());
    }

    @Test
    void missingAdvisorIsUnavailableAndDuplicateRejected() {
        AdvisorRegistry reg = new AdvisorRegistry(nanos::get);
        TickStamp now = new TickStamp(0, 1, 0);
        assertInstanceOf(ToolCallResult.Unavailable.class, reg.call(riskCall(now, 0.5), Recommendation.RiskAssessment.class, () -> now));
        reg.register(risk(0, false));
        assertThrows(IllegalStateException.class, () -> reg.register(risk(0, false)));
    }

    @Test
    void asyncAdvisorIsRateLimitedAndStaleOnArrivalAfterEpochChange() {
        AdvisorRegistry reg = new AdvisorRegistry(nanos::get);
        CompletableFuture<AgentAnswer<Recommendation.ChatReply>> pending = new CompletableFuture<>();
        reg.registerAsync(new AsyncAdvisor<ToolArguments.ChatArgs, Recommendation.ChatReply>() {
            @Override
            public String id() {
                return "fake-llm";
            }

            @Override
            public AdvisorKind kind() {
                return AdvisorKind.CHAT_RESPONSE;
            }

            @Override
            public Class<ToolArguments.ChatArgs> argumentType() {
                return ToolArguments.ChatArgs.class;
            }

            @Override
            public Class<Recommendation.ChatReply> recommendationType() {
                return Recommendation.ChatReply.class;
            }

            @Override
            public Duration budget() {
                return Duration.ofSeconds(5);
            }

            @Override
            public CompletableFuture<AgentAnswer<Recommendation.ChatReply>> submit(ToolCall<ToolArguments.ChatArgs> call) {
                return pending;
            }
        }, 1);
        AtomicLong epoch = new AtomicLong();
        TickStamp issued = new TickStamp(0, 5, 0);
        ToolCall<ToolArguments.ChatArgs> call = new ToolCall<>("chat-1", AdvisorKind.CHAT_RESPONSE, Observation.builder(issued).build(),
                new ToolArguments.ChatArgs(List.of(), "terse"), Duration.ofSeconds(5), 50);
        CompletableFuture<ToolCallResult<Recommendation.ChatReply>> first = reg.callAsync(call, Recommendation.ChatReply.class, () -> new TickStamp(epoch.get(), 5, 0));
        CompletableFuture<ToolCallResult<Recommendation.ChatReply>> second = reg.callAsync(call, Recommendation.ChatReply.class, () -> new TickStamp(epoch.get(), 5, 0));
        assertInstanceOf(ToolCallResult.Unavailable.class, second.join(), "rate limit of 1/hour");
        epoch.set(1); // logout happened while the LLM was thinking
        pending.complete(AgentAnswer.answer(new Recommendation.ChatReply(true, "hey", 3), 0.8, "greeting"));
        assertInstanceOf(ToolCallResult.Stale.class, first.join());
    }

    @Test
    void goapArgsStripGeActionsForIronman() {
        GoapAction buy = new GoapAction("buy-axe", "Buy axe on GE", Map.of("item:995", 100), Map.of("item:1351", 1), 1.0, Set.of(GoapAction.TAG_GE));
        GoapAction smith = new GoapAction("smith-axe", "Smith bronze axe", Map.of("item:2349", 1), Map.of("item:1351", 1), 5.0, Set.of());
        WorldState goal = new WorldState(Map.of("item:1351", 1));
        ToolArguments.GoapArgs iron = ToolArguments.GoapArgs.forAccount("axe", WorldState.EMPTY, goal, List.of(buy, smith), 6, 100, AccountMode.IRONMAN, true);
        ToolArguments.GoapArgs main = ToolArguments.GoapArgs.forAccount("axe", WorldState.EMPTY, goal, List.of(buy, smith), 6, 100, AccountMode.STANDARD, true);
        ToolArguments.GoapArgs mainNoGe = ToolArguments.GoapArgs.forAccount("axe", WorldState.EMPTY, goal, List.of(buy, smith), 6, 100, AccountMode.STANDARD, false);
        assertEquals(List.of(smith), iron.actions());
        assertEquals(2, main.actions().size());
        assertEquals(List.of(smith), mainNoGe.actions());
        assertThrows(IllegalArgumentException.class, () -> new GoapAction("free", "zero cost", Map.of(), Map.of("x", 1), 0.0, Set.of()));
    }

    @Test
    void scriptContextInvalidatesDecisionsOnLogout() throws IOException {
        SimulatedServerBotAPI api = SimulatedWorlds.draynorStarter(7L, AccountMode.STANDARD);
        ProfileConfig profile = ProfileLoader.load(Path.of("profiles/sample-profile.json"));
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        ScriptContext ctx = ScriptContext.create(api, profile, new AdvisorRegistry(nanos::get), clock, 99L);

        Blackboard.Key<String> plan = Blackboard.Key.epoch("plannedTarget", String.class);
        Blackboard.Key<Integer> trips = Blackboard.Key.session("bankTrips", Integer.class);
        ctx.blackboard().put(plan, "willow-100");
        ctx.blackboard().put(trips, 3);
        TickStamp before = ctx.stamp();
        assertTrue(ctx.isFresh(before, 5));

        assertTrue(api.logout().success());
        TickStamp after = ctx.stamp();
        assertFalse(ctx.isFresh(before, 5), "decision from before logout must be stale");
        assertEquals(before.epoch() + 1, after.epoch());
        assertTrue(ctx.blackboard().get(plan).isEmpty(), "epoch-scoped entries cleared");
        assertEquals(3, ctx.blackboard().get(trips).orElseThrow(), "session-scoped entries survive");
    }

    @Test
    void failureLedgerTripsCircuitBreaker() throws IOException {
        SimulatedServerBotAPI api = SimulatedWorlds.draynorStarter(7L, AccountMode.IRONMAN);
        ProfileConfig profile = ProfileLoader.load(Path.of("profiles/sample-profile.json"));
        ScriptContext ctx = ScriptContext.create(api, profile, AdvisorRegistry.systemClock(), Clock.systemUTC(), 1L);
        String key = "obtain:1359";
        for (int i = 0; i < 3; i++) {
            ctx.failures().recordFailure(key, ActionFailure.ACCOUNT_RESTRICTED, "ironman cannot buy rune axe", api.currentTick());
        }
        assertTrue(ctx.failures().exhausted(key, profile.account().ironman().maxObtainAttempts()));
        ctx.invalidateDecisions();
        assertTrue(ctx.failures().exhausted(key, 3), "ledger survives epoch changes (breaks)");
        ctx.failures().recordSuccess(key);
        assertFalse(ctx.failures().exhausted(key, 3));
    }
}
