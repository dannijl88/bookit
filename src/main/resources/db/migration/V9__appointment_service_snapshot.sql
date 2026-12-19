-- Fase 4: instantanea del servicio en cada cita.
--
-- Guardar nombre, duracion y precio en el momento de reservar permite que
-- editar un servicio no cambie citas ya existentes. Las citas antiguas se
-- rellenan con los datos vivos del servicio en el momento de migrar.

alter table appointments add column service_name varchar(255);
alter table appointments add column service_duration_minutes integer;
alter table appointments add column service_price double precision;

update appointments a
   set service_name = s.name,
       service_duration_minutes = s.duration,
       service_price = s.price
  from services s
 where s.id = a.service_id;
