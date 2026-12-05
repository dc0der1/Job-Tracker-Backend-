package com.example.jobTracker.services;

import com.example.jobTracker.dtos.AccountResponse;
import com.example.jobTracker.entities.Plan;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** The account's plan and how much of it is in use. */
@Service
@RequiredArgsConstructor
public class AccountService {

    private final IKanbanRepository kanbanRepository;
    private final IFolderRepository folderRepository;
    private final IDocumentRepository documentRepository;

    @Transactional(readOnly = true)
    public AccountResponse getAccount(UserEntity user) {
        Plan plan = user.currentPlan();
        UUID id = user.getId();
        long lockedBoards = kanbanRepository.countByUserIdAndLockedTrue(id);
        long lockedFolders = folderRepository.countByUserIdAndLockedTrue(id);
        long lockedFiles = documentRepository.countByFolderUserIdAndLockedTrue(id);
        boolean somethingLocked = lockedBoards + lockedFolders + lockedFiles > 0;
        return new AccountResponse(
                user.getUsername(),
                user.getEmail(),
                plan.name(),
                plan == Plan.PREMIUM ? user.getPremiumUntil() : null,
                plan == Plan.FREE ? user.getPremiumUntil() : null,
                kanbanRepository.countByUserIdAndLockedFalse(id),
                plan.getMaxBoards(),
                folderRepository.countByUserIdAndLockedFalse(id),
                plan.getMaxFolders(),
                documentRepository.countByFolderUserIdAndLockedFalse(id),
                plan.getMaxFiles(),
                documentRepository.sumUnlockedSizeByUserId(id),
                plan.getMaxStorage(),
                lockedBoards,
                lockedFolders,
                lockedFiles,
                plan == Plan.FREE && !user.isFreeChoiceUsed() && somethingLocked,
                user.isReminderEmails()
        );
    }
}
