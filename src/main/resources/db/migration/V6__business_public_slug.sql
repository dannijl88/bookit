-- G2: enlace publico estable por negocio.
--
-- Anade business.slug (nullable), rellena las filas existentes con SQL puro
-- (translate + regexp_replace, sin extensiones), resuelve colisiones con -2,
-- -3... y finalmente lo hace NOT NULL + UNIQUE.
--
-- El slug no se regenera al renombrar el negocio: los enlaces y QR impresos
-- deben seguir funcionando. El propietario puede cambiarlo explicitamente.

alter table business add column slug varchar(80);

do $$
declare
    r record;
    base text;
    candidate text;
    suffix integer;
begin
    for r in
        select id, name
        from business
        order by id
    loop
        -- minusculas, sin tildes/ñ y solo [a-z0-9] separado por guiones
        base := lower(translate(r.name,
            'áàâäãéèêëíìîïóòôöõúùûüñçÁÀÂÄÃÉÈÊËÍÌÎÏÓÒÔÖÕÚÙÛÜÑÇ',
            'aaaaaeeeeiiiiooooouuuuncAAAAAEEEEIIIIOOOOOUUUUNC'));
        base := regexp_replace(base, '[^a-z0-9]+', '-', 'g');
        base := trim(both '-' from base);

        -- longitud maxima 80, sin cortar dejando un guion final
        if length(base) > 80 then
            base := trim(both '-' from left(base, 80));
        end if;

        -- nombres sin letras/numeros utiles: fallback determinista
        if base = '' then
            base := 'negocio-' || r.id;
        end if;

        candidate := base;
        suffix := 1;

        -- palabras reservadas: la generacion automatica les anade sufijo
        if base in ('api', 'admin', 'negocio', 'panel', 'login') then
            suffix := 2;
            candidate := base || '-2';
        end if;

        -- colisiones con filas ya procesadas: -2, -3...
        while exists (select 1 from business where slug = candidate) loop
            suffix := suffix + 1;
            candidate := trim(both '-' from left(base, 80 - length('-' || suffix)))
                || '-' || suffix;
        end loop;

        update business set slug = candidate where id = r.id;
    end loop;
end $$;

alter table business alter column slug set not null;
alter table business add constraint uk_business_slug unique (slug);
