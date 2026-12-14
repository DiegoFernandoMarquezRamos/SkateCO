package com.ud4.skateco.dto.auth;

import com.ud4.skateco.entity.RolUsuario;
import com.ud4.skateco.entity.Usuario;
import java.util.UUID;

public record AuthResponse(
        String token,
        String tokenType,
        long expiresInMs,
        UserSummary user
) {
    public record UserSummary(
            UUID id,
            String username,
            String email,
            RolUsuario rol
    ) {
        public static UserSummary from(Usuario usuario) {
            return new UserSummary(
                    usuario.getId(),
                    usuario.getUsername(),
                    usuario.getEmail(),
                    usuario.getRol()
            );
        }
    }
}
