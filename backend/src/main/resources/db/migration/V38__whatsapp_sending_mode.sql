-- WhatsApp sending mode per school (see WhatsAppMode): OFF, OWN_PHONE (staff send each message from their own phone
-- through a wa.me link) or AUTOMATIC (the WhatsApp Business API). Null until the school chooses; the platform default
-- (akshara.notifications.whatsapp-default-mode, Own phone) applies until then, so existing schools start in Own phone.
alter table notifications.settings add column whatsapp_mode varchar(20);
alter table notifications.settings add constraint ck_settings_whatsapp_mode
    check (whatsapp_mode is null or whatsapp_mode in ('OFF', 'OWN_PHONE', 'AUTOMATIC'));

-- READY: waiting on the "Send from your phone" page. sent_by_*: who sent it from their phone.
alter table notifications.message drop constraint ck_message_status;
alter table notifications.message add constraint ck_message_status
    check (status in ('QUEUED', 'SENT', 'FAILED', 'SIMULATED', 'SKIPPED', 'READY'));
alter table notifications.message add column sent_by_id uuid;
alter table notifications.message add column sent_by_name varchar(200);
alter table notifications.message add constraint fk_message_sent_by
    foreign key (tenant_id, sent_by_id) references identity.user_account (tenant_id, id) on delete set null (sent_by_id);
create index ix_message_ready on notifications.message (tenant_id, created_at) where status = 'READY';

-- The Super Admin's school list shows each school's choice (null: not chosen) without reading any other settings.
create function notifications.tenant_whatsapp_modes()
    returns table (tenant_id uuid, whatsapp_mode varchar)
    language sql stable security definer
    set search_path = pg_catalog
as $$ select s.tenant_id, s.whatsapp_mode from notifications.settings s where s.whatsapp_mode is not null $$;

revoke all on function notifications.tenant_whatsapp_modes() from public;
grant execute on function notifications.tenant_whatsapp_modes() to ${appRole};

-- ---------------------------------------------------------------- new permission for schools that already exist

-- messages.send: the "Send from your phone" page. New schools get it from RoleCatalog; existing schools keep their
-- stored roles, so append it to the matching built-in roles once. Idempotent.
update identity.role
set permissions = array_append(permissions, 'messages.send')
where system_role
  and code in ('SCHOOL_ADMIN', 'PRINCIPAL', 'ACCOUNTANT', 'FRONT_OFFICE')
  and not ('messages.send' = any (permissions));
