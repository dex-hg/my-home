ALTER TABLE usuarios
    ADD COLUMN administrador_principal BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN rol_anterior VARCHAR(40),
    ADD CONSTRAINT ck_myhome_administrador_principal CHECK (NOT administrador_principal OR rol = 'ADMIN'),
    ADD CONSTRAINT ck_myhome_rol_anterior CHECK (rol_anterior IS NULL OR
        (rol = 'ADMIN' AND rol_anterior IN ('INQUILINO', 'PROPIETARIO', 'REPRESENTANTE')));

CREATE UNIQUE INDEX uq_myhome_administrador_principal ON usuarios(administrador_principal) WHERE administrador_principal;

WITH designada AS (
    SELECT id_usuario FROM usuarios WHERE rol = 'ADMIN' AND lower(trim(correo)) = 'admin@demo.myhome.invalid'
)
UPDATE usuarios u SET administrador_principal = TRUE, version_acceso = u.version_acceso + 1
FROM designada WHERE u.id_usuario = designada.id_usuario;
