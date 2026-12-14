package com.ud4.skateco.repository;

import com.ud4.skateco.entity.FotoSpot;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FotoSpotRepository extends JpaRepository<FotoSpot, UUID> {

    List<FotoSpot> findBySpotId(UUID spotId);

    boolean existsByObjectKey(String objectKey);
}
