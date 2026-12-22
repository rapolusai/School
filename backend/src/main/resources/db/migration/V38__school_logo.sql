-- A school's own logo, shown in its app after sign-in. The image is a stored file owned by ("school", "logo", <tenant id>).
alter table platform.tenant
    add column logo_file_id uuid;
