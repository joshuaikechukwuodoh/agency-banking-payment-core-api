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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String JWT_SECRET = "test-secret-value-with-at-least-32-chars";

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditService auditService;

    private AuthService authService;
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        JwtService jwtService = new JwtService(JWT_SECRET, 3_600_000);
        authService = new AuthService(userRepository, passwordEncoder, jwtService, auditService);
    }

    @Test
    void registerCreatesActiveUserWithHashedPasswordAndReturnsToken() {
        RegisterRequest request = new RegisterRequest(
                "John@Example.com",
                "08012345678",
                "StrongPassword123!",
                Role.CUSTOMER
        );

        when(userRepository.existsByEmail("john@example.com")).thenReturn(false);
        when(userRepository.existsByPhoneNumber("08012345678")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(UUID.randomUUID());
            return user;
        });

        AuthResponse response = authService.register(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User savedUser = userCaptor.getValue();

        assertThat(savedUser.getEmail()).isEqualTo("john@example.com");
        assertThat(savedUser.getPhoneNumber()).isEqualTo("08012345678");
        assertThat(savedUser.getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(savedUser.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(savedUser.getPasswordHash()).isNotEqualTo("StrongPassword123!");
        assertThat(passwordEncoder.matches("StrongPassword123!", savedUser.getPasswordHash())).isTrue();
        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.email()).isEqualTo("john@example.com");
        verify(auditService).record(
                savedUser.getId(),
                "USER_REGISTERED",
                "USER",
                savedUser.getId().toString(),
                "{\"role\":\"CUSTOMER\"}"
        );
    }

    @Test
    void registerRejectsDuplicateEmail() {
        RegisterRequest request = new RegisterRequest(
                "john@example.com",
                null,
                "StrongPassword123!",
                Role.CUSTOMER
        );

        when(userRepository.existsByEmail("john@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Email is already registered");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void registerRejectsDuplicatePhoneNumber() {
        RegisterRequest request = new RegisterRequest(
                "john@example.com",
                "08012345678",
                "StrongPassword123!",
                Role.CUSTOMER
        );

        when(userRepository.existsByEmail("john@example.com")).thenReturn(false);
        when(userRepository.existsByPhoneNumber("08012345678")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Phone number is already registered");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void registerRejectsAdminRole() {
        RegisterRequest request = new RegisterRequest(
                "admin@example.com",
                null,
                "StrongPassword123!",
                Role.ADMIN
        );

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Public registration cannot create admin users");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void loginReturnsTokenWhenPasswordIsValid() {
        User user = activeUser("john@example.com", "StrongPassword123!");
        when(userRepository.findByEmail("john@example.com")).thenReturn(Optional.of(user));

        AuthResponse response = authService.login(new LoginRequest("john@example.com", "StrongPassword123!"));

        assertThat(response.accessToken()).isNotBlank();
        JwtService jwtService = new JwtService(JWT_SECRET, 3_600_000);
        assertThat(jwtService.isTokenValid(response.accessToken(), "john@example.com")).isTrue();
        assertThat(jwtService.extractUserId(response.accessToken())).isEqualTo(user.getId().toString());
        assertThat(jwtService.extractRole(response.accessToken())).isEqualTo(Role.CUSTOMER.name());
        assertThat(response.userId()).isEqualTo(user.getId());
        assertThat(response.email()).isEqualTo("john@example.com");
        assertThat(response.role()).isEqualTo(Role.CUSTOMER);
        verify(auditService).record(
                user.getId(),
                "USER_LOGIN",
                "USER",
                user.getId().toString(),
                "{\"role\":\"CUSTOMER\"}"
        );
    }

    @Test
    void loginRejectsInvalidPassword() {
        User user = activeUser("john@example.com", "StrongPassword123!");
        when(userRepository.findByEmail("john@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("john@example.com", "WrongPassword123!")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void loginRejectsDisabledUser() {
        User disabledUser = activeUser("john@example.com", "StrongPassword123!");
        disabledUser.setStatus(UserStatus.DISABLED);
        when(userRepository.findByEmail("john@example.com")).thenReturn(Optional.of(disabledUser));

        assertThatThrownBy(() -> authService.login(new LoginRequest("john@example.com", "StrongPassword123!")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("User account is not active");
    }

    @Test
    void loginRejectsSuspendedUser() {
        User suspendedUser = activeUser("jane@example.com", "StrongPassword123!");
        suspendedUser.setStatus(UserStatus.SUSPENDED);
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(suspendedUser));

        assertThatThrownBy(() -> authService.login(new LoginRequest("jane@example.com", "StrongPassword123!")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("User account is not active");
    }

    private User activeUser(String email, String password) {
        return User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .passwordHash(passwordEncoder.encode(password))
                .role(Role.CUSTOMER)
                .status(UserStatus.ACTIVE)
                .build();
    }
}
