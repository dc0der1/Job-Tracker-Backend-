package com.example.jobTracker.dtos;

import java.util.List;

/** Everything the Insights page needs: the user's boards and every job on them. */
public record InsightsResponse(List<InsightBoardResponse> boards, List<InsightJobResponse> jobs) {
}
