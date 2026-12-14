package com.ud4.skateco.dto.spot;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateTipoObstaculoRequest(
        @NotBlank @Size(max = 30) String codigo,
        @NotBlank @Size(max = 50) String nombreEs
) {
}
