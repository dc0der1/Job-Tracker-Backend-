package com.example.jobTracker.integrationTest;

import com.example.jobTracker.storage.FileStorage;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;

/** File storage in memory, standing in for R2. {@link #put} plays the browser's upload. */
public class FakeFileStorage implements FileStorage {

    public static final String HOST = "https://storage.test/bucket/";

    public final Map<String, byte[]> objects = new ConcurrentHashMap<>();

    @TestConfiguration
    public static class Config {
        @Bean
        @Primary
        public FakeFileStorage fakeFileStorage() {
            return new FakeFileStorage();
        }
    }

    /** What the browser does with an upload URL. */
    public void put(URI uploadUrl, byte[] data) {
        objects.put(uploadUrl.getPath().substring("/bucket/".length()), data);
    }

    @Override
    public SignedUrl signUpload(String key, String contentType, long size) {
        URI url = UriComponentsBuilder.fromUriString(HOST + key)
                .queryParam("size", size).build().toUri();
        return new SignedUrl(url, Map.of("content-type", contentType), Instant.now().plusSeconds(300));
    }

    @Override
    public SignedUrl signDownload(String key, String contentType, String contentDisposition) {
        URI url = UriComponentsBuilder.fromUriString(HOST + key)
                .queryParam("response-content-type", contentType)
                .queryParam("response-content-disposition", contentDisposition)
                .encode().build().toUri();
        return new SignedUrl(url, Map.of(), Instant.now().plusSeconds(300));
    }

    @Override
    public OptionalLong size(String key) {
        byte[] data = objects.get(key);
        return data == null ? OptionalLong.empty() : OptionalLong.of(data.length);
    }

    @Override
    public byte[] readStart(String key, int length) {
        byte[] data = objects.get(key);
        return Arrays.copyOf(data, Math.min(length, data.length));
    }

    @Override
    public void move(String fromKey, String toKey) {
        objects.put(toKey, objects.remove(fromKey));
    }

    @Override
    public void delete(Collection<String> keys) {
        keys.forEach(objects::remove);
    }
}
