-- School fees go straight to the school: parents pay by cash at the counter, or by UPI / bank transfer to the
-- school's own UPI ID or bank account (never to Rapolus). A parent who paid that way tells the school ("I have
-- paid", with the UPI or bank reference); the accountant checks it against the school's bank and confirms it, which
-- issues the receipt, or turns it down with a reason.

create table fees.payment_settings (
    id                  uuid primary key,
    tenant_id           uuid         not null references platform.tenant (id),
    upi_id              varchar(100),
    upi_name            varchar(100),
    bank_account_name   varchar(100),
    bank_name           varchar(100),
    bank_account_number varchar(30),
    bank_ifsc           varchar(11),
    note                varchar(300),
    created_at          timestamptz  not null,
    updated_at          timestamptz  not null,
    version             bigint       not null default 0,
    constraint uq_payment_settings_tenant unique (tenant_id),
    constraint ck_payment_settings_upi check (upi_id is null or upi_id ~ '^[A-Za-z0-9._-]{2,200}@[A-Za-z][A-Za-z0-9.-]{1,63}$'),
    constraint ck_payment_settings_ifsc check (bank_ifsc is null or bank_ifsc ~ '^[A-Z]{4}0[A-Z0-9]{6}$'),
    constraint ck_payment_settings_account check (bank_account_number is null or bank_account_number ~ '^[0-9]{6,18}$')
);

create table fees.payment_claim (
    id               uuid primary key,
    tenant_id        uuid         not null references platform.tenant (id),
    student_id       uuid         not null,
    amount_paise     bigint       not null,
    mode             varchar(13)  not null,
    reference        varchar(100) not null,
    paid_on          date         not null,
    note             varchar(300),
    status           varchar(9)   not null,
    claimed_by       uuid,
    claimed_by_name  varchar(200),
    claimed_at       timestamptz  not null,
    decided_by       uuid,
    decided_by_name  varchar(200),
    decided_at       timestamptz,
    reject_reason    varchar(300),
    receipt_id       uuid,
    version          bigint       not null default 0,
    constraint ck_payment_claim_mode check (mode in ('UPI', 'BANK_TRANSFER')),
    constraint ck_payment_claim_status check (status in ('PENDING', 'CONFIRMED', 'REJECTED')),
    constraint ck_payment_claim_amount check (amount_paise > 0),
    constraint ck_payment_claim_decision check (
        (status = 'PENDING' and decided_at is null and receipt_id is null and reject_reason is null)
        or (status = 'CONFIRMED' and decided_at is not null and receipt_id is not null)
        or (status = 'REJECTED' and decided_at is not null and reject_reason is not null))
);

-- One reference counts once: the same UPI or bank reference cannot be claimed twice while a claim with it stands.
create unique index uq_payment_claim_reference on fees.payment_claim (tenant_id, mode, upper(reference))
    where status <> 'REJECTED';
create index ix_payment_claim_status on fees.payment_claim (tenant_id, status, claimed_at);
create index ix_payment_claim_student on fees.payment_claim (tenant_id, student_id, claimed_at);

alter table fees.payment_settings enable row level security;
create policy tenant_isolation on fees.payment_settings
    using (tenant_id = platform.current_tenant_id())
    with check (tenant_id = platform.current_tenant_id());

alter table fees.payment_claim enable row level security;
create policy tenant_isolation on fees.payment_claim
    using (tenant_id = platform.current_tenant_id())
    with check (tenant_id = platform.current_tenant_id());

grant select, insert, update on fees.payment_settings, fees.payment_claim to ${appRole};
