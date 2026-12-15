package com.ud4.skateco.repository;

import com.ud4.skateco.entity.EstadoSpot;
import com.ud4.skateco.entity.Spot;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpotRepository extends JpaRepository<Spot, UUID> {

    List<Spot> findByEstado(EstadoSpot estado);

    long countByCreadorId(UUID creadorId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Spot s SET s.creador = null WHERE s.creador.id = :usuarioId")
    int detachCreator(@Param("usuarioId") UUID usuarioId);

    @Query(
            value = """
                    SELECT DISTINCT s.*
                    FROM spots s
                    WHERE s.estado = 'PUBLICADO'
                      AND ST_Intersects(
                          s.geometria,
                          ST_MakeEnvelope(:minLon, :minLat, :maxLon, :maxLat, 4326)::geography
                      )
                    ORDER BY s.fecha_creacion DESC
                    """,
            nativeQuery = true
    )
    List<Spot> findPublishedInBoundingBox(
            @Param("minLon") double minLon,
            @Param("minLat") double minLat,
            @Param("maxLon") double maxLon,
            @Param("maxLat") double maxLat
    );

    @Query(
            value = """
                    SELECT DISTINCT s.*
                    FROM spots s
                    JOIN obstaculos_spot os ON os.spot_id = s.id
                    JOIN tipos_obstaculo t ON t.id = os.tipo_id
                    WHERE s.estado = 'PUBLICADO'
                      AND ST_Intersects(
                          s.geometria,
                          ST_MakeEnvelope(:minLon, :minLat, :maxLon, :maxLat, 4326)::geography
                      )
                      AND UPPER(t.codigo) IN (:codigos)
                    ORDER BY s.fecha_creacion DESC
                    """,
            nativeQuery = true
    )
    List<Spot> findPublishedInBoundingBoxByObstacleCodes(
            @Param("minLon") double minLon,
            @Param("minLat") double minLat,
            @Param("maxLon") double maxLon,
            @Param("maxLat") double maxLat,
            @Param("codigos") List<String> codigos
    );

    @Query(
            value = """
                    SELECT CASE WHEN COUNT(*) > 0 THEN TRUE ELSE FALSE END
                    FROM spots s
                    WHERE s.id = :spotId
                      AND ST_DWithin(
                          s.geometria,
                          ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography,
                          :radiusMeters
                      )
                    """,
            nativeQuery = true
    )
    boolean isWithinDistance(
            @Param("spotId") UUID spotId,
            @Param("lon") double lon,
            @Param("lat") double lat,
            @Param("radiusMeters") double radiusMeters
    );
}
