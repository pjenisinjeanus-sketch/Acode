package com.aeglen.aio.config;

/** Standard-account GE and upkeep behaviour. Ironman profiles must disable both GE flags. */
public record EconomyConfig(
        boolean geBuyEnabled,
        boolean geSellEnabled,
        long sellMinValueGp,
        long sellSmallStackMaxQuantity,
        int maxBuyPremiumPercent,
        int restockQuantityMultiplier,
        long minCashReserveGp,
        boolean bondRenewalCheck,
        int membershipWarnDays) {

    public EconomyConfig {
        Checks.require(sellMinValueGp >= 0, "economy.sellMinValueGp must be >= 0");
        Checks.require(sellSmallStackMaxQuantity >= 0, "economy.sellSmallStackMaxQuantity must be >= 0");
        Checks.range(maxBuyPremiumPercent, 0, 500, "economy.maxBuyPremiumPercent");
        Checks.range(restockQuantityMultiplier, 1, 100, "economy.restockQuantityMultiplier");
        Checks.require(minCashReserveGp >= 0, "economy.minCashReserveGp must be >= 0");
        Checks.range(membershipWarnDays, 0, 365, "economy.membershipWarnDays");
    }
}
