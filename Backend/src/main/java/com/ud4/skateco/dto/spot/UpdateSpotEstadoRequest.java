package com.ud4.skateco.dto.spot;

import com.ud4.skateco.entity.EstadoSpot;
import jakarta.validation.constraints.NotNull;

public record UpdateSpotEstadoRequest(
        @NotNull EstadoSpot estado
) {
}
