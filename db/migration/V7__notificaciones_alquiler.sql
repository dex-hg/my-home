CREATE TABLE notificaciones (
    id_notificacion BIGSERIAL PRIMARY KEY,
    id_destinatario BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    tipo VARCHAR(40) NOT NULL,
    id_referencia BIGINT NOT NULL CHECK (id_referencia > 0),
    contenido VARCHAR(500) NOT NULL,
    fecha_creacion TIMESTAMP WITH TIME ZONE NOT NULL,
    fecha_lectura TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_myhome_notificacion_evento UNIQUE (id_destinatario, tipo, id_referencia),
    CHECK (tipo IN ('PROPUESTA_RECIBIDA', 'PROPUESTA_ACEPTADA', 'PROPUESTA_RECHAZADA',
        'PROPUESTA_RETIRADA', 'VISITA_CANCELADA_POR_ALQUILER')),
    CHECK (fecha_lectura IS NULL OR fecha_lectura >= fecha_creacion)
);

CREATE INDEX ix_myhome_notificaciones_bandeja ON notificaciones(id_destinatario, id_notificacion DESC);
CREATE INDEX ix_myhome_notificaciones_sin_leer ON notificaciones(id_destinatario)
    WHERE fecha_lectura IS NULL;

-- Incluir las propuestas que ya esperan respuesta, sin generar avisos del resto del historial.
INSERT INTO notificaciones(id_destinatario, tipo, id_referencia, contenido, fecha_creacion)
SELECT id_inquilino, 'PROPUESTA_RECIBIDA', id_propuesta,
       nombre_propietario || ' te ha propuesto el alquiler de ' || titulo_inmueble || '. Revisa los importes y responde.',
       CURRENT_TIMESTAMP
FROM propuestas_alquiler
WHERE estado = 'PENDIENTE'
ORDER BY fecha_propuesta, id_propuesta;
