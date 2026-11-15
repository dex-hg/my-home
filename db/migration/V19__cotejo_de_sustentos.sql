ALTER TABLE inmuebles ADD COLUMN revision_cotejo INTEGER NOT NULL DEFAULT 0;

CREATE TABLE cotejos_sustento (
    id_cotejo BIGSERIAL PRIMARY KEY,
    id_inmueble BIGINT NOT NULL REFERENCES inmuebles(id_inmueble) ON DELETE CASCADE,
    id_sustento BIGINT,
    edicion INTEGER NOT NULL CHECK (edicion > 0),
    estado VARCHAR(12) NOT NULL CHECK (estado IN ('PENDIENTE', 'LISTO', 'SUPERADO')),
    proximo_intento TIMESTAMP WITH TIME ZONE NOT NULL,
    intentos INTEGER NOT NULL CHECK (intentos BETWEEN 0 AND 2),
    terminado_en TIMESTAMP WITH TIME ZONE,
    resultado VARCHAR(6000),
    UNIQUE (id_inmueble, edicion),
    FOREIGN KEY (id_inmueble, id_sustento) REFERENCES sustentos_inmueble(id_inmueble, id_sustento) ON DELETE CASCADE
);

CREATE INDEX ix_myhome_cola_sustentos ON cotejos_sustento(proximo_intento, id_cotejo) WHERE estado = 'PENDIENTE';
