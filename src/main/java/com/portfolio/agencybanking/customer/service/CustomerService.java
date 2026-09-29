package com.portfolio.agencybanking.customer.service;

import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.customer.dto.CreateCustomerRequest;
import com.portfolio.agencybanking.customer.dto.CustomerResponse;
import com.portfolio.agencybanking.customer.entity.Customer;
import com.portfolio.agencybanking.customer.entity.KycStatus;
import com.portfolio.agencybanking.customer.repository.CustomerRepository;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private static final int MAX_CUSTOMER_NUMBER_ATTEMPTS = 10;

    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    @Transactional
    public CustomerResponse createCustomerProfile(String authenticatedEmail, CreateCustomerRequest request) {
        User user = getAuthenticatedUser(authenticatedEmail);

        if (user.getRole() != Role.CUSTOMER) {
            throw new AccessDeniedException("Only customer users can create a customer profile");
        }

        if (customerRepository.existsByUserId(user.getId())) {
            throw new IllegalArgumentException("Customer profile already exists for this user");
        }

        Customer customer = Customer.builder()
                .user(user)
                .customerNumber(generateCustomerNumber())
                .firstName(request.firstName().trim())
                .lastName(request.lastName().trim())
                .phoneNumber(request.phoneNumber().trim())
                .email(user.getEmail())
                .kycStatus(KycStatus.PENDING)
                .build();

        Customer savedCustomer = customerRepository.save(customer);
        auditService.record(
                user.getId(),
                "CUSTOMER_CREATED",
                "CUSTOMER",
                savedCustomer.getId().toString(),
                "{\"customerNumber\":\"" + savedCustomer.getCustomerNumber() + "\"}"
        );

        return toResponse(savedCustomer);
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomerById(UUID id) {
        return customerRepository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found"));
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomerByCustomerNumber(String customerNumber) {
        return customerRepository.findByCustomerNumber(customerNumber)
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found"));
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCurrentCustomerProfile(String authenticatedEmail) {
        User user = getAuthenticatedUser(authenticatedEmail);

        return customerRepository.findByUserId(user.getId())
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Customer profile not found"));
    }

    private User getAuthenticatedUser(String authenticatedEmail) {
        return userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user not found"));
    }

    private String generateCustomerNumber() {
        for (int attempt = 0; attempt < MAX_CUSTOMER_NUMBER_ATTEMPTS; attempt++) {
            String customerNumber = "CUS-" + UUID.randomUUID().toString()
                    .replace("-", "")
                    .substring(0, 12)
                    .toUpperCase();

            if (!customerRepository.existsByCustomerNumber(customerNumber)) {
                return customerNumber;
            }
        }

        throw new IllegalStateException("Could not generate a unique customer number");
    }

    private CustomerResponse toResponse(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getCustomerNumber(),
                customer.getFirstName(),
                customer.getLastName(),
                customer.getPhoneNumber(),
                customer.getEmail(),
                customer.getKycStatus(),
                customer.getCreatedAt()
        );
    }
}
