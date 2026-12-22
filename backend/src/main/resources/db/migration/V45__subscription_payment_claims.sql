-- Schools pay their Rapolus subscription by UPI or bank transfer straight to Rapolus's own account (owner decision
-- 2026-12-22: "A now, Razorpay later"). The school then tells Rapolus ("I have paid", with the UTR / UPI reference);
-- the Super Admin checks it against the bank statement and confirms it, which records the payment on the invoice,
-- or turns it down with a reason the school sees.

create table billing.payment_claim (
    id               uuid primary key,
    tenant_id        uuid         not null references platform.tenant (id),
    invoice_id       uuid         not null,
    amount_paise     bigint       not null,
    mode             varchar(13)  not null,
    reference        varchar(100) not null,
    paid_on          date         not null,
    note             varchar(300),
    status           varchar(9)   not null,
    claimed_by       uuid,
    claimed_by_name  varchar(200) not null,
    claimed_at       timestamptz  not null,
    decided_by_name  varchar(200),
    decided_at       timestamptz,
    reject_reason    varchar(300),
    version          bigint       not null default 0,
    constraint fk_payment_claim_invoice foreign key (tenant_id, invoice_id) references billing.invoice (tenant_id, id),
    constraint ck_billing_claim_mode check (mode in ('UPI', 'BANK_TRANSFER')),
    constraint ck_billing_claim_status check (status in ('PENDING', 'CONFIRMED', 'REJECTED')),
    constraint ck_billing_claim_amount check (amount_paise > 0),
    constraint ck_billing_claim_decision check (
        (status = 'PENDING' and decided_at is null and reject_reason is null)
        or (status = 'CONFIRMED' and decided_at is not null)
        or (status = 'REJECTED' and decided_at is not null and reject_reason is not null))
);

-- One reference counts once per school while a claim with it stands; one open claim per invoice at a time.
create unique index uq_billing_claim_reference on billing.payment_claim (tenant_id, mode, upper(reference))
    where status <> 'REJECTED';
create unique index uq_billing_claim_open on billing.payment_claim (invoice_id) where status = 'PENDING';
create index ix_billing_claim_tenant on billing.payment_claim (tenant_id, claimed_at desc);

alter table billing.payment_claim enable row level security;
create policy tenant_isolation on billing.payment_claim
    using (tenant_id = platform.current_tenant_id())
    with check (tenant_id = platform.current_tenant_id());

grant select, insert on billing.payment_claim to ${appRole};
grant update (status, decided_by_name, decided_at, reject_reason, version) on billing.payment_claim to ${appRole};

-- Schools with payments waiting for the Super Admin: how many and since when (no amounts, references or names).
create function billing.pending_payment_claims()
    returns table (tenant_id uuid, pending bigint, oldest timestamptz)
    language sql stable security definer
    set search_path = pg_catalog
as $$
    select c.tenant_id, count(*), min(c.claimed_at)
    from billing.payment_claim c
    where c.status = 'PENDING'
    group by c.tenant_id
$$;
revoke all on function billing.pending_payment_claims() from public;
grant execute on function billing.pending_payment_claims() to ${appRole};
