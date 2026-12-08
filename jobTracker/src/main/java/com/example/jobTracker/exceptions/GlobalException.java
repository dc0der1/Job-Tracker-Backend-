package com.example.jobTracker.exceptions;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import com.example.jobTracker.storage.StorageUnavailableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalException {

    @ExceptionHandler({UserAlreadyExistsException.class})
    public ResponseEntity<?> handleAlreadyExistentData(UserAlreadyExistsException e) {
        return ResponseEntity.badRequest().body(errorMessage("Already exists", "This email is already taken!"));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class})
    public ResponseEntity<?> handleValidationExceptions(MethodArgumentNotValidException e) {
        Map<String, String> errors = new HashMap<>();
        e.getBindingResult().getFieldErrors().forEach(error -> {
            System.out.println(error.getField() + " -> " + error.getDefaultMessage());
            errors.put(error.getField(), error.getDefaultMessage());
        });
        return ResponseEntity.badRequest().body(errors);
    }

    @ExceptionHandler(InvalidGoogleLoginException.class)
    public ResponseEntity<?> handleGoogleLogin(InvalidGoogleLoginException e) {
        return ResponseEntity.badRequest().body(errorMessage("Invalid login", e.getMessage()));
    }

    @ExceptionHandler(InvalidLoginException.class)
    public ResponseEntity<?> handleLoginValidationExceptions(InvalidLoginException e) {
        return ResponseEntity.badRequest().body(errorMessage("Invalid login", e.getMessage()));
    }

    @ExceptionHandler({
            KanbanNotFoundException.class,
            ColumnNotFoundException.class,
            JobNotFoundException.class,
            FolderNotFoundException.class,
            DocumentNotFoundException.class
    })
    public ResponseEntity<?> handleNotFound(RuntimeException e) {
        return ResponseEntity.status(404).body(errorMessage("Not found", e.getMessage()));
    }

    /** The extension tried to add a job that's already on the board; it can ask and try again with "force". */
    @ExceptionHandler(DuplicateJobException.class)
    public ResponseEntity<?> handleDuplicateJob(DuplicateJobException e) {
        return ResponseEntity.status(409).body(Map.of("duplicate", e.getMessage(), "jobId", e.getJobId().toString()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<?> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.badRequest().body(errorMessage("Bad request", "Invalid " + e.getName()));
    }

    /** Unreadable JSON, e.g. an unknown contact type or a date that isn't YYYY-MM-DD. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<?> handleUnreadableBody(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(errorMessage("Bad request", "Invalid request body"));
    }

    @ExceptionHandler(InvalidResetLinkException.class)
    public ResponseEntity<?> handleInvalidResetLink(InvalidResetLinkException e) {
        return ResponseEntity.badRequest().body(errorMessage("reset", e.getMessage()));
    }

    @ExceptionHandler(ContactUnavailableException.class)
    public ResponseEntity<?> handleContactUnavailable(ContactUnavailableException e) {
        return ResponseEntity.status(502).body(errorMessage("contact", e.getMessage()));
    }

    @ExceptionHandler(DeleteConfirmationException.class)
    public ResponseEntity<?> handleDeleteConfirmation(DeleteConfirmationException e) {
        return ResponseEntity.badRequest().body(errorMessage("confirm", e.getMessage()));
    }

    @ExceptionHandler(InvalidConfirmLinkException.class)
    public ResponseEntity<?> handleInvalidConfirmLink(InvalidConfirmLinkException e) {
        return ResponseEntity.badRequest().body(errorMessage("confirm", e.getMessage()));
    }

    @ExceptionHandler(CaptchaException.class)
    public ResponseEntity<?> handleCaptcha(CaptchaException e) {
        return ResponseEntity.badRequest().body(errorMessage("captcha", e.getMessage()));
    }

    @ExceptionHandler(LimitReachedException.class)
    public ResponseEntity<?> handleLimitReached(LimitReachedException e) {
        return ResponseEntity.badRequest().body(errorMessage(e.getField(), e.getMessage()));
    }

    @ExceptionHandler(com.example.jobTracker.billing.BillingException.class)
    public ResponseEntity<?> billing(com.example.jobTracker.billing.BillingException e) {
        return ResponseEntity.status(e.getStatus()).body(errorMessage("billing", e.getMessage()));
    }

    @ExceptionHandler(PremiumRequiredException.class)
    public ResponseEntity<?> handlePremiumRequired(PremiumRequiredException e) {
        return ResponseEntity.status(402).body(errorMessage("premium", e.getMessage()));
    }

    @ExceptionHandler(LockedException.class)
    public ResponseEntity<?> handleLocked(LockedException e) {
        return ResponseEntity.status(423).body(errorMessage("locked", e.getMessage()));
    }

    @ExceptionHandler(InvalidDocumentException.class)
    public ResponseEntity<?> handleInvalidDocument(InvalidDocumentException e) {
        return ResponseEntity.badRequest().body(errorMessage("file", e.getMessage()));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<?> handleMissingParameter(MissingServletRequestParameterException e) {
        return ResponseEntity.badRequest().body(errorMessage("Bad request", "Missing " + e.getParameterName()));
    }

    /** File storage (R2) isn't configured or couldn't be reached. */
    @ExceptionHandler(StorageUnavailableException.class)
    public ResponseEntity<?> handleStorageUnavailable(StorageUnavailableException e) {
        log.error("File storage: {}", e.getMessage(), e.getCause());
        return ResponseEntity.status(503).body(errorMessage("file",
                "Files can’t be uploaded or opened right now. Please try again later."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> handleGeneralError(Exception e) {
        log.error("Unhandled error", e);
        return ResponseEntity.internalServerError().body(errorMessage("error", "Internal server error"));
    }

    private Map<String, String> errorMessage(String error, String message) {
        return Map.of(error, message);
    }
}
