package com.akshara.billing;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Rapolus's own UPI ID and bank account ({@code akshara.billing.pay-to.*}, BILLING_PAY_* in the server's .env), shown
 * on the schools' invoices for paying by UPI or bank transfer. Blank values are simply not shown.
 */
@ConfigurationProperties("akshara.billing.pay-to")
public record PayToProperties(
        @DefaultValue("") String upiId,
        @DefaultValue("") String upiName,
        @DefaultValue("") String bankAccountName,
        @DefaultValue("") String bankName,
        @DefaultValue("") String bankAccountNumber,
        @DefaultValue("") String bankIfsc) {

    static String orNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    boolean upi() {
        return orNull(upiId) != null;
    }

    boolean bank() {
        return orNull(bankAccountNumber) != null && orNull(bankIfsc) != null;
    }
}
