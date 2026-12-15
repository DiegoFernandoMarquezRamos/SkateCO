package com.ud4.skateco;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ud4.skateco.config.S3BucketInitializer;
import com.ud4.skateco.dto.spot.PhotoConfirmRequest;
import com.ud4.skateco.dto.spot.PhotoPresignRequest;
import com.ud4.skateco.entity.FotoSpot;
import com.ud4.skateco.entity.Spot;
import com.ud4.skateco.repository.FotoSpotRepository;
import com.ud4.skateco.repository.SpotRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;

class PhotoPresignIntegrationTest extends AbstractPostgisIntegrationTest {

    private static final String BUCKET = "skateco-spots";

    static final LocalStackContainer LOCALSTACK =
            new LocalStackContainer(DockerImageName.parse("localstack/localstack:3.8"))
                    .withServices(LocalStackContainer.Service.S3);

    static {
        LOCALSTACK.start();
    }

    @DynamicPropertySource
    static void registerS3Properties(DynamicPropertyRegistry registry) {
        registry.add("app.storage.endpoint",
                () -> LOCALSTACK.getEndpointOverride(LocalStackContainer.Service.S3).toString());
        registry.add("app.storage.region", LOCALSTACK::getRegion);
        registry.add("app.storage.bucket", () -> BUCKET);
        registry.add("app.storage.access-key", LOCALSTACK::getAccessKey);
        registry.add("app.storage.secret-key", LOCALSTACK::getSecretKey);
        registry.add("app.storage.path-style-access", () -> true);
    }

    private static S3Client s3Client;

    @BeforeAll
    static void initS3Client() {
        s3Client = S3Client.builder()
                .endpointOverride(LOCALSTACK.getEndpointOverride(LocalStackContainer.Service.S3))
                .region(Region.of(LOCALSTACK.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(LOCALSTACK.getAccessKey(), LOCALSTACK.getSecretKey())
                ))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }

    @Autowired
    private S3BucketInitializer s3BucketInitializer;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SpotRepository spotRepository;

    @Autowired
    private FotoSpotRepository fotoSpotRepository;

    @Test
    void cp11_presignedPutDirectToLocalStackAndConfirmInPostgres() throws Exception {
        // Re-running initializer confirms idempotency (bucket already auto-created on startup)
        s3BucketInitializer.run(null);

        Spot spot = spotRepository.findAll().stream().findFirst().orElseThrow();
        UUID spotId = spot.getId();

        byte[] webpBytes = "RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1);

        // Unauthenticated request -> 401
        mockMvc.perform(post("/api/spots/{spotId}/photos/presign", spotId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PhotoPresignRequest("image/webp", webpBytes.length))))
                .andExpect(status().isUnauthorized());

        // Non-WebP format -> 400
        mockMvc.perform(post("/api/spots/{spotId}/photos/presign", spotId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PhotoPresignRequest("image/jpeg", webpBytes.length))))
                .andExpect(status().isBadRequest());

        // 1. Request presigned URL
        String presignJson = mockMvc.perform(post("/api/spots/{spotId}/photos/presign", spotId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PhotoPresignRequest("image/webp", webpBytes.length))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uploadUrl").isNotEmpty())
                .andExpect(jsonPath("$.objectKey").isNotEmpty())
                .andExpect(jsonPath("$.expiresInSeconds").value(300))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode presignNode = objectMapper.readTree(presignJson);
        String uploadUrl = presignNode.get("uploadUrl").asText();
        String objectKey = presignNode.get("objectKey").asText();
        assertThat(objectKey).startsWith("spots/" + spotId + "/").endsWith(".webp");

        // 2. Direct HTTP PUT of WebP bytes to LocalStack presigned URL
        HttpClient httpClient = HttpClient.newHttpClient();
        HttpRequest putRequest = HttpRequest.newBuilder()
                .uri(URI.create(uploadUrl))
                .header("Content-Type", "image/webp")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(webpBytes))
                .build();
        HttpResponse<Void> putResponse = httpClient.send(putRequest, HttpResponse.BodyHandlers.discarding());
        assertThat(putResponse.statusCode()).isBetween(200, 299);

        // 3. Confirm photo metadata in PostgreSQL
        mockMvc.perform(post("/api/spots/{spotId}/photos/confirm", spotId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PhotoConfirmRequest(objectKey, "image/webp", webpBytes.length))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.objectKey").value(objectKey))
                .andExpect(jsonPath("$.formato").value("image/webp"))
                .andExpect(jsonPath("$.pesoBytes").value(webpBytes.length));

        List<FotoSpot> savedFotos = fotoSpotRepository.findBySpotId(spotId);
        assertThat(savedFotos).anyMatch(f -> f.getObjectKey().equals(objectKey)
                && "image/webp".equals(f.getFormato())
                && f.getPesoBytes() == webpBytes.length);

        // 4. Verify object exists in LocalStack S3
        HeadObjectResponse head = s3Client.headObject(
                HeadObjectRequest.builder().bucket(BUCKET).key(objectKey).build());
        assertThat(head.contentLength()).isEqualTo(webpBytes.length);
        assertThat(head.contentType()).isEqualTo("image/webp");
    }
}
