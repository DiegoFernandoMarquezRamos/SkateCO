package com.ud4.skateco.service;

import com.ud4.skateco.dto.spot.PhotoConfirmRequest;
import com.ud4.skateco.dto.spot.PhotoPresignRequest;
import com.ud4.skateco.dto.spot.PhotoPresignResponse;
import com.ud4.skateco.dto.spot.SpotResponse;
import com.ud4.skateco.entity.FotoSpot;
import com.ud4.skateco.entity.Spot;
import com.ud4.skateco.exception.ConflictException;
import com.ud4.skateco.exception.DomainValidationException;
import com.ud4.skateco.exception.ResourceNotFoundException;
import com.ud4.skateco.repository.FotoSpotRepository;
import com.ud4.skateco.repository.SpotRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SpotPhotoService {

    private static final String REQUIRED_FORMAT = "image/webp";

    private final SpotRepository spotRepository;
    private final FotoSpotRepository fotoSpotRepository;
    private final S3PresignedUrlService presignedUrlService;

    public SpotPhotoService(
            SpotRepository spotRepository,
            FotoSpotRepository fotoSpotRepository,
            S3PresignedUrlService presignedUrlService
    ) {
        this.spotRepository = spotRepository;
        this.fotoSpotRepository = fotoSpotRepository;
        this.presignedUrlService = presignedUrlService;
    }

    @Transactional(readOnly = true)
    public PhotoPresignResponse presignUpload(UUID spotId, PhotoPresignRequest request) {
        if (!spotRepository.existsById(spotId)) {
            throw new ResourceNotFoundException("Spot no encontrado");
        }
        validateWebpAndSize(request.formato(), request.pesoBytes());

        S3PresignedUrlService.PresignedUpload upload =
                presignedUrlService.generateWebpUploadUrl(spotId, request.pesoBytes());
        return new PhotoPresignResponse(upload.uploadUrl(), upload.objectKey(), upload.expiresInSeconds());
    }

    @Transactional
    public SpotResponse.FotoResponse confirmUpload(UUID spotId, PhotoConfirmRequest request) {
        Spot spot = spotRepository.findById(spotId)
                .orElseThrow(() -> new ResourceNotFoundException("Spot no encontrado"));

        validateWebpAndSize(request.formato(), request.pesoBytes());

        String expectedPrefix = "spots/" + spotId + "/";
        if (!request.objectKey().startsWith(expectedPrefix)) {
            throw new DomainValidationException("objectKey no corresponde al spot indicado");
        }
        if (fotoSpotRepository.existsByObjectKey(request.objectKey())) {
            throw new ConflictException("La fotografía ya está registrada");
        }

        FotoSpot foto = new FotoSpot();
        foto.setSpot(spot);
        foto.setObjectKey(request.objectKey());
        foto.setFormato(REQUIRED_FORMAT);
        foto.setPesoBytes(request.pesoBytes());

        FotoSpot saved = fotoSpotRepository.save(foto);
        return new SpotResponse.FotoResponse(
                saved.getId(),
                saved.getObjectKey(),
                presignedUrlService.generateReadUrl(saved.getObjectKey()),
                saved.getFormato(),
                saved.getPesoBytes()
        );
    }

    private void validateWebpAndSize(String formato, int pesoBytes) {
        if (!REQUIRED_FORMAT.equalsIgnoreCase(formato.trim())) {
            throw new DomainValidationException("Formato no soportado: solo se permite image/webp");
        }
        if (pesoBytes <= 0) {
            throw new DomainValidationException("pesoBytes debe ser mayor que 0");
        }
    }
}
