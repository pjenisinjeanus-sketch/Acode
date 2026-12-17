package com.aeglen.aio.config;

import java.util.List;

/**
 * Player-owned-house routing. Traversal uses the house only when it saves at least
 * {@code minTileSavings} tiles over the best non-POH route.
 */
public record PohConfig(
        boolean enabled,
        PohEntryMethod entryMethod,
        boolean useNexus,
        List<String> nexusDestinations,
        boolean useJewelleryBox,
        JewelleryBoxTier jewelleryBoxTier,
        boolean usePool,
        int minTileSavings) {

    public PohConfig {
        Checks.nonNull(entryMethod, "poh.entryMethod");
        nexusDestinations = Checks.list(nexusDestinations, "poh.nexusDestinations");
        Checks.nonNull(jewelleryBoxTier, "poh.jewelleryBoxTier");
        Checks.require(!useNexus || !nexusDestinations.isEmpty(), "poh.nexusDestinations required when useNexus");
        Checks.require(!useJewelleryBox || jewelleryBoxTier != JewelleryBoxTier.NONE, "poh.jewelleryBoxTier must not be NONE when useJewelleryBox");
        Checks.range(minTileSavings, 0, 10_000, "poh.minTileSavings");
    }
}
