package com.ud4.skateco.service;

import com.ud4.skateco.dto.spot.CreateSpotRequest;
import com.ud4.skateco.dto.spot.SpotResponse;
import com.ud4.skateco.dto.spot.ValidateSpotRequest;
import com.ud4.skateco.dto.spot.ValidacionResponse;
import com.ud4.skateco.entity.EstadoSpot;
import com.ud4.skateco.entity.ObstaculoSpot;
import com.ud4.skateco.entity.Spot;
import com.ud4.skateco.entity.TipoObstaculo;
import com.ud4.skateco.entity.Usuario;
import com.ud4.skateco.entity.ValidacionSpot;
import com.ud4.skateco.exception.ConflictException;
import com.ud4.skateco.exception.DomainValidationException;
import com.ud4.skateco.exception.ResourceNotFoundException;
import com.ud4.skateco.repository.SpotRepository;
import com.ud4.skateco.repository.TipoObstaculoRepository;
import com.ud4.skateco.repository.UsuarioRepository;
import com.ud4.skateco.repository.ValidacionSpotRepository;
import com.ud4.skateco.spatial.GeometryHelper;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SpotService {

    private static final double VALIDATION_RADIUS_METERS = 100.0;
    private static final double MAX_GEOGRAPHY_BBOX_LON_SPAN = 120.0;
    private static final double MAX_GEOGRAPHY_BBOX_LAT_SPAN = 80.0;

    private final SpotRepository spotRepository;
    private final UsuarioRepository usuarioRepository;
    private final TipoObstaculoRepository tipoObstaculoRepository;
    private final ValidacionSpotRepository validacionSpotRepository;

    public SpotService(
            SpotRepository spotRepository,
            UsuarioRepository usuarioRepository,
            TipoObstaculoRepository tipoObstaculoRepository,
            ValidacionSpotRepository validacionSpotRepository
    ) {
        this.spotRepository = spotRepository;
        this.usuarioRepository = usuarioRepository;
        this.tipoObstaculoRepository = tipoObstaculoRepository;
        this.validacionSpotRepository = validacionSpotRepository;
    }

    @Transactional(readOnly = true)
    public List<SpotResponse> findPublished(
            Double minLon,
            Double minLat,
            Double maxLon,
            Double maxLat,
            List<String> obstacleCodes
    ) {
        List<String> normalizedCodes = obstacleCodes == null
                ? List.of()
                : obstacleCodes.stream()
                        .filter(c -> c != null && !c.isBlank())
                        .map(c -> c.trim().toUpperCase())
                        .toList();

        boolean hasBbox = minLon != null && minLat != null && maxLon != null && maxLat != null;
        if (hasBbox && (minLon > maxLon || minLat > maxLat)) {
            throw new DomainValidationException("Bounding box inválido: min debe ser menor o igual que max");
        }

        boolean isWideBbox = hasBbox
                && ((maxLon - minLon) >= MAX_GEOGRAPHY_BBOX_LON_SPAN
                        || (maxLat - minLat) >= MAX_GEOGRAPHY_BBOX_LAT_SPAN);

        List<Spot> spots;
        if (hasBbox && !isWideBbox) {
            spots = normalizedCodes.isEmpty()
                    ? spotRepository.findPublishedInBoundingBox(minLon, minLat, maxLon, maxLat)
                    : spotRepository.findPublishedInBoundingBoxByObstacleCodes(
                            minLon, minLat, maxLon, maxLat, normalizedCodes);
        } else {
            spots = spotRepository.findByEstado(EstadoSpot.PUBLICADO);
            if (isWideBbox) {
                spots = spots.stream()
                        .filter(s -> {
                            double lon = s.getGeometria().getX();
                            double lat = s.getGeometria().getY();
                            return lon >= minLon && lon <= maxLon && lat >= minLat && lat <= maxLat;
                        })
                        .toList();
            }
            if (!normalizedCodes.isEmpty()) {
                spots = spots.stream()
                        .filter(s -> s.getObstaculos().stream()
                                .anyMatch(o -> normalizedCodes.contains(o.getTipo().getCodigo().toUpperCase())))
                        .toList();
            }
        }
        return spots.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public SpotResponse getById(UUID spotId) {
        Spot spot = spotRepository.findById(spotId)
                .orElseThrow(() -> new ResourceNotFoundException("Spot no encontrado"));
        return toResponse(spot);
    }

    @Transactional
    public SpotResponse create(UUID userId, CreateSpotRequest request) {
        Usuario creador = usuarioRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        Spot spot = new Spot();
        spot.setCreador(creador);
        spot.setNombre(request.nombre().trim());
        spot.setDescripcion(request.descripcion());
        spot.setEstadoSuelo(request.estadoSuelo());
        spot.setGeometria(GeometryHelper.createPoint(request.longitud(), request.latitud()));
        spot.setEstado(EstadoSpot.PUBLICADO);

        if (request.obstaculos() != null) {
            for (CreateSpotRequest.ObstaculoInput item : request.obstaculos()) {
                TipoObstaculo tipo = tipoObstaculoRepository.findByCodigoIgnoreCase(item.tipoCodigo().trim())
                        .orElseThrow(() -> new DomainValidationException(
                                "Tipo de obstáculo desconocido: " + item.tipoCodigo()));
                ObstaculoSpot obstaculo = new ObstaculoSpot();
                obstaculo.setSpot(spot);
                obstaculo.setTipo(tipo);
                obstaculo.setDetalles(item.detalles());
                spot.getObstaculos().add(obstaculo);
            }
        }

        Spot saved = spotRepository.save(spot);
        return toResponse(saved);
    }

    @Transactional
    public ValidacionResponse validateSpot(UUID spotId, UUID userId, ValidateSpotRequest request) {
        Spot spot = spotRepository.findById(spotId)
                .orElseThrow(() -> new ResourceNotFoundException("Spot no encontrado"));
        Usuario usuario = usuarioRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        if (validacionSpotRepository.existsBySpotIdAndUsuarioId(spotId, userId)) {
            throw new ConflictException("El usuario ya ha validado este spot");
        }

        boolean withinDistance = spotRepository.isWithinDistance(
                spotId, request.longitud(), request.latitud(), VALIDATION_RADIUS_METERS);
        if (!withinDistance) {
            throw new DomainValidationException(
                    "Debes estar a menos de 100 metros del spot para validarlo");
        }

        ValidacionSpot validacion = new ValidacionSpot();
        validacion.setSpot(spot);
        validacion.setUsuario(usuario);
        validacion.setVotoPositivo(request.votoPositivo());
        ValidacionSpot saved = validacionSpotRepository.save(validacion);

        return new ValidacionResponse(
                saved.getId(),
                spot.getId(),
                usuario.getId(),
                saved.isVotoPositivo(),
                saved.getFechaVoto()
        );
    }

    @Transactional
    public SpotResponse updateEstado(UUID spotId, EstadoSpot nuevoEstado) {
        Spot spot = spotRepository.findById(spotId)
                .orElseThrow(() -> new ResourceNotFoundException("Spot no encontrado"));
        spot.setEstado(nuevoEstado);
        return toResponse(spotRepository.save(spot));
    }

    private SpotResponse toResponse(Spot spot) {
        List<SpotResponse.ObstaculoResponse> obstaculos = spot.getObstaculos().stream()
                .map(o -> new SpotResponse.ObstaculoResponse(
                        o.getId(),
                        o.getTipo().getCodigo(),
                        o.getTipo().getNombreEs(),
                        o.getDetalles()
                ))
                .toList();

        List<SpotResponse.FotoResponse> fotos = spot.getFotos().stream()
                .map(f -> new SpotResponse.FotoResponse(
                        f.getId(),
                        f.getObjectKey(),
                        f.getFormato(),
                        f.getPesoBytes()
                ))
                .toList();

        long votosPositivos = validacionSpotRepository.countBySpotIdAndVotoPositivoTrue(spot.getId());

        return new SpotResponse(
                spot.getId(),
                spot.getNombre(),
                spot.getDescripcion(),
                spot.getEstadoSuelo(),
                spot.getEstado(),
                spot.getGeometria().getX(),
                spot.getGeometria().getY(),
                spot.getFechaCreacion(),
                obstaculos,
                fotos,
                votosPositivos
        );
    }
}
