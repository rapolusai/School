package com.akshara.billing;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.akshara.billing.BillingForms.CancelForm;
import com.akshara.billing.BillingForms.DetailsForm;
import com.akshara.billing.BillingForms.PlanForm;
import com.akshara.billing.BillingForms.SandboxForm;
import com.akshara.billing.BillingForms.VerifyForm;
import com.akshara.billing.BillingViews.InvoiceCheckoutResult;
import com.akshara.billing.BillingViews.InvoiceOrderView;
import com.akshara.billing.BillingViews.InvoiceView;
import com.akshara.billing.BillingViews.Notice;
import com.akshara.billing.BillingViews.PlanAccessView;
import com.akshara.billing.BillingViews.PlanChangeQuote;
import com.akshara.billing.BillingViews.SandboxInvoiceCheckout;
import com.akshara.billing.BillingViews.SchoolBilling;
import com.akshara.platform.Plan;

/**
 * A school's own billing with Rapolus: its plan, trial, subscription and invoices (billing.read, School Admins), its
 * billing details (also settings.manage), and paying an open invoice online through Rapolus's payment gateway (also
 * settings.manage). Payments that reach Akshara's bank account outside the app are still recorded by the Super Admin.
 */
@RestController
@RequestMapping("/api/billing")
public class SchoolBillingController {

    static final String READ = "hasAuthority('billing.read')";
    static final String MANAGE = "hasAuthority('billing.read') and hasAuthority('settings.manage')";

    private final BillingAccounts accounts;
    private final BillingService billing;
    private final OnlineInvoicePayments online;
    private final PlanLimits limits;
    private final PlanChanges planChanges;
    private final SubscriptionPayments payments;

    SchoolBillingController(BillingAccounts accounts, BillingService billing, OnlineInvoicePayments online,
            PlanLimits limits, PlanChanges planChanges, SubscriptionPayments payments) {
        this.payments = payments;
        this.accounts = accounts;
        this.billing = billing;
        this.online = online;
        this.limits = limits;
        this.planChanges = planChanges;
    }

    /** What the school's plan allows now (any signed-in member of the school: the web app's menu uses it). */
    @GetMapping("/plan-access")
    @PreAuthorize("isAuthenticated()")
    public PlanAccessView planAccess() {
        return limits.current();
    }

    @GetMapping
    @PreAuthorize(READ)
    public SchoolBilling billing() {
        return accounts.schoolBilling();
    }

    @GetMapping("/notice")
    @PreAuthorize(READ)
    public Notice notice() {
        return accounts.notice();
    }

    @GetMapping("/invoices/{id}")
    @PreAuthorize(READ)
    public InvoiceView invoice(@PathVariable UUID id) {
        return accounts.invoice(id);
    }

    @PutMapping("/details")
    @PreAuthorize(MANAGE)
    public SchoolBilling details(@Valid @RequestBody DetailsForm request) {
        return billing.updateOwnDetails(request);
    }

    // ------------------------------------------------------------------ changing the plan

    /** What changing to the plan would do now, and cost (nothing changes). */
    @GetMapping("/plan/quote")
    @PreAuthorize(MANAGE)
    public PlanChangeQuote quote(@RequestParam Plan plan) {
        return planChanges.quote(plan);
    }

    /** Upgrade at once (with a prorated invoice), downgrade at the next renewal, or keep the plan. */
    @PostMapping("/plan")
    @PreAuthorize(MANAGE)
    public SchoolBilling changePlan(@Valid @RequestBody PlanForm request) {
        return planChanges.change(request.plan());
    }

    /** Withdraws a scheduled downgrade. */
    @DeleteMapping("/plan/pending")
    @PreAuthorize(MANAGE)
    public SchoolBilling withdrawDowngrade() {
        return planChanges.withdrawDowngrade();
    }

    /** Cancels at the end of the current period. */
    @PostMapping("/cancel")
    @PreAuthorize(MANAGE)
    public SchoolBilling cancel(@Valid @RequestBody(required = false) CancelForm request) {
        return planChanges.cancel(request == null ? null : request.reason());
    }

    /** Takes a cancellation back. */
    @PostMapping("/resume")
    @PreAuthorize(MANAGE)
    public SchoolBilling resume() {
        return planChanges.resume();
    }

    // ------------------------------------------------------------------ paying Rapolus by UPI or bank transfer

    /** Where to pay Rapolus (null when not set up) and the payments the school has sent. */
    @GetMapping("/payments")
    @PreAuthorize(READ)
    public DirectPayments directPayments() {
        return new DirectPayments(payments.payTo(), payments.claims());
    }

    /** "I have paid": the UTR / UPI reference of money the school sent to Rapolus for the invoice. */
    @PostMapping("/invoices/{id}/claims")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    public SubscriptionPayments.ClaimView claim(@PathVariable UUID id,
            @Valid @RequestBody SubscriptionPayments.ClaimForm request) {
        return payments.claim(id, request);
    }

    public record DirectPayments(SubscriptionPayments.PayTo payTo, List<SubscriptionPayments.ClaimView> claims) {
    }

    // ------------------------------------------------------------------ paying an invoice online

    /** Starts (or reuses) an online payment of the invoice's whole balance. */
    @PostMapping("/invoices/{id}/orders")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    public InvoiceOrderView pay(@PathVariable UUID id) {
        return online.createOrder(id);
    }

    @GetMapping("/orders/{orderId}")
    @PreAuthorize(MANAGE)
    public InvoiceOrderView order(@PathVariable UUID orderId) {
        return online.order(orderId);
    }

    /** Records the payment the gateway's checkout reported, after checking its signature. */
    @PostMapping("/orders/{orderId}/verify")
    @PreAuthorize(MANAGE)
    public InvoiceView verify(@PathVariable UUID orderId, @Valid @RequestBody VerifyForm request) {
        return online.verify(orderId, request);
    }

    /** The sandbox gateway's checkout page (no money moves). */
    @GetMapping("/sandbox/orders/{gatewayOrderId}")
    @PreAuthorize(MANAGE)
    public SandboxInvoiceCheckout sandboxCheckout(@PathVariable String gatewayOrderId) {
        return online.sandboxCheckout(gatewayOrderId);
    }

    @PostMapping("/sandbox/orders/{gatewayOrderId}/complete")
    @PreAuthorize(MANAGE)
    public InvoiceCheckoutResult sandboxComplete(@PathVariable String gatewayOrderId,
            @Valid @RequestBody SandboxForm request) {
        return online.completeSandbox(gatewayOrderId, request.outcome());
    }
}
