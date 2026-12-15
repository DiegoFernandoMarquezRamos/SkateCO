package com.ud4.skateco.controller;

import com.ud4.skateco.dto.spot.CreateSpotRequest;
import com.ud4.skateco.dto.spot.PhotoConfirmRequest;
import com.ud4.skateco.dto.spot.PhotoPresignRequest;
import com.ud4.skateco.dto.spot.PhotoPresignResponse;
import com.ud4.skateco.dto.spot.SpotResponse;
import com.ud4.skateco.dto.spot.UpdateSpotRequest;
import com.ud4.skateco.dto.spot.ValidateSpotRequest;
import com.ud4.skateco.dto.spot.ValidacionResponse;
import com.ud4.skateco.service.SpotPhotoService;
import com.ud4.skateco.service.SpotService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/spots")
public class SpotController {

    private final SpotService spotService;
    private final SpotPhotoService spotPhotoService;

    public SpotController(SpotService spotService, SpotPhotoService spotPhotoService) {
        this.spotService = spotService;
        this.spotPhotoService = spotPhotoService;
    }

    @GetMapping
    public List<SpotResponse> listPublished(
            @RequestParam(required = false) Double minLon,
            @RequestParam(required = false) Double minLat,
            @RequestParam(required = false) Double maxLon,
            @RequestParam(required = false) Double maxLat,
            @RequestParam(required = false) List<String> obstaculos
    ) {
        return spotService.findPublished(minLon, minLat, maxLon, maxLat, obstaculos);
    }

    @GetMapping("/{id}")
    public SpotResponse getById(@PathVariable UUID id) {
        return spotService.getById(id);
    }

    @PostMapping
    public ResponseEntity<SpotResponse> create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateSpotRequest request
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.status(HttpStatus.CREATED).body(spotService.create(userId, request));
    }

    @PatchMapping("/{id}")
    public SpotResponse update(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication,
            @Valid @RequestBody UpdateSpotRequest request
    ) {
        UUID actingUserId = tryParseUuid(jwt != null ? jwt.getSubject() : null);
        boolean isAdmin = hasAdminRole(authentication, jwt);
        return spotService.update(id, actingUserId, isAdmin, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication
    ) {
        UUID actingUserId = tryParseUuid(jwt != null ? jwt.getSubject() : null);
        boolean isAdmin = hasAdminRole(authentication, jwt);
        spotService.delete(id, actingUserId, isAdmin);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/validaciones")
    public ResponseEntity<ValidacionResponse> validate(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ValidateSpotRequest request
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(spotService.validateSpot(id, userId, request));
    }

    @PostMapping("/{spotId}/photos/presign")
    public PhotoPresignResponse presignPhotoUpload(
            @PathVariable UUID spotId,
            @Valid @RequestBody PhotoPresignRequest request
    ) {
        return spotPhotoService.presignUpload(spotId, request);
    }

    @PostMapping("/{spotId}/photos/confirm")
    public ResponseEntity<SpotResponse.FotoResponse> confirmPhotoUpload(
            @PathVariable UUID spotId,
            @Valid @RequestBody PhotoConfirmRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(spotPhotoService.confirmUpload(spotId, request));
    }

    private boolean hasAdminRole(Authentication authentication, Jwt jwt) {
        if (authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))) {
            return true;
        }
        return jwt != null && "ADMIN".equalsIgnoreCase(jwt.getClaimAsString("role"));
    }

    private UUID tryParseUuid(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
