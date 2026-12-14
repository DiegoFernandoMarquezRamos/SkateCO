package com.ud4.skateco.service;

import com.ud4.skateco.config.S3StorageProperties;
import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.time.Duration;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * Generates S3 presigned PUT URLs so clients upload WebP photos directly to Object Storage.
 */
@Service
@EnableConfigurationProperties(S3StorageProperties.class)
public class S3PresignedUrlService {

    public record PresignedUpload(String uploadUrl, String objectKey, long expiresInSeconds) {
    }

    private final S3StorageProperties properties;
    private final S3Presigner presigner;

    public S3PresignedUrlService(S3StorageProperties properties) {
        this.properties = properties;

        S3Presigner.Builder builder = S3Presigner.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(properties.accessKey(), properties.secretKey())
                ))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(properties.pathStyleAccess())
                        .build());

        if (properties.endpoint() != null && !properties.endpoint().isBlank()) {
            builder.endpointOverride(URI.create(properties.endpoint()));
        }

        this.presigner = builder.build();
    }

    public PresignedUpload generateWebpUploadUrl(UUID spotId, int pesoBytes) {
        String objectKey = "spots/" + spotId + "/" + UUID.randomUUID() + ".webp";

        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(properties.bucket())
                .key(objectKey)
                .contentType("image/webp")
                .contentLength((long) pesoBytes)
                .build();

        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(properties.presignExpirationSeconds()))
                .putObjectRequest(putObjectRequest)
                .build();

        PresignedPutObjectRequest presigned = presigner.presignPutObject(presignRequest);
        return new PresignedUpload(
                presigned.url().toString(),
                objectKey,
                properties.presignExpirationSeconds()
        );
    }

    @PreDestroy
    public void close() {
        presigner.close();
    }
}
