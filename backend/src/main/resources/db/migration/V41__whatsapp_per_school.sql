-- Each school chooses how WhatsApp messages go:
--   OFF      nothing goes on WhatsApp;
--   OWN      the school sends them itself from its own WhatsApp: they wait in the app's WhatsApp outbox, where staff
--            open each one in WhatsApp with one tap (free);
--   RAPOLUS  Rapolus sends them from the company's WhatsApp Business number, counted against the school's message
--            balance (paid packs; every school starts with 100 free messages).
-- A school without a row works as RAPOLUS with the 100 free messages.
create table notifications.whatsapp_settings (
    id          uuid primary key,
    tenant_id   uuid        not null references platform.tenant (id),
    mode        varchar(8)  not null,
    credits     integer     not null,
    created_at  timestamptz not null,
    updated_at  timestamptz not null,
    version     bigint      not null default 0,
    constraint uq_whatsapp_settings_tenant unique (tenant_id),
    constraint ck_whatsapp_settings_mode check (mode in ('OFF', 'OWN', 'RAPOLUS')),
    constraint ck_whatsapp_settings_credits check (credits >= 0)
);

alter table notifications.whatsapp_settings enable row level security;
create policy tenant_isolation on notifications.whatsapp_settings
    using (tenant_id = platform.current_tenant_id())
    with check (tenant_id = platform.current_tenant_id());

grant select, insert, update on notifications.whatsapp_settings to ${appRole};
