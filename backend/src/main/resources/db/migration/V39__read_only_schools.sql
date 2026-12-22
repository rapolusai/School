-- A school whose subscription lapsed (trial or invoice unpaid past the grace period, or a cancelled subscription that
-- ended) becomes READ_ONLY instead of being locked out: everyone can still sign in and see the school's records, but
-- nothing can be changed until the subscription is paid. SUSPENDED stays for the Super Admin's own suspension.
alter table platform.tenant drop constraint ck_tenant_status;
alter table platform.tenant add constraint ck_tenant_status
    check (status in ('TRIAL', 'ACTIVE', 'PAST_DUE', 'READ_ONLY', 'SUSPENDED'));

alter table billing.subscription drop constraint ck_subscription_suspension;
alter table billing.subscription add constraint ck_subscription_suspension check (
    (suspended_at is null and suspension_reason is null and status_before_suspension is null)
    or (suspended_at is not null and suspension_reason is not null
        and status_before_suspension in ('TRIAL', 'ACTIVE', 'PAST_DUE', 'READ_ONLY')));
