package com.portfolio.agencybanking.payment.controller;

import com.portfolio.agencybanking.common.dto.ApiResponse;
import com.portfolio.agencybanking.payment.dto.InitiatePaymentRequest;
import com.portfolio.agencybanking.payment.dto.PaymentResponse;
import com.portfolio.agencybanking.payment.dto.VerifyPaymentRequest;
import com.portfolio.agencybanking.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static com.portfolio.agencybanking.common.config.OpenApiConfig.BEARER_AUTH;

@RestController
@RequiredArgsConstructor
@Tag(name = "Payment", description = "External payment initiation and verification APIs")
@SecurityRequirement(name = BEARER_AUTH)
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/api/payments/initiate")
    @Operation(summary = "Initiate payment", description = "Authenticated users only. Creates an idempotent payment request and calls the simulator provider.")
    public ResponseEntity<ApiResponse<PaymentResponse>> initiate(
            @Valid @RequestBody InitiatePaymentRequest request,
            Authentication authentication
    ) {
        PaymentResponse response = paymentService.initiatePayment(authentication.getName(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Payment initiated", response));
    }

    @PostMapping("/api/payments/verify")
    @Operation(summary = "Verify payment", description = "Authenticated users only. Verifies payment status with the simulator provider; client-supplied status is not trusted.")
    public ResponseEntity<ApiResponse<PaymentResponse>> verify(
            @Valid @RequestBody VerifyPaymentRequest request,
            Authentication authentication
    ) {
        PaymentResponse response = paymentService.verifyPayment(authentication.getName(), request);
        return ResponseEntity.ok(ApiResponse.success("Payment verified", response));
    }
}
