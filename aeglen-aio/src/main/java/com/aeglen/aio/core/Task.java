package com.aeglen.aio.core;

import com.aeglen.aio.config.StopCondition;
import com.aeglen.aio.data.AttentionLevel;

import java.util.List;
import java.util.Optional;

/**
 * One schedulable unit of work (a node in the task state machine). Implementations must be
 * re-entrant across calls: all progress lives in the game state or the
 * {@link ScriptContext} blackboard, never in local loops that span many ticks. A single
 * {@link #execute} call performs at most one logical action and returns.
 */
public interface Task {

    /** Stable id, matches {@code TaskConfig.id()} in the profile. */
    String id();

    String displayName();

    TaskCategory category();

    /** Precision this task needs; governs advisor budgets and staleness checks. */
    AttentionLevel attention();

    /**
     * Cheap, side-effect-free precondition check. Returning a {@code Blocked} lets the
     * scheduler resolve prerequisites (bank, buy, gather) before entering the task, which
     * prevents "start, discover missing axe, bail" thrash.
     */
    Optional<TaskResult.Blocked> checkPreconditions(ScriptContext ctx);

    /** True when the task's goal or any of its stop conditions are satisfied. */
    boolean isComplete(ScriptContext ctx);

    /** Performs one step. Must never throw for expected game conditions. */
    TaskResult execute(ScriptContext ctx);

    /**
     * Whether the scheduler may switch away from this task between steps. Tasks mid-way
     * through a transaction (e.g. bank open with a half-withdrawn loadout) return false
     * until they reach a consistent state.
     */
    default boolean interruptible(ScriptContext ctx) {
        return true;
    }

    /** Max consecutive {@link TaskResult.Retry} results per ledger key before giving up. */
    default int maxRetries() {
        return 5;
    }

    default List<StopCondition> stopConditions() {
        return List.of();
    }

    default void onStart(ScriptContext ctx) {
    }

    default void onStop(ScriptContext ctx, TaskResult lastResult) {
    }
}
