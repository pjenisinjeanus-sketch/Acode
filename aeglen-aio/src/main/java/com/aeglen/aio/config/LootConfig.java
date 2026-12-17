package com.aeglen.aio.config;

import java.util.List;

/**
 * Looting rules: pick up stacks worth at least {@code minValueGp} (total stack value),
 * untradeables when enabled, always the allow-list, never the deny-list (deny wins).
 */
public record LootConfig(boolean enabled, long minValueGp, boolean lootUntradeables, List<Integer> alwaysLootIds, List<Integer> neverLootIds, int maxLootDistance, boolean eatForLootSpace) {

    public LootConfig {
        Checks.require(minValueGp >= 0, "loot.minValueGp must be >= 0");
        alwaysLootIds = Checks.list(alwaysLootIds, "loot.alwaysLootIds");
        neverLootIds = Checks.list(neverLootIds, "loot.neverLootIds");
        Checks.range(maxLootDistance, 0, 20, "loot.maxLootDistance");
        for (Integer id : alwaysLootIds) {
            Checks.require(!neverLootIds.contains(id), "item " + id + " is in both alwaysLootIds and neverLootIds");
        }
    }
}
