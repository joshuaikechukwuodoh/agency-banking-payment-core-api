package com.portfolio.agencybanking.auth.dto;

import com.portfolio.agencybanking.user.entity.Role;

import java.util.UUID;

public record AuthResponse(
        String tokenType,
        String accessToken,
        long expiresInSeconds,
        UUID userId,
        String email,
        Role role
) {
}
