package com.example.jobTracker.dtos;

import java.time.Instant;

/**
 * The signed-in account: its plan, what the plan allows and how much is used.
 * Flat on purpose (no nested types), so the native image's reflection hints
 * for the dtos package cover it.
 *
 * @param plan           "FREE" or "PREMIUM"
 * @param premiumUntil   when Premium ends; null on the free plan
 * @param premiumEndedAt when Premium ended, if the account had it; null otherwise
 * @param boards         usable boards (locked ones aren't counted)
 * @param storage        bytes used by the account's usable files
 * @param maxStorage     bytes the plan allows
 * @param lockedBoards   boards locked because they're beyond the free plan
 * @param canChoose      the one-time choice of what to keep on the free plan is available
 * @param reminderEmails follow-up and deadline reminder emails are on (they're sent on Premium only)
 */
public record AccountResponse(
        String username,
        String email,
        String plan,
        Instant premiumUntil,
        Instant premiumEndedAt,
        long boards,
        int maxBoards,
        long folders,
        int maxFolders,
        long files,
        int maxFiles,
        long storage,
        long maxStorage,
        long lockedBoards,
        long lockedFolders,
        long lockedFiles,
        boolean canChoose,
        boolean reminderEmails
) {}
