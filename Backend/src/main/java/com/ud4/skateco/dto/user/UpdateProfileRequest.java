package com.ud4.skateco.dto.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @Size(min = 3, max = 30) String username,
        @Email @Size(max = 100) String email
) {
}
