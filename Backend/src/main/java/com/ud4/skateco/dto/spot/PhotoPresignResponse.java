package com.ud4.skateco.dto.spot;

public record PhotoPresignResponse(
        String uploadUrl,
        String objectKey,
        long expiresInSeconds
) {
}
