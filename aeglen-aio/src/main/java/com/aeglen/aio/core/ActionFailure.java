package com.aeglen.aio.core;

/**
 * Why a {@link BotAPI} action was rejected. Every rejection carries one of these so tasks
 * can branch on cause instead of parsing strings. {@link #NONE} is used only by successes.
 */
public enum ActionFailure {
    NONE(false),
    NOT_LOGGED_IN(true),
    BUSY(true),
    INVALID_ARGUMENT(false),
    ALREADY_IN_STATE(false),
    INVENTORY_FULL(false),
    ITEM_NOT_FOUND(false),
    INSUFFICIENT_QUANTITY(false),
    NOT_NOTEABLE(false),
    NOT_EQUIPABLE(false),
    NOT_CONSUMABLE(false),
    BANK_CLOSED(false),
    BANK_NOT_NEARBY(false),
    BANK_RESTRICTED(false),
    LEVEL_TOO_LOW(false),
    MISSING_REQUIREMENT(false),
    TARGET_NOT_FOUND(false),
    TARGET_DEAD(false),
    TARGET_BUSY(true),
    OUT_OF_RANGE(false),
    UNREACHABLE(false),
    UNKNOWN_TELEPORT(false),
    ACCOUNT_RESTRICTED(false),
    INSUFFICIENT_FUNDS(false),
    PRICE_LIMIT_EXCEEDED(false),
    IN_COMBAT(true);

    private final boolean transientFailure;

    ActionFailure(boolean transientFailure) {
        this.transientFailure = transientFailure;
    }

    /**
     * True when retrying the same action a few ticks later may succeed without any other
     * change (player busy, target fighting someone else). Non-transient failures require a
     * different action first (bank, walk, restock) and must not be blindly retried.
     */
    public boolean transientFailure() {
        return transientFailure;
    }
}
