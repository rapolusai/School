-- WhatsApp credits the school can see coming, buy, and the wording of its messages.
--   1. whatsapp_settings.warned_level: the low-balance email already sent for the current balance (0 none, 1 under 50,
--      2 none left), so each warning goes once; adding messages resets it.
--   2. whatsapp_pack_order: a school asks to buy a pack of Rapolus WhatsApp messages; the Super Admin marks it paid
--      (with the payment reference) and the messages are added.
--   3. template_override: a school's own English wording for a message template (its own WhatsApp, email and the
--      in-app copy). Placeholders are checked by the API.
--   4. notifications.whatsapp_overview(): per school, its WhatsApp choice, balance, messages used since a time and
--      any pack it asked for, for the Super Admin, who works without a school selected (row-level security).

-- One version of each feature: a pack request is a row of whatsapp_pack_order (below), not V42's
-- whatsapp_settings.pack_requested_at, and the Super Admin's WhatsApp page reads whatsapp_overview (below), not V42's
-- platform.tenant_whatsapp_balances(). Neither was used in production.
drop function platform.tenant_whatsapp_balances();
alter table notifications.whatsapp_settings drop column pack_requested_at;

alter table notifications.whatsapp_settings add column warned_level smallint not null default 0;
alter table notifications.whatsapp_settings add constraint ck_whatsapp_settings_warned check (warned_level between 0 and 2);

create table notifications.whatsapp_pack_order (
    id                uuid primary key,
    tenant_id         uuid         not null references platform.tenant (id),
    messages          integer      not null,
    price_paise       bigint       not null,
    status            varchar(10)  not null,
    requested_by_name varchar(200) not null,
    requested_at      timestamptz  not null,
    decided_by_name   varchar(200),
    decided_at        timestamptz,
    reference         varchar(100),
    version           bigint       not null default 0,
    constraint ck_pack_order_messages check (messages between 1 and 1000000),
    constraint ck_pack_order_price check (price_paise >= 0),
    constraint ck_pack_order_status check (status in ('REQUESTED', 'PAID', 'CANCELLED')),
    constraint ck_pack_order_decided check ((status = 'REQUESTED') = (decided_at is null)),
    constraint ck_pack_order_paid check (status <> 'PAID' or reference is not null)
);
create unique index uq_pack_order_open on notifications.whatsapp_pack_order (tenant_id) where status = 'REQUESTED';
create index ix_pack_order_tenant on notifications.whatsapp_pack_order (tenant_id, requested_at desc);

create table notifications.template_override (
    id              uuid primary key,
    tenant_id       uuid          not null references platform.tenant (id),
    template_key    varchar(60)   not null,
    body            varchar(1000) not null,
    updated_by_name varchar(200)  not null,
    updated_at      timestamptz   not null,
    version         bigint        not null default 0,
    constraint uq_template_override unique (tenant_id, template_key),
    constraint ck_template_override_body check (char_length(btrim(body)) between 10 and 1000)
);

alter table notifications.whatsapp_pack_order enable row level security;
create policy tenant_isolation on notifications.whatsapp_pack_order
    using (tenant_id = platform.current_tenant_id())
    with check (tenant_id = platform.current_tenant_id());

alter table notifications.template_override enable row level security;
create policy tenant_isolation on notifications.template_override
    using (tenant_id = platform.current_tenant_id())
    with check (tenant_id = platform.current_tenant_id());

grant select, insert, update on notifications.whatsapp_pack_order to ${appRole};
grant select, insert, update, delete on notifications.template_override to ${appRole};

-- A school that never chose works as Rapolus WhatsApp with 100 free messages (WhatsAppSettings.FREE_MESSAGES).
-- "Used" counts WhatsApp messages that went out through Rapolus (sent or simulated), not the school's own WhatsApp.
create function notifications.whatsapp_overview(p_since timestamptz)
    returns table (tenant_id uuid, mode varchar, credits integer, used_since bigint, pack_id uuid,
                   pack_messages integer, pack_price_paise bigint, pack_requested_at timestamptz,
                   pack_requested_by varchar)
    language sql stable security definer
    set search_path = pg_catalog
as $$
    select t.id,
           coalesce(s.mode, 'RAPOLUS')::varchar,
           coalesce(s.credits, 100),
           (select count(*) from notifications.message m
             where m.tenant_id = t.id and m.channel = 'WHATSAPP' and m.status in ('SENT', 'SIMULATED')
               and coalesce(m.provider_ref, '') <> 'own-whatsapp' and m.sent_at >= p_since),
           p.id, p.messages, p.price_paise, p.requested_at, p.requested_by_name
    from platform.tenant t
    left join notifications.whatsapp_settings s on s.tenant_id = t.id
    left join notifications.whatsapp_pack_order p on p.tenant_id = t.id and p.status = 'REQUESTED'
$$;
revoke all on function notifications.whatsapp_overview(timestamptz) from public;
grant execute on function notifications.whatsapp_overview(timestamptz) to ${appRole};
