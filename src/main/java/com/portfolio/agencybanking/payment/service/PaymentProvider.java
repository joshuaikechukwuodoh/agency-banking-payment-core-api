package com.portfolio.agencybanking.payment.service;

import com.portfolio.agencybanking.payment.entity.PaymentRequest;

public interface PaymentProvider {

    String providerName();

    PaymentProviderResponse initiate(PaymentRequest paymentRequest);

    PaymentProviderResponse verify(PaymentRequest paymentRequest);
}
