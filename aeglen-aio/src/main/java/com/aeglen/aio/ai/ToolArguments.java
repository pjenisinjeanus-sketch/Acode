package com.aeglen.aio.ai;

import com.aeglen.aio.data.AccountMode;
import com.aeglen.aio.data.ChatMessage;

import java.util.List;

/**
 * Per-tool typed arguments (the "parameters" half of a tool call). The observation carries
 * shared state; these carry what is specific to the question being asked.
 */
public sealed interface ToolArguments
        permits ToolArguments.UtilityArgs, ToolArguments.GoapArgs, ToolArguments.RiskArgs,
        ToolArguments.BehaviorArgs, ToolArguments.ChatArgs, ToolArguments.StuckRecoveryArgs {

    /** "Which of these goals next?" */
    record UtilityArgs(List<GoalCandidate> candidates) implements ToolArguments {
        public UtilityArgs {
            candidates = List.copyOf(candidates);
        }
    }

    /**
     * "How do I get from current to goal?" Bounded by {@code maxDepth}/{@code maxNodes} so a
     * planner can never spin on an unreachable goal; exhaustion yields a decline, which the
     * caller records in the failure ledger.
     */
    record GoapArgs(String goalId, WorldState current, WorldState goal, List<GoapAction> actions, int maxDepth, int maxNodes) implements ToolArguments {
        public GoapArgs {
            if (goalId == null || current == null || goal == null) {
                throw new IllegalArgumentException("goalId, current and goal required");
            }
            if (maxDepth <= 0 || maxNodes <= 0) {
                throw new IllegalArgumentException("maxDepth and maxNodes must be > 0");
            }
            actions = List.copyOf(actions);
        }

        /**
         * Builds args with account restrictions applied: GE-tagged actions are removed for
         * ironmen or when GE buying is disabled, so the planner cannot produce a plan that
         * depends on trading.
         */
        public static GoapArgs forAccount(String goalId, WorldState current, WorldState goal, List<GoapAction> actions,
                                          int maxDepth, int maxNodes, AccountMode mode, boolean geBuyingEnabled) {
            boolean allowGe = mode.geAllowed() && geBuyingEnabled;
            List<GoapAction> filtered = actions.stream().filter(a -> allowGe || !a.tagged(GoapAction.TAG_GE)).toList();
            return new GoapArgs(goalId, current, goal, filtered, maxDepth, maxNodes);
        }
    }

    /** "How dangerous is right now?" Thresholds come from the active task's escape config. */
    record RiskArgs(double escapeThreshold, double foodReserveRatio, boolean hardcore) implements ToolArguments {
        public RiskArgs {
            if (escapeThreshold <= 0 || escapeThreshold > 1 || foodReserveRatio < 0 || foodReserveRatio > 1) {
                throw new IllegalArgumentException("thresholds must be within (0,1]/[0,1]");
            }
        }
    }

    /** "Tick this behavior tree." */
    record BehaviorArgs(String treeId) implements ToolArguments {
        public BehaviorArgs {
            if (treeId == null || treeId.isBlank()) {
                throw new IllegalArgumentException("treeId required");
            }
        }
    }

    /** "Should I answer this chat, and how?" */
    record ChatArgs(List<ChatMessage> recentMessages, String persona) implements ToolArguments {
        public ChatArgs {
            if (persona == null) {
                throw new IllegalArgumentException("persona required");
            }
            recentMessages = List.copyOf(recentMessages);
        }
    }

    /** "Deterministic recovery failed; what now?" {@code allowedActions} is the whitelist. */
    record StuckRecoveryArgs(String situation, int stuckTicks, List<String> attemptedRecoveries, List<String> allowedActions) implements ToolArguments {
        public StuckRecoveryArgs {
            if (situation == null || stuckTicks < 0) {
                throw new IllegalArgumentException("situation required, stuckTicks >= 0");
            }
            attemptedRecoveries = List.copyOf(attemptedRecoveries);
            allowedActions = List.copyOf(allowedActions);
            if (allowedActions.isEmpty()) {
                throw new IllegalArgumentException("allowedActions whitelist must not be empty");
            }
        }
    }
}
