package com.aeglen.aio.config;

import com.aeglen.aio.data.AccountMode;

/** Account type and economy rules. Contradictions (ironman + GE) are rejected, not silently fixed. */
public record AccountConfig(AccountMode mode, boolean members, boolean autosaveOnStart, EconomyConfig economy, IronmanConfig ironman) {

    public AccountConfig {
        Checks.nonNull(mode, "account.mode");
        Checks.nonNull(economy, "account.economy");
        Checks.nonNull(ironman, "account.ironman");
        if (mode.ironman()) {
            Checks.require(!economy.geBuyEnabled() && !economy.geSellEnabled(),
                    "account.economy GE buying/selling must be disabled for " + mode);
            Checks.require(!economy.bondRenewalCheck() || members,
                    "bond renewal check requires a members account");
        }
    }

    /** True when automation may place GE buy offers. */
    public boolean mayBuyFromGe() {
        return mode.geAllowed() && economy.geBuyEnabled();
    }

    public boolean maySellToGe() {
        return mode.geAllowed() && economy.geSellEnabled();
    }
}
