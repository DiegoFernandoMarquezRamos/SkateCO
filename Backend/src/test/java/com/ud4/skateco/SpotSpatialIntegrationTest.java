package com.ud4.skateco;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ud4.skateco.dto.spot.CreateSpotRequest;
import com.ud4.skateco.dto.spot.CreateTipoObstaculoRequest;
import com.ud4.skateco.dto.spot.UpdateSpotEstadoRequest;
import com.ud4.skateco.dto.spot.UpdateSpotRequest;
import com.ud4.skateco.dto.spot.ValidateSpotRequest;
import com.ud4.skateco.entity.CredencialUsuario;
import com.ud4.skateco.entity.EstadoSpot;
import com.ud4.skateco.entity.EstadoSuelo;
import com.ud4.skateco.entity.RolUsuario;
import com.ud4.skateco.entity.Usuario;
import com.ud4.skateco.repository.UsuarioRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;

class SpotSpatialIntegrationTest extends AbstractPostgisIntegrationTest {

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Usuario createTestUser(String suffix) {
        Usuario user = new Usuario();
        user.setUsername("skater_" + suffix);
        user.setEmail("skater_" + suffix + "@skateco.es");
        user.setRol(RolUsuario.USER);
        CredencialUsuario cred = new CredencialUsuario();
        cred.setPasswordHash(passwordEncoder.encode("Pass1234!"));
        user.setCredencial(cred);
        return usuarioRepository.save(user);
    }

    @Test
    void cp04_boundingBoxAndObstacleFilterWithPostgisGist() throws Exception {
        // Madrid center bbox includes Plaza de Colón (-3.6900, 40.4250) and Madrid Río (-3.7042, 40.3955)
        mockMvc.perform(get("/api/spots")
                        .param("minLon", "-3.75")
                        .param("minLat", "40.38")
                        .param("maxLon", "-3.65")
                        .param("maxLat", "40.45"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nombre", hasItem("Plaza de Colón")))
                .andExpect(jsonPath("$[*].nombre", hasItem("Skatepark Madrid Río")));

        // Filter by LEDGE returns Plaza de Colón and excludes Skatepark Madrid Río (BOWL)
        mockMvc.perform(get("/api/spots")
                        .param("minLon", "-3.75")
                        .param("minLat", "40.38")
                        .param("maxLon", "-3.65")
                        .param("maxLat", "40.45")
                        .param("obstaculos", "LEDGE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nombre", hasItem("Plaza de Colón")))
                .andExpect(jsonPath("$[*].nombre", not(hasItem("Skatepark Madrid Río"))));

        // Barcelona bbox returns no Madrid spots
        mockMvc.perform(get("/api/spots")
                        .param("minLon", "2.10")
                        .param("minLat", "41.35")
                        .param("maxLon", "2.22")
                        .param("maxLat", "41.45"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void cp04_worldWideBoundingBoxReturnsPublishedSpotsAndRejectsInvertedBounds() throws Exception {
        // World bbox (-180, -85, 180, 85) avoids PostGIS geography spherical degeneration
        mockMvc.perform(get("/api/spots")
                        .param("minLon", "-180")
                        .param("minLat", "-85")
                        .param("maxLon", "180")
                        .param("maxLat", "85"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nombre", hasItem("Plaza de Colón")))
                .andExpect(jsonPath("$[*].nombre", hasItem("Skatepark Madrid Río")));

        // World bbox combined with obstacle filter still filters accurately
        mockMvc.perform(get("/api/spots")
                        .param("minLon", "-180")
                        .param("minLat", "-85")
                        .param("maxLon", "180")
                        .param("maxLat", "85")
                        .param("obstaculos", "LEDGE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nombre", hasItem("Plaza de Colón")))
                .andExpect(jsonPath("$[*].nombre", not(hasItem("Skatepark Madrid Río"))));

        // Inverted bbox (min > max) still returns 400 Bad Request
        mockMvc.perform(get("/api/spots")
                        .param("minLon", "10")
                        .param("minLat", "40")
                        .param("maxLon", "-10")
                        .param("maxLat", "41"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cp04_createSpotAndValidateProximityWithStDWithinAndUniqueVote() throws Exception {
        Usuario user = createTestUser(UUID.randomUUID().toString().substring(0, 8));

        CreateSpotRequest createRequest = new CreateSpotRequest(
                "Spot Retiro",
                "Bordillos de granito en el parque",
                EstadoSuelo.LISO,
                -3.6844,
                40.4153,
                List.of(new CreateSpotRequest.ObstaculoInput("LEDGE", "Bordillo bajo"))
        );

        String createdJson = mockMvc.perform(post("/api/spots")
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Spot Retiro"))
                .andExpect(jsonPath("$.longitud").value(-3.6844))
                .andExpect(jsonPath("$.latitud").value(40.4153))
                .andReturn()
                .getResponse()
                .getContentAsString();

        UUID spotId = UUID.fromString(objectMapper.readTree(createdJson).get("id").asText());

        // ~500m away -> rejected by ST_DWithin < 100m
        ValidateSpotRequest farRequest = new ValidateSpotRequest(-3.6905, 40.4153, true);
        mockMvc.perform(post("/api/spots/{id}/validaciones", spotId)
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(farRequest)))
                .andExpect(status().isBadRequest());

        // ~40m away -> accepted
        ValidateSpotRequest nearRequest = new ValidateSpotRequest(-3.6848, 40.4153, true);
        mockMvc.perform(post("/api/spots/{id}/validaciones", spotId)
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(nearRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.votoPositivo").value(true));

        // Duplicate vote by same user -> 409 Conflict
        mockMvc.perform(post("/api/spots/{id}/validaciones", spotId)
                        .with(jwt().jwt(j -> j.subject(user.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(nearRequest)))
                .andExpect(status().isConflict());

        // Admin archives the spot -> excluded from public bbox query
        mockMvc.perform(patch("/api/admin/spots/{id}/estado", spotId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateSpotEstadoRequest(EstadoSpot.ARCHIVADO))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ARCHIVADO"));

        mockMvc.perform(get("/api/spots")
                        .param("minLon", "-3.75")
                        .param("minLat", "40.38")
                        .param("maxLon", "-3.65")
                        .param("maxLat", "40.45"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nombre", not(hasItem("Spot Retiro"))));

        // Admin adds new obstacle type
        mockMvc.perform(post("/api/admin/obstaculos")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTipoObstaculoRequest("POLE_JAM", "Pole Jam"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value("POLE_JAM"));
    }

    @Test
    void patchAndDeleteSpotEnforceCreatorOrAdminOwnership() throws Exception {
        Usuario creator = createTestUser("own_" + UUID.randomUUID().toString().substring(0, 6));
        Usuario stranger = createTestUser("str_" + UUID.randomUUID().toString().substring(0, 6));

        String createdJson = mockMvc.perform(post("/api/spots")
                        .with(jwt().jwt(j -> j.subject(creator.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateSpotRequest(
                                "Spot Editable",
                                "Original",
                                EstadoSuelo.RUGOSO,
                                -3.69,
                                40.42,
                                List.of(new CreateSpotRequest.ObstaculoInput("STAIRS", "6 escalones"))
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.creadorId").value(creator.getId().toString()))
                .andExpect(jsonPath("$.creadorUsername").value(creator.getUsername()))
                .andReturn()
                .getResponse()
                .getContentAsString();
        UUID spotId = UUID.fromString(objectMapper.readTree(createdJson).get("id").asText());

        // Another USER cannot PATCH -> 403
        mockMvc.perform(patch("/api/spots/{id}", spotId)
                        .with(jwt().jwt(j -> j.subject(stranger.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateSpotRequest("Hijack", null, null, null, null, null))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        // Sending only longitud without latitud -> 400
        mockMvc.perform(patch("/api/spots/{id}", spotId)
                        .with(jwt().jwt(j -> j.subject(creator.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateSpotRequest(null, null, null, -3.70, null, null))))
                .andExpect(status().isBadRequest());

        // Creator can PATCH -> 200
        mockMvc.perform(patch("/api/spots/{id}", spotId)
                        .with(jwt().jwt(j -> j.subject(creator.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateSpotRequest(
                                "Spot Editado",
                                "Actualizado",
                                EstadoSuelo.LISO,
                                -3.695,
                                40.421,
                                List.of(new CreateSpotRequest.ObstaculoInput("HANDRAIL", "Barandilla redonda"))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Spot Editado"))
                .andExpect(jsonPath("$.estadoSuelo").value("LISO"))
                .andExpect(jsonPath("$.longitud").value(-3.695))
                .andExpect(jsonPath("$.latitud").value(40.421))
                .andExpect(jsonPath("$.obstaculos[0].codigo").value("HANDRAIL"));

        // ADMIN can also PATCH -> 200
        mockMvc.perform(patch("/api/spots/{id}", spotId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateSpotRequest("Spot Moderado", null, null, null, null, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Spot Moderado"));

        // Another USER cannot DELETE -> 403
        mockMvc.perform(delete("/api/spots/{id}", spotId)
                        .with(jwt().jwt(j -> j.subject(stranger.getId().toString()).claim("role", "USER"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());

        // ADMIN can DELETE -> 204
        mockMvc.perform(delete("/api/spots/{id}", spotId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/spots/{id}", spotId))
                .andExpect(status().isNotFound());
    }
}
