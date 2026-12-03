package com.example.jobTracker.exceptions;

public class KanbanNotFoundException extends RuntimeException {
    public KanbanNotFoundException(String message) {
        super(message);
    }
}
