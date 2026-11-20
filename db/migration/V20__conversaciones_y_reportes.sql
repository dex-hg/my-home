CREATE TABLE conversaciones_chat (
    id_conversacion BIGSERIAL PRIMARY KEY,
    id_inmueble BIGINT NOT NULL REFERENCES inmuebles(id_inmueble),
    id_propietario BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    id_inquilino BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    ultima_actividad TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_myhome_conversacion_participantes UNIQUE (id_inmueble, id_propietario, id_inquilino),
    CHECK (id_propietario <> id_inquilino)
);

CREATE INDEX ix_myhome_chat_propietario ON conversaciones_chat(id_propietario, ultima_actividad DESC, id_conversacion DESC);
CREATE INDEX ix_myhome_chat_inquilino ON conversaciones_chat(id_inquilino, ultima_actividad DESC, id_conversacion DESC);

CREATE TABLE mensajes_chat (
    id_mensaje BIGSERIAL PRIMARY KEY,
    id_conversacion BIGINT NOT NULL REFERENCES conversaciones_chat(id_conversacion),
    id_remitente BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    contenido VARCHAR(1200),
    enviado_en TIMESTAMP WITH TIME ZONE NOT NULL,
    CHECK (contenido IS NULL OR length(trim(contenido)) > 0)
);

CREATE INDEX ix_myhome_chat_hilo ON mensajes_chat(id_conversacion, id_mensaje DESC);
CREATE INDEX ix_myhome_chat_limite ON mensajes_chat(id_remitente, enviado_en);

CREATE TABLE reportes_chat (
    id_reporte BIGSERIAL PRIMARY KEY,
    id_mensaje BIGINT NOT NULL REFERENCES mensajes_chat(id_mensaje),
    id_denunciante BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    contenido_denunciado VARCHAR(1200) NOT NULL,
    motivo VARCHAR(20) NOT NULL,
    estado VARCHAR(20) NOT NULL,
    reportado_en TIMESTAMP WITH TIME ZONE NOT NULL,
    resuelto_en TIMESTAMP WITH TIME ZONE,
    id_moderador BIGINT REFERENCES usuarios(id_usuario),
    CONSTRAINT uq_myhome_reporte_mensaje UNIQUE (id_mensaje),
    CHECK (motivo IN ('INSULTO', 'ODIO', 'ACOSO', 'SPAM', 'OTRO')),
    CHECK (estado IN ('PENDIENTE', 'RETIRADO', 'DESESTIMADO')),
    CHECK ((estado = 'PENDIENTE') = (resuelto_en IS NULL)),
    CHECK ((resuelto_en IS NULL) = (id_moderador IS NULL)),
    CHECK (resuelto_en IS NULL OR resuelto_en >= reportado_en)
);

CREATE INDEX ix_myhome_chat_reportes_estado ON reportes_chat(estado, id_reporte DESC);
CREATE INDEX ix_myhome_chat_denunciante ON reportes_chat(id_denunciante);
CREATE INDEX ix_myhome_chat_moderador ON reportes_chat(id_moderador);

ALTER TABLE notificaciones DROP CONSTRAINT ck_myhome_tipo_notificacion;
ALTER TABLE notificaciones ADD CONSTRAINT ck_myhome_tipo_notificacion CHECK (tipo IN (
    'PROPUESTA_RECIBIDA', 'PROPUESTA_ACEPTADA', 'PROPUESTA_RECHAZADA', 'PROPUESTA_RETIRADA',
    'VISITA_CANCELADA_POR_ALQUILER', 'ANUNCIO_APROBADO', 'ANUNCIO_RECHAZADO', 'VISITA_RESERVADA',
    'VISITA_CANCELADA_AL_PROPIETARIO', 'VISITA_CANCELADA_AL_VISITANTE', 'VISITA_CANCELADA_POR_RECHAZO',
    'CUENTA_VETADA', 'VISITA_VETO_AGENDA', 'VISITA_VETO_VISITANTE', 'PROPUESTA_VETO_DUENO', 'PROPUESTA_VETO_INQUILINO',
    'VISITA_UBICACION_CORREGIDA', 'MENSAJE_CHAT', 'REPORTE_CHAT'));
