package com.aeglen.aio.config;

import java.util.List;

/** Movement preferences. Teleport ids match {@code TeleportSpec.id()} values exposed by the adapter. */
public record TraversalConfig(
        boolean preferTeleports,
        List<String> allowedTeleportIds,
        int minTeleportSavingsTiles,
        int enableRunAtEnergy,
        int walkTimeoutTicks,
        PohConfig poh) {

    public TraversalConfig {
        allowedTeleportIds = Checks.list(allowedTeleportIds, "traversal.allowedTeleportIds");
        Checks.range(minTeleportSavingsTiles, 0, 10_000, "traversal.minTeleportSavingsTiles");
        Checks.range(enableRunAtEnergy, 0, 100, "traversal.enableRunAtEnergy");
        Checks.range(walkTimeoutTicks, 5, 10_000, "traversal.walkTimeoutTicks");
        Checks.nonNull(poh, "traversal.poh");
    }
}
