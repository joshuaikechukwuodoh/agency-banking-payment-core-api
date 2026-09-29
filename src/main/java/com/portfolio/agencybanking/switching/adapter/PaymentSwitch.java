package com.portfolio.agencybanking.switching.adapter;

import com.portfolio.agencybanking.iso8583.message.Iso8583Request;
import com.portfolio.agencybanking.iso8583.message.Iso8583Response;

public interface PaymentSwitch {

    Iso8583Response sendFinancialRequest(Iso8583Request request);

    Iso8583Response balanceEnquiry(Iso8583Request request);

    Iso8583Response sendReversal(Iso8583Request request);
}
