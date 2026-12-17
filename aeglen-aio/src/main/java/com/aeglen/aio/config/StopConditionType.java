package com.aeglen.aio.config;

/** Stop-condition kinds usable globally or per task. */
public enum StopConditionType {
    NONE,
    RUNTIME_MINUTES,
    LEVEL_REACHED,
    XP_GAINED,
    PROFIT_GAINED
}
