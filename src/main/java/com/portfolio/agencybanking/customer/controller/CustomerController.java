package com.portfolio.agencybanking.customer.controller;

import com.portfolio.agencybanking.common.dto.ApiResponse;
import com.portfolio.agencybanking.customer.dto.CreateCustomerRequest;
import com.portfolio.agencybanking.customer.dto.CustomerResponse;
import com.portfolio.agencybanking.customer.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static com.portfolio.agencybanking.common.config.OpenApiConfig.BEARER_AUTH;

@RestController
@RequestMapping("/api/customers")
@RequiredArgsConstructor
@Tag(name = "Customer", description = "Customer profile APIs")
@SecurityRequirement(name = BEARER_AUTH)
public class CustomerController {

    private final CustomerService customerService;

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Create customer profile", description = "Expected role: CUSTOMER. Creates the authenticated user's customer profile.")
    public ResponseEntity<ApiResponse<CustomerResponse>> createCustomer(
            @Valid @RequestBody CreateCustomerRequest request,
            Authentication authentication
    ) {
        CustomerResponse response = customerService.createCustomerProfile(authentication.getName(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Customer profile created", response));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Get my customer profile", description = "Expected role: CUSTOMER. Returns the authenticated customer's profile.")
    public ResponseEntity<ApiResponse<CustomerResponse>> getCurrentCustomer(Authentication authentication) {
        CustomerResponse response = customerService.getCurrentCustomerProfile(authentication.getName());
        return ResponseEntity.ok(ApiResponse.success("Customer profile retrieved", response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Get customer by ID", description = "Expected role: ADMIN. Retrieves a customer profile by internal UUID.")
    public ResponseEntity<ApiResponse<CustomerResponse>> getCustomerById(@PathVariable UUID id) {
        CustomerResponse response = customerService.getCustomerById(id);
        return ResponseEntity.ok(ApiResponse.success("Customer retrieved", response));
    }

    @GetMapping("/number/{customerNumber}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<CustomerResponse>> getCustomerByCustomerNumber(
            @PathVariable String customerNumber
    ) {
        CustomerResponse response = customerService.getCustomerByCustomerNumber(customerNumber);
        return ResponseEntity.ok(ApiResponse.success("Customer retrieved", response));
    }
}
