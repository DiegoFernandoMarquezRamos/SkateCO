package com.ud4.skateco.repository;

import com.ud4.skateco.entity.ObstaculoSpot;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ObstaculoSpotRepository extends JpaRepository<ObstaculoSpot, UUID> {

    List<ObstaculoSpot> findBySpotId(UUID spotId);
}
