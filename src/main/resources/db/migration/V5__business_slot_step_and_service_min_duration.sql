-- G9: paso de slots configurable por negocio y duración mínima de servicio.
--
-- slot_step_minutes NULL conserva el comportamiento actual: la disponibilidad
-- genera huecos cada `service.duration` minutos. Un valor entre 5 y 120 permite
-- separar los inicios de hueco (p. ej. servicio de 60 min con paso de 30 min).

alter table business
    add column slot_step_minutes integer;

alter table business
    add constraint ck_business_slot_step_minutes
        check (slot_step_minutes is null or (slot_step_minutes between 5 and 120));

-- V1 declara el check de duración inline y sin nombre:
--     duration integer not null check ((duration>=30))
-- PostgreSQL lo nombra automáticamente (en una base limpia es
-- services_duration_check), pero ese nombre no está garantizado porque el
-- esquema de Neon se creó antes con Hibernate. Se localiza por su definición
-- y se elimina dinámicamente en vez de asumir un nombre.
do $$
declare
    duration_constraint text;
begin
    select conname
      into duration_constraint
      from pg_constraint
     where conrelid = 'services'::regclass
       and contype = 'c'
       and pg_get_constraintdef(oid) ~ 'duration\s*>=\s*30'
     limit 1;

    if duration_constraint is not null then
        execute format('alter table services drop constraint %I', duration_constraint);
    end if;
end $$;

alter table services
    add constraint ck_services_duration_min_5 check (duration >= 5);
