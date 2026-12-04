package com.example.jobTracker.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Connection to an S3-compatible bucket ("storage.*" in application.properties).
 * For Cloudflare R2 the endpoint is https://ACCOUNT_ID.r2.cloudflarestorage.com
 * and the region is "auto".
 */
@ConfigurationProperties("storage")
public record StorageProperties(
        String endpoint,
        String bucket,
        String accessKeyId,
        String secretAccessKey,
        String region,
        /** How long signed upload and download URLs stay valid. */
        Duration urlTtl
) {
    public StorageProperties {
        if (region == null || region.isBlank()) region = "auto";
        if (urlTtl == null) urlTtl = Duration.ofMinutes(5);
    }

    /** False until the endpoint, bucket and keys are all set. */
    public boolean isConfigured() {
        return notBlank(endpoint) && notBlank(bucket) && notBlank(accessKeyId) && notBlank(secretAccessKey);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
