package com.example.jobTracker;

import com.example.jobTracker.dtos.FolderResponse;
import com.example.jobTracker.dtos.KanbanResponse;
import com.example.jobTracker.dtos.LoginResponse;
import com.example.jobTracker.dtos.SignedUrlResponse;
import com.example.jobTracker.dtos.StartUploadRequest;
import org.junit.jupiter.api.Test;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The native image keeps what JSON and Hibernate need (checked here, without a slow native build). */
class NativeHintsTest {

    private final RuntimeHints hints = new RuntimeHints();

    NativeHintsTest() {
        new NativeHints.Registrar().registerHints(hints, getClass().getClassLoader());
    }

    @Test
    void dtosCanBeReadAndWrittenAsJson() throws Exception {
        for (Class<?> dto : new Class<?>[]{LoginResponse.class, KanbanResponse.class, FolderResponse.class, StartUploadRequest.class}) {
            assertTrue(RuntimeHintsPredicates.reflection().onType(dto).test(hints), dto.getSimpleName());
        }
        assertTrue(RuntimeHintsPredicates.reflection().onMethodInvocation(LoginResponse.class.getMethod("getToken")).test(hints));
        // Records: their accessors.
        assertTrue(RuntimeHintsPredicates.reflection().onMethodInvocation(SignedUrlResponse.class.getMethod("url")).test(hints));
    }

    @Test
    void hibernateCanMakeArraysOfAttributeTypes() {
        assertTrue(RuntimeHintsPredicates.reflection().onType(UUID[].class).test(hints));
    }
}
