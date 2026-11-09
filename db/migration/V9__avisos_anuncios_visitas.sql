ALTER TABLE notificaciones
    ADD COLUMN id_inmueble BIGINT REFERENCES inmuebles(id_inmueble),
    DROP CONSTRAINT notificaciones_tipo_check;

ALTER TABLE notificaciones
    ADD CONSTRAINT ck_myhome_tipo_notificacion CHECK (tipo IN (
        'PROPUESTA_RECIBIDA', 'PROPUESTA_ACEPTADA', 'PROPUESTA_RECHAZADA', 'PROPUESTA_RETIRADA',
        'VISITA_CANCELADA_POR_ALQUILER', 'ANUNCIO_APROBADO', 'ANUNCIO_RECHAZADO', 'VISITA_RESERVADA',
        'VISITA_CANCELADA_AL_PROPIETARIO', 'VISITA_CANCELADA_AL_VISITANTE', 'VISITA_CANCELADA_POR_RECHAZO')),
    ADD CONSTRAINT ck_myhome_aviso_revision_inmueble CHECK (
        (tipo IN ('ANUNCIO_APROBADO', 'ANUNCIO_RECHAZADO')) = (id_inmueble IS NOT NULL));

CREATE INDEX ix_myhome_notificaciones_inmueble ON notificaciones(id_inmueble)
    WHERE id_inmueble IS NOT NULL;

-- Solo se amplían los avisos de movimientos nuevos. No se generan avisos del historial anterior.
