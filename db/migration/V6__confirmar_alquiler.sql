ALTER TABLE inmuebles
    ADD COLUMN estado_disponibilidad VARCHAR(20) NOT NULL DEFAULT 'DISPONIBLE',
    ADD CONSTRAINT ck_myhome_disponibilidad CHECK (estado_disponibilidad IN ('DISPONIBLE', 'ALQUILADO'));

CREATE TABLE propuestas_alquiler (
    id_propuesta BIGSERIAL PRIMARY KEY,
    id_inmueble BIGINT NOT NULL REFERENCES inmuebles(id_inmueble),
    id_cita BIGINT NOT NULL REFERENCES citas_visita(id_cita),
    id_propietario BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    id_inquilino BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    titulo_inmueble VARCHAR(160) NOT NULL,
    nombre_propietario VARCHAR(150) NOT NULL,
    nombre_inquilino VARCHAR(150) NOT NULL,
    precio_mensual_soles NUMERIC(10,2) NOT NULL CHECK (precio_mensual_soles > 0),
    garantia_soles NUMERIC(10,2) NOT NULL CHECK (garantia_soles >= 0),
    estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
    fecha_propuesta TIMESTAMP WITH TIME ZONE NOT NULL,
    fecha_respuesta TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    CHECK (id_propietario <> id_inquilino),
    CHECK (estado IN ('PENDIENTE', 'ACEPTADA', 'RECHAZADA', 'RETIRADA')),
    CHECK ((estado = 'PENDIENTE' AND fecha_respuesta IS NULL)
        OR (estado <> 'PENDIENTE' AND fecha_respuesta IS NOT NULL)),
    CHECK (fecha_respuesta IS NULL OR fecha_respuesta >= fecha_propuesta)
);

-- Una aceptación conserva el cierre e impide generar otra propuesta para esa unidad.
CREATE UNIQUE INDEX uq_myhome_alquiler_vigente ON propuestas_alquiler(id_inmueble)
    WHERE estado IN ('PENDIENTE', 'ACEPTADA');
CREATE INDEX ix_myhome_alquiler_inquilino ON propuestas_alquiler(id_inquilino, fecha_propuesta DESC);
CREATE INDEX ix_myhome_alquiler_propietario ON propuestas_alquiler(id_propietario, fecha_propuesta DESC);
