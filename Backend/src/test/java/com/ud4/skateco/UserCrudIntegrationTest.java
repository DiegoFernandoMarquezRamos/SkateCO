package com.ud4.skateco;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ud4.skateco.dto.auth.LoginRequest;
import com.ud4.skateco.dto.spot.CreateSpotRequest;
import com.ud4.skateco.dto.spot.ValidateSpotRequest;
import com.ud4.skateco.dto.user.ChangePasswordRequest;
import com.ud4.skateco.dto.user.UpdateProfileRequest;
import com.ud4.skateco.entity.CredencialUsuario;
import com.ud4.skateco.entity.EstadoSuelo;
import com.ud4.skateco.entity.RolUsuario;
import com.ud4.skateco.entity.Spot;
import com.ud4.skateco.entity.Usuario;
import com.ud4.skateco.repository.CredencialUsuarioRepository;
import com.ud4.skateco.repository.SpotRepository;
import com.ud4.skateco.repository.UsuarioRepository;
import com.ud4.skateco.repository.ValidacionSpotRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.transaction.support.TransactionTemplate;

class UserCrudIntegrationTest extends AbstractPostgisIntegrationTest {

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CredencialUsuarioRepository credencialRepository;

    @Autowired
    private SpotRepository spotRepository;

    @Autowired
    private ValidacionSpotRepository validacionSpotRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private Usuario saveUser(String prefix, RolUsuario rol, String rawPassword) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Usuario u = new Usuario();
        u.setUsername(prefix + "_" + suffix);
        u.setEmail(prefix + "_" + suffix + "@skateco.es");
        u.setRol(rol);
        CredencialUsuario cred = new CredencialUsuario();
        cred.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setCredencial(cred);
        return usuarioRepository.save(u);
    }

    @Test
    void getAndPatchProfileAndChangePassword() throws Exception {
        Usuario user = saveUser("prof", RolUsuario.USER, "OldPass123!");
        Usuario other = saveUser("other", RolUsuario.USER, "OtherPass1!");

        // Create 1 spot + 1 validation for profile counts
        String spotJson = mockMvc.perform(post("/api/spots")
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateSpotRequest(
                                "Spot Perfil", "Desc", EstadoSuelo.LISO, -3.70, 40.41, List.of()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.creadorId").value(user.getId().toString()))
                .andExpect(jsonPath("$.creadorUsername").value(user.getUsername()))
                .andReturn()
                .getResponse()
                .getContentAsString();
        UUID spotId = UUID.fromString(objectMapper.readTree(spotJson).get("id").asText());

        mockMvc.perform(post("/api/spots/{id}/validaciones", spotId)
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ValidateSpotRequest(-3.70, 40.41, true))))
                .andExpect(status().isCreated());

        // GET /api/users/me
        mockMvc.perform(get("/api/users/me")
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.username").value(user.getUsername()))
                .andExpect(jsonPath("$.spotsCreados").value(1))
                .andExpect(jsonPath("$.validacionesRealizadas").value(1));

        // PATCH /api/users/me duplicate email -> 409
        mockMvc.perform(patch("/api/users/me")
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateProfileRequest(null, other.getEmail()))))
                .andExpect(status().isConflict());

        // PATCH /api/users/me updates username & email and returns renewed JWT
        String newUsername = "upd_" + UUID.randomUUID().toString().substring(0, 8);
        String newEmail = newUsername + "@skateco.es";
        String patchJson = mockMvc.perform(patch("/api/users/me")
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateProfileRequest(newUsername, newEmail))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.username").value(newUsername))
                .andExpect(jsonPath("$.user.email").value(newEmail))
                .andExpect(jsonPath("$.user.rol").value("USER"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Jwt renewedJwt = jwtDecoder.decode(objectMapper.readTree(patchJson).get("token").asText());
        assertThat(renewedJwt.getClaimAsString("username")).isEqualTo(newUsername);
        assertThat(renewedJwt.getClaimAsString("email")).isEqualTo(newEmail);

        // Simulate failed attempts before password change
        CredencialUsuario cred = credencialRepository.findById(user.getId()).orElseThrow();
        cred.setIntentosFallidos(3);
        cred.setBloqueadoHasta(OffsetDateTime.now().plusMinutes(5));
        credencialRepository.save(cred);

        // PUT /api/users/me/password wrong current -> 401
        mockMvc.perform(put("/api/users/me/password")
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChangePasswordRequest("WrongPass!", "NewPass123!"))))
                .andExpect(status().isUnauthorized());

        // PUT /api/users/me/password same password -> 400
        mockMvc.perform(put("/api/users/me/password")
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChangePasswordRequest("OldPass123!", "OldPass123!"))))
                .andExpect(status().isBadRequest());

        // PUT /api/users/me/password valid -> 204, resets lockout & allows login with new password
        mockMvc.perform(put("/api/users/me/password")
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChangePasswordRequest("OldPass123!", "NewPass123!"))))
                .andExpect(status().isNoContent());

        CredencialUsuario updatedCred = credencialRepository.findById(user.getId()).orElseThrow();
        assertThat(updatedCred.getIntentosFallidos()).isZero();
        assertThat(updatedCred.getBloqueadoHasta()).isNull();

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(newEmail, "NewPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void deleteSelfAndAdminDeleteUserPreserveSpotsAndProtectLastAdmin() throws Exception {
        // Ensure clean admin count scenario: create a user and test self-delete preserving spots
        Usuario user = saveUser("delme", RolUsuario.USER, "Pass1234!");
        String spotJson = mockMvc.perform(post("/api/spots")
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateSpotRequest(
                                "Spot Comunitario Preservado", "Debe sobrevivir", EstadoSuelo.RUGOSO,
                                -3.71, 40.42, List.of()))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        UUID preservedSpotId = UUID.fromString(objectMapper.readTree(spotJson).get("id").asText());

        mockMvc.perform(post("/api/spots/{id}/validaciones", preservedSpotId)
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ValidateSpotRequest(-3.71, 40.42, true))))
                .andExpect(status().isCreated());

        // DELETE /api/users/me -> 204
        mockMvc.perform(delete("/api/users/me")
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isNoContent());

        assertThat(usuarioRepository.existsById(user.getId())).isFalse();
        assertThat(credencialRepository.existsById(user.getId())).isFalse();
        assertThat(validacionSpotRepository.countByUsuarioId(user.getId())).isZero();

        Spot preservedSpot = spotRepository.findById(preservedSpotId).orElseThrow();
        assertThat(preservedSpot.getCreador()).isNull();

        // Remove any pre-existing admins so we can deterministically test last-admin guard
        transactionTemplate.executeWithoutResult(status -> {
            List<Usuario> existingAdmins = usuarioRepository.findAll().stream()
                    .filter(u -> u.getRol() == RolUsuario.ADMIN)
                    .toList();
            for (Usuario a : existingAdmins) {
                spotRepository.detachCreator(a.getId());
                usuarioRepository.deleteById(a.getId());
            }
            usuarioRepository.flush();
        });

        Usuario soloAdmin = saveUser("soloadm", RolUsuario.ADMIN, "Admin1234!");

        // Last admin cannot delete self via DELETE /api/users/me -> 409
        mockMvc.perform(delete("/api/users/me")
                        .with(jwt().jwt(j -> j.subject(soloAdmin.getId().toString()).claim("role", "ADMIN"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isConflict());

        // Admin cannot delete self via DELETE /api/admin/users/{id} -> 400
        mockMvc.perform(delete("/api/admin/users/{id}", soloAdmin.getId())
                        .with(jwt().jwt(j -> j.subject(soloAdmin.getId().toString()).claim("role", "ADMIN"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isBadRequest());

        // Admin deleting last admin (different subject) -> 409
        mockMvc.perform(delete("/api/admin/users/{id}", soloAdmin.getId())
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()).claim("role", "ADMIN"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isConflict());

        // Admin deleting nonexistent user -> 404
        mockMvc.perform(delete("/api/admin/users/{id}", UUID.randomUUID())
                        .with(jwt().jwt(j -> j.subject(soloAdmin.getId().toString()).claim("role", "ADMIN"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());

        // Admin deleting a regular user -> 204 and preserves their spot with creador = null
        Usuario targetUser = saveUser("target", RolUsuario.USER, "Target123!");
        String targetSpotJson = mockMvc.perform(post("/api/spots")
                        .with(jwt().jwt(j -> j.subject(targetUser.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateSpotRequest(
                                "Spot De Target", "Desc", EstadoSuelo.LISO, -3.72, 40.43, List.of()))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        UUID targetSpotId = UUID.fromString(objectMapper.readTree(targetSpotJson).get("id").asText());

        mockMvc.perform(delete("/api/admin/users/{id}", targetUser.getId())
                        .with(jwt().jwt(j -> j.subject(soloAdmin.getId().toString()).claim("role", "ADMIN"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());

        assertThat(usuarioRepository.existsById(targetUser.getId())).isFalse();
        assertThat(spotRepository.findById(targetSpotId).orElseThrow().getCreador()).isNull();
    }
}
