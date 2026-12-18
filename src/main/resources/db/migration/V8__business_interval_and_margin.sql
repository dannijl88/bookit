-- Fase 3: intervalo de inicio configurable (por defecto 15 min) y margen
-- entre citas (por defecto 0 min).
--
-- Los negocios existentes que tenían slot_step_minutes NULL pasan a 15 min;
-- los valores ya guardados se preservan. El margen nuevo empieza en 0 para
-- no alterar la disponibilidad actual de ningún negocio.

update business
   set slot_step_minutes = 15
 where slot_step_minutes is null;

alter table business
    alter column slot_step_minutes set default 15;

alter table business
    alter column slot_step_minutes set not null;

alter table business
    add column appointment_margin_minutes integer not null default 0;

alter table business
    add constraint ck_business_appointment_margin_minutes
        check (appointment_margin_minutes in (0, 5, 10, 15, 30));
