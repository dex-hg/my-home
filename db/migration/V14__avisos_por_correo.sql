ALTER TABLE usuarios
    ADD COLUMN avisos_correo INTEGER NOT NULL DEFAULT 0 CHECK (avisos_correo BETWEEN 0 AND 7);

CREATE TABLE envios_notificacion (
    id_notificacion BIGINT PRIMARY KEY REFERENCES notificaciones(id_notificacion) ON DELETE CASCADE,
    clave_envio UUID NOT NULL UNIQUE,
    destino VARCHAR(120) NOT NULL,
    estado VARCHAR(16) NOT NULL CHECK (estado IN ('PENDIENTE', 'ENVIADO', 'OMITIDO', 'FALLIDO')),
    intentos INTEGER NOT NULL CHECK (intentos BETWEEN 0 AND 4),
    siguiente_en TIMESTAMP WITH TIME ZONE NOT NULL,
    vence_en TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_myhome_envios_pendientes ON envios_notificacion(siguiente_en, id_notificacion)
    WHERE estado = 'PENDIENTE';
