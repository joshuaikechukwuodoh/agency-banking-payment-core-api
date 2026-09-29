package com.portfolio.agencybanking.iso8583.service;

import com.portfolio.agencybanking.iso8583.mapper.ResponseCodeMapper;
import com.portfolio.agencybanking.iso8583.message.Iso8583Request;
import com.portfolio.agencybanking.iso8583.message.Iso8583Response;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Service
@RequiredArgsConstructor
public class Iso8583Service {

    public static final String FINANCIAL_REQUEST_MTI = "0200";
    public static final String FINANCIAL_RESPONSE_MTI = "0210";
    public static final String PURCHASE_PROCESSING_CODE = "000000";
    public static final String NGN_CURRENCY_CODE = "566";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final DateTimeFormatter RRN_TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("MMddHHmmss").withZone(ZoneOffset.UTC);

    private final ResponseCodeMapper responseCodeMapper;

    public Iso8583Request buildFinancialRequest(
            BigDecimal amount,
            String terminalId,
            String merchantId,
            String currencyCode
    ) {
        Iso8583Request request = new Iso8583Request(
                FINANCIAL_REQUEST_MTI,
                PURCHASE_PROCESSING_CODE,
                amount,
                generateStan(),
                generateRrn(),
                terminalId,
                merchantId,
                mapCurrencyCode(currencyCode),
                Instant.now()
        );

        validateRequiredFields(request);
        return request;
    }

    public Iso8583Response buildResponse(Iso8583Request request, String responseCode) {
        validateRequiredFields(request);
        requireText(responseCode, "responseCode");

        return new Iso8583Response(
                FINANCIAL_RESPONSE_MTI,
                request.stan(),
                request.rrn(),
                responseCode,
                responseCodeMapper.toMessage(responseCode)
        );
    }

    public String generateStan() {
        return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
    }

    public String generateRrn() {
        return RRN_TIMESTAMP_FORMATTER.format(Instant.now()) + generateStan();
    }

    public String mapCurrencyCode(String currencyCode) {
        String normalizedCurrencyCode = requireText(currencyCode, "currencyCode").toUpperCase();
        if ("NGN".equals(normalizedCurrencyCode) || NGN_CURRENCY_CODE.equals(normalizedCurrencyCode)) {
            return NGN_CURRENCY_CODE;
        }

        return normalizedCurrencyCode;
    }

    public void validateRequiredFields(Iso8583Request request) {
        if (request == null) {
            throw new IllegalArgumentException("ISO 8583 request is required");
        }

        requireText(request.mti(), "mti");
        requireText(request.processingCode(), "processingCode");
        requireText(request.stan(), "stan");
        requireText(request.rrn(), "rrn");
        requireText(request.terminalId(), "terminalId");
        requireText(request.merchantId(), "merchantId");
        requireText(request.currencyCode(), "currencyCode");

        if (request.amount() == null || request.amount().signum() <= 0) {
            throw new IllegalArgumentException("amount must be greater than zero");
        }

        if (request.transmissionDateTime() == null) {
            throw new IllegalArgumentException("transmissionDateTime is required");
        }
    }

    private String requireText(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalArgumentException(fieldName + " is required");
        }

        return value.trim();
    }
}
