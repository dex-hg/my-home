CREATE TABLE contratos_alquiler (
    id_contrato BIGSERIAL PRIMARY KEY,
    id_alquiler BIGINT NOT NULL REFERENCES alquileres(id_alquiler),
    adjuntado_por BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    nombre VARCHAR(140) NOT NULL,
    fecha_carga TIMESTAMP WITH TIME ZONE NOT NULL,
    numero_version INTEGER NOT NULL CHECK (numero_version BETWEEN 1 AND 5),
    contenido BYTEA NOT NULL CHECK (octet_length(contenido) BETWEEN 1 AND 3145728),
    huella VARCHAR(64) NOT NULL CHECK (length(huella) = 64),
    UNIQUE (id_alquiler, numero_version),
    UNIQUE (id_alquiler, huella)
);
