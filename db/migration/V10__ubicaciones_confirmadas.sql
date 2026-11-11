-- Las referencias por zona de las versiones anteriores no acreditan una ubicación real.
ALTER TABLE inmuebles ADD COLUMN ubicacion_confirmada BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE inmuebles ADD CONSTRAINT ck_myhome_ubicacion_confirmada CHECK (
    NOT ubicacion_confirmada OR (
        latitud IS NOT NULL AND longitud IS NOT NULL
        AND latitud BETWEEN -90 AND 90 AND longitud BETWEEN -180 AND 180
    )
);

ALTER TABLE historial_anuncios DROP CONSTRAINT historial_anuncios_accion_check;
ALTER TABLE historial_anuncios ADD CONSTRAINT historial_anuncios_accion_check
    CHECK (accion IN ('APROBADO', 'RECHAZADO', 'REENVIADO', 'UBICACION'));
