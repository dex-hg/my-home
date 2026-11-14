CREATE TABLE disponibilidad_visitas (
    id_inmueble BIGINT PRIMARY KEY REFERENCES inmuebles(id_inmueble) ON DELETE CASCADE,
    version BIGINT NOT NULL,
    horario_propio BOOLEAN NOT NULL
);

CREATE TABLE franjas_visita (
    id_inmueble BIGINT NOT NULL REFERENCES disponibilidad_visitas(id_inmueble) ON DELETE CASCADE,
    dia_semana INTEGER,
    fecha DATE,
    inicio_minuto INTEGER,
    fin_minuto INTEGER,
    CHECK ((dia_semana IS NOT NULL AND dia_semana BETWEEN 1 AND 7 AND fecha IS NULL)
        OR (dia_semana IS NULL AND fecha IS NOT NULL)),
    CHECK ((inicio_minuto IS NULL AND fin_minuto IS NULL AND fecha IS NOT NULL)
        OR (inicio_minuto IS NOT NULL AND fin_minuto IS NOT NULL
            AND inicio_minuto >= 0 AND fin_minuto <= 1440 AND fin_minuto - inicio_minuto >= 45))
);

CREATE INDEX ix_myhome_franjas_inmueble ON franjas_visita(id_inmueble);
