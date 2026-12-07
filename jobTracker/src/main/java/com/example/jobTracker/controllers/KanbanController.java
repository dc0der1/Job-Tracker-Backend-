package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.BulkDeleteRequest;
import com.example.jobTracker.dtos.CreateKanbanRequest;
import com.example.jobTracker.dtos.KanbanResponse;
import com.example.jobTracker.dtos.UpdateKanbanRequest;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.KanbanService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/kanban")
@RequiredArgsConstructor
public class KanbanController {

    private final KanbanService kanbanService;

    @PostMapping("/create")
    public ResponseEntity<?> createKanban(
            @RequestBody
            @Valid
            CreateKanbanRequest request,
            @AuthenticationPrincipal
            UserEntity user
    ) {

        return ResponseEntity.created(URI.create("/api/kanban/create"))
                .body(KanbanResponse.fromModel(kanbanService.createKanban(request, user)));
    }

    /** One of the user's boards, with its columns and jobs. */
    @GetMapping("/{kanbanId}")
    public ResponseEntity<?> getKanban(@PathVariable UUID kanbanId, @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(KanbanResponse.fromModel(kanbanService.getKanban(kanbanId, user)));
    }

    /** Renames the board and/or changes its description. */
    @PutMapping("/{kanbanId}")
    public ResponseEntity<?> updateKanban(
            @PathVariable UUID kanbanId,
            @RequestBody @Valid UpdateKanbanRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        return ResponseEntity.ok(KanbanResponse.fromModel(kanbanService.updateKanban(kanbanId, request, user)));
    }

    /** Deletes the board with all its columns and jobs. */
    @DeleteMapping("/{kanbanId}")
    public ResponseEntity<?> deleteKanban(@PathVariable UUID kanbanId, @AuthenticationPrincipal UserEntity user) {
        kanbanService.deleteKanban(kanbanId, user);
        return ResponseEntity.noContent().build();
    }

    /** Lists the authenticated user's boards, each with its columns in order. */
    @GetMapping
    public ResponseEntity<?> getKanbans(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(kanbanService.getKanbans(user).stream()
                .map(KanbanResponse::fromModel)
                .toList());
    }

    /** Deletes several boards (with their columns and jobs) at once, locked ones too. All or nothing. */
    @PostMapping("/delete")
    public ResponseEntity<?> deleteMany(
            @RequestBody @Valid BulkDeleteRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        kanbanService.deleteKanbans(request.ids(), user);
        return ResponseEntity.noContent().build();
    }

    /** Deletes the chosen jobs on this board. All or nothing. Answers with the updated board. */
    @PostMapping("/{kanbanId}/jobs/delete")
    public ResponseEntity<?> deleteJobs(
            @PathVariable UUID kanbanId,
            @RequestBody @Valid BulkDeleteRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        return ResponseEntity.ok(KanbanResponse.fromModel(kanbanService.deleteJobs(kanbanId, request.ids(), user)));
    }

    /** "Clear columns": deletes every job on this board; the columns stay. Answers with the emptied board. */
    @PostMapping("/{kanbanId}/jobs/clear")
    public ResponseEntity<?> clearJobs(@PathVariable UUID kanbanId, @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(KanbanResponse.fromModel(kanbanService.clearJobs(kanbanId, user)));
    }
}
