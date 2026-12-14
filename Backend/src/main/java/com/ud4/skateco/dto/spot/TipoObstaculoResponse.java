package com.ud4.skateco.dto.spot;

import com.ud4.skateco.entity.TipoObstaculo;

public record TipoObstaculoResponse(
        Short id,
        String codigo,
        String nombreEs
) {
    public static TipoObstaculoResponse from(TipoObstaculo entity) {
        return new TipoObstaculoResponse(entity.getId(), entity.getCodigo(), entity.getNombreEs());
    }
}
