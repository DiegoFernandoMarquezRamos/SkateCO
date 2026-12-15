package com.ud4.skateco.dto.user;

import com.ud4.skateco.entity.RolUsuario;
import com.ud4.skateco.entity.Usuario;
import java.time.OffsetDateTime;
import java.util.UUID;

public record UserProfileResponse(
        UUID id,
        String username,
        String email,
        RolUsuario rol,
        OffsetDateTime fechaRegistro,
        long spotsCreados,
        long validacionesRealizadas
) {
    public static UserProfileResponse from(Usuario usuario, long spotsCreados, long validacionesRealizadas) {
        return new UserProfileResponse(
                usuario.getId(),
                usuario.getUsername(),
                usuario.getEmail(),
                usuario.getRol(),
                usuario.getFechaRegistro(),
                spotsCreados,
                validacionesRealizadas
        );
    }
}
