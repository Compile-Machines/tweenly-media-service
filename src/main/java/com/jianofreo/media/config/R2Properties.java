package com.jianofreo.media.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cloudflare R2, where finished videos are kept (any S3-compatible storage works).
 * Without these settings the files simply stay on the disk.
 *
 * @param endpoint https://ACCOUNT_ID.r2.cloudflarestorage.com
 */
@ConfigurationProperties(prefix = "app.r2")
public record R2Properties(String endpoint, String bucket, String accessKeyId, String secretAccessKey) {

    public boolean enabled() {
        boolean all = filled(endpoint) && filled(bucket) && filled(accessKeyId) && filled(secretAccessKey);
        if (!all && (filled(endpoint) || filled(bucket) || filled(accessKeyId) || filled(secretAccessKey))) {
            throw new IllegalStateException("Set all four R2_ settings, or none of them");
        }
        return all;
    }

    private static boolean filled(String value) {
        return value != null && !value.isBlank();
    }

    /** The key must never end up in a log. */
    @Override
    public String toString() {
        return "R2Properties[endpoint=" + endpoint + ", bucket=" + bucket + "]";
    }
}
