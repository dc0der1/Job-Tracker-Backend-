package com.example.jobTracker.dtos;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * A short-lived URL for the browser. For an upload: PUT the file to {@code url}
 * with {@code headers}, then complete it with {@code documentId}. For a download:
 * open {@code url}.
 */
public record SignedUrlResponse(UUID documentId, URI url, Map<String, String> headers, Instant expiresAt) {}
