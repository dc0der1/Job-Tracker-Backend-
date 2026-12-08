package com.example.jobTracker.dtos;

/** The job the extension added, and where it went. */
public record ExtensionJobResponse(JobResponse job, String boardTitle, String columnName) {}
