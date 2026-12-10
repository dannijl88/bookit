-- G3a: citas de invitado (sin cuenta de cliente).
--
-- client_id ya es nullable en V1 (su unico constraint es la FK
-- FKgdcpcx3yc2abu5oyb2078lc24), asi que no hay que eliminar ningun NOT NULL.
-- Se anaden los datos del invitado y el consentimiento, y un check que exige
-- cliente o invitado con nombre y telefono.
--
-- No se crean indices sobre guest_email/guest_phone: en G3a ninguna consulta
-- filtra por esos campos. El antiabuso de G3b anadira el indice que necesite
-- junto con su consulta real.

alter table appointments add column guest_name varchar(255);
alter table appointments add column guest_phone varchar(255);
alter table appointments add column guest_email varchar(255);
alter table appointments add column privacy_consent_at timestamp(6);

-- Si la base ya tuviera citas sin cliente (huerfanas), el check fallaria con un
-- error criptico. Mejor detectarlo y parar con un mensaje accionable.
do $$
begin
    if exists (select 1 from appointments where client_id is null) then
        raise exception 'V7: existen citas sin client_id; revisa esos datos antes de anadir el check de invitado';
    end if;
end $$;

alter table appointments add constraint ck_appointments_client_or_guest
    check (client_id is not null or (guest_name is not null and guest_phone is not null));
