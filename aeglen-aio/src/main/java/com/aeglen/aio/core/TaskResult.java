package com.aeglen.aio.core;

import com.aeglen.aio.data.GameItem;

import java.util.List;

/**
 * Outcome of one {@link Task#execute(ScriptContext)} step. Sealed so the scheduler's switch
 * is exhaustive: adding a new outcome is a compile error everywhere it is not handled.
 */
public sealed interface TaskResult
        permits TaskResult.Progress, TaskResult.Retry, TaskResult.Blocked, TaskResult.Interrupted,
        TaskResult.Completed, TaskResult.Failed {

    /** Human-readable detail for logs and the overlay. */
    String detail();

    /** Work was done; call again after {@code waitTicks} ticks. */
    record Progress(String detail, int waitTicks) implements TaskResult {
        public Progress {
            requireDetail(detail);
            if (waitTicks < 0) {
                throw new IllegalArgumentException("waitTicks must be >= 0");
            }
        }
    }

    /**
     * A transient failure. The scheduler must record it in the {@link FailureLedger} under
     * {@code ledgerKey} and stop retrying once the task's retry cap is hit.
     */
    record Retry(String detail, String ledgerKey, ActionFailure cause, int backoffTicks) implements TaskResult {
        public Retry {
            requireDetail(detail);
            if (ledgerKey == null || ledgerKey.isBlank() || cause == null) {
                throw new IllegalArgumentException("ledgerKey and cause required");
            }
            if (backoffTicks < 0) {
                throw new IllegalArgumentException("backoffTicks must be >= 0");
            }
        }
    }

    /**
     * The task cannot proceed until a prerequisite is satisfied. The scheduler routes these
     * to banking/GE/GOAP gathering, never back into the same task.
     */
    record Blocked(String detail, BlockReason reason, List<GameItem> missingItems) implements TaskResult {
        public Blocked {
            requireDetail(detail);
            if (reason == null) {
                throw new IllegalArgumentException("reason required");
            }
            missingItems = List.copyOf(missingItems);
        }

        public static Blocked of(BlockReason reason, String detail) {
            return new Blocked(detail, reason, List.of());
        }
    }

    /** A higher-priority concern pre-empted the task; it may resume later. */
    record Interrupted(String detail, InterruptReason reason) implements TaskResult {
        public Interrupted {
            requireDetail(detail);
            if (reason == null) {
                throw new IllegalArgumentException("reason required");
            }
        }
    }

    /** The task reached its goal or a stop condition; remove it from rotation. */
    record Completed(String detail, CompletionReason reason) implements TaskResult {
        public Completed {
            requireDetail(detail);
            if (reason == null) {
                throw new IllegalArgumentException("reason required");
            }
        }
    }

    /** Unrecoverable error. {@code fatal} stops the whole script, otherwise only this task. */
    record Failed(String detail, boolean fatal) implements TaskResult {
        public Failed {
            requireDetail(detail);
        }
    }

    enum BlockReason {
        MISSING_ITEMS,
        INVENTORY_FULL,
        LEVEL_TOO_LOW,
        QUEST_REQUIRED,
        UNREACHABLE,
        /** GE purchase required but the account is ironman or GE buying is disabled. */
        ACCOUNT_RESTRICTED,
        /** Retry/gather budget exhausted: the prerequisite is considered unobtainable. */
        UNOBTAINABLE,
        INSUFFICIENT_FUNDS
    }

    enum InterruptReason { THREAT_DETECTED, LOW_HEALTH, BREAK_DUE, LOGGED_OUT, STALE_STATE, STOP_REQUESTED }

    enum CompletionReason { GOAL_REACHED, STOP_CONDITION, NOTHING_TO_DO, USER_REQUEST }

    private static void requireDetail(String detail) {
        if (detail == null) {
            throw new IllegalArgumentException("detail must be non-null");
        }
    }
}
