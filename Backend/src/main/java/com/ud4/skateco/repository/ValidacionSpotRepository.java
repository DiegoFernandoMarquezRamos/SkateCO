package com.ud4.skateco.repository;

import com.ud4.skateco.entity.ValidacionSpot;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ValidacionSpotRepository extends JpaRepository<ValidacionSpot, UUID> {

    boolean existsBySpotIdAndUsuarioId(UUID spotId, UUID usuarioId);

    long countBySpotIdAndVotoPositivoTrue(UUID spotId);

    long countByUsuarioId(UUID usuarioId);
}
