package com.ud4.skateco.dto.spot;

import com.ud4.skateco.entity.EstadoSpot;
import com.ud4.skateco.entity.EstadoSuelo;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record SpotResponse(
        UUID id,
        UUID creadorId,
        String creadorUsername,
        String nombre,
        String descripcion,
        EstadoSuelo estadoSuelo,
        EstadoSpot estado,
        double longitud,
        double latitud,
        OffsetDateTime fechaCreacion,
        List<ObstaculoResponse> obstaculos,
        List<FotoResponse> fotos,
        long votosPositivos
) {
    public record ObstaculoResponse(
            UUID id,
            String codigo,
            String nombreEs,
            String detalles
    ) {
    }

    public record FotoResponse(
            UUID id,
            String objectKey,
            String url,
            String formato,
            int pesoBytes
    ) {
    }
}
