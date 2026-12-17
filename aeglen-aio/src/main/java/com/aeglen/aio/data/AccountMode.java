package com.aeglen.aio.data;

/** Account type. All ironman variants are barred from Grand Exchange and player trading. */
public enum AccountMode {
    STANDARD(false),
    IRONMAN(true),
    HARDCORE_IRONMAN(true),
    ULTIMATE_IRONMAN(true);

    private final boolean ironman;

    AccountMode(boolean ironman) {
        this.ironman = ironman;
    }

    public boolean ironman() {
        return ironman;
    }

    public boolean geAllowed() {
        return !ironman;
    }

    /** Ultimate ironmen cannot use the bank. */
    public boolean bankAllowed() {
        return this != ULTIMATE_IRONMAN;
    }

    /** Hardcore ironmen lose status on death, so escape thresholds should be stricter. */
    public boolean deathIsPermanentStatusLoss() {
        return this == HARDCORE_IRONMAN;
    }
}
