ALTER TABLE usuarios
    ADD COLUMN correo_verificado_en TIMESTAMP WITH TIME ZONE,
    ADD COLUMN dos_pasos BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN version_acceso BIGINT NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_myhome_dos_pasos_correo CHECK (NOT dos_pasos OR correo_verificado_en IS NOT NULL);

CREATE TABLE verificaciones_correo (
    id UUID PRIMARY KEY,
    id_usuario BIGINT NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    finalidad VARCHAR(32) NOT NULL,
    destino VARCHAR(120) NOT NULL,
    objetivo VARCHAR(120),
    version_acceso BIGINT NOT NULL,
    huella VARCHAR(64) NOT NULL,
    caduca_en TIMESTAMP WITH TIME ZONE NOT NULL,
    limite_en TIMESTAMP WITH TIME ZONE NOT NULL,
    reenviar_desde TIMESTAMP WITH TIME ZONE NOT NULL,
    intentos INTEGER NOT NULL CHECK (intentos BETWEEN 0 AND 5)
);

CREATE INDEX ix_myhome_verificaciones_usuario ON verificaciones_correo(id_usuario, limite_en);
