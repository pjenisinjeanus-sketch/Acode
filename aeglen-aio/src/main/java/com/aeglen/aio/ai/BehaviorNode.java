package com.aeglen.aio.ai;

import java.util.Optional;

/**
 * A behavior-tree node: a pure function of the observation. Composites (selector, sequence,
 * parallel, decorators) and leaves (conditions, actions) implement this in Stage 2.
 */
public interface BehaviorNode {

    enum Status { SUCCESS, FAILURE, RUNNING }

    /** A node's result plus the action chosen by the leaf that produced it, if any. */
    record Outcome(Status status, Optional<Recommendation.ActionRecommendation> action) {
        public Outcome {
            if (status == null || action == null) {
                throw new IllegalArgumentException("status and action required");
            }
            if (status == Status.FAILURE && action.isPresent()) {
                throw new IllegalArgumentException("a failed node cannot emit an action");
            }
        }

        public static Outcome success() {
            return new Outcome(Status.SUCCESS, Optional.empty());
        }

        public static Outcome failure() {
            return new Outcome(Status.FAILURE, Optional.empty());
        }

        public static Outcome act(Recommendation.ActionRecommendation action) {
            return new Outcome(Status.RUNNING, Optional.of(action));
        }
    }

    String name();

    Outcome tick(Observation observation);
}
