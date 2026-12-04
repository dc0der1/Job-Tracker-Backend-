package com.example.jobTracker.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.util.Collection;
import java.util.OptionalLong;

@Slf4j
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class StorageConfig {

    @Bean
    public FileStorage fileStorage(StorageProperties properties) {
        if (!properties.isConfigured()) {
            log.warn("File storage isn't configured (storage.* / R2_* environment variables): "
                    + "uploading and opening documents will answer 503.");
            return new UnconfiguredFileStorage();
        }

        URI endpoint = URI.create(properties.endpoint());
        Region region = Region.of(properties.region());
        StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.accessKeyId(), properties.secretAccessKey()));
        // Path-style URLs (endpoint/bucket/key) work with R2 and any other S3-compatible store.
        S3Configuration s3 = S3Configuration.builder().pathStyleAccessEnabled(true).build();

        S3Client client = S3Client.builder()
                .endpointOverride(endpoint)
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(s3)
                .httpClient(UrlConnectionHttpClient.create())
                // R2 doesn't support every checksum the SDK sends by default.
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .build();
        S3Presigner presigner = S3Presigner.builder()
                .endpointOverride(endpoint)
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(s3)
                .build();
        return new S3FileStorage(client, presigner, properties.bucket(), properties.urlTtl());
    }

    /** Used until storage is configured: everything else in the app keeps working. */
    static class UnconfiguredFileStorage implements FileStorage {
        private static StorageUnavailableException unavailable() {
            return new StorageUnavailableException("File storage isn't configured");
        }

        @Override public SignedUrl signUpload(String key, String contentType, long size) { throw unavailable(); }
        @Override public SignedUrl signDownload(String key, String contentType, String disposition) { throw unavailable(); }
        @Override public OptionalLong size(String key) { throw unavailable(); }
        @Override public byte[] readStart(String key, int length) { throw unavailable(); }
        @Override public void move(String fromKey, String toKey) { throw unavailable(); }
        @Override public void delete(Collection<String> keys) { throw unavailable(); }
    }
}
