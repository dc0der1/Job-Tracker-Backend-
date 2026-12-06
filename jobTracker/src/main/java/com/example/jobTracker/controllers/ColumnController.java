package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.ColumnColorRequest;
import com.example.jobTracker.dtos.ColumnResponse;
import com.example.jobTracker.dtos.ColumnStageRequest;
import com.example.jobTracker.dtos.CreateColumnRequest;
import com.example.jobTracker.dtos.MoveColumnRequest;
import com.example.jobTracker.dtos.UpdateColumnRequest;
import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.ColumnService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/column")
@RequiredArgsConstructor
public class ColumnController {

    private final ColumnService columnService;

    @PostMapping("/create")
    public ResponseEntity<?> createColumn(
            @RequestBody @Valid CreateColumnRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        ColumnEntity column = columnService.createColumn(request, user);
        return ResponseEntity.created(URI.create("/api/column/" + column.getId()))
                .body(ColumnResponse.fromModel(column));
    }

    @PatchMapping("/{columnId}")
    public ResponseEntity<?> updateColumn(
            @PathVariable UUID columnId,
            @RequestBody @Valid UpdateColumnRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        return ResponseEntity.ok(ColumnResponse.fromModel(columnService.updateColumn(columnId, request, user)));
    }

    /** Sets the colour of the column's name chip. */
    @PatchMapping("/{columnId}/color")
    public ResponseEntity<?> setColor(
            @PathVariable UUID columnId,
            @RequestBody @Valid ColumnColorRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        return ResponseEntity.ok(ColumnResponse.fromModel(columnService.setColor(columnId, request.color(), user)));
    }

    /** Sets what the column means for Insights (Applied, Interview, Offer…). */
    @PatchMapping("/{columnId}/stage")
    public ResponseEntity<?> setStage(
            @PathVariable UUID columnId,
            @RequestBody @Valid ColumnStageRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        return ResponseEntity.ok(ColumnResponse.fromModel(columnService.setStage(columnId, request.stage(), user)));
    }

    /** Moves the column and returns all of the board's columns in their new order. */
    @PatchMapping("/{columnId}/position")
    public ResponseEntity<?> moveColumn(
            @PathVariable UUID columnId,
            @RequestBody @Valid MoveColumnRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        return ResponseEntity.ok(columnService.moveColumn(columnId, request, user).stream()
                .map(ColumnResponse::fromModel)
                .toList());
    }

    @DeleteMapping("/{columnId}")
    public ResponseEntity<?> deleteColumn(
            @PathVariable UUID columnId,
            @AuthenticationPrincipal UserEntity user
    ) {
        columnService.deleteColumn(columnId, user);
        return ResponseEntity.noContent().build();
    }
}
