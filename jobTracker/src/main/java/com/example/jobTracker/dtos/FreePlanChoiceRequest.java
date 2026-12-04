package com.example.jobTracker.dtos;

import java.util.List;
import java.util.UUID;

/**
 * What to keep usable on the free plan after Premium ended. Everything else is
 * locked. Null lists mean "none".
 */
public record FreePlanChoiceRequest(
        List<UUID> boardIds,
        List<UUID> folderIds,
        List<UUID> documentIds
) {}
