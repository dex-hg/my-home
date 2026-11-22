ALTER TABLE inmuebles
    ADD COLUMN pausado_en TIMESTAMP WITH TIME ZONE,
    ADD COLUMN disponibilidad_confirmada_en TIMESTAMP WITH TIME ZONE,
    ADD CONSTRAINT ck_myhome_pausa_disponible CHECK (pausado_en IS NULL OR estado_disponibilidad = 'DISPONIBLE');

ALTER TABLE historial_anuncios DROP CONSTRAINT historial_anuncios_accion_check,
    ADD CONSTRAINT historial_anuncios_accion_check
        CHECK (accion IN ('APROBADO', 'RECHAZADO', 'REENVIADO', 'UBICACION', 'ARCHIVOS', 'FICHA',
                          'PAUSA', 'REACTIVACION', 'CONFIRMACION'));
