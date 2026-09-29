package com.portfolio.agencybanking.switching.service;

import com.portfolio.agencybanking.iso8583.message.Iso8583Request;
import com.portfolio.agencybanking.iso8583.message.Iso8583Response;
import com.portfolio.agencybanking.switching.adapter.PaymentSwitch;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnBean(PaymentSwitch.class)
@RequiredArgsConstructor
public class PaymentSwitchService {

    private final PaymentSwitch paymentSwitch;

    public Iso8583Response sendFinancialRequest(Iso8583Request request) {
        return paymentSwitch.sendFinancialRequest(request);
    }

    public Iso8583Response balanceEnquiry(Iso8583Request request) {
        return paymentSwitch.balanceEnquiry(request);
    }

    public Iso8583Response sendReversal(Iso8583Request request) {
        return paymentSwitch.sendReversal(request);
    }
}
