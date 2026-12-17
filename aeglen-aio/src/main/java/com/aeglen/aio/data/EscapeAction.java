package com.aeglen.aio.data;

/**
 * Ordered from least to most disruptive. Risk advisors recommend one; the combat layer
 * executes the first one that is currently possible.
 */
public enum EscapeAction {
    NONE, EAT, DRINK_RESTORE, ENABLE_PROTECTION_PRAYER, RETREAT_TO_SAFESPOT, TELEPORT, LOGOUT
}
