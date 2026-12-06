package com.example.jobTracker.dtos;

import java.util.UUID;

/** A board to filter Insights by. */
public record InsightBoardResponse(UUID boardId, String title) {
}
