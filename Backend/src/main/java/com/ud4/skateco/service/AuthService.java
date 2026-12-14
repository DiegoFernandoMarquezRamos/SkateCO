package com.ud4.skateco.service;

import com.ud4.skateco.config.JwtProperties;
import com.ud4.skateco.dto.auth.AuthResponse;
import com.ud4.skateco.dto.auth.LoginRequest;
import com.ud4.skateco.dto.auth.RegisterRequest;
import com.ud4.skateco.entity.CredencialUsuario;
import com.ud4.skateco.entity.RolUsuario;
import com.ud4.skateco.entity.Usuario;
import com.ud4.skateco.exception.AccountLockedException;
import com.ud4.skateco.exception.ConflictException;
import com.ud4.skateco.exception.InvalidCredentialsException;
import com.ud4.skateco.repository.CredencialUsuarioRepository;
import com.ud4.skateco.repository.UsuarioRepository;
import com.ud4.skateco.security.JwtTokenService;
import java.time.OffsetDateTime;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    public static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCK_DURATION_MINUTES = 15;

    private final UsuarioRepository usuarioRepository;
    private final CredencialUsuarioRepository credencialRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final JwtProperties jwtProperties;

    public AuthService(
            UsuarioRepository usuarioRepository,
            CredencialUsuarioRepository credencialRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            JwtProperties jwtProperties
    ) {
        this.usuarioRepository = usuarioRepository;
        this.credencialRepository = credencialRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        String normalizedUsername = request.username().trim();

        if (usuarioRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("El email ya está registrado");
        }
        if (usuarioRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            throw new ConflictException("El nombre de usuario ya está en uso");
        }

        Usuario usuario = new Usuario();
        usuario.setUsername(normalizedUsername);
        usuario.setEmail(normalizedEmail);
        usuario.setRol(RolUsuario.USER);

        CredencialUsuario credencial = new CredencialUsuario();
        credencial.setPasswordHash(passwordEncoder.encode(request.password()));
        usuario.setCredencial(credencial);

        Usuario saved = usuarioRepository.save(usuario);
        String token = jwtTokenService.generateToken(saved);
        return new AuthResponse(
                token,
                "Bearer",
                jwtProperties.expirationMs(),
                AuthResponse.UserSummary.from(saved)
        );
    }

    @Transactional(noRollbackFor = {InvalidCredentialsException.class, AccountLockedException.class})
    public AuthResponse login(LoginRequest request) {
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new InvalidCredentialsException("Credenciales inválidas"));

        CredencialUsuario credencial = credencialRepository.findById(usuario.getId())
                .orElseThrow(() -> new InvalidCredentialsException("Credenciales inválidas"));

        OffsetDateTime now = OffsetDateTime.now();
        if (credencial.getBloqueadoHasta() != null && credencial.getBloqueadoHasta().isAfter(now)) {
            throw new AccountLockedException("Cuenta bloqueada temporalmente por demasiados intentos fallidos");
        }

        if (!passwordEncoder.matches(request.password(), credencial.getPasswordHash())) {
            int attempts = credencial.getIntentosFallidos() + 1;
            credencial.setIntentosFallidos(attempts);
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                credencial.setBloqueadoHasta(now.plusMinutes(LOCK_DURATION_MINUTES));
            }
            credencialRepository.save(credencial);
            throw new InvalidCredentialsException("Credenciales inválidas");
        }

        credencial.setIntentosFallidos(0);
        credencial.setBloqueadoHasta(null);
        credencialRepository.save(credencial);

        String token = jwtTokenService.generateToken(usuario);
        return new AuthResponse(
                token,
                "Bearer",
                jwtProperties.expirationMs(),
                AuthResponse.UserSummary.from(usuario)
        );
    }
}
