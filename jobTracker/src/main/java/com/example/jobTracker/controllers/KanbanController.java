package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.CreateKanbanRequest;
import com.example.jobTracker.dtos.KanbanResponse;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.KanbanService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.security.Principal;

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
}
