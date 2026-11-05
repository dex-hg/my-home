-- PostgreSQL. Se ejecuta por Flyway en una transacción, después de respaldar.
-- En una instalación existente, la línea base explícita debe ser versión 0.
CREATE TABLE IF NOT EXISTS roles (
    id_rol SERIAL PRIMARY KEY, nombre_rol VARCHAR(40) NOT NULL UNIQUE,
    descripcion VARCHAR(150) NOT NULL
);
INSERT INTO roles(nombre_rol, descripcion) VALUES
    ('INQUILINO', 'Cuenta que busca vivienda'), ('PROPIETARIO', 'Cuenta que publica sus inmuebles'),
    ('REPRESENTANTE', 'Representación pendiente de alcance específico'), ('ADMIN', 'Revisión administrativa')
ON CONFLICT(nombre_rol) DO NOTHING;

CREATE TABLE IF NOT EXISTS usuarios (
    id_usuario BIGSERIAL PRIMARY KEY, id_rol INTEGER REFERENCES roles(id_rol),
    nombre_completo VARCHAR(150) NOT NULL, correo VARCHAR(120) NOT NULL,
    dni VARCHAR(8) NOT NULL, telefono VARCHAR(15) NOT NULL DEFAULT '',
    password_bcrypt VARCHAR(255), password TEXT, rol VARCHAR(40),
    estado_cuenta VARCHAR(40) DEFAULT 'ACTIVO', fecha_registro TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS id_rol INTEGER;
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS password TEXT;
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS password_bcrypt VARCHAR(255);
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS rol VARCHAR(40);
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS estado_cuenta VARCHAR(40) DEFAULT 'ACTIVO';
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS telefono VARCHAR(15) DEFAULT '';
ALTER TABLE usuarios ALTER COLUMN estado_cuenta TYPE VARCHAR(40);
ALTER TABLE usuarios ALTER COLUMN password DROP NOT NULL;
UPDATE usuarios SET rol = roles.nombre_rol FROM roles WHERE usuarios.id_rol = roles.id_rol;
UPDATE usuarios SET correo = lower(trim(correo)), telefono = COALESCE(telefono, ''),
    estado_cuenta = COALESCE(estado_cuenta, 'REQUIERE_RESTABLECIMIENTO');

CREATE TABLE IF NOT EXISTS inmuebles (
    id_inmueble BIGSERIAL PRIMARY KEY, id_propietario BIGINT, id_revisor BIGINT,
    fecha_revision TIMESTAMP WITH TIME ZONE, version BIGINT NOT NULL DEFAULT 0,
    titulo VARCHAR(160), tipo_operacion VARCHAR(40), zona_sjl VARCHAR(80),
    direccion_referencia VARCHAR(200), precio_mensual_soles NUMERIC(10,2), garantia_soles NUMERIC(10,2),
    area_m2 INTEGER, habitaciones INTEGER, propietario_nombre VARCHAR(150),
    tipo_acreditacion VARCHAR(50), codigo_documento VARCHAR(60), sello_verificacion VARCHAR(45),
    perfil_familiar VARCHAR(80), cantidad_max_hijos INTEGER, acepta_mascotas BOOLEAN,
    especie_permitida VARCHAR(40), cantidad_max_mascotas INTEGER, regla_areas_comunes VARCHAR(220),
    promedio_resenas NUMERIC(3,2), imagen_url VARCHAR(2048), latitud DOUBLE PRECISION, longitud DOUBLE PRECISION
);
ALTER TABLE inmuebles ADD COLUMN IF NOT EXISTS id_propietario BIGINT;
ALTER TABLE inmuebles ADD COLUMN IF NOT EXISTS id_revisor BIGINT;
ALTER TABLE inmuebles ADD COLUMN IF NOT EXISTS fecha_revision TIMESTAMP WITH TIME ZONE;
ALTER TABLE inmuebles ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE inmuebles ADD COLUMN IF NOT EXISTS tipo_operacion VARCHAR(40) DEFAULT 'Alquiler';
ALTER TABLE inmuebles ADD COLUMN IF NOT EXISTS imagen_url VARCHAR(2048);
ALTER TABLE inmuebles ADD COLUMN IF NOT EXISTS latitud DOUBLE PRECISION;
ALTER TABLE inmuebles ADD COLUMN IF NOT EXISTS longitud DOUBLE PRECISION;
ALTER TABLE inmuebles ADD COLUMN IF NOT EXISTS promedio_resenas_legado NUMERIC;
ALTER TABLE inmuebles ALTER COLUMN propietario_nombre TYPE VARCHAR(150);
ALTER TABLE inmuebles ALTER COLUMN imagen_url TYPE VARCHAR(2048);
UPDATE inmuebles SET promedio_resenas_legado = promedio_resenas WHERE promedio_resenas_legado IS NULL;

CREATE TABLE IF NOT EXISTS citas_visita (
    id_cita BIGSERIAL PRIMARY KEY, id_inmueble BIGINT, id_inquilino BIGINT,
    id_cancelador BIGINT, fecha_cancelacion TIMESTAMP WITH TIME ZONE, version BIGINT NOT NULL DEFAULT 0,
    titulo_inmueble VARCHAR(160), direccion_inmueble VARCHAR(255), nombre_inquilino VARCHAR(150),
    dni_inquilino VARCHAR(8), telefono_inquilino VARCHAR(15), correo_inquilino VARCHAR(120),
    detalle_mascota_inquilino VARCHAR(150), fecha_hora_visita VARCHAR(60), estado_cita VARCHAR(40)
);
ALTER TABLE citas_visita ADD COLUMN IF NOT EXISTS id_inquilino BIGINT;
ALTER TABLE citas_visita ADD COLUMN IF NOT EXISTS id_cancelador BIGINT;
ALTER TABLE citas_visita ADD COLUMN IF NOT EXISTS fecha_cancelacion TIMESTAMP WITH TIME ZONE;
ALTER TABLE citas_visita ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE citas_visita ADD COLUMN IF NOT EXISTS direccion_inmueble VARCHAR(255);
ALTER TABLE citas_visita ADD COLUMN IF NOT EXISTS correo_inquilino VARCHAR(120);
ALTER TABLE citas_visita ALTER COLUMN nombre_inquilino TYPE VARCHAR(150);
ALTER TABLE citas_visita ALTER COLUMN estado_cita TYPE VARCHAR(40);

CREATE TABLE IF NOT EXISTS resenas_verificadas (
    id_resena BIGSERIAL PRIMARY KEY, id_inmueble BIGINT, id_autor BIGINT,
    visible BOOLEAN NOT NULL DEFAULT FALSE, titulo_inmueble VARCHAR(160), nombre_autor VARCHAR(150),
    codigo_contrato_cerrado VARCHAR(40), pts_comunicacion INTEGER, pts_veracidad_fotos INTEGER,
    pts_trato_mascotas INTEGER, pts_instalaciones INTEGER, pts_seguridad_ruido_sjl INTEGER,
    pts_cumplimiento INTEGER, promedio_seis_criterios NUMERIC(3,2), comentario VARCHAR(300)
);
ALTER TABLE resenas_verificadas ADD COLUMN IF NOT EXISTS id_autor BIGINT;
ALTER TABLE resenas_verificadas ADD COLUMN IF NOT EXISTS visible BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE resenas_verificadas ALTER COLUMN nombre_autor TYPE VARCHAR(150);
UPDATE resenas_verificadas SET visible = FALSE WHERE id_autor IS NULL;

-- Estas tablas heredadas se conservan sin inventar documentos ni relaciones.
CREATE TABLE IF NOT EXISTS expedientes_verificacion (
    id_expediente BIGSERIAL PRIMARY KEY, id_inmueble BIGINT, id_admin_revisor BIGINT,
    tipo_acreditacion VARCHAR(50), codigo_documento VARCHAR(60), archivo_dni_pdf VARCHAR(255),
    archivo_sustento_pdf VARCHAR(255), estado_revision VARCHAR(30) DEFAULT 'PENDIENTE',
    observacion VARCHAR(255), fecha_revision TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS reglas_convivencia (
    id_regla BIGSERIAL PRIMARY KEY, id_inmueble BIGINT UNIQUE, perfil_familiar VARCHAR(80),
    cantidad_max_hijos INTEGER, acepta_mascotas BOOLEAN, especie_permitida VARCHAR(40),
    cantidad_max_mascotas INTEGER, permite_areas_comunes BOOLEAN, normas_detalle VARCHAR(220)
);
CREATE TABLE IF NOT EXISTS acreditaciones_resena (
    id_acreditacion BIGSERIAL PRIMARY KEY, id_inmueble BIGINT NOT NULL, id_inquilino BIGINT NOT NULL,
    id_administrador BIGINT NOT NULL, codigo_contrato VARCHAR(40) NOT NULL,
    observacion VARCHAR(500) NOT NULL, fecha_acreditacion TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE(id_inmueble, id_inquilino, codigo_contrato)
);

-- Alinear SERIAL INTEGER heredados con los identificadores Long de JPA.
DO $$
DECLARE columna RECORD;
BEGIN
    FOR columna IN SELECT * FROM (VALUES
        ('usuarios','id_usuario'), ('inmuebles','id_inmueble'), ('inmuebles','id_propietario'),
        ('citas_visita','id_cita'), ('citas_visita','id_inmueble'),
        ('resenas_verificadas','id_resena'), ('resenas_verificadas','id_inmueble'),
        ('expedientes_verificacion','id_expediente'), ('expedientes_verificacion','id_inmueble'),
        ('expedientes_verificacion','id_admin_revisor'), ('reglas_convivencia','id_regla'),
        ('reglas_convivencia','id_inmueble')) AS columnas(tabla, nombre)
    LOOP
        EXECUTE format('ALTER TABLE %I ALTER COLUMN %I TYPE BIGINT', columna.tabla, columna.nombre);
    END LOOP;
    IF EXISTS(SELECT 1 FROM inmuebles WHERE precio_mensual_soles::numeric <> round(precio_mensual_soles::numeric, 2)
            OR garantia_soles::numeric <> round(garantia_soles::numeric, 2)) THEN
        RAISE EXCEPTION 'Existen importes con más de dos decimales. Conciliar antes de migrar.';
    END IF;
END $$;
ALTER TABLE inmuebles ALTER COLUMN precio_mensual_soles TYPE NUMERIC(10,2);
ALTER TABLE inmuebles ALTER COLUMN garantia_soles TYPE NUMERIC(10,2);
ALTER TABLE inmuebles ALTER COLUMN promedio_resenas TYPE NUMERIC(3,2);
ALTER TABLE resenas_verificadas ALTER COLUMN promedio_seis_criterios TYPE NUMERIC(3,2);

DO $$
DECLARE relacion RECORD;
BEGIN
    FOR relacion IN SELECT * FROM (VALUES
        ('usuarios','id_rol','roles','id_rol'),
        ('inmuebles','id_propietario','usuarios','id_usuario'), ('inmuebles','id_revisor','usuarios','id_usuario'),
        ('citas_visita','id_inmueble','inmuebles','id_inmueble'), ('citas_visita','id_inquilino','usuarios','id_usuario'),
        ('citas_visita','id_cancelador','usuarios','id_usuario'),
        ('resenas_verificadas','id_inmueble','inmuebles','id_inmueble'), ('resenas_verificadas','id_autor','usuarios','id_usuario'),
        ('acreditaciones_resena','id_inmueble','inmuebles','id_inmueble'),
        ('acreditaciones_resena','id_inquilino','usuarios','id_usuario'),
        ('acreditaciones_resena','id_administrador','usuarios','id_usuario')) AS relaciones(tabla, columna, referida, clave)
    LOOP
        IF NOT EXISTS(SELECT 1 FROM pg_constraint WHERE conrelid = relacion.tabla::regclass
                AND conname = 'fk_myhome_' || relacion.tabla || '_' || relacion.columna) THEN
            EXECUTE format('ALTER TABLE %I ADD CONSTRAINT %I FOREIGN KEY (%I) REFERENCES %I(%I)',
                relacion.tabla, 'fk_myhome_' || relacion.tabla || '_' || relacion.columna,
                relacion.columna, relacion.referida, relacion.clave);
        END IF;
    END LOOP;
END $$;

-- Un conflicto heredado hace fallar la migración; nunca se borran filas para resolverlo.
CREATE UNIQUE INDEX IF NOT EXISTS uq_myhome_correo_normalizado ON usuarios(lower(trim(correo)));
CREATE UNIQUE INDEX IF NOT EXISTS uq_myhome_dni ON usuarios(dni);
CREATE UNIQUE INDEX IF NOT EXISTS uq_myhome_turno_activo ON citas_visita(id_inmueble, fecha_hora_visita)
    WHERE estado_cita IS DISTINCT FROM 'CANCELADA';
CREATE UNIQUE INDEX IF NOT EXISTS uq_myhome_opinion_contrato ON resenas_verificadas(id_inmueble, id_autor, codigo_contrato_cerrado)
    WHERE id_autor IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_myhome_inmuebles_propietario ON inmuebles(id_propietario);
CREATE INDEX IF NOT EXISTS ix_myhome_visitas_inquilino ON citas_visita(id_inquilino);
UPDATE inmuebles SET promedio_resenas = COALESCE((SELECT round(avg(promedio_seis_criterios), 2)
    FROM resenas_verificadas r WHERE r.id_inmueble = inmuebles.id_inmueble AND r.visible AND r.id_autor IS NOT NULL), 0);

-- Mantener las secuencias por encima de los IDs que ya existan.
DO $$
DECLARE identificador RECORD; secuencia TEXT; maximo BIGINT; ultimo BIGINT;
BEGIN
    FOR identificador IN SELECT * FROM (VALUES ('usuarios','id_usuario'), ('inmuebles','id_inmueble'),
        ('citas_visita','id_cita'), ('resenas_verificadas','id_resena')) AS claves(tabla, columna)
    LOOP
        secuencia := pg_get_serial_sequence(identificador.tabla, identificador.columna);
        IF secuencia IS NOT NULL THEN
            EXECUTE format('ALTER SEQUENCE %s AS BIGINT', secuencia);
            EXECUTE format('SELECT max(%I) FROM %I', identificador.columna, identificador.tabla) INTO maximo;
            EXECUTE format('SELECT last_value FROM %s', secuencia) INTO ultimo;
            IF maximo IS NOT NULL AND maximo >= ultimo THEN PERFORM setval(secuencia::regclass, maximo, true); END IF;
        END IF;
    END LOOP;
END $$;
