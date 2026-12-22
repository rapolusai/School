-- The Super Admin's school list shows each school's WhatsApp choice and Rapolus message balance without reading
-- any school's rows directly (row-level security stays on for the runtime role). Schools without a row use the
-- defaults (Rapolus WhatsApp, 100 free messages); the API fills those in.
-- A school admin can ask Rapolus for a message pack; the Super Admin sees the request in the schools list and it
-- clears when a pack is added.
alter table notifications.whatsapp_settings add column pack_requested_at timestamptz;

create function platform.tenant_whatsapp_balances()
    returns table (tenant_id uuid, mode varchar, credits integer, pack_requested_at timestamptz)
    language sql stable security definer
    set search_path = pg_catalog
as $$ select s.tenant_id, s.mode, s.credits, s.pack_requested_at from notifications.whatsapp_settings s $$;

revoke all on function platform.tenant_whatsapp_balances() from public;
grant execute on function platform.tenant_whatsapp_balances() to ${appRole};
