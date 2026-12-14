package com.ud4.skateco.service;

import com.ud4.skateco.dto.spot.CreateTipoObstaculoRequest;
import com.ud4.skateco.dto.spot.TipoObstaculoResponse;
import com.ud4.skateco.entity.TipoObstaculo;
import com.ud4.skateco.exception.ConflictException;
import com.ud4.skateco.repository.TipoObstaculoRepository;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ObstaculoService {

    private final TipoObstaculoRepository tipoObstaculoRepository;

    public ObstaculoService(TipoObstaculoRepository tipoObstaculoRepository) {
        this.tipoObstaculoRepository = tipoObstaculoRepository;
    }

    @Transactional(readOnly = true)
    public List<TipoObstaculoResponse> listAll() {
        return tipoObstaculoRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(TipoObstaculoResponse::from)
                .toList();
    }

    @Transactional
    public TipoObstaculoResponse create(CreateTipoObstaculoRequest request) {
        String normalizedCode = request.codigo().trim().toUpperCase();
        if (tipoObstaculoRepository.existsByCodigoIgnoreCase(normalizedCode)) {
            throw new ConflictException("Ya existe un tipo de obstáculo con el código " + normalizedCode);
        }
        TipoObstaculo tipo = new TipoObstaculo();
        tipo.setCodigo(normalizedCode);
        tipo.setNombreEs(request.nombreEs().trim());
        return TipoObstaculoResponse.from(tipoObstaculoRepository.save(tipo));
    }
}
