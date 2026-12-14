package com.ud4.skateco;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ud4.skateco.dto.auth.LoginRequest;
import com.ud4.skateco.dto.auth.RegisterRequest;
import com.ud4.skateco.entity.CredencialUsuario;
import com.ud4.skateco.entity.RolUsuario;
import com.ud4.skateco.entity.Usuario;
import com.ud4.skateco.repository.CredencialUsuarioRepository;
import com.ud4.skateco.repository.UsuarioRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class AuthIntegrationTest extends AbstractPostgisIntegrationTest {

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CredencialUsuarioRepository credencialRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Test
    void cp01_registerAndLoginUserAndAdminWithJwtClaimsAndNoSensitiveFields() throws Exception {
        RegisterRequest register = new RegisterRequest("skater_cp01", "cp01_user@skateco.es", "Secret1234!");

        String registerBody = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.rol").value("USER"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.user.intentosFallidos").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(registerBody).doesNotContain("passwordHash", "intentosFallidos", "bloqueadoHasta");

        String userToken = objectMapper.readTree(registerBody).get("token").asText();
        Jwt decodedUserJwt = jwtDecoder.decode(userToken);
        assertThat(decodedUserJwt.getClaimAsString("role")).isEqualTo("USER");

        Usuario admin = new Usuario();
        admin.setUsername("admin_cp01");
        admin.setEmail("cp01_admin@skateco.es");
        admin.setRol(RolUsuario.ADMIN);
        CredencialUsuario adminCred = new CredencialUsuario();
        adminCred.setPasswordHash(passwordEncoder.encode("Admin1234!"));
        admin.setCredencial(adminCred);
        usuarioRepository.save(admin);

        LoginRequest adminLogin = new LoginRequest("cp01_admin@skateco.es", "Admin1234!");
        String adminBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminLogin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.rol").value("ADMIN"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String adminToken = objectMapper.readTree(adminBody).get("token").asText();
        Jwt decodedAdminJwt = jwtDecoder.decode(adminToken);
        assertThat(decodedAdminJwt.getClaimAsString("role")).isEqualTo("ADMIN");
    }

    @Test
    void cp02_lockAccountAfterFiveFailedAttemptsEvenWithCorrectPasswordOnSixth() throws Exception {
        RegisterRequest register = new RegisterRequest("skater_cp02", "cp02_lock@skateco.es", "CorrectPass1!");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated());

        LoginRequest wrongLogin = new LoginRequest("cp02_lock@skateco.es", "WrongPass!");
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(wrongLogin)))
                    .andExpect(status().isUnauthorized());
        }

        Usuario usuario = usuarioRepository.findByEmailIgnoreCase("cp02_lock@skateco.es").orElseThrow();
        CredencialUsuario credencial = credencialRepository.findById(usuario.getId()).orElseThrow();
        assertThat(credencial.getIntentosFallidos()).isEqualTo(5);
        assertThat(credencial.getBloqueadoHasta()).isNotNull();

        LoginRequest correctLogin = new LoginRequest("cp02_lock@skateco.es", "CorrectPass1!");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(correctLogin)))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.error").value("ACCOUNT_LOCKED"));
    }

    @Test
    void cp03_adminEndpointsRequireAdminRoleWithMockMvcJwt() throws Exception {
        UUID anySpotId = UUID.randomUUID();
        String payload = "{\"estado\":\"ARCHIVADO\"}";

        mockMvc.perform(patch("/api/admin/spots/{id}/estado", anySpotId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/admin/spots/{id}/estado", anySpotId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());
    }
}
