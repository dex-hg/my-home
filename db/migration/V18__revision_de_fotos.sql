ALTER TABLE fotos_inmueble ADD COLUMN publicada BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE lotes_fotos (
    id_lote BIGSERIAL PRIMARY KEY,
    id_inmueble BIGINT NOT NULL REFERENCES inmuebles(id_inmueble) ON DELETE CASCADE,
    edicion INTEGER NOT NULL CHECK (edicion > 0),
    id_portada_preferida BIGINT NOT NULL,
    id_portada_anterior BIGINT,
    retirar BIGINT[] NOT NULL CHECK (cardinality(retirar) <= 6),
    estado VARCHAR(12) NOT NULL CHECK (estado IN ('ACTIVO', 'CERRADO', 'SUPERADO')),
    creado_en TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (id_inmueble, edicion)
);
CREATE UNIQUE INDEX uq_myhome_lote_fotos_activo ON lotes_fotos(id_inmueble) WHERE estado = 'ACTIVO';

-- El historial conserva el identificador y el nombre después de eliminar el archivo rechazado.
CREATE TABLE revisiones_foto (
    id_revision BIGSERIAL PRIMARY KEY,
    id_lote BIGINT NOT NULL REFERENCES lotes_fotos(id_lote) ON DELETE CASCADE,
    id_foto BIGINT NOT NULL UNIQUE,
    nombre VARCHAR(140) NOT NULL,
    estado VARCHAR(12) NOT NULL CHECK (estado IN ('PENDIENTE', 'MESA', 'ACEPTADA', 'RECHAZADA', 'SUPERADA')),
    categoria VARCHAR(16),
    motivo VARCHAR(300),
    version_analisis VARCHAR(90),
    analizada_en TIMESTAMP WITH TIME ZONE,
    proximo_intento TIMESTAMP WITH TIME ZONE NOT NULL,
    intentos INTEGER NOT NULL CHECK (intentos BETWEEN 0 AND 2),
    id_revisor BIGINT REFERENCES usuarios(id_usuario),
    motivo_mesa VARCHAR(300),
    decidida_en TIMESTAMP WITH TIME ZONE
);
CREATE INDEX ix_myhome_revisiones_foto_lote ON revisiones_foto(id_lote, id_revision);
CREATE INDEX ix_myhome_cola_fotos ON revisiones_foto(proximo_intento, id_revision) WHERE estado = 'PENDIENTE';
CREATE INDEX ix_myhome_fotos_mesa ON revisiones_foto(id_lote) WHERE estado = 'MESA';
