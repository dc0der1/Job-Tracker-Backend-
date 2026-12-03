package com.example.jobTracker.exceptions;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import com.example.jobTracker.services.DocumentService;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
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

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<?> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.badRequest().body(errorMessage("Bad request", "Invalid " + e.getName()));
    }

    /** Unreadable JSON, e.g. an unknown contact type or a date that isn't YYYY-MM-DD. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<?> handleUnreadableBody(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(errorMessage("Bad request", "Invalid request body"));
    }

    @ExceptionHandler(InvalidDocumentException.class)
    public ResponseEntity<?> handleInvalidDocument(InvalidDocumentException e) {
        return ResponseEntity.badRequest().body(errorMessage("file", e.getMessage()));
    }

    /** Over spring.servlet.multipart.max-file-size / max-request-size. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<?> handleUploadTooLarge(MaxUploadSizeExceededException e) {
        return ResponseEntity.badRequest().body(errorMessage("file", DocumentService.FILE_TOO_LARGE));
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<?> handleMissingPart(MissingServletRequestPartException e) {
        if ("file".equals(e.getRequestPartName())) {
            return ResponseEntity.badRequest().body(errorMessage("file", DocumentService.FILE_MISSING));
        }
        return ResponseEntity.badRequest().body(errorMessage("Bad request", "Missing " + e.getRequestPartName()));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<?> handleMissingParameter(MissingServletRequestParameterException e) {
        return ResponseEntity.badRequest().body(errorMessage("Bad request", "Missing " + e.getParameterName()));
    }

    /** A request to an upload endpoint that isn't a readable multipart form. */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<?> handleBadMultipart(MultipartException e) {
        return ResponseEntity.badRequest().body(errorMessage("Bad request", "Invalid request body"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> handleGeneralError(Exception e) {
        log.error(e.getMessage());
        System.out.println(e.getMessage());
        return ResponseEntity.internalServerError().body(errorMessage("error", "Internal server error"));
    }

    private Map<String, String> errorMessage(String error, String message) {
        return Map.of(error, message);
    }
}
