package com.ud4.skateco.repository;

import com.ud4.skateco.entity.TipoObstaculo;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TipoObstaculoRepository extends JpaRepository<TipoObstaculo, Short> {

    Optional<TipoObstaculo> findByCodigoIgnoreCase(String codigo);

    boolean existsByCodigoIgnoreCase(String codigo);
}
