-- Akshara is not registered for GST yet. Invoices issued while it is not registered add no GST and show no seller
-- GSTIN; this records which kind each invoice is, so it always prints as it was issued. Earlier invoices charged GST.
alter table billing.invoice add column gst_charged boolean not null default true;
