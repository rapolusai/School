package com.akshara.fees;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.akshara.audit.AuditService;
import com.akshara.audit.AuditService.Actor;
import com.akshara.fees.FeeForms.PaymentForm;
import com.akshara.fees.FeeViews.ReceiptView;
import com.akshara.shared.ApiException;
import com.akshara.shared.TenantContext;

/**
 * School fees paid straight to the school, never to Rapolus: the school's own UPI ID and bank account, shown to
 * parents, and the parents' "I have paid" claims that the accountant confirms (issuing the receipt) or turns down.
 * Online card payment through a gateway is offered only when the API's fee gateway is on ({@code PAYMENTS_GATEWAY});
 * with "off" parents pay the school directly.
 */
@Service
public class DirectPayments {

    static final Pattern UPI = Pattern.compile("^[A-Za-z0-9._-]{2,200}@[A-Za-z][A-Za-z0-9.-]{1,63}$");
    static final Pattern IFSC = Pattern.compile("^[A-Z]{4}0[A-Z0-9]{6}$");
    static final Pattern ACCOUNT = Pattern.compile("^[0-9]{6,18}$");

    /** The fee gateway setting that switches online card payment off. */
    static final String OFF = "off";

    // ------------------------------------------------------------------ forms and views

    public record SettingsForm(@Size(max = 100) String upiId, @Size(max = 100) String upiName,
            @Size(max = 100) String bankAccountName, @Size(max = 100) String bankName,
            @Size(max = 30) String bankAccountNumber, @Size(max = 11) String bankIfsc, @Size(max = 300) String note) {
    }

    public record SettingsView(String upiId, String upiName, String bankAccountName, String bankName,
            String bankAccountNumber, String bankIfsc, String note, boolean onlineGateway) {
    }

    /** What a parent sees under "Pay the school": the online button only with the gateway on. */
    public record PayOptions(boolean online, String upiId, String upiName, String bankAccountName, String bankName,
            String bankAccountNumber, String bankIfsc, String note) {
    }

    public record ClaimForm(@NotNull @Min(100) @Max(FeeForms.MAX_AMOUNT_PAISE) Long amountPaise,
            @NotNull PaymentMode mode, @NotNull @Size(min = 4, max = 100) String reference, @NotNull LocalDate paidOn,
            @Size(max = 300) String note) {
    }

    public record RejectForm(@NotNull @Size(min = 3, max = 300) String reason) {
    }

    public record ClaimView(UUID id, UUID studentId, String studentName, String classLabel, String admissionNo,
            long amountPaise, PaymentMode mode, String reference, LocalDate paidOn, String note, String status,
            String claimedByName, Instant claimedAt, String decidedByName, Instant decidedAt, String rejectReason,
            UUID receiptId, String receiptNo) {
    }

    // ------------------------------------------------------------------

    private final PaymentSettingsRepository settings;
    private final PaymentClaimRepository claims;
    private final FeePaymentService payments;
    private final FeeDuesService dues;
    private final StudentRoster roster;
    private final ReceiptRepository receipts;
    private final PaymentProperties properties;
    private final AuditService audit;

    DirectPayments(PaymentSettingsRepository settings, PaymentClaimRepository claims, FeePaymentService payments,
            FeeDuesService dues, StudentRoster roster, ReceiptRepository receipts, PaymentProperties properties,
            AuditService audit) {
        this.settings = settings;
        this.claims = claims;
        this.payments = payments;
        this.dues = dues;
        this.roster = roster;
        this.receipts = receipts;
        this.properties = properties;
        this.audit = audit;
    }

    /** Whether parents may pay online through the fee gateway. */
    public boolean onlineGateway() {
        return !OFF.equalsIgnoreCase(properties.gateway());
    }

    // ------------------------------------------------------------------ settings

    @Transactional(readOnly = true)
    public SettingsView settings() {
        TenantContext.require();
        PaymentSettings s = settings.findFirstBy().orElse(null);
        if (s == null) {
            return new SettingsView(null, null, null, null, null, null, null, onlineGateway());
        }
        return new SettingsView(s.getUpiId(), s.getUpiName(), s.getBankAccountName(), s.getBankName(),
                s.getBankAccountNumber(), s.getBankIfsc(), s.getNote(), onlineGateway());
    }

    @Transactional
    public SettingsView saveSettings(SettingsForm form) {
        TenantContext.require();
        String upiId = Fees.blankToNull(form.upiId());
        String upiName = Fees.blankToNull(form.upiName());
        String accountName = Fees.blankToNull(form.bankAccountName());
        String bankName = Fees.blankToNull(form.bankName());
        String account = form.bankAccountNumber() == null ? null
                : Fees.blankToNull(form.bankAccountNumber().replaceAll("\\s", ""));
        String ifsc = form.bankIfsc() == null ? null : Fees.blankToNull(form.bankIfsc().toUpperCase());
        if (upiId != null && !UPI.matcher(upiId).matches()) {
            throw ApiException.badRequest("Enter the school's UPI ID, like schoolname@okicici.", "upiId");
        }
        if (upiId != null && upiName == null) {
            throw ApiException.badRequest("Enter the name the UPI ID is registered in.", "upiName");
        }
        boolean anyBank = accountName != null || bankName != null || account != null || ifsc != null;
        if (anyBank) {
            if (accountName == null) {
                throw ApiException.badRequest("Enter the account holder's name.", "bankAccountName");
            }
            if (account == null || !ACCOUNT.matcher(account).matches()) {
                throw ApiException.badRequest("Enter the account number: 6 to 18 digits.", "bankAccountNumber");
            }
            if (ifsc == null || !IFSC.matcher(ifsc).matches()) {
                throw ApiException.badRequest("Enter the 11-character IFSC, like SBIN0001234.", "bankIfsc");
            }
        }
        PaymentSettings s = settings.findFirstBy().orElseGet(PaymentSettings::create);
        s.apply(upiId, upiName, accountName, bankName, account, ifsc, Fees.blankToNull(form.note()));
        settings.saveAndFlush(s);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("upi", upiId != null);
        details.put("bankAccount", account == null ? false : "••••" + account.substring(account.length() - 4));
        audit.record("fees.payment_settings_changed", "payment_settings", s.getId(), details);
        return settings();
    }

    /** For a parent paying their own child's fees (the caller checks the child is theirs). */
    @Transactional(readOnly = true)
    public PayOptions payOptions() {
        SettingsView s = settings();
        return new PayOptions(onlineGateway(), s.upiId(), s.upiName(), s.bankAccountName(), s.bankName(),
                s.bankAccountNumber(), s.bankIfsc(), s.note());
    }

    // ------------------------------------------------------------------ claims

    /** A parent tells the school they paid by UPI or bank transfer. */
    @Transactional
    public ClaimView claim(UUID studentId, ClaimForm form, Actor by) {
        TenantContext.require();
        if (form.mode() != PaymentMode.UPI && form.mode() != PaymentMode.BANK_TRANSFER) {
            throw ApiException.badRequest("Choose UPI or bank transfer.", "mode");
        }
        SettingsView s = settings();
        if (form.mode() == PaymentMode.UPI && s.upiId() == null
                || form.mode() == PaymentMode.BANK_TRANSFER && s.bankAccountNumber() == null) {
            throw ApiException.badRequest("The school does not take fees this way yet.", "mode");
        }
        LocalDate today = SchoolDay.today();
        if (form.paidOn().isAfter(today) || form.paidOn().isBefore(today.minusDays(60))) {
            throw ApiException.badRequest("Enter the day you paid: today or within the last 60 days.", "paidOn");
        }
        String reference = form.reference().strip().replaceAll("\\s+", "");
        if (reference.length() < 4) {
            throw ApiException.badRequest("Enter the UPI or bank reference number of the payment.", "reference");
        }
        long payable = dues.studentFees(studentId).totals().balancePaise();
        if (payable <= 0) {
            throw Fees.conflict("Nothing due", "Nothing is due from this student.");
        }
        if (form.amountPaise() > payable) {
            throw ApiException.badRequest("This is more than the " + Fees.rupees(payable) + " due.", "amountPaise");
        }
        if (claims.referenceTaken(form.mode(), reference)) {
            throw new ApiException(org.springframework.http.HttpStatus.CONFLICT, "Already sent",
                    "A payment with this reference has already been sent to the school.",
                    Map.of("reference", "A payment with this reference has already been sent to the school."));
        }
        PaymentClaim claim = new PaymentClaim(studentId, form.amountPaise(), form.mode(), reference, form.paidOn(),
                Fees.blankToNull(form.note()), by);
        try {
            claims.saveAndFlush(claim);
        } catch (DataIntegrityViolationException e) {
            throw Fees.conflict("Already sent", "A payment with this reference has already been sent to the school.");
        }
        audit.record(by, "fees.payment_claimed", "payment_claim", claim.getId(), Map.of("amountPaise",
                form.amountPaise(), "mode", form.mode().name(), "student", roster.student(studentId).fullName()));
        return view(claim);
    }

    @Transactional(readOnly = true)
    public List<ClaimView> claimsOf(UUID studentId) {
        TenantContext.require();
        return claims.findTop50ByStudentIdOrderByClaimedAtDesc(studentId).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<ClaimView> list(boolean pendingOnly) {
        TenantContext.require();
        return (pendingOnly ? claims.findTop200ByStatusOrderByClaimedAtAsc(PaymentClaim.Status.PENDING)
                : claims.findTop200ByOrderByClaimedAtDesc()).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public long pendingCount() {
        TenantContext.require();
        return claims.countPending();
    }

    /** The accountant found the money in the school's account: the receipt is issued for the day it was paid. */
    @Transactional
    public ClaimView confirm(UUID claimId, Actor actor) {
        TenantContext.require();
        Actor by = Fees.actor(actor);
        PaymentClaim claim = pending(claimId);
        ReceiptView receipt = payments.recordCounterPayment(claim.getStudentId(),
                new PaymentForm(claim.getAmountPaise(), claim.getMode(), null, null, claim.getReference(), null,
                        true, "Paid to the school's " + (claim.getMode() == PaymentMode.UPI ? "UPI" : "bank account")
                                + " by " + claim.getClaimedByName()),
                claim.getPaidOn(), null, by);
        claim.confirm(receipt.id(), by);
        claims.saveAndFlush(claim);
        audit.record(by, "fees.payment_claim_confirmed", "payment_claim", claim.getId(),
                Map.of("receiptNo", receipt.receiptNo(), "amountPaise", claim.getAmountPaise()));
        return view(claim);
    }

    @Transactional
    public ClaimView reject(UUID claimId, RejectForm form, Actor actor) {
        TenantContext.require();
        Actor by = Fees.actor(actor);
        PaymentClaim claim = pending(claimId);
        String reason = form.reason().strip();
        claim.reject(reason, by);
        claims.saveAndFlush(claim);
        audit.record(by, "fees.payment_claim_rejected", "payment_claim", claim.getId(),
                Map.of("reason", reason, "amountPaise", claim.getAmountPaise()));
        return view(claim);
    }

    private PaymentClaim pending(UUID claimId) {
        PaymentClaim claim = claims.lock(claimId).orElseThrow(() -> ApiException.notFound("Payment"));
        if (claim.getStatus() != PaymentClaim.Status.PENDING) {
            throw Fees.conflict("Already decided", "This payment was already "
                    + claim.getStatus().name().toLowerCase() + ".");
        }
        return claim;
    }

    private ClaimView view(PaymentClaim c) {
        StudentRoster.Entry s = roster.student(c.getStudentId());
        String receiptNo = c.getReceiptId() == null ? null
                : receipts.findById(c.getReceiptId()).map(Receipt::getReceiptNo).orElse(null);
        return new ClaimView(c.getId(), c.getStudentId(), s.fullName(), s.classLabel(), s.admissionNo(),
                c.getAmountPaise(), c.getMode(), c.getReference(), c.getPaidOn(), c.getNote(), c.getStatus().name(),
                c.getClaimedByName(), c.getClaimedAt(), c.getDecidedByName(), c.getDecidedAt(), c.getRejectReason(),
                c.getReceiptId(), receiptNo);
    }
}
