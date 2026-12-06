package com.example.jobTracker.services;

import com.example.jobTracker.dtos.InsightBoardResponse;
import com.example.jobTracker.dtos.InsightJobResponse;
import com.example.jobTracker.dtos.InsightsResponse;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.Plan;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.PremiumRequiredException;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;

/** Reply, interview and offer rates across the user's boards (Premium). */
@Service
@RequiredArgsConstructor
public class InsightsService {

    public static final String PREMIUM_ONLY = "Insights are part of Premium.";

    private final IJobRepository jobRepository;
    private final IKanbanRepository kanbanRepository;

    @Transactional(readOnly = true)
    public InsightsResponse getInsights(UserEntity user) {
        if (user.currentPlan() != Plan.PREMIUM) throw new PremiumRequiredException(PREMIUM_ONLY);
        return new InsightsResponse(
                kanbanRepository.findAllByUserId(user.getId()).stream()
                        .sorted(Comparator.comparing(KanbanEntity::getCreatedAt))
                        .map(k -> new InsightBoardResponse(k.getId(), k.getKanbanTitle()))
                        .toList(),
                jobRepository.findAllForUser(user.getId()).stream()
                        .map(InsightJobResponse::fromModel)
                        .toList()
        );
    }
}
