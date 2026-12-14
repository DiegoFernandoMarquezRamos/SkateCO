package com.ud4.skateco.dto.spot;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

public record ValidateSpotRequest(
        @DecimalMin("-180.0") @DecimalMax("180.0") double longitud,
        @DecimalMin("-90.0") @DecimalMax("90.0") double latitud,
        boolean votoPositivo
) {
}
