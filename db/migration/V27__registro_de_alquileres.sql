ALTER TABLE propuestas_alquiler
    ADD COLUMN fecha_inicio DATE,
    ADD COLUMN fecha_fin DATE,
    ADD COLUMN condiciones VARCHAR(1000),
    ADD CONSTRAINT ck_myhome_propuesta_condiciones CHECK (
        (fecha_inicio IS NULL AND fecha_fin IS NULL AND condiciones IS NULL)
        OR (fecha_inicio IS NOT NULL AND fecha_fin IS NOT NULL AND fecha_fin >= fecha_inicio
            AND condiciones IS NOT NULL AND length(trim(condiciones)) > 0)),
    ADD CONSTRAINT uq_myhome_propuesta_inmueble_estado UNIQUE (id_propuesta, id_inmueble, estado);

CREATE TABLE alquileres (
    id_alquiler BIGSERIAL PRIMARY KEY,
    id_propuesta BIGINT NOT NULL UNIQUE,
    id_inmueble BIGINT NOT NULL,
    estado_propuesta VARCHAR(20) NOT NULL DEFAULT 'ACEPTADA' CHECK (estado_propuesta = 'ACEPTADA'),
    fecha_inicio DATE,
    fecha_fin DATE,
    confirmado_en TIMESTAMP WITH TIME ZONE NOT NULL,
    estado VARCHAR(16) NOT NULL CHECK (estado IN ('ACTIVO', 'FINALIZADO')),
    finalizado_en TIMESTAMP WITH TIME ZONE,
    finalizado_por BIGINT REFERENCES usuarios(id_usuario),
    reabierto_en TIMESTAMP WITH TIME ZONE,
    reabierto_por BIGINT REFERENCES usuarios(id_usuario),
    fechas_registradas_en TIMESTAMP WITH TIME ZONE,
    fechas_registradas_por BIGINT REFERENCES usuarios(id_usuario),
    FOREIGN KEY (id_propuesta, id_inmueble, estado_propuesta)
        REFERENCES propuestas_alquiler(id_propuesta, id_inmueble, estado),
    CHECK ((fecha_inicio IS NULL AND fecha_fin IS NULL) OR
           (fecha_inicio IS NOT NULL AND fecha_fin IS NOT NULL AND fecha_fin >= fecha_inicio)),
    CHECK ((estado = 'ACTIVO' AND finalizado_en IS NULL AND finalizado_por IS NULL) OR
           (estado = 'FINALIZADO' AND finalizado_en IS NOT NULL AND finalizado_por IS NOT NULL
            AND finalizado_en >= confirmado_en)),
    CHECK ((reabierto_en IS NULL AND reabierto_por IS NULL) OR
           (reabierto_en IS NOT NULL AND reabierto_por IS NOT NULL AND estado = 'FINALIZADO'
            AND reabierto_en >= finalizado_en)),
    CHECK ((fechas_registradas_en IS NULL AND fechas_registradas_por IS NULL) OR
           (fechas_registradas_en IS NOT NULL AND fechas_registradas_por IS NOT NULL AND fecha_inicio IS NOT NULL
            AND fechas_registradas_en >= confirmado_en))
);

CREATE UNIQUE INDEX uq_myhome_alquiler_activo ON alquileres(id_inmueble) WHERE estado = 'ACTIVO';
CREATE INDEX ix_myhome_alquiler_historial ON alquileres(id_inmueble, finalizado_en DESC, id_alquiler DESC)
    WHERE estado = 'FINALIZADO';

INSERT INTO alquileres(id_propuesta, id_inmueble, confirmado_en, estado)
SELECT id_propuesta, id_inmueble, fecha_respuesta, 'ACTIVO'
FROM propuestas_alquiler WHERE estado = 'ACEPTADA';

UPDATE inmuebles i
SET estado_disponibilidad = 'ALQUILADO', pausado_en = NULL, version = version + 1
WHERE i.estado_disponibilidad <> 'ALQUILADO' AND EXISTS (
    SELECT 1 FROM alquileres a WHERE a.id_inmueble = i.id_inmueble AND a.estado = 'ACTIVO');

DROP INDEX uq_myhome_alquiler_vigente;
CREATE UNIQUE INDEX uq_myhome_propuesta_pendiente ON propuestas_alquiler(id_inmueble) WHERE estado = 'PENDIENTE';
