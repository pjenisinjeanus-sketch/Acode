package com.aeglen.aio.ai;

import java.time.Duration;

/**
 * A synchronous lightweight advisor (utility scorer, GOAP planner, behavior tree, risk model,
 * or a future small ML model). Contract:
 * <ul>
 *   <li>Pure with respect to the game: reads only the {@link ToolCall}, never calls BotAPI.</li>
 *   <li>Deterministic for identical inputs (seed any randomness from the observation stamp).</li>
 *   <li>Returns well inside {@link #budget()}; the registry discards late answers.</li>
 *   <li>Thread-safe; may be invoked concurrently by the overlay's "explain" view.</li>
 * </ul>
 */
public interface DecisionAgent<A extends ToolArguments, R extends Recommendation> {

    String id();

    AdvisorKind kind();

    Class<A> argumentType();

    Class<R> recommendationType();

    Duration budget();

    AgentAnswer<R> decide(ToolCall<A> call);
}
