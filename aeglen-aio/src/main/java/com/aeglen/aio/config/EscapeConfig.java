package com.aeglen.aio.config;

import com.aeglen.aio.data.EscapeAction;

import java.util.List;

/** When and how to leave a fight. */
public record EscapeConfig(
        boolean enabled,
        int escapeHpPercent,
        double riskThreshold,
        EscapeAction primaryAction,
        EscapeAction fallbackAction,
        List<String> teleportIds,
        boolean logoutAfterEscape,
        boolean escapeOnSkulledPlayer) {

    public EscapeConfig {
        Checks.range(escapeHpPercent, 0, 99, "escape.escapeHpPercent");
        Checks.range(riskThreshold, 0.05, 1.0, "escape.riskThreshold");
        Checks.nonNull(primaryAction, "escape.primaryAction");
        Checks.nonNull(fallbackAction, "escape.fallbackAction");
        teleportIds = Checks.list(teleportIds, "escape.teleportIds");
        Checks.require(!enabled || primaryAction != EscapeAction.NONE, "escape.primaryAction must not be NONE when enabled");
        Checks.require(primaryAction != EscapeAction.TELEPORT && fallbackAction != EscapeAction.TELEPORT || !teleportIds.isEmpty(),
                "escape.teleportIds required when TELEPORT is an escape action");
    }
}
