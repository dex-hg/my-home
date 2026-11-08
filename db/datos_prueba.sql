-- Datos ficticios para una base LOCAL de pruebas, con Flyway actualizado hasta V8.
-- Ejecutar el archivo completo con My Home detenido. No modifica registros existentes.
-- Cuentas: consultar db/DATOS-PRUEBA.md. Clave compartida de demostración: MyHome-Demo2026!
-- Repetir la carga conserva los cambios hechos al probar; no reinicia los escenarios.
BEGIN;
SET LOCAL search_path = public, pg_temp;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '30s';

DO $demostracion$
DECLARE
    correos TEXT[] := ARRAY['admin@demo.myhome.invalid', 'lucia@demo.myhome.invalid', 'jorge@demo.myhome.invalid',
        'daniel@demo.myhome.invalid', 'camila@demo.myhome.invalid', 'sofia@demo.myhome.invalid',
        'mateo@demo.myhome.invalid', 'elena@demo.myhome.invalid'];
    documentos TEXT[] := ARRAY['00000001','00000002','00000003','00000004','00000005','00000006','00000007','00000008'];
    perfiles TEXT[] := ARRAY['ADMIN','PROPIETARIO','PROPIETARIO','INQUILINO','INQUILINO','INQUILINO','INQUILINO','INQUILINO'];
    nombres TEXT[] := ARRAY['Administrador de demostración','Lucía Rivas · DEMO','Jorge Salas · DEMO',
        'Daniel Mendoza · DEMO','Camila Torres · DEMO','Sofía Ramos · DEMO','Mateo León · DEMO','Elena Cruz · DEMO'];
    fotos TEXT[] := ARRAY['photo-1502672260266-1c1ef2d93688','photo-1522708323590-d24dbb6b0267',
        'photo-1560448204-e02f11c3d0e2','photo-1600585154340-be6161a56a0c'];
    clave_bcrypt TEXT := '$2a$10$JpJRGyI/ZUX9VweBR5oZCuDfCcyr0ARXftGRKMFc0b/7cOii6q98K';
    cuentas BIGINT[] := '{}';
    propiedades BIGINT[] := '{}';
    visitas BIGINT[] := '{}';
    propuestas BIGINT[] := '{}';
    sabado DATE := date_trunc('week', CURRENT_TIMESTAMP AT TIME ZONE 'America/Lima')::DATE + 12;
    instante TIMESTAMP WITH TIME ZONE := CURRENT_TIMESTAMP;
    identificador BIGINT;
    posicion INTEGER;
    fila RECORD;
    vivienda RECORD;
    visitante RECORD;
BEGIN
    PERFORM pg_advisory_xact_lock(hashtext('myhome:datos-demostracion:v1'));
    IF to_regclass('public.flyway_schema_history') IS NULL OR to_regclass('public.historial_anuncios') IS NULL THEN
        RAISE EXCEPTION 'Inicia primero My Home con el perfil desarrollo para aplicar las migraciones hasta V8.';
    END IF;
    IF NOT EXISTS(SELECT 1 FROM flyway_schema_history WHERE version = '8' AND success) THEN
        RAISE EXCEPTION 'Falta aplicar V8 con Flyway. No se cargaron datos.';
    END IF;
    IF (SELECT count(*) FROM usuarios u JOIN unnest(correos, documentos, perfiles) AS d(correo, dni, rol)
            ON lower(trim(u.correo)) = d.correo AND u.dni = d.dni AND u.rol = d.rol) = 8 THEN
        RAISE NOTICE 'Las cuentas de demostración ya existen. Se conservan los escenarios y sus cambios.';
        RETURN;
    END IF;
    IF EXISTS(SELECT 1 FROM usuarios WHERE lower(trim(correo)) = ANY(correos) OR dni = ANY(documentos)) THEN
        RAISE EXCEPTION 'Hay un correo o DNI reservado para esta demostración. Usa una base de pruebas distinta; no se reemplazó ninguna cuenta.';
    END IF;
    IF (SELECT count(*) FROM roles WHERE nombre_rol IN ('ADMIN','PROPIETARIO','INQUILINO')) <> 3 THEN
        RAISE EXCEPTION 'Faltan los roles de My Home. No se cargaron datos.';
    END IF;

    FOR posicion IN 1..8 LOOP
        INSERT INTO usuarios(id_rol, nombre_completo, correo, dni, telefono, password_bcrypt, rol, estado_cuenta)
        SELECT id_rol, nombres[posicion], correos[posicion], documentos[posicion], '90000000' || posicion,
            clave_bcrypt, perfiles[posicion], 'ACTIVO' FROM roles WHERE nombre_rol = perfiles[posicion]
        RETURNING id_usuario INTO identificador;
        cuentas[posicion] := identificador;
    END LOOP;

    FOR fila IN SELECT * FROM (VALUES
        (1,'Departamento luminoso en Campoy','Campoy',1200,78,3,2,2,1,'APROBADO','DISPONIBLE'),
        (2,'Departamento cerca del parque en Zárate','Zárate',1450,92,3,3,3,2,'APROBADO','DISPONIBLE'),
        (3,'Departamento con reseñas en Las Flores','Las Flores',1100,65,2,2,2,1,'APROBADO','DISPONIBLE'),
        (4,'Estudio para pareja en Bayóvar','Bayóvar',850,35,1,3,0,0,'APROBADO','DISPONIBLE'),
        (5,'Departamento familiar en Mangomarca','Mangomarca',1400,88,3,3,3,2,'APROBADO','DISPONIBLE'),
        (6,'Departamento amplio en Canto Grande','Canto Grande',1700,115,4,2,3,2,'APROBADO','DISPONIBLE'),
        (7,'Estudio cerca de Caja de Agua','Caja de Agua',800,30,1,3,0,0,'APROBADO','DISPONIBLE'),
        (8,'Departamento de dos habitaciones en San Carlos','San Carlos',1250,72,2,2,2,1,'APROBADO','DISPONIBLE'),
        (9,'Anuncio para corregir en Campoy','Campoy',1050,62,2,2,2,1,'RECHAZADO','DISPONIBLE'),
        (10,'Anuncio por revisar en Zárate','Zárate',1300,80,3,3,2,1,'PENDIENTE DE VALIDACIÓN','DISPONIBLE'),
        (11,'Alquiler confirmado en Las Flores','Las Flores',1500,95,3,2,2,1,'APROBADO','ALQUILADO')
    ) AS datos(numero,titulo,zona,precio,area,habitaciones,propietario,hijos,mascotas,revision,disponibilidad) LOOP
        INSERT INTO inmuebles(id_propietario, propietario_nombre, titulo, tipo_operacion, zona_sjl, direccion_referencia,
            precio_mensual_soles, garantia_soles, area_m2, habitaciones, tipo_acreditacion, codigo_documento,
            sello_verificacion, motivo_rechazo, id_revisor, fecha_revision, estado_disponibilidad,
            perfil_familiar, cantidad_max_hijos, acepta_mascotas, especie_permitida, cantidad_max_mascotas,
            regla_areas_comunes, promedio_resenas, imagen_url, latitud, longitud)
        VALUES(cuentas[fila.propietario], nombres[fila.propietario], '[DEMO] ' || fila.titulo,
            CASE WHEN fila.numero IN (4,7) THEN 'Alquiler Temporal' ELSE 'Alquiler' END, fila.zona,
            'Dirección ficticia de demostración, zona ' || fila.zona, fila.precio, fila.precio * 2,
            fila.area, fila.habitaciones, 'Partida Registral SUNARP', 'DEMO-' || lpad(fila.numero::TEXT,3,'0'),
            fila.revision, CASE WHEN fila.numero = 9 THEN 'El código de sustento no coincide. Corrige el número del documento y reenvía el anuncio.' END,
            CASE WHEN fila.numero <> 10 THEN cuentas[1] END,
            CASE WHEN fila.numero = 9 THEN instante - INTERVAL '1 day' WHEN fila.numero <> 10 THEN instante - INTERVAL '12 days' END,
            fila.disponibilidad, CASE WHEN fila.hijos > 0 THEN 'Familia con hijos, pareja o persona sola' ELSE 'Pareja o persona sola' END,
            fila.hijos, fila.mascotas > 0, CASE WHEN fila.mascotas > 0 THEN 'Perros y Gatos' ELSE 'Sin mascotas' END,
            fila.mascotas, 'Normas ficticias: respetar el descanso y mantener limpias las áreas comunes.', 0,
            'https://images.unsplash.com/' || fotos[1 + (fila.numero - 1) % 4] || '?auto=format&fit=crop&w=800&q=80',
            CASE fila.zona WHEN 'Campoy' THEN -12.0165 WHEN 'Zárate' THEN -12.0225 WHEN 'Las Flores' THEN -12.0085
                WHEN 'Bayóvar' THEN -11.9598 WHEN 'Mangomarca' THEN -12.0110 WHEN 'Canto Grande' THEN -11.9752
                WHEN 'Caja de Agua' THEN -12.0285 ELSE -11.9860 END,
            CASE fila.zona WHEN 'Campoy' THEN -76.9690 WHEN 'Zárate' THEN -77.0010 WHEN 'Las Flores' THEN -77.0040
                WHEN 'Bayóvar' THEN -76.9875 WHEN 'Mangomarca' THEN -76.9810 WHEN 'Canto Grande' THEN -76.9942
                WHEN 'Caja de Agua' THEN -77.0125 ELSE -76.9950 END)
        RETURNING id_inmueble INTO identificador;
        propiedades[fila.numero] := identificador;
        IF fila.numero <> 10 THEN
            INSERT INTO historial_anuncios(id_inmueble,id_actor,nombre_actor,accion,observacion,fecha_evento)
            SELECT id_inmueble, id_revisor, nombres[1], CASE WHEN fila.numero = 9 THEN 'RECHAZADO' ELSE 'APROBADO' END,
                motivo_rechazo, fecha_revision FROM inmuebles WHERE id_inmueble = identificador;
        END IF;
    END LOOP;

    FOR fila IN SELECT * FROM (VALUES
        (1,1,4,0,TIME '10:30','CONFIRMADA',NULL::TEXT),
        (2,1,5,0,TIME '15:30','CONFIRMADA',NULL),
        (3,2,6,1,TIME '11:00','CONFIRMADA',NULL),
        (4,3,8,-14,TIME '10:30','CONFIRMADA',NULL),
        (5,3,4,-14,TIME '15:30','CONFIRMADA',NULL),
        (6,5,5,-13,TIME '11:00','CONFIRMADA',NULL),
        (7,11,7,-14,TIME '10:30','CONFIRMADA',NULL),
        (8,11,8,1,TIME '16:00','CANCELADA','INMUEBLE_ALQUILADO'),
        (9,9,6,0,TIME '15:30','CANCELADA','INMUEBLE_RECHAZADO'),
        (10,4,8,1,TIME '11:00','CONFIRMADA',NULL),
        (11,6,5,7,TIME '10:30','CONFIRMADA',NULL)
    ) AS datos(numero,inmueble,inquilino,dias,hora,estado,motivo) LOOP
        SELECT * INTO vivienda FROM inmuebles WHERE id_inmueble = propiedades[fila.inmueble];
        SELECT * INTO visitante FROM usuarios WHERE id_usuario = cuentas[fila.inquilino];
        INSERT INTO citas_visita(id_inmueble,id_inquilino,titulo_inmueble,direccion_inmueble,nombre_inquilino,
            dni_inquilino,telefono_inquilino,correo_inquilino,detalle_mascota_inquilino,inicio_visita,
            estado_cita,id_cancelador,fecha_cancelacion,motivo_cancelacion)
        VALUES(vivienda.id_inmueble,visitante.id_usuario,vivienda.titulo,vivienda.direccion_referencia,
            visitante.nombre_completo,visitante.dni,visitante.telefono,visitante.correo,
            'Grupo ficticio de demostración, sin hijos ni mascotas.',
            ((sabado + fila.dias) + fila.hora) AT TIME ZONE 'America/Lima', fila.estado,
            CASE WHEN fila.motivo = 'INMUEBLE_ALQUILADO' THEN cuentas[7] WHEN fila.motivo IS NOT NULL THEN cuentas[1] END,
            CASE WHEN fila.motivo = 'INMUEBLE_ALQUILADO' THEN instante - INTERVAL '3 days'
                 WHEN fila.motivo IS NOT NULL THEN instante - INTERVAL '1 day' END, fila.motivo)
        RETURNING id_cita INTO identificador;
        visitas[fila.numero] := identificador;
    END LOOP;

    FOR fila IN SELECT * FROM (VALUES (1,1,1,4,'PENDIENTE',2,NULL::INTEGER),
        (2,3,5,4,'RECHAZADA',8,7), (3,5,6,5,'RETIRADA',6,5), (4,11,7,7,'ACEPTADA',4,3)
    ) AS datos(numero,inmueble,cita,inquilino,estado,dias_propuesta,dias_respuesta) LOOP
        SELECT * INTO vivienda FROM inmuebles WHERE id_inmueble = propiedades[fila.inmueble];
        INSERT INTO propuestas_alquiler(id_inmueble,id_cita,id_propietario,id_inquilino,titulo_inmueble,
            nombre_propietario,nombre_inquilino,precio_mensual_soles,garantia_soles,estado,fecha_propuesta,fecha_respuesta)
        VALUES(vivienda.id_inmueble,visitas[fila.cita],vivienda.id_propietario,cuentas[fila.inquilino],vivienda.titulo,
            vivienda.propietario_nombre,nombres[fila.inquilino],vivienda.precio_mensual_soles,vivienda.garantia_soles,
            fila.estado,instante - fila.dias_propuesta * INTERVAL '1 day',instante - fila.dias_respuesta * INTERVAL '1 day')
        RETURNING id_propuesta INTO identificador;
        propuestas[fila.numero] := identificador;
        INSERT INTO notificaciones(id_destinatario,tipo,id_referencia,contenido,fecha_creacion,fecha_lectura)
        VALUES(cuentas[fila.inquilino],'PROPUESTA_RECIBIDA',identificador,
            vivienda.propietario_nombre || ' te ha propuesto el alquiler de ' || vivienda.titulo || '. Revisa los importes y responde.',
            instante - fila.dias_propuesta * INTERVAL '1 day', instante - fila.dias_respuesta * INTERVAL '1 day');
        IF fila.estado <> 'PENDIENTE' THEN
            INSERT INTO notificaciones(id_destinatario,tipo,id_referencia,contenido,fecha_creacion)
            VALUES(CASE WHEN fila.estado = 'RETIRADA' THEN cuentas[fila.inquilino] ELSE vivienda.id_propietario END,
                CASE fila.estado WHEN 'RETIRADA' THEN 'PROPUESTA_RETIRADA' WHEN 'ACEPTADA' THEN 'PROPUESTA_ACEPTADA' ELSE 'PROPUESTA_RECHAZADA' END,
                identificador, CASE fila.estado
                    WHEN 'RETIRADA' THEN vivienda.propietario_nombre || ' retiró la propuesta para ' || vivienda.titulo || '.'
                    WHEN 'ACEPTADA' THEN nombres[fila.inquilino] || ' confirmó el alquiler de ' || vivienda.titulo || '.'
                    ELSE nombres[fila.inquilino] || ' rechazó la propuesta para ' || vivienda.titulo || '.' END,
                instante - fila.dias_respuesta * INTERVAL '1 day');
        END IF;
    END LOOP;
    INSERT INTO notificaciones(id_destinatario,tipo,id_referencia,contenido,fecha_creacion)
    SELECT cuentas[8], 'VISITA_CANCELADA_POR_ALQUILER', visitas[8],
        'Tu visita a ' || titulo || ' fue cancelada porque se confirmó el alquiler. El registro y el motivo se conservan en Mis visitas.',
        instante - INTERVAL '3 days' FROM inmuebles WHERE id_inmueble = propiedades[11];

    FOR fila IN SELECT * FROM (VALUES (3,8,5), (5,5,4)) AS datos(inmueble,autor,puntos) LOOP
        SELECT * INTO vivienda FROM inmuebles WHERE id_inmueble = propiedades[fila.inmueble];
        INSERT INTO acreditaciones_resena(id_inmueble,id_inquilino,id_administrador,codigo_contrato,observacion,fecha_acreditacion)
        VALUES(vivienda.id_inmueble,cuentas[fila.autor],cuentas[1],'DEMO-RESENA-' || fila.inmueble,
            'Acreditación ficticia para probar reseñas; no representa un contrato real.',instante - INTERVAL '15 days');
        INSERT INTO resenas_verificadas(id_inmueble,id_autor,visible,titulo_inmueble,nombre_autor,codigo_contrato_cerrado,
            pts_comunicacion,pts_veracidad_fotos,pts_trato_mascotas,pts_instalaciones,pts_seguridad_ruido_sjl,
            pts_cumplimiento,promedio_seis_criterios,comentario)
        VALUES(vivienda.id_inmueble,cuentas[fila.autor],TRUE,vivienda.titulo,nombres[fila.autor],
            'DEMO-RESENA-' || fila.inmueble,fila.puntos,fila.puntos,fila.puntos,fila.puntos,fila.puntos,fila.puntos,fila.puntos,
            'Reseña ficticia para revisar la presentación de las valoraciones del inmueble.');
        UPDATE inmuebles SET promedio_resenas = fila.puntos WHERE id_inmueble = vivienda.id_inmueble;
    END LOOP;
    RAISE NOTICE 'Demostración cargada: 8 cuentas, 11 inmuebles, 11 visitas, 4 propuestas, 8 avisos y 2 reseñas.';
END
$demostracion$;
COMMIT;

SELECT nombre_completo, correo, rol FROM usuarios WHERE correo LIKE '%@demo.myhome.invalid' ORDER BY id_usuario;
