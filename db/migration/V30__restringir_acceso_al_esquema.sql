-- El esquema myhome se provisiona para Supabase. Las instalaciones locales en public conservan sus permisos.
DO $$
DECLARE
    rol_api NAME;
    tabla RECORD;
    secuencia NAME;
BEGIN
    IF current_schema() IS DISTINCT FROM 'myhome' THEN
        RETURN;
    END IF;

    REVOKE ALL ON SCHEMA myhome FROM PUBLIC;
    REVOKE ALL ON ALL TABLES IN SCHEMA myhome FROM PUBLIC;
    REVOKE ALL ON ALL SEQUENCES IN SCHEMA myhome FROM PUBLIC;
    REVOKE EXECUTE ON ALL ROUTINES IN SCHEMA myhome FROM PUBLIC;

    FOR rol_api IN SELECT rolname FROM pg_roles WHERE rolname IN ('anon', 'authenticated', 'service_role')
    LOOP
        EXECUTE format('REVOKE ALL ON SCHEMA myhome FROM %I', rol_api);
        EXECUTE format('REVOKE ALL ON ALL TABLES IN SCHEMA myhome FROM %I', rol_api);
        EXECUTE format('REVOKE ALL ON ALL SEQUENCES IN SCHEMA myhome FROM %I', rol_api);
        EXECUTE format('REVOKE ALL ON ALL ROUTINES IN SCHEMA myhome FROM %I', rol_api);
    END LOOP;

    GRANT USAGE ON SCHEMA myhome TO myhome_aplicacion;
    GRANT SELECT ON myhome.roles, myhome.flyway_schema_history TO myhome_aplicacion;
    GRANT SELECT, INSERT ON myhome.usuarios, myhome.inmuebles, myhome.citas_visita, myhome.resenas_verificadas,
        myhome.acreditaciones_resena, myhome.invitaciones_administrativas, myhome.propuestas_alquiler,
        myhome.notificaciones, myhome.historial_anuncios, myhome.sustentos_inmueble, myhome.fotos_inmueble,
        myhome.disponibilidad_visitas, myhome.franjas_visita, myhome.verificaciones_correo, myhome.envios_notificacion,
        myhome.vetos_cuenta, myhome.lotes_fotos, myhome.revisiones_foto, myhome.cotejos_sustento,
        myhome.conversaciones_chat, myhome.mensajes_chat, myhome.reportes_chat, myhome.restablecimientos_contrasena,
        myhome.favoritos_inmueble, myhome.busquedas_guardadas, myhome.alquileres, myhome.contratos_alquiler TO myhome_aplicacion;
    GRANT UPDATE ON myhome.usuarios, myhome.inmuebles, myhome.citas_visita, myhome.resenas_verificadas,
        myhome.invitaciones_administrativas, myhome.propuestas_alquiler, myhome.notificaciones, myhome.fotos_inmueble,
        myhome.disponibilidad_visitas, myhome.verificaciones_correo, myhome.envios_notificacion, myhome.vetos_cuenta,
        myhome.lotes_fotos, myhome.revisiones_foto, myhome.cotejos_sustento, myhome.conversaciones_chat, myhome.mensajes_chat,
        myhome.reportes_chat, myhome.restablecimientos_contrasena, myhome.busquedas_guardadas, myhome.alquileres TO myhome_aplicacion;
    GRANT DELETE ON myhome.fotos_inmueble, myhome.franjas_visita, myhome.verificaciones_correo,
        myhome.restablecimientos_contrasena, myhome.favoritos_inmueble, myhome.busquedas_guardadas TO myhome_aplicacion;

    -- Limitar las secuencias a las columnas generadas de las tablas en las que el backend inserta.
    FOR secuencia IN
        SELECT generador.relname
        FROM pg_class generador
        JOIN pg_depend dependencia ON dependencia.objid = generador.oid AND dependencia.classid = 'pg_class'::regclass
        WHERE generador.relnamespace = 'myhome'::regnamespace AND generador.relkind = 'S'
          AND dependencia.refclassid = 'pg_class'::regclass AND dependencia.deptype IN ('a', 'i')
          AND has_table_privilege('myhome_aplicacion', dependencia.refobjid, 'INSERT')
    LOOP
        EXECUTE format('GRANT USAGE ON SEQUENCE myhome.%I TO myhome_aplicacion', secuencia);
    END LOOP;

    -- Flyway mantiene abierto su historial mientras aplica la migración. Su acceso queda limitado por los GRANT.
    FOR tabla IN
        SELECT oid, relname FROM pg_class
        WHERE relnamespace = 'myhome'::regnamespace AND relkind IN ('r', 'p') AND relname <> 'flyway_schema_history'
    LOOP
        EXECUTE format('ALTER TABLE myhome.%I ENABLE ROW LEVEL SECURITY', tabla.relname);
        IF has_table_privilege('myhome_aplicacion', tabla.oid, 'INSERT') THEN
            EXECUTE format('CREATE POLICY acceso_backend ON myhome.%I TO myhome_aplicacion USING (true) WITH CHECK (true)', tabla.relname);
        ELSIF has_table_privilege('myhome_aplicacion', tabla.oid, 'SELECT') THEN
            EXECUTE format('CREATE POLICY lectura_backend ON myhome.%I FOR SELECT TO myhome_aplicacion USING (true)', tabla.relname);
        END IF;
    END LOOP;
END $$;
