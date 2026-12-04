package com.example.jobTracker.entities;

import lombok.Getter;

/**
 * What an account may store. Every account is on {@link #FREE} unless it has
 * Premium time left ({@link UserEntity#getPremiumUntil()}).
 *
 * <p>The limits exist so one account can't fill the storage (or the bill), and
 * so Premium has something to offer. Accounts already over a limit keep
 * everything; they just can't add more of that kind.
 */
@Getter
public enum Plan {

    FREE("Free", 3, 10, 20, 50L * 1024 * 1024),
    PREMIUM("Premium", 25, 100, 500, 1024L * 1024 * 1024);

    private final String displayName;
    private final int maxBoards;
    private final int maxFolders;
    private final int maxFiles;
    /** Bytes, across all of the account's files. */
    private final long maxStorage;

    Plan(String displayName, int maxBoards, int maxFolders, int maxFiles, long maxStorage) {
        this.displayName = displayName;
        this.maxBoards = maxBoards;
        this.maxFolders = maxFolders;
        this.maxFiles = maxFiles;
        this.maxStorage = maxStorage;
    }

    /** "50 MB", "1 GB". */
    public String storageLabel() {
        long mb = maxStorage / (1024 * 1024);
        return mb % 1024 == 0 ? (mb / 1024) + " GB" : mb + " MB";
    }

    /** Appended to limit messages on the free plan, pointing to what Premium allows. */
    public String upgradeHint(String premiumAmount) {
        return this == FREE ? " Premium allows " + premiumAmount + "." : "";
    }
}
