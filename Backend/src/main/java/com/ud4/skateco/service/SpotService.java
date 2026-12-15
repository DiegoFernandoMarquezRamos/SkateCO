package com.ud4.skateco.service;

import com.ud4.skateco.dto.spot.CreateSpotRequest;
import com.ud4.skateco.dto.spot.SpotResponse;
import com.ud4.skateco.dto.spot.UpdateSpotRequest;
import com.ud4.skateco.dto.spot.ValidateSpotRequest;
import com.ud4.skateco.dto.spot.ValidacionResponse;
import com.ud4.skateco.entity.EstadoSpot;
import com.ud4.skateco.entity.FotoSpot;
import com.ud4.skateco.entity.ObstaculoSpot;
import com.ud4.skateco.entity.Spot;
import com.ud4.skateco.entity.TipoObstaculo;
import com.ud4.skateco.entity.Usuario;
import com.ud4.skateco.entity.ValidacionSpot;
import com.ud4.skateco.exception.ConflictException;
import com.ud4.skateco.exception.DomainValidationException;
import com.ud4.skateco.exception.ForbiddenException;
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
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class SpotService {

    private static final double VALIDATION_RADIUS_METERS = 100.0;
    private static final double MAX_GEOGRAPHY_BBOX_LON_SPAN = 120.0;
    private static final double MAX_GEOGRAPHY_BBOX_LAT_SPAN = 80.0;

    private final SpotRepository spotRepository;
    private final UsuarioRepository usuarioRepository;
    private final TipoObstaculoRepository tipoObstaculoRepository;
    private final ValidacionSpotRepository validacionSpotRepository;
    private final S3PresignedUrlService presignedUrlService;

    public SpotService(
            SpotRepository spotRepository,
            UsuarioRepository usuarioRepository,
            TipoObstaculoRepository tipoObstaculoRepository,
            ValidacionSpotRepository validacionSpotRepository,
            S3PresignedUrlService presignedUrlService
    ) {
        this.spotRepository = spotRepository;
        this.usuarioRepository = usuarioRepository;
        this.tipoObstaculoRepository = tipoObstaculoRepository;
        this.validacionSpotRepository = validacionSpotRepository;
        this.presignedUrlService = presignedUrlService;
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

        addObstacles(spot, request.obstaculos());

        Spot saved = spotRepository.save(spot);
        return toResponse(saved);
    }

    @Transactional
    public SpotResponse update(UUID spotId, UUID actingUserId, boolean isAdmin, UpdateSpotRequest request) {
        Spot spot = spotRepository.findById(spotId)
                .orElseThrow(() -> new ResourceNotFoundException("Spot no encontrado"));

        assertCreatorOrAdmin(spot, actingUserId, isAdmin);

        boolean hasLon = request.longitud() != null;
        boolean hasLat = request.latitud() != null;
        if (hasLon != hasLat) {
            throw new DomainValidationException("longitud y latitud deben enviarse juntas");
        }

        if (request.nombre() != null) {
            String trimmedName = request.nombre().trim();
            if (trimmedName.isBlank()) {
                throw new DomainValidationException("nombre no puede estar vacío");
            }
            spot.setNombre(trimmedName);
        }
        if (request.descripcion() != null) {
            spot.setDescripcion(request.descripcion());
        }
        if (request.estadoSuelo() != null) {
            spot.setEstadoSuelo(request.estadoSuelo());
        }
        if (hasLon) {
            spot.setGeometria(GeometryHelper.createPoint(request.longitud(), request.latitud()));
        }
        if (request.obstaculos() != null) {
            spot.getObstaculos().clear();
            addObstacles(spot, request.obstaculos());
        }

        Spot saved = spotRepository.save(spot);
        return toResponse(saved);
    }

    @Transactional
    public void delete(UUID spotId, UUID actingUserId, boolean isAdmin) {
        Spot spot = spotRepository.findById(spotId)
                .orElseThrow(() -> new ResourceNotFoundException("Spot no encontrado"));

        assertCreatorOrAdmin(spot, actingUserId, isAdmin);

        List<String> objectKeys = spot.getFotos().stream()
                .map(FotoSpot::getObjectKey)
                .toList();

        spotRepository.delete(spot);
        spotRepository.flush();

        if (!objectKeys.isEmpty()) {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        presignedUrlService.deleteObjectsBestEffort(objectKeys);
                    }
                });
            } else {
                presignedUrlService.deleteObjectsBestEffort(objectKeys);
            }
        }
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

    private void addObstacles(Spot spot, List<CreateSpotRequest.ObstaculoInput> inputs) {
        if (inputs == null) {
            return;
        }
        for (CreateSpotRequest.ObstaculoInput item : inputs) {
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

    private void assertCreatorOrAdmin(Spot spot, UUID actingUserId, boolean isAdmin) {
        if (isAdmin) {
            return;
        }
        if (actingUserId != null
                && spot.getCreador() != null
                && actingUserId.equals(spot.getCreador().getId())) {
            return;
        }
        throw new ForbiddenException("Solo el creador del spot o un administrador puede realizar esta acción");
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
                        presignedUrlService.generateReadUrl(f.getObjectKey()),
                        f.getFormato(),
                        f.getPesoBytes()
                ))
                .toList();

        long votosPositivos = validacionSpotRepository.countBySpotIdAndVotoPositivoTrue(spot.getId());
        Usuario creador = spot.getCreador();

        return new SpotResponse(
                spot.getId(),
                creador != null ? creador.getId() : null,
                creador != null ? creador.getUsername() : null,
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
