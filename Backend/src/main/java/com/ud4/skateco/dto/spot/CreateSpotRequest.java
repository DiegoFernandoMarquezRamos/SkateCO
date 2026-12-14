package com.ud4.skateco.dto.spot;

import com.ud4.skateco.entity.EstadoSuelo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreateSpotRequest(
        @NotBlank @Size(max = 100) String nombre,
        @Size(max = 2000) String descripcion,
        @NotNull EstadoSuelo estadoSuelo,
        @DecimalMin("-180.0") @DecimalMax("180.0") double longitud,
        @DecimalMin("-90.0") @DecimalMax("90.0") double latitud,
        @Valid List<ObstaculoInput> obstaculos
) {
    public record ObstaculoInput(
            @NotBlank @Size(max = 30) String tipoCodigo,
            @Size(max = 100) String detalles
    ) {
    }
}
