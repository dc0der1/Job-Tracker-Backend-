package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.ColumnResponse;
import com.example.jobTracker.dtos.CreateJobRequest;
import com.example.jobTracker.dtos.JobDetailsRequest;
import com.example.jobTracker.dtos.JobResponse;
import com.example.jobTracker.dtos.MoveJobRequest;
import com.example.jobTracker.entities.JobEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.JobService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/job")
@RequiredArgsConstructor
public class JobController {

    private final JobService jobService;

    @PostMapping("/create")
    public ResponseEntity<?> createJob(
            @RequestBody @Valid CreateJobRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        JobEntity job = jobService.createJob(request, user);
        return ResponseEntity.created(URI.create("/api/job/" + job.getId()))
                .body(JobResponse.fromModel(job));
    }

    /** Replaces the job's details (everything except its column and order). */
    @PutMapping("/{jobId}")
    public ResponseEntity<?> updateJob(
            @PathVariable UUID jobId,
            @RequestBody @Valid JobDetailsRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        return ResponseEntity.ok(JobResponse.fromModel(jobService.updateJob(jobId, request, user)));
    }

    /** Moves the job and returns the affected columns (with their jobs) in their new state. */
    @PatchMapping("/{jobId}/move")
    public ResponseEntity<?> moveJob(
            @PathVariable UUID jobId,
            @RequestBody @Valid MoveJobRequest request,
            @AuthenticationPrincipal UserEntity user
    ) {
        return ResponseEntity.ok(jobService.moveJob(jobId, request, user).stream()
                .map(ColumnResponse::fromModel)
                .toList());
    }

    @DeleteMapping("/{jobId}")
    public ResponseEntity<?> deleteJob(
            @PathVariable UUID jobId,
            @AuthenticationPrincipal UserEntity user
    ) {
        jobService.deleteJob(jobId, user);
        return ResponseEntity.noContent().build();
    }
}
