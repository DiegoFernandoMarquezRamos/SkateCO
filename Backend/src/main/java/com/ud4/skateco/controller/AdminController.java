package com.ud4.skateco.controller;

import com.ud4.skateco.dto.spot.CreateTipoObstaculoRequest;
import com.ud4.skateco.dto.spot.SpotResponse;
import com.ud4.skateco.dto.spot.TipoObstaculoResponse;
import com.ud4.skateco.dto.spot.UpdateSpotEstadoRequest;
import com.ud4.skateco.service.ObstaculoService;
import com.ud4.skateco.service.SpotService;
import com.ud4.skateco.service.UserService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final SpotService spotService;
    private final ObstaculoService obstaculoService;
    private final UserService userService;

    public AdminController(
            SpotService spotService,
            ObstaculoService obstaculoService,
            UserService userService
    ) {
        this.spotService = spotService;
        this.obstaculoService = obstaculoService;
        this.userService = userService;
    }

    @PatchMapping("/spots/{id}/estado")
    public SpotResponse updateSpotEstado(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateSpotEstadoRequest request
    ) {
        return spotService.updateEstado(id, request.estado());
    }

    @PostMapping("/obstaculos")
    public ResponseEntity<TipoObstaculoResponse> createTipoObstaculo(
            @Valid @RequestBody CreateTipoObstaculoRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(obstaculoService.create(request));
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<Void> deleteUser(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID actingAdminId = tryParseUuid(jwt != null ? jwt.getSubject() : null);
        userService.deleteUserByAdmin(id, actingAdminId);
        return ResponseEntity.noContent().build();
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
