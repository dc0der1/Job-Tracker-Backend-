package com.example.jobTracker.exceptions;

/** The uploaded file was empty, too big, or not a PDF/DOCX. Reported as {"file": message}. */
public class InvalidDocumentException extends RuntimeException {
    public InvalidDocumentException(String message) {
        super(message);
    }
}
