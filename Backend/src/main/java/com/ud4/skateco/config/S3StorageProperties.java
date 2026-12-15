package com.ud4.skateco.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.storage")
public record S3StorageProperties(
        String endpoint,
        String publicEndpoint,
        String region,
        String bucket,
        String accessKey,
        String secretKey,
        long presignExpirationSeconds,
        long presignReadExpirationSeconds,
        boolean pathStyleAccess
) {
    public String effectivePublicEndpoint() {
        if (publicEndpoint != null && !publicEndpoint.isBlank()) {
            return publicEndpoint;
        }
        return endpoint;
    }

    public long effectivePresignReadExpirationSeconds() {
        return presignReadExpirationSeconds > 0 ? presignReadExpirationSeconds : 3600L;
    }
}
