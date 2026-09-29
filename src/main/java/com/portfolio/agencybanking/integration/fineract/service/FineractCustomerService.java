package com.portfolio.agencybanking.integration.fineract.service;

import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.customer.entity.Customer;
import com.portfolio.agencybanking.customer.repository.CustomerRepository;
import com.portfolio.agencybanking.integration.fineract.client.FineractClient;
import com.portfolio.agencybanking.integration.fineract.client.FineractIntegrationException;
import com.portfolio.agencybanking.integration.fineract.dto.FineractCustomerRequest;
import com.portfolio.agencybanking.integration.fineract.dto.FineractCustomerResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FineractCustomerService {

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final String LOCALE = "en";

    private final FineractClient fineractClient;
    private final CustomerRepository customerRepository;
    private final AuditService auditService;

    @Transactional
    public FineractCustomerResponse createCustomer(UUID customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found"));

        if (customer.getFineractCustomerId() != null) {
            return new FineractCustomerResponse(customer.getFineractCustomerId(), customer.getFineractCustomerId(), null, null);
        }

        try {
            FineractCustomerResponse response = fineractClient.post(
                    "/clients",
                    toRequest(customer),
                    FineractCustomerResponse.class
            );
            Long fineractCustomerId = requireExternalId(response.externalId(), "Fineract customer ID missing");
            customer.setFineractCustomerId(fineractCustomerId);
            customerRepository.save(customer);
            auditService.record(
                    customer.getUser().getId(),
                    "FINERACT_CUSTOMER_CREATED",
                    "CUSTOMER",
                    customer.getId().toString(),
                    "{\"fineractCustomerId\":" + fineractCustomerId + "}"
            );
            return response;
        } catch (RuntimeException exception) {
            auditService.record(
                    customer.getUser().getId(),
                    "FINERACT_REQUEST_FAILED",
                    "CUSTOMER",
                    customer.getId().toString(),
                    "{\"operation\":\"CREATE_CUSTOMER\"}"
            );
            throw exception;
        }
    }

    FineractCustomerRequest toRequest(Customer customer) {
        return new FineractCustomerRequest(
                fineractClient.properties().officeId(),
                customer.getFirstName(),
                customer.getLastName(),
                customer.getPhoneNumber(),
                customer.getEmail(),
                customer.getCustomerNumber(),
                true,
                LocalDate.now().format(DateTimeFormatter.ofPattern(DATE_FORMAT)),
                DATE_FORMAT,
                LOCALE
        );
    }

    private Long requireExternalId(Long externalId, String message) {
        if (externalId == null) {
            throw new FineractIntegrationException(message);
        }

        return externalId;
    }
}
