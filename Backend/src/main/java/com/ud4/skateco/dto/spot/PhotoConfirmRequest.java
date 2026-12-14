package com.ud4.skateco.dto.spot;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PhotoConfirmRequest(
        @NotBlank @Size(max = 255) String objectKey,
        @NotBlank @Size(max = 15) String formato,
        @Positive int pesoBytes
) {
}
