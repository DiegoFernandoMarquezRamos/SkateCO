package com.ud4.skateco.dto.spot;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ValidacionResponse(
        UUID id,
        UUID spotId,
        UUID usuarioId,
        boolean votoPositivo,
        OffsetDateTime fechaVoto
) {
}
