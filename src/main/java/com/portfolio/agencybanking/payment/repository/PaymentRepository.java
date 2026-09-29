package com.portfolio.agencybanking.payment.repository;

import com.portfolio.agencybanking.payment.entity.PaymentRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<PaymentRequest, UUID> {

    Optional<PaymentRequest> findByIdempotencyKey(String idempotencyKey);

    Optional<PaymentRequest> findByProviderReference(String providerReference);
}
