-- Homework for every student, with or without a phone:
--   1. submission.handed_in: how it reached the teacher. APP (the student's own sign-in), PARENT (a parent's
--      sign-in, for children without one) or CLASS (the notebook, ticked by the teacher in class, maybe with a photo
--      the teacher took). submitted_by_name says who.
--   2. A new status NOT_DONE: the teacher recorded that the student did not do it (parents can be told).
--   3. homework.extension: a later due date for one student (absent on the day, ill, a family matter).
alter table homework.submission add column handed_in varchar(10) not null default 'APP';
alter table homework.submission add column submitted_by_name varchar(200);
alter table homework.submission add constraint ck_submission_handed_in check (handed_in in ('APP', 'PARENT', 'CLASS'));
alter table homework.submission drop constraint ck_submission_status;
alter table homework.submission add constraint ck_submission_status
    check (status in ('SUBMITTED', 'REVIEWED', 'NEEDS_REDO', 'NOT_DONE'));

create table homework.extension (
    id           uuid         primary key,
    tenant_id    uuid         not null references platform.tenant (id),
    homework_id  uuid         not null,
    student_id   uuid         not null,
    due_on       date         not null,
    reason       varchar(200),
    set_by_name  varchar(200) not null,
    created_at   timestamptz  not null,
    updated_at   timestamptz  not null,
    version      bigint       not null default 0,
    constraint uq_extension unique (homework_id, student_id),
    constraint fk_extension_homework foreign key (tenant_id, homework_id)
        references homework.homework (tenant_id, id) on delete cascade,
    constraint fk_extension_student foreign key (tenant_id, student_id)
        references students.student (tenant_id, id) on delete cascade
);
create index ix_extension_tenant_student on homework.extension (tenant_id, student_id);

alter table homework.extension enable row level security;
create policy tenant_isolation on homework.extension
    using (tenant_id = platform.current_tenant_id())
    with check (tenant_id = platform.current_tenant_id());
grant select, insert, update, delete on homework.extension to ${appRole};
