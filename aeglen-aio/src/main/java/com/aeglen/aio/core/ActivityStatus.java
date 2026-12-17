package com.aeglen.aio.core;

import java.time.Instant;
import java.util.Optional;

/**
 * What the overlay shows for "Current Task / Active AI Advisor / Decision / Next Break".
 * Published atomically by the main loop and read by the UI thread.
 */
public record ActivityStatus(String currentTask, String activeAdvisor, String lastDecision, Optional<Instant> nextBreakAt) {

    public static final ActivityStatus IDLE = new ActivityStatus("Idle", "None", "None", Optional.empty());

    public ActivityStatus {
        if (currentTask == null || activeAdvisor == null || lastDecision == null || nextBreakAt == null) {
            throw new IllegalArgumentException("all fields required");
        }
    }

    public ActivityStatus withTask(String task) {
        return new ActivityStatus(task, activeAdvisor, lastDecision, nextBreakAt);
    }

    public ActivityStatus withDecision(String advisor, String decision) {
        return new ActivityStatus(currentTask, advisor, decision, nextBreakAt);
    }

    public ActivityStatus withNextBreak(Optional<Instant> next) {
        return new ActivityStatus(currentTask, activeAdvisor, lastDecision, next);
    }
}
