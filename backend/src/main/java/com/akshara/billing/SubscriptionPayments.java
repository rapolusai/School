package com.akshara.billing;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.akshara.audit.AuditService;
import com.akshara.audit.AuditService.Actor;
import com.akshara.billing.BillingForms.PaymentForm;
import com.akshara.shared.ApiException;
import com.akshara.shared.CurrentUser;
import com.akshara.shared.TenantContext;

/**
 * Paying a Rapolus invoice by UPI or bank transfer straight to Rapolus's account: the invoice shows where to pay
 * ({@link PayToProperties}); the school then sends the UTR / UPI reference ("I have paid"); the Super Admin finds the
 * money in the bank statement and confirms it, which records the payment on the invoice (and, once nothing is left,
 * marks it paid), or turns it down with a reason the school sees. No money passes through the app.
 */
@Service
public class SubscriptionPayments {

    public record PayTo(String upiId, String upiName, String bankAccountName, String bankName,
            String bankAccountNumber, String bankIfsc) {
    }

    public record ClaimForm(@NotNull @Min(100) @Max(BillingForms.MAX_AMOUNT_PAISE) Long amountPaise,
            @NotNull PaymentMode mode, @NotNull @Size(min = 4, max = 100) String reference, @NotNull LocalDate paidOn,
            @Size(max = 300) String note) {
    }

    public record RejectForm(@NotNull @Size(min = 3, max = 300) String reason) {
    }

    public record ClaimView(UUID id, UUID invoiceId, String invoiceNo, long amountPaise, PaymentMode mode,
            String reference, LocalDate paidOn, String note, String status, String claimedByName, Instant claimedAt,
            String decidedByName, Instant decidedAt, String rejectReason) {
    }

    private final PayToProperties payTo;
    private final SubscriptionPaymentClaimRepository claims;
    private final InvoiceRepository invoices;
    private final BillingService billing;
    private final AuditService audit;

    SubscriptionPayments(PayToProperties payTo, SubscriptionPaymentClaimRepository claims, InvoiceRepository invoices,
            BillingService billing, AuditService audit) {
        this.payTo = payTo;
        this.claims = claims;
        this.invoices = invoices;
        this.billing = billing;
        this.audit = audit;
    }

    /** Where to pay Rapolus; null when neither a UPI ID nor a bank account is set. */
    public PayTo payTo() {
        if (!payTo.upi() && !payTo.bank()) {
            return null;
        }
        return new PayTo(payTo.upi() ? PayToProperties.orNull(payTo.upiId()) : null,
                payTo.upi() ? PayToProperties.orNull(payTo.upiName()) : null,
                payTo.bank() ? PayToProperties.orNull(payTo.bankAccountName()) : null,
                payTo.bank() ? PayToProperties.orNull(payTo.bankName()) : null,
                payTo.bank() ? PayToProperties.orNull(payTo.bankAccountNumber()) : null,
                payTo.bank() ? PayToProperties.orNull(payTo.bankIfsc()).toUpperCase(java.util.Locale.ROOT) : null);
    }

    /** The school tells Rapolus it paid an invoice by UPI or bank transfer. */
    @Transactional
    public ClaimView claim(UUID invoiceId, ClaimForm form) {
        TenantContext.require();
        Actor by = new Actor(CurrentUser.id().orElse(null), CurrentUser.name().orElse("School admin"));
        if (form.mode() != PaymentMode.UPI && form.mode() != PaymentMode.BANK_TRANSFER) {
            throw ApiException.badRequest("Choose UPI or bank transfer.", "mode");
        }
        if (form.mode() == PaymentMode.UPI && !payTo.upi() || form.mode() == PaymentMode.BANK_TRANSFER && !payTo.bank()) {
            throw ApiException.badRequest("Rapolus does not take payments this way yet.", "mode");
        }
        Invoice invoice = invoices.lock(invoiceId).orElseThrow(() -> ApiException.notFound("Invoice"));
        if (invoice.isCancelled()) {
            throw conflict("Cancelled", "Invoice " + invoice.getInvoiceNo() + " is cancelled.");
        }
        if (invoice.isPaid()) {
            throw conflict("Already paid", "Invoice " + invoice.getInvoiceNo() + " is already paid.");
        }
        if (claims.openFor(invoiceId)) {
            throw conflict("Already sent", "A payment for this invoice is already waiting for Rapolus to confirm it.");
        }
        LocalDate today = BillingDay.today();
        if (form.paidOn().isAfter(today) || form.paidOn().isBefore(today.minusDays(90))) {
            throw ApiException.badRequest("Enter the day you paid: today or within the last 90 days.", "paidOn");
        }
        String reference = form.reference().strip().replaceAll("\\s+", "");
        if (reference.length() < 4) {
            throw ApiException.badRequest("Enter the UTR or UPI reference number of the payment.", "reference");
        }
        if (form.amountPaise() > invoice.balancePaise()) {
            throw ApiException.badRequest("This is more than the " + BillingService.rupees(invoice.balancePaise())
                    + " due on this invoice.", "amountPaise");
        }
        if (claims.referenceTaken(form.mode(), reference)) {
            throw conflict("Already sent", "A payment with this reference has already been sent to Rapolus.");
        }
        String note = form.note() == null || form.note().isBlank() ? null : form.note().strip();
        SubscriptionPaymentClaim claim = new SubscriptionPaymentClaim(invoiceId, form.amountPaise(), form.mode(),
                reference, form.paidOn(), note, by);
        try {
            claims.saveAndFlush(claim);
        } catch (DataIntegrityViolationException e) {
            throw conflict("Already sent", "This payment has already been sent to Rapolus.");
        }
        audit.record(by, "invoice.payment_claimed", "invoice", invoiceId, Map.of("invoiceNo", invoice.getInvoiceNo(),
                "amountPaise", form.amountPaise(), "mode", form.mode().name(), "reference", reference));
        return view(claim, invoice.getInvoiceNo());
    }

    /** The school's payments sent to Rapolus, newest first (the school's own, or one school's for the Super Admin). */
    @Transactional(readOnly = true)
    public List<ClaimView> claims() {
        TenantContext.require();
        List<SubscriptionPaymentClaim> list = claims.findTop50ByOrderByClaimedAtDesc();
        Map<UUID, String> numbers = new HashMap<>();
        for (SubscriptionPaymentClaim c : list) {
            numbers.computeIfAbsent(c.getInvoiceId(),
                    id -> invoices.findById(id).map(Invoice::getInvoiceNo).orElse(null));
        }
        return list.stream().map(c -> view(c, numbers.get(c.getInvoiceId()))).toList();
    }

    /** The Super Admin found the money in Rapolus's account: the payment is recorded on the invoice. */
    @Transactional
    public ClaimView confirm(UUID claimId, Actor by) {
        TenantContext.require();
        SubscriptionPaymentClaim claim = pending(claimId);
        billing.recordPayment(claim.getInvoiceId(), new PaymentForm(claim.getAmountPaise(), claim.getMode(),
                claim.getReference(), claim.getPaidOn()), by);
        claim.confirm(by);
        claims.saveAndFlush(claim);
        String invoiceNo = invoices.findById(claim.getInvoiceId()).map(Invoice::getInvoiceNo).orElse(null);
        audit.record(by, "invoice.payment_claim_confirmed", "invoice", claim.getInvoiceId(),
                Map.of("invoiceNo", String.valueOf(invoiceNo), "amountPaise", claim.getAmountPaise(),
                        "reference", claim.getReference()));
        return view(claim, invoiceNo);
    }

    /** The money is not in Rapolus's account (or the reference is wrong): the school sees the reason. */
    @Transactional
    public ClaimView reject(UUID claimId, RejectForm form, Actor by) {
        TenantContext.require();
        SubscriptionPaymentClaim claim = pending(claimId);
        String reason = form.reason().strip();
        claim.reject(reason, by);
        claims.saveAndFlush(claim);
        String invoiceNo = invoices.findById(claim.getInvoiceId()).map(Invoice::getInvoiceNo).orElse(null);
        audit.record(by, "invoice.payment_claim_rejected", "invoice", claim.getInvoiceId(),
                Map.of("invoiceNo", String.valueOf(invoiceNo), "amountPaise", claim.getAmountPaise(),
                        "reason", reason));
        return view(claim, invoiceNo);
    }

    private SubscriptionPaymentClaim pending(UUID claimId) {
        SubscriptionPaymentClaim claim = claims.lock(claimId).orElseThrow(() -> ApiException.notFound("Payment"));
        if (claim.getStatus() != SubscriptionPaymentClaim.Status.PENDING) {
            throw conflict("Already decided", "This payment was already "
                    + claim.getStatus().name().toLowerCase(java.util.Locale.ROOT) + ".");
        }
        return claim;
    }

    private static ClaimView view(SubscriptionPaymentClaim c, String invoiceNo) {
        return new ClaimView(c.getId(), c.getInvoiceId(), invoiceNo, c.getAmountPaise(), c.getMode(),
                c.getReference(), c.getPaidOn(), c.getNote(), c.getStatus().name(), c.getClaimedByName(),
                c.getClaimedAt(), c.getDecidedByName(), c.getDecidedAt(), c.getRejectReason());
    }

    private static ApiException conflict(String title, String detail) {
        return new ApiException(HttpStatus.CONFLICT, title, detail);
    }
}
