package com.ud4.skateco.service;

import com.ud4.skateco.config.S3StorageProperties;
import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * Generates S3 presigned PUT/GET URLs and performs best-effort S3 object cleanup.
 */
@Service
@EnableConfigurationProperties(S3StorageProperties.class)
public class S3PresignedUrlService {

    private static final Logger log = LoggerFactory.getLogger(S3PresignedUrlService.class);

    public record PresignedUpload(String uploadUrl, String objectKey, long expiresInSeconds) {
    }

    private final S3StorageProperties properties;
    private final S3Presigner presigner;
    private final S3Client s3Client;

    public S3PresignedUrlService(S3StorageProperties properties) {
        this.properties = properties;

        StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.accessKey(), properties.secretKey())
        );
        S3Configuration s3Config = S3Configuration.builder()
                .pathStyleAccessEnabled(properties.pathStyleAccess())
                .build();

        S3Presigner.Builder presignerBuilder = S3Presigner.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(credentials)
                .serviceConfiguration(s3Config);

        String presignEndpoint = properties.effectivePublicEndpoint();
        if (presignEndpoint != null && !presignEndpoint.isBlank()) {
            presignerBuilder.endpointOverride(URI.create(presignEndpoint));
        }
        this.presigner = presignerBuilder.build();

        S3ClientBuilder clientBuilder = S3Client.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(credentials)
                .serviceConfiguration(s3Config)
                .overrideConfiguration(ClientOverrideConfiguration.builder()
                        .apiCallTimeout(Duration.ofSeconds(10))
                        .apiCallAttemptTimeout(Duration.ofSeconds(5))
                        .build());

        if (properties.endpoint() != null && !properties.endpoint().isBlank()) {
            clientBuilder.endpointOverride(URI.create(properties.endpoint()));
        }
        this.s3Client = clientBuilder.build();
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

    public String generateReadUrl(String objectKey) {
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(properties.bucket())
                .key(objectKey)
                .build();

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(properties.effectivePresignReadExpirationSeconds()))
                .getObjectRequest(getObjectRequest)
                .build();

        PresignedGetObjectRequest presigned = presigner.presignGetObject(presignRequest);
        return presigned.url().toString();
    }

    public void deleteObjectsBestEffort(List<String> objectKeys) {
        if (objectKeys == null || objectKeys.isEmpty()) {
            return;
        }
        for (String key : objectKeys) {
            try {
                s3Client.deleteObject(DeleteObjectRequest.builder()
                        .bucket(properties.bucket())
                        .key(key)
                        .build());
            } catch (SdkException ex) {
                log.warn("Could not delete S3 object '{}' from bucket '{}': {}",
                        key, properties.bucket(), ex.getMessage());
            }
        }
    }

    @PreDestroy
    public void close() {
        presigner.close();
        s3Client.close();
    }
}
