package com.example.jobTracker.services;

import com.example.jobTracker.billing.BillingException;
import com.example.jobTracker.billing.StripeApi;
import com.example.jobTracker.billing.StripeException;
import com.example.jobTracker.email.AccountEmail;
import com.example.jobTracker.email.EmailException;
import com.example.jobTracker.email.EmailSender;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.DeleteConfirmationException;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IExtensionTokenRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.storage.StoredFilesDeleted;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/**
 * "Delete my account": the user's boards, jobs, folders, files (from storage
 * too) and the account itself, plus the customer in Stripe, which cancels any
 * subscription right away. Payment records stay in Stripe, as bookkeeping law
 * requires.
 */
@Slf4j
@Service
public class AccountDeletionService {

    public static final String WRONG_CONFIRMATION = "Type your email address exactly as shown to confirm.";

    private final IUserRepository userRepository;
    private final IKanbanRepository kanbanRepository;
    private final IFolderRepository folderRepository;
    private final IDocumentRepository documentRepository;
    private final IExtensionTokenRepository extensionTokenRepository;
    private final StripeApi stripe;
    private final EmailSender emailSender;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final String appUrl;
    private final String supportEmail;

    public AccountDeletionService(
            IUserRepository userRepository,
            IKanbanRepository kanbanRepository,
            IFolderRepository folderRepository,
            IDocumentRepository documentRepository,
            IExtensionTokenRepository extensionTokenRepository,
            StripeApi stripe,
            EmailSender emailSender,
            ApplicationEventPublisher events,
            TransactionTemplate transaction,
            @Value("${app.url:http://localhost:3000}") String appUrl,
            @Value("${email.support:}") String supportEmail
    ) {
        this.userRepository = userRepository;
        this.kanbanRepository = kanbanRepository;
        this.folderRepository = folderRepository;
        this.documentRepository = documentRepository;
        this.extensionTokenRepository = extensionTokenRepository;
        this.stripe = stripe;
        this.emailSender = emailSender;
        this.events = events;
        this.transaction = transaction;
        this.appUrl = appUrl.replaceAll("/+$", "");
        this.supportEmail = supportEmail;
    }

    /**
     * Deletes everything. {@code typedEmail} must be the account's email, so it
     * can't happen by a slip. If Stripe can't be reached nothing is deleted, so
     * no subscription keeps charging an account that's gone.
     */
    public void delete(UserEntity principal, String typedEmail) {
        UserEntity user = userRepository.findById(principal.getId()).orElseThrow();
        if (typedEmail == null || !typedEmail.trim().equalsIgnoreCase(user.getEmail())) {
            throw new DeleteConfirmationException(WRONG_CONFIRMATION);
        }

        if (user.getStripeCustomerId() != null && stripe.isEnabled()) {
            try {
                stripe.deleteCustomer(user.getStripeCustomerId());
            } catch (StripeException e) {
                // Already gone (or from test mode): nothing left to cancel.
                if (!e.isResourceMissing()) {
                    log.error("Couldn't delete the Stripe customer of user {}", user.getId(), e);
                    throw new BillingException(502, BillingService.UNAVAILABLE);
                }
            }
        }

        transaction.executeWithoutResult(status -> {
            List<String> files = documentRepository.findStorageKeysForUser(user.getId());
            extensionTokenRepository.deleteAllForUser(user.getId());
            documentRepository.deleteAllForUser(user.getId());
            folderRepository.deleteAllForUser(user.getId());
            kanbanRepository.deleteAll(kanbanRepository.findAllByUserId(user.getId()));
            userRepository.deleteById(user.getId());
            // Removed from storage once the deletion is committed.
            events.publishEvent(new StoredFilesDeleted(files));
        });
        log.info("Deleted account {}", user.getId());

        try {
            emailSender.send(AccountEmail.accountDeleted(user.getEmail(), user.getUsername(), appUrl, supportEmail));
        } catch (EmailException e) {
            log.warn("Couldn't send the \"account deleted\" email for {}: {}", user.getId(), e.getMessage());
        }
    }
}
