ALTER TABLE usuarios ADD COLUMN vetado_hasta TIMESTAMP WITH TIME ZONE,
    ADD CONSTRAINT ck_myhome_principal_sin_veto CHECK (NOT administrador_principal OR vetado_hasta IS NULL);

CREATE TABLE vetos_cuenta (
    id_veto BIGSERIAL PRIMARY KEY,
    id_cuenta BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    id_responsable BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    motivo VARCHAR(350) NOT NULL,
    aplicado_en TIMESTAMP WITH TIME ZONE NOT NULL,
    vence_en TIMESTAMP WITH TIME ZONE NOT NULL,
    levantado_en TIMESTAMP WITH TIME ZONE,
    id_levanto BIGINT REFERENCES usuarios(id_usuario),
    CHECK (vence_en > aplicado_en),
    CHECK ((levantado_en IS NULL) = (id_levanto IS NULL)),
    CHECK (levantado_en IS NULL OR levantado_en >= aplicado_en)
);

CREATE INDEX ix_myhome_vetos_cuenta ON vetos_cuenta(id_cuenta, id_veto DESC);

ALTER TABLE citas_visita ADD COLUMN id_veto BIGINT REFERENCES vetos_cuenta(id_veto);
ALTER TABLE propuestas_alquiler ADD COLUMN id_veto BIGINT REFERENCES vetos_cuenta(id_veto);

ALTER TABLE notificaciones DROP CONSTRAINT ck_myhome_tipo_notificacion;
ALTER TABLE notificaciones ADD CONSTRAINT ck_myhome_tipo_notificacion CHECK (tipo IN (
    'PROPUESTA_RECIBIDA', 'PROPUESTA_ACEPTADA', 'PROPUESTA_RECHAZADA', 'PROPUESTA_RETIRADA',
    'VISITA_CANCELADA_POR_ALQUILER', 'ANUNCIO_APROBADO', 'ANUNCIO_RECHAZADO', 'VISITA_RESERVADA',
    'VISITA_CANCELADA_AL_PROPIETARIO', 'VISITA_CANCELADA_AL_VISITANTE', 'VISITA_CANCELADA_POR_RECHAZO',
    'CUENTA_VETADA', 'VISITA_VETO_AGENDA', 'VISITA_VETO_VISITANTE', 'PROPUESTA_VETO_DUENO', 'PROPUESTA_VETO_INQUILINO'));
