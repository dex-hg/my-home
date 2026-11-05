CREATE TABLE IF NOT EXISTS roles (
    id_rol SERIAL PRIMARY KEY,
    nombre_rol VARCHAR(40) NOT NULL UNIQUE,
    descripcion VARCHAR(150) NOT NULL
);

CREATE TABLE IF NOT EXISTS usuarios (
    id_usuario SERIAL PRIMARY KEY,
    id_rol INTEGER NOT NULL REFERENCES roles(id_rol),
    dni VARCHAR(8) NOT NULL UNIQUE,
    nombre_completo VARCHAR(150) NOT NULL,
    correo VARCHAR(120) NOT NULL UNIQUE,
    password_bcrypt VARCHAR(255) NOT NULL,
    telefono VARCHAR(15) NOT NULL,
    estado_cuenta VARCHAR(20) DEFAULT 'ACTIVO',
    fecha_registro TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS inmuebles (
    id_inmueble SERIAL PRIMARY KEY,
    id_propietario INTEGER REFERENCES usuarios(id_usuario),
    titulo VARCHAR(160) NOT NULL,
    zona_sjl VARCHAR(80) NOT NULL,
    direccion_referencia VARCHAR(200) NOT NULL,
    precio_mensual_soles NUMERIC(10,2) NOT NULL,
    garantia_soles NUMERIC(10,2) NOT NULL,
    area_m2 INTEGER NOT NULL,
    habitaciones INTEGER NOT NULL,
    propietario_nombre VARCHAR(140) NOT NULL,
    tipo_acreditacion VARCHAR(50) NOT NULL,
    codigo_documento VARCHAR(60) NOT NULL,
    sello_verificacion VARCHAR(45) NOT NULL,
    perfil_familiar VARCHAR(80) NOT NULL,
    cantidad_max_hijos INTEGER NOT NULL,
    acepta_mascotas BOOLEAN DEFAULT TRUE,
    especie_permitida VARCHAR(40) NOT NULL,
    cantidad_max_mascotas INTEGER NOT NULL,
    regla_areas_comunes VARCHAR(220) NOT NULL,
    promedio_resenas NUMERIC(3,2) DEFAULT 4.80
);

CREATE TABLE IF NOT EXISTS expedientes_verificacion (
    id_expediente SERIAL PRIMARY KEY,
    id_inmueble INTEGER NOT NULL REFERENCES inmuebles(id_inmueble) ON DELETE CASCADE,
    id_admin_revisor INTEGER REFERENCES usuarios(id_usuario),
    tipo_acreditacion VARCHAR(50) NOT NULL,
    codigo_documento VARCHAR(60) NOT NULL,
    archivo_dni_pdf VARCHAR(255) NOT NULL,
    archivo_sustento_pdf VARCHAR(255) NOT NULL,
    estado_revision VARCHAR(30) DEFAULT 'APROBADO',
    observacion VARCHAR(255),
    fecha_revision TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS reglas_convivencia (
    id_regla SERIAL PRIMARY KEY,
    id_inmueble INTEGER NOT NULL UNIQUE REFERENCES inmuebles(id_inmueble) ON DELETE CASCADE,
    perfil_familiar VARCHAR(80) NOT NULL,
    cantidad_max_hijos INTEGER NOT NULL,
    acepta_mascotas BOOLEAN DEFAULT TRUE,
    especie_permitida VARCHAR(40) NOT NULL,
    cantidad_max_mascotas INTEGER NOT NULL,
    permite_areas_comunes BOOLEAN DEFAULT TRUE,
    normas_detalle VARCHAR(220) NOT NULL
);

CREATE TABLE IF NOT EXISTS citas_visita (
    id_cita SERIAL PRIMARY KEY,
    id_inmueble INTEGER NOT NULL REFERENCES inmuebles(id_inmueble) ON DELETE CASCADE,
    titulo_inmueble VARCHAR(160) NOT NULL,
    nombre_inquilino VARCHAR(140) NOT NULL,
    dni_inquilino VARCHAR(8) NOT NULL,
    telefono_inquilino VARCHAR(15) NOT NULL,
    detalle_mascota_inquilino VARCHAR(150) NOT NULL,
    fecha_hora_visita VARCHAR(60) NOT NULL,
    estado_cita VARCHAR(30) DEFAULT 'CONFIRMADA SIN CRUCE'
);

CREATE TABLE IF NOT EXISTS resenas_verificadas (
    id_resena SERIAL PRIMARY KEY,
    id_inmueble INTEGER NOT NULL REFERENCES inmuebles(id_inmueble) ON DELETE CASCADE,
    titulo_inmueble VARCHAR(160) NOT NULL,
    nombre_autor VARCHAR(140) NOT NULL,
    codigo_contrato_cerrado VARCHAR(40) NOT NULL,
    pts_comunicacion INTEGER CHECK (pts_comunicacion BETWEEN 1 AND 5),
    pts_veracidad_fotos INTEGER CHECK (pts_veracidad_fotos BETWEEN 1 AND 5),
    pts_trato_mascotas INTEGER CHECK (pts_trato_mascotas BETWEEN 1 AND 5),
    pts_instalaciones INTEGER CHECK (pts_instalaciones BETWEEN 1 AND 5),
    pts_seguridad_ruido_sjl INTEGER CHECK (pts_seguridad_ruido_sjl BETWEEN 1 AND 5),
    pts_cumplimiento INTEGER CHECK (pts_cumplimiento BETWEEN 1 AND 5),
    promedio_seis_criterios NUMERIC(3,2) NOT NULL,
    comentario VARCHAR(300) NOT NULL
);

INSERT INTO roles (nombre_rol, descripcion) VALUES
('INQUILINO', 'Busca viviendas en SJL, filtra por familia, hijos y convivencia, agenda visitas y califica'),
('PROPIETARIO', 'Titular con Partida Registral SUNARP o Hoja Resumen PU'),
('REPRESENTANTE', 'Apoderado familiar con Carta Poder Legalizada y recibo de servicios'),
('ADMIN', 'Administrador validador de expedientes documentales en My Home')
ON CONFLICT (nombre_rol) DO NOTHING;

INSERT INTO usuarios (id_rol, dni, nombre_completo, correo, password_bcrypt, telefono) VALUES
(1, '74125896', 'Andrea Salazar Quispe', 'andrea.sjl@correo.pe', '$2a$12$K8y7vR9zPq1mN3xL5bV2eO8wQ4tY6uI0pA2sD4fG6hJ8kL0mN2p', '987654321'),
(2, '41258963', 'Carlos Mendoza Quispe', 'carlos.zarate@correo.pe', '$2a$12$K8y7vR9zPq1mN3xL5bV2eO8wQ4tY6uI0pA2sD4fG6hJ8kL0mN2p', '999111222'),
(3, '45896321', 'Rosa Elena Vargas', 'rosa.lasflores@correo.pe', '$2a$12$K8y7vR9zPq1mN3xL5bV2eO8wQ4tY6uI0pA2sD4fG6hJ8kL0mN2p', '988333444'),
(4, '70112233', 'Eber Villacorta (Admin)', 'admin@myhome-sjl.pe', '$2a$12$K8y7vR9zPq1mN3xL5bV2eO8wQ4tY6uI0pA2sD4fG6hJ8kL0mN2p', '977555666')
ON CONFLICT (dni) DO NOTHING;

SELECT * FROM roles;
SELECT id_usuario, dni, nombre_completo, correo, estado_cuenta FROM usuarios;
SELECT * FROM usuarios;
