-- Invoices without GST. While Akshara is not registered for GST (akshara.billing.gst-registered = false) it may not
-- charge any, so an invoice is issued with tax_split 'NONE': no CGST, SGST or IGST, and the total is the taxable value.
-- Invoices already issued keep the tax they were issued with.
alter table billing.invoice drop constraint ck_invoice_tax;
alter table billing.invoice add constraint ck_invoice_tax check (
    (tax_split = 'CGST_SGST' and igst_paise = 0 and cgst_paise >= 0 and sgst_paise >= 0)
    or (tax_split = 'IGST' and cgst_paise = 0 and sgst_paise = 0 and igst_paise >= 0)
    or (tax_split = 'NONE' and cgst_paise = 0 and sgst_paise = 0 and igst_paise = 0));
