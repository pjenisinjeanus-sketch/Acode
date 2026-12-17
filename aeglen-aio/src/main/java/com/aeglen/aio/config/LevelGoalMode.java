package com.aeglen.aio.config;

/** What happens on reaching a skill's target level. */
public enum LevelGoalMode {
    /** Stop the task on the exact tick the level is reached. */
    STRICT,
    /** Finish the current inventory/trip and allow up to {@code overlevelAllowance} extra levels. */
    SOFT_OVERLEVEL
}
