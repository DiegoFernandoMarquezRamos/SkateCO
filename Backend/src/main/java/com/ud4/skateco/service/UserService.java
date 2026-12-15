package com.ud4.skateco.service;

import com.ud4.skateco.config.JwtProperties;
import com.ud4.skateco.dto.auth.AuthResponse;
import com.ud4.skateco.dto.user.ChangePasswordRequest;
import com.ud4.skateco.dto.user.UpdateProfileRequest;
import com.ud4.skateco.dto.user.UserProfileResponse;
import com.ud4.skateco.entity.CredencialUsuario;
import com.ud4.skateco.entity.RolUsuario;
import com.ud4.skateco.entity.Usuario;
import com.ud4.skateco.exception.ConflictException;
import com.ud4.skateco.exception.DomainValidationException;
import com.ud4.skateco.exception.InvalidCredentialsException;
import com.ud4.skateco.exception.ResourceNotFoundException;
import com.ud4.skateco.repository.CredencialUsuarioRepository;
import com.ud4.skateco.repository.SpotRepository;
import com.ud4.skateco.repository.UsuarioRepository;
import com.ud4.skateco.repository.ValidacionSpotRepository;
import com.ud4.skateco.security.JwtTokenService;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UsuarioRepository usuarioRepository;
    private final CredencialUsuarioRepository credencialRepository;
    private final SpotRepository spotRepository;
    private final ValidacionSpotRepository validacionSpotRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final JwtProperties jwtProperties;

    public UserService(
            UsuarioRepository usuarioRepository,
            CredencialUsuarioRepository credencialRepository,
            SpotRepository spotRepository,
            ValidacionSpotRepository validacionSpotRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            JwtProperties jwtProperties
    ) {
        this.usuarioRepository = usuarioRepository;
        this.credencialRepository = credencialRepository;
        this.spotRepository = spotRepository;
        this.validacionSpotRepository = validacionSpotRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.jwtProperties = jwtProperties;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        Usuario usuario = usuarioRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
        long spotsCreados = spotRepository.countByCreadorId(userId);
        long validacionesRealizadas = validacionSpotRepository.countByUsuarioId(userId);
        return UserProfileResponse.from(usuario, spotsCreados, validacionesRealizadas);
    }

    @Transactional
    public AuthResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        Usuario usuario = usuarioRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        boolean hasUsername = request.username() != null;
        boolean hasEmail = request.email() != null;
        if (!hasUsername && !hasEmail) {
            throw new DomainValidationException("Debes indicar al menos username o email para actualizar");
        }

        if (hasUsername) {
            String normalizedUsername = request.username().trim();
            if (normalizedUsername.length() < 3 || normalizedUsername.length() > 30) {
                throw new DomainValidationException("username debe tener entre 3 y 30 caracteres");
            }
            if (usuarioRepository.existsByUsernameIgnoreCaseAndIdNot(normalizedUsername, userId)) {
                throw new ConflictException("El nombre de usuario ya está en uso");
            }
            usuario.setUsername(normalizedUsername);
        }

        if (hasEmail) {
            String normalizedEmail = request.email().trim().toLowerCase();
            if (normalizedEmail.isBlank()) {
                throw new DomainValidationException("El email no puede estar vacío");
            }
            if (usuarioRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, userId)) {
                throw new ConflictException("El email ya está registrado");
            }
            usuario.setEmail(normalizedEmail);
        }

        Usuario saved = usuarioRepository.save(usuario);
        String token = jwtTokenService.generateToken(saved);
        return new AuthResponse(
                token,
                "Bearer",
                jwtProperties.expirationMs(),
                AuthResponse.UserSummary.from(saved)
        );
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        CredencialUsuario credencial = credencialRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        if (!passwordEncoder.matches(request.currentPassword(), credencial.getPasswordHash())) {
            throw new InvalidCredentialsException("La contraseña actual es incorrecta");
        }
        if (passwordEncoder.matches(request.newPassword(), credencial.getPasswordHash())) {
            throw new DomainValidationException("La nueva contraseña debe ser diferente a la actual");
        }

        credencial.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        credencial.setIntentosFallidos(0);
        credencial.setBloqueadoHasta(null);
        credencialRepository.save(credencial);
    }

    @Transactional
    public void deleteOwnAccount(UUID userId) {
        Usuario usuario = usuarioRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
        deleteUserInternal(usuario);
    }

    @Transactional
    public void deleteUserByAdmin(UUID targetUserId, UUID actingAdminId) {
        if (actingAdminId != null && actingAdminId.equals(targetUserId)) {
            throw new DomainValidationException(
                    "No puedes eliminar tu propia cuenta desde la ruta admin; usa DELETE /api/users/me");
        }
        Usuario target = usuarioRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
        deleteUserInternal(target);
    }

    private void deleteUserInternal(Usuario usuario) {
        if (usuario.getRol() == RolUsuario.ADMIN && usuarioRepository.countByRol(RolUsuario.ADMIN) <= 1) {
            throw new ConflictException("No se puede eliminar al último usuario administrador");
        }
        UUID id = usuario.getId();
        spotRepository.detachCreator(id);
        usuarioRepository.deleteById(id);
        usuarioRepository.flush();
    }
}
