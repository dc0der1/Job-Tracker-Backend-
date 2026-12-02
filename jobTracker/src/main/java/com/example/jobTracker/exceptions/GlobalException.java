package com.example.jobTracker.exceptions;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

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

    @ExceptionHandler(InvalidLoginException.class)
    public ResponseEntity<?> handleLoginValidationExceptions(InvalidLoginException e) {
        return ResponseEntity.badRequest().body(errorMessage("Invalid login", e.getMessage()));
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
