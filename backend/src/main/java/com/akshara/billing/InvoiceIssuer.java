package com.akshara.billing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.persistence.EntityManager;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import com.akshara.audit.AuditService;
import com.akshara.audit.AuditService.Actor;
import com.akshara.platform.Plan;
import com.akshara.platform.TenantView;
import com.akshara.shared.TenantContext;

/**
 * Issues GST invoices for a school's subscription, with Rapolus's gap-free invoice numbers: one series per financial
 * year (April to March, India) across all schools, because Akshara is the one seller. Runs inside the caller's
 * transaction, as the school, so the invoice row is checked by row-level security and the audit entry lands in the
 * school's trail.
 */
@Component
class InvoiceIssuer {

    private final InvoiceRepository invoices;
    private final BillingProperties properties;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final EntityManager entityManager;

    InvoiceIssuer(InvoiceRepository invoices, BillingProperties properties, AuditService audit,
            ApplicationEventPublisher events, EntityManager entityManager) {
        this.invoices = invoices;
        this.properties = properties;
        this.audit = audit;
        this.events = events;
        this.entityManager = entityManager;
    }

    /**
     * The invoice for the subscription's current period at the school's plan, cycle and billed students, dated today.
     * Due {@code paymentTermsDays} after today, or on the period's first day if that is later. The caller has locked the
     * subscription and checked the school's billing state and the plan's student limit, in its transaction.
     */
    Invoice issue(Subscription subscription, TenantView school, Actor by) {
        return issue(subscription, school, by, BillingDay.today());
    }

    /** As {@link #issue(Subscription, TenantView, Actor)}, dated {@code today} (the renewal job's day). */
    Invoice issue(Subscription subscription, TenantView school, Actor by, LocalDate today) {
        TenantContext.require();
        String financialYear = GstMath.financialYear(today);
        // The price of the school's slab for one period: one amount, printed as the invoice's rate and line total.
        long unit = PlanCatalog.of(school.plan()).pricePaise(subscription.getBilledStudents(),
                subscription.getBillingCycle());
        long taxable = unit;
        BillingProperties.Seller seller = properties.seller();
        GstMath.Tax tax = properties.tax(taxable, subscription.getStateCode());
        LocalDate due = today.plusDays(properties.paymentTermsDays());
        if (subscription.getPeriodStart().isAfter(due)) {
            due = subscription.getPeriodStart();
        }
        String buyerName = subscription.getLegalName() != null ? subscription.getLegalName() : school.name();
        int seq = nextSeq(financialYear);
        Invoice invoice = invoices.saveAndFlush(new Invoice(new Invoice.Issue(
                GstMath.invoiceNo(properties.invoicePrefix(), financialYear, seq), financialYear, seq, today, due,
                school.plan(), subscription.getBillingCycle(), subscription.getPeriodStart(),
                subscription.getPeriodEnd(), subscription.getBilledStudents(), unit, tax, properties.sacCode(), seller,
                buyerName, subscription.getBillingAddress(), subscription.getStateCode(), subscription.getGstin(),
                by.name(), Invoice.PERIOD, null)));

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("invoiceNo", invoice.getInvoiceNo());
        details.put("plan", school.plan().name());
        details.put("billingCycle", subscription.getBillingCycle().name());
        details.put("billedStudents", subscription.getBilledStudents());
        details.put("periodStart", subscription.getPeriodStart().toString());
        details.put("periodEnd", subscription.getPeriodEnd().toString());
        details.put("totalPaise", invoice.getTotalPaise());
        audit.record(by, "invoice.issued", "invoice", invoice.getId(), details);
        events.publishEvent(new SubscriptionInvoiceIssued(school.id(), invoice.getId(), invoice.getInvoiceNo(),
                invoice.getTotalPaise(), invoice.getDueDate()));
        return invoice;
    }

    /**
     * The invoice for an upgrade from {@code from} to the school's (new) plan during the current period: the
     * difference between the two plans' prices for one period of the cycle at the billed students, prorated by day for
     * what is left of the period ({@code remainingDays} of {@code periodDays}, today included) and rounded half up to
     * whole paise, plus GST like any invoice. Its period runs from today (or the period's first
     * day, if later) to the period's end. Dated {@code today}, due {@code paymentTermsDays} later.
     */
    Invoice issueUpgrade(Subscription subscription, TenantView school, Plan from, Actor by, LocalDate today) {
        TenantContext.require();
        Proration proration = Proration.of(subscription, from, school.plan(), today);
        String financialYear = GstMath.financialYear(today);
        long taxable = proration.amountPaise();
        BillingProperties.Seller seller = properties.seller();
        GstMath.Tax tax = properties.tax(taxable, subscription.getStateCode());
        LocalDate due = today.plusDays(properties.paymentTermsDays());
        String buyerName = subscription.getLegalName() != null ? subscription.getLegalName() : school.name();
        int seq = nextSeq(financialYear);
        Invoice invoice = invoices.saveAndFlush(new Invoice(new Invoice.Issue(
                GstMath.invoiceNo(properties.invoicePrefix(), financialYear, seq), financialYear, seq, today, due,
                school.plan(), subscription.getBillingCycle(), proration.from(), subscription.getPeriodEnd(),
                subscription.getBilledStudents(), proration.amountPaise(), tax, properties.sacCode(), seller,
                buyerName, subscription.getBillingAddress(), subscription.getStateCode(), subscription.getGstin(),
                by.name(), Invoice.UPGRADE, from)));

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("invoiceNo", invoice.getInvoiceNo());
        details.put("kind", Invoice.UPGRADE);
        details.put("plan", school.plan().name());
        details.put("previousPlan", from.name());
        details.put("billingCycle", subscription.getBillingCycle().name());
        details.put("billedStudents", subscription.getBilledStudents());
        details.put("periodStart", proration.from().toString());
        details.put("periodEnd", subscription.getPeriodEnd().toString());
        details.put("remainingDays", proration.remainingDays());
        details.put("periodDays", proration.periodDays());
        details.put("totalPaise", invoice.getTotalPaise());
        audit.record(by, "invoice.issued", "invoice", invoice.getId(), details);
        events.publishEvent(new SubscriptionInvoiceIssued(school.id(), invoice.getId(), invoice.getInvoiceNo(),
                invoice.getTotalPaise(), invoice.getDueDate()));
        return invoice;
    }

    /**
     * What an upgrade costs for the rest of the current period at the billed students: from {@code from} (today, or
     * the period's first day if later) to the period's end, {@code remainingDays} of the period's {@code periodDays}.
     */
    record Proration(LocalDate from, long remainingDays, long periodDays, long amountPaise) {

        static Proration of(Subscription subscription, Plan fromPlan, Plan toPlan, LocalDate today) {
            BillingCycle cycle = subscription.getBillingCycle();
            LocalDate start = subscription.getPeriodStart();
            LocalDate end = subscription.getPeriodEnd();
            LocalDate from = today.isAfter(start) ? today : start;
            long periodDays = ChronoUnit.DAYS.between(start, end) + 1;
            long remaining = Math.max(0, ChronoUnit.DAYS.between(from, end) + 1);
            int students = subscription.getBilledStudents();
            long difference = PlanCatalog.of(toPlan).pricePaise(students, cycle)
                    - PlanCatalog.of(fromPlan).pricePaise(students, cycle);
            long unit = difference <= 0 || remaining == 0 ? 0
                    : BigDecimal.valueOf(difference).multiply(BigDecimal.valueOf(remaining))
                            .divide(BigDecimal.valueOf(periodDays), 0, RoundingMode.HALF_UP)
                            .longValueExact();
            return new Proration(from, remaining, periodDays, unit);
        }
    }

    /**
     * The next number of the financial year. The counter row is locked FOR UPDATE until the transaction ends, so
     * concurrent invoices get consecutive numbers, and an invoice that rolls back gives its number back.
     */
    private int nextSeq(String financialYear) {
        entityManager.createNativeQuery("insert into billing.invoice_counter (financial_year, last_seq, updated_at) "
                + "values (?1, 0, now()) on conflict (financial_year) do nothing")
                .setParameter(1, financialYear).executeUpdate();
        Number last = (Number) entityManager.createNativeQuery("select last_seq from billing.invoice_counter "
                + "where financial_year = ?1 for update")
                .setParameter(1, financialYear).getSingleResult();
        int next = last.intValue() + 1;
        entityManager.createNativeQuery("update billing.invoice_counter set last_seq = ?2, updated_at = now() "
                + "where financial_year = ?1")
                .setParameter(1, financialYear).setParameter(2, next).executeUpdate();
        return next;
    }
}
