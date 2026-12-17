package com.aeglen.aio.ai;

/**
 * The decision doctrine: which kind of logic is allowed to decide what.
 *
 * <h2>{@link #DETERMINISTIC_RULE}</h2>
 * Safety invariants and reflexes that must be predictable and auditable: eat below the food
 * threshold, bank when the inventory is full, stop immediately on a strict level goal, never
 * touch the GE as an ironman, log out when a stop condition fires, abort a high-attention
 * decision that arrives stale. These are never delegated to a model, because a wrong answer
 * is a death, a ban-flag or a lost account status.
 *
 * <h2>{@link #LIGHTWEIGHT_AI}</h2>
 * Choices between several valid options, computed in microseconds, pure and deterministic for
 * a given seed:
 * <ul>
 *   <li><b>Utility AI</b> — which goal to pursue next (skill vs. profit vs. quest vs. break),
 *       evaluated on task completion or every N ticks, never every tick.</li>
 *   <li><b>GOAP</b> — prerequisite chains (gather logs → fletch → ...; buy vs. gather), invoked
 *       only when a task returns {@code Blocked}. Ironman runs strip GE actions from the
 *       action set before planning.</li>
 *   <li><b>Behavior trees</b> — reactive combat/bossing each tick inside the HIGH attention
 *       budget.</li>
 *   <li><b>Risk scorer</b> — continuous threat estimate feeding the escape rules.</li>
 * </ul>
 *
 * <h2>{@link #ASYNC_LLM}</h2>
 * Optional and off the tick loop. Only for genuinely open-ended input: replying to a player's
 * chat, or proposing a recovery when deterministic stuck-recovery has been exhausted. Calls are
 * rate-limited, time-boxed, discarded if stale, and their recommendations are validated
 * against a whitelist before anything executes. The bot must behave correctly with this tier
 * disabled.
 */
public enum DecisionTier {
    DETERMINISTIC_RULE,
    LIGHTWEIGHT_AI,
    ASYNC_LLM
}
