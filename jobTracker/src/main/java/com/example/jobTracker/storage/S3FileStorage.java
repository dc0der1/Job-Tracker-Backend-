package com.example.jobTracker.storage;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

import java.net.URI;
import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.function.Supplier;

/** {@link FileStorage} on an S3-compatible bucket, such as Cloudflare R2. */
public class S3FileStorage implements FileStorage {

    /** DeleteObjects accepts at most this many keys per request. */
    private static final int DELETE_BATCH = 1000;
    private static final String UNAVAILABLE = "File storage couldn't be reached";

    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;
    private final Duration urlTtl;

    public S3FileStorage(S3Client client, S3Presigner presigner, String bucket, Duration urlTtl) {
        this.client = client;
        this.presigner = presigner;
        this.bucket = bucket;
        this.urlTtl = urlTtl;
    }

    @Override
    public SignedUrl signUpload(String key, String contentType, long size) {
        PresignedPutObjectRequest signed = call(() -> presigner.presignPutObject(r -> r
                .signatureDuration(urlTtl)
                .putObjectRequest(p -> p.bucket(bucket).key(key).contentType(contentType).contentLength(size))));

        // The browser must send the signed headers. It sets Host and Content-Length
        // itself (and isn't allowed to), but the signature still covers them, so
        // a file of any other size is refused by the bucket.
        Map<String, String> headers = new HashMap<>();
        signed.signedHeaders().forEach((name, values) -> {
            if (!name.equalsIgnoreCase("host") && !name.equalsIgnoreCase("content-length")) {
                headers.put(name, String.join(",", values));
            }
        });
        return new SignedUrl(toUri(signed.url()), headers, signed.expiration());
    }

    @Override
    public SignedUrl signDownload(String key, String contentType, String contentDisposition) {
        PresignedGetObjectRequest signed = call(() -> presigner.presignGetObject(r -> r
                .signatureDuration(urlTtl)
                .getObjectRequest(g -> g.bucket(bucket).key(key)
                        .responseContentType(contentType)
                        .responseContentDisposition(contentDisposition)
                        .responseCacheControl("private, no-store"))));
        return new SignedUrl(toUri(signed.url()), Map.of(), signed.expiration());
    }

    @Override
    public OptionalLong size(String key) {
        try {
            return OptionalLong.of(client.headObject(r -> r.bucket(bucket).key(key)).contentLength());
        } catch (S3Exception e) {
            if (e.statusCode() == 404) return OptionalLong.empty();
            throw new StorageUnavailableException(UNAVAILABLE, e);
        } catch (SdkException e) {
            throw new StorageUnavailableException(UNAVAILABLE, e);
        }
    }

    @Override
    public byte[] readStart(String key, int length) {
        return call(() -> client.getObjectAsBytes(r -> r.bucket(bucket).key(key).range("bytes=0-" + (length - 1)))
                .asByteArray());
    }

    @Override
    public void move(String fromKey, String toKey) {
        call(() -> client.copyObject(r -> r
                .sourceBucket(bucket).sourceKey(fromKey)
                .destinationBucket(bucket).destinationKey(toKey)));
        call(() -> client.deleteObject(r -> r.bucket(bucket).key(fromKey)));
    }

    @Override
    public void delete(Collection<String> keys) {
        List<ObjectIdentifier> all = keys.stream().map(k -> ObjectIdentifier.builder().key(k).build()).toList();
        for (int from = 0; from < all.size(); from += DELETE_BATCH) {
            List<ObjectIdentifier> batch = all.subList(from, Math.min(from + DELETE_BATCH, all.size()));
            call(() -> client.deleteObjects(r -> r.bucket(bucket)
                    .delete(Delete.builder().objects(batch).quiet(true).build())));
        }
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (SdkException e) {
            throw new StorageUnavailableException(UNAVAILABLE, e);
        }
    }

    private static URI toUri(java.net.URL url) {
        try {
            return url.toURI();
        } catch (java.net.URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}
