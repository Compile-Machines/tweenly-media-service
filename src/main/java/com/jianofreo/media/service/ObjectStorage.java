package com.jianofreo.media.service;

import com.jianofreo.media.config.R2Properties;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;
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
import java.nio.file.Path;
import java.time.Duration;

/** The few things we do with R2: store a file, give a temporary link to it, delete it. */
@Component
public class ObjectStorage {

    /** Long enough to watch or download a big video on a slow connection. */
    private static final Duration LINK_LIFETIME = Duration.ofHours(6);

    private final String bucket;
    private final S3Client client;
    private final S3Presigner presigner;

    public ObjectStorage(R2Properties r2) {
        if (!r2.enabled()) {
            bucket = null;
            client = null;
            presigner = null;
            return;
        }
        bucket = r2.bucket();
        URI endpoint = URI.create(r2.endpoint());
        Region region = Region.of("auto"); // R2 has only one
        var login = StaticCredentialsProvider.create(AwsBasicCredentials.create(r2.accessKeyId(), r2.secretAccessKey()));
        // Not in chunks: outside AWS that can be stored as "Content-Encoding: aws-chunked", and browsers then can't play the file
        S3Configuration paths = S3Configuration.builder().pathStyleAccessEnabled(true).chunkedEncodingEnabled(false).build();
        client = S3Client.builder().endpointOverride(endpoint).region(region).credentialsProvider(login)
                .serviceConfiguration(paths)
                // The newest checksums are not supported everywhere outside AWS
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(Duration.ofSeconds(10)).socketTimeout(Duration.ofMinutes(2)))
                .build();
        presigner = S3Presigner.builder().endpointOverride(endpoint).region(region).credentialsProvider(login)
                .serviceConfiguration(paths).build();
    }

    public boolean enabled() {
        return client != null;
    }

    public void put(String key, Path file) {
        client.putObject(request -> request.bucket(bucket).key(key).contentType("video/mp4"), file);
    }

    /** @param disposition what the browser does with it: "inline", or "attachment; filename=..." */
    public URI link(String key, String disposition) {
        return URI.create(presigner.presignGetObject(link -> link.signatureDuration(LINK_LIFETIME)
                .getObjectRequest(get -> get.bucket(bucket).key(key).responseContentDisposition(disposition)))
                .url().toString());
    }

    /** Also fine when it is already gone. */
    public void delete(String key) {
        client.deleteObject(request -> request.bucket(bucket).key(key));
    }

    @PreDestroy
    void close() {
        if (client != null) {
            client.close();
            presigner.close();
        }
    }
}
