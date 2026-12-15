package com.ud4.skateco.dto.spot;

import com.ud4.skateco.entity.EstadoSuelo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import java.util.List;

public record UpdateSpotRequest(
        @Size(max = 100) String nombre,
        @Size(max = 2000) String descripcion,
        EstadoSuelo estadoSuelo,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double longitud,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double latitud,
        @Valid List<CreateSpotRequest.ObstaculoInput> obstaculos
) {
}
