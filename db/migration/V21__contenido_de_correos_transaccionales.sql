ALTER TABLE envios_notificacion
    ADD COLUMN detalle_correo VARCHAR(160),
    ADD COLUMN version_plantilla INTEGER,
    ADD COLUMN remitente_envio VARCHAR(320),
    ADD COLUMN asunto_envio VARCHAR(200),
    ADD COLUMN texto_envio TEXT,
    ADD COLUMN html_envio TEXT,
    ADD CONSTRAINT ck_myhome_correo_congelado CHECK (
        (version_plantilla IS NULL AND remitente_envio IS NULL AND asunto_envio IS NULL AND texto_envio IS NULL AND html_envio IS NULL)
        OR (version_plantilla IS NOT NULL AND version_plantilla >= 0
            AND remitente_envio IS NOT NULL AND asunto_envio IS NOT NULL AND texto_envio IS NOT NULL
            AND (version_plantilla = 0) = (html_envio IS NULL))
    );

-- Los envíos que ya se intentaron conservan el formato anterior cuando el procesador los retoma.
UPDATE envios_notificacion e
SET detalle_correo = to_char(c.inicio_visita AT TIME ZONE 'America/Lima', 'DD/MM/YYYY "a las" HH24:MI')
FROM notificaciones n JOIN citas_visita c ON c.id_cita = n.id_referencia
WHERE e.id_notificacion = n.id_notificacion AND n.tipo = 'VISITA_RESERVADA'
    AND e.estado = 'PENDIENTE' AND e.intentos = 0 AND c.inicio_visita IS NOT NULL;

UPDATE envios_notificacion e SET detalle_correo = left(i.titulo, 160)
FROM notificaciones n JOIN inmuebles i ON i.id_inmueble = n.id_inmueble AND i.id_propietario = n.id_destinatario
WHERE e.id_notificacion = n.id_notificacion AND n.tipo = 'ANUNCIO_APROBADO'
    AND e.estado = 'PENDIENTE' AND e.intentos = 0;
