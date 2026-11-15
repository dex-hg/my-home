ALTER TABLE inmuebles
    ADD COLUMN latitud_referencia DOUBLE PRECISION,
    ADD COLUMN longitud_referencia DOUBLE PRECISION,
    ADD COLUMN correccion_ubicacion_pendiente BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT ck_myhome_referencia_fija CHECK (
        (latitud_referencia IS NULL AND longitud_referencia IS NULL)
        OR (latitud_referencia IS NOT NULL AND longitud_referencia IS NOT NULL
            AND latitud_referencia BETWEEN -90 AND 90 AND longitud_referencia BETWEEN -180 AND 180)
    );

ALTER TABLE historial_anuncios ADD COLUMN latitud DOUBLE PRECISION, ADD COLUMN longitud DOUBLE PRECISION;

-- Las observaciones de ubicación anteriores registraban los puntos con siete decimales.
-- Solo se usan los pares enlazados a una aprobación por movimientos consecutivos.
WITH historial AS (
    SELECT id_evento, id_inmueble, accion, observacion,
        lag(accion) OVER movimientos AS accion_anterior,
        lag(observacion) OVER movimientos AS observacion_anterior
    FROM historial_anuncios
    WINDOW movimientos AS (PARTITION BY id_inmueble ORDER BY id_evento)
), pares AS (
    SELECT id_inmueble, id_evento, CASE
        WHEN accion = 'UBICACION' AND accion_anterior = 'APROBADO' THEN
            regexp_match(observacion, '^Punto anterior: (-?[0-9]+\.[0-9]{7}), (-?[0-9]+\.[0-9]{7})[.]')
        WHEN accion = 'APROBADO' AND accion_anterior = 'UBICACION' THEN
            regexp_match(observacion_anterior, 'Punto enviado: (-?[0-9]+\.[0-9]{7}), (-?[0-9]+\.[0-9]{7})[.]')
    END AS punto
    FROM historial
), primeras AS (
    SELECT DISTINCT ON (id_inmueble) id_inmueble, punto[1]::DOUBLE PRECISION AS latitud, punto[2]::DOUBLE PRECISION AS longitud
    FROM pares
    WHERE punto[1]::DOUBLE PRECISION BETWEEN -90 AND 90 AND punto[2]::DOUBLE PRECISION BETWEEN -180 AND 180
    ORDER BY id_inmueble, id_evento
)
UPDATE inmuebles i SET latitud_referencia = p.latitud, longitud_referencia = p.longitud
FROM primeras p WHERE p.id_inmueble = i.id_inmueble;

UPDATE inmuebles SET latitud_referencia = latitud, longitud_referencia = longitud
WHERE latitud_referencia IS NULL AND ubicacion_confirmada
    AND sello_verificacion IN ('APROBADO', 'PROPIETARIO VERIFICADO', 'REPRESENTANTE AUTORIZADO');

WITH pendientes AS (
    SELECT id_inmueble, max(id_evento) FILTER (WHERE accion = 'UBICACION') AS ubicacion,
        max(id_evento) FILTER (WHERE accion IN ('APROBADO', 'RECHAZADO')) AS decision
    FROM historial_anuncios GROUP BY id_inmueble
)
UPDATE inmuebles i SET correccion_ubicacion_pendiente = TRUE
FROM pendientes p WHERE p.id_inmueble = i.id_inmueble AND i.sello_verificacion = 'PENDIENTE DE VALIDACIÓN'
    AND p.ubicacion > coalesce(p.decision, 0);

ALTER TABLE notificaciones DROP CONSTRAINT ck_myhome_tipo_notificacion;
ALTER TABLE notificaciones ADD CONSTRAINT ck_myhome_tipo_notificacion CHECK (tipo IN (
    'PROPUESTA_RECIBIDA', 'PROPUESTA_ACEPTADA', 'PROPUESTA_RECHAZADA', 'PROPUESTA_RETIRADA',
    'VISITA_CANCELADA_POR_ALQUILER', 'ANUNCIO_APROBADO', 'ANUNCIO_RECHAZADO', 'VISITA_RESERVADA',
    'VISITA_CANCELADA_AL_PROPIETARIO', 'VISITA_CANCELADA_AL_VISITANTE', 'VISITA_CANCELADA_POR_RECHAZO',
    'CUENTA_VETADA', 'VISITA_VETO_AGENDA', 'VISITA_VETO_VISITANTE', 'PROPUESTA_VETO_DUENO', 'PROPUESTA_VETO_INQUILINO',
    'VISITA_UBICACION_CORREGIDA'));
