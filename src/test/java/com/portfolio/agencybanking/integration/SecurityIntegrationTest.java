package com.portfolio.agencybanking.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.agencybanking.account.dto.AccountResponse;
import com.portfolio.agencybanking.account.dto.CreateAccountRequest;
import com.portfolio.agencybanking.account.entity.AccountType;
import com.portfolio.agencybanking.account.service.AccountService;
import com.portfolio.agencybanking.agent.dto.CreateAgentRequest;
import com.portfolio.agencybanking.auth.dto.AuthResponse;
import com.portfolio.agencybanking.auth.dto.RegisterRequest;
import com.portfolio.agencybanking.auth.service.AuthService;
import com.portfolio.agencybanking.customer.dto.CreateCustomerRequest;
import com.portfolio.agencybanking.customer.service.CustomerService;
import com.portfolio.agencybanking.payment.dto.InitiatePaymentRequest;
import com.portfolio.agencybanking.payment.dto.PaymentResponse;
import com.portfolio.agencybanking.payment.dto.VerifyPaymentRequest;
import com.portfolio.agencybanking.payment.service.PaymentService;
import com.portfolio.agencybanking.transaction.dto.DepositRequest;
import com.portfolio.agencybanking.transaction.dto.TransactionResponse;
import com.portfolio.agencybanking.transaction.service.TransactionService;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.wallet.service.WalletService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityIntegrationTest {

    private static final String TEST_SECRET = "test-secret-value-with-at-least-32-chars";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AuthService authService;

    @Autowired
    private CustomerService customerService;

    @Autowired
    private AccountService accountService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private PaymentService paymentService;

    @Test
    void customerCannotAccessAdminOnlyEndpoint() throws Exception {
        String token = register(Role.CUSTOMER).accessToken();

        mockMvc.perform(get("/api/customers/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void agentCannotAccessAdminOnlyEndpoint() throws Exception {
        String token = register(Role.AGENT).accessToken();

        mockMvc.perform(get("/api/settlements")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotCreateAgentProfile() throws Exception {
        String token = register(Role.CUSTOMER).accessToken();

        mockMvc.perform(post("/api/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateAgentRequest(
                                "Wrong Role Business",
                                phone(unique())
                        ))))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedUsersCannotAccessProtectedEndpoints() throws Exception {
        mockMvc.perform(get("/api/transactions"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidJwtIsRejected() throws Exception {
        mockMvc.perform(get("/api/transactions")
                        .header("Authorization", "Bearer invalid.jwt.value"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredJwtIsRejected() throws Exception {
        String expiredToken = Jwts.builder()
                .claims(Map.of("role", "CUSTOMER", "userId", UUID.randomUUID().toString()))
                .subject("expired@example.com")
                .issuedAt(Date.from(Instant.now().minusSeconds(7200)))
                .expiration(Date.from(Instant.now().minusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        mockMvc.perform(get("/api/transactions")
                .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerCannotReadAnotherCustomersTransactionByReference() throws Exception {
        CustomerFixture owner = onboardCustomer();
        CustomerFixture other = onboardCustomer();
        TransactionResponse deposit = transactionService.deposit(
                owner.email,
                new DepositRequest(
                        owner.accountNumber,
                        new BigDecimal("1000.00"),
                        "NGN",
                        "Ownership test deposit",
                        "deposit-" + owner.unique
                )
        );

        mockMvc.perform(get("/api/transactions/" + deposit.reference())
                        .header("Authorization", "Bearer " + other.token))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotVerifyAnotherCustomersPayment() throws Exception {
        CustomerFixture owner = onboardCustomer();
        CustomerFixture other = onboardCustomer();
        PaymentResponse payment = paymentService.initiatePayment(
                owner.email,
                new InitiatePaymentRequest(
                        "payment-" + owner.unique,
                        "SIMULATOR",
                        new BigDecimal("1000.00"),
                        "NGN",
                        "Ownership test payment"
                )
        );

        mockMvc.perform(post("/api/payments/verify")
                        .header("Authorization", "Bearer " + other.token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyPaymentRequest(payment.providerReference(), null))))
                .andExpect(status().isForbidden());
    }

    private AuthResponse register(Role role) {
        return registerUser(role).authResponse;
    }

    private TestUser registerUser(Role role) {
        String unique = unique();
        String email = role.name().toLowerCase() + "-" + unique + "@example.com";
        AuthResponse authResponse = authService.register(new RegisterRequest(
                email,
                phone(unique),
                "Password123!",
                role
        ));
        return new TestUser(unique, email, authResponse);
    }

    private CustomerFixture onboardCustomer() {
        TestUser user = registerUser(Role.CUSTOMER);
        customerService.createCustomerProfile(
                user.email,
                new CreateCustomerRequest("Security", "User", phone(user.unique))
        );
        AccountResponse account = accountService.createAccount(
                user.email,
                new CreateAccountRequest(AccountType.SAVINGS, "NGN")
        );
        walletService.createWalletForAccount(account.id());
        return new CustomerFixture(user.unique, user.email, user.authResponse.accessToken(), account.accountNumber());
    }

    private String unique() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private String phone(String unique) {
        String digits = unique.replaceAll("[^0-9]", "");
        String padded = (digits + "123456789012345").substring(0, 10);
        return "081" + padded;
    }

    private record TestUser(String unique, String email, AuthResponse authResponse) {
    }

    private record CustomerFixture(String unique, String email, String token, String accountNumber) {
    }
}
