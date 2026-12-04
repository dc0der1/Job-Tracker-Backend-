package com.example.jobTracker.storage;

import java.net.URI;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.OptionalLong;

/**
 * Where uploaded documents' bytes live (Cloudflare R2 in production). The
 * browser uploads and downloads through short-lived signed URLs, so files never
 * pass through the frontend's server or this API.
 */
public interface FileStorage {

    /**
     * A URL the browser can PUT exactly {@code size} bytes of {@code contentType}
     * to, under {@code key}. {@code headers} must be sent with the request.
     */
    SignedUrl signUpload(String key, String contentType, long size);

    /** A URL that serves the object with the given Content-Type and Content-Disposition. */
    SignedUrl signDownload(String key, String contentType, String contentDisposition);

    /** The object's size in bytes, or empty if there is no such object. */
    OptionalLong size(String key);

    /** The object's first {@code length} bytes (fewer if it's shorter). */
    byte[] readStart(String key, int length);

    /** Moves an object to another key. */
    void move(String fromKey, String toKey);

    /** Deletes the objects; keys that don't exist are ignored. */
    void delete(Collection<String> keys);

    record SignedUrl(URI url, Map<String, String> headers, Instant expiresAt) {}
}
