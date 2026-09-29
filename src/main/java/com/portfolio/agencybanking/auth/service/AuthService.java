package com.portfolio.agencybanking.auth.service;

import com.portfolio.agencybanking.auth.dto.AuthResponse;
import com.portfolio.agencybanking.auth.dto.LoginRequest;
import com.portfolio.agencybanking.auth.dto.RegisterRequest;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.common.security.JwtService;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.entity.UserStatus;
import com.portfolio.agencybanking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        Role requestedRole = request.role();
        if (requestedRole == Role.ADMIN) {
            throw new IllegalArgumentException("Public registration cannot create admin users");
        }

        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email is already registered");
        }

        String phoneNumber = normalizePhoneNumber(request.phoneNumber());
        if (phoneNumber != null && userRepository.existsByPhoneNumber(phoneNumber)) {
            throw new IllegalArgumentException("Phone number is already registered");
        }

        User user = User.builder()
                .email(email)
                .phoneNumber(phoneNumber)
                .passwordHash(passwordEncoder.encode(request.password()))
                .role(requestedRole)
                .status(UserStatus.ACTIVE)
                .build();

        User savedUser = userRepository.save(user);
        auditService.record(
                savedUser.getId(),
                "USER_REGISTERED",
                "USER",
                savedUser.getId().toString(),
                "{\"role\":\"" + savedUser.getRole().name() + "\"}"
        );
        return buildAuthResponse(savedUser);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid email or password");
        }

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new IllegalArgumentException("User account is not active");
        }

        auditService.record(
                user.getId(),
                "USER_LOGIN",
                "USER",
                user.getId().toString(),
                "{\"role\":\"" + user.getRole().name() + "\"}"
        );
        return buildAuthResponse(user);
    }

    private AuthResponse buildAuthResponse(User user) {
        String token = jwtService.generateToken(
                user.getEmail(),
                Map.of(
                        "userId", user.getId().toString(),
                        "role", user.getRole().name()
                )
        );

        return new AuthResponse(
                "Bearer",
                token,
                jwtService.getExpirationSeconds(),
                user.getId(),
                user.getEmail(),
                user.getRole()
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }

    private String normalizePhoneNumber(String phoneNumber) {
        return StringUtils.hasText(phoneNumber) ? phoneNumber.trim() : null;
    }
}
