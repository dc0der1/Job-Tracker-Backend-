package com.example.jobTracker.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/**
 * Published when documents are deleted. Their bytes are removed from storage
 * only once the deletion is committed, so a rolled-back delete keeps its files.
 */
public record StoredFilesDeleted(List<String> keys) {

    @Slf4j
    @Component
    static class Listener {
        private final FileStorage storage;

        Listener(FileStorage storage) {
            this.storage = storage;
        }

        @TransactionalEventListener
        void deleteFiles(StoredFilesDeleted event) {
            if (event.keys().isEmpty()) return;
            try {
                storage.delete(event.keys());
            } catch (RuntimeException e) {
                // The records are already gone; the files are only orphaned, not exposed.
                log.warn("Couldn't delete {} file(s) from storage: {}", event.keys().size(), e.getMessage());
            }
        }
    }
}
