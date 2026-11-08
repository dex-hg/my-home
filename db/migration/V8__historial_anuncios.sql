CREATE TABLE historial_anuncios (
    id_evento BIGSERIAL PRIMARY KEY,
    id_inmueble BIGINT NOT NULL REFERENCES inmuebles(id_inmueble),
    id_actor BIGINT REFERENCES usuarios(id_usuario),
    nombre_actor VARCHAR(150),
    accion VARCHAR(20) NOT NULL CHECK (accion IN ('APROBADO', 'RECHAZADO', 'REENVIADO')),
    observacion VARCHAR(500),
    fecha_evento TIMESTAMP WITH TIME ZONE
);

CREATE INDEX ix_myhome_historial_anuncio ON historial_anuncios(id_inmueble, id_evento DESC);

-- Solo se recupera la última decisión conocida. Los datos heredados ausentes quedan nulos.
INSERT INTO historial_anuncios(id_inmueble, id_actor, nombre_actor, accion, observacion, fecha_evento)
SELECT i.id_inmueble, i.id_revisor, u.nombre_completo,
       CASE WHEN i.sello_verificacion = 'RECHAZADO' THEN 'RECHAZADO' ELSE 'APROBADO' END,
       CASE WHEN i.sello_verificacion = 'RECHAZADO' THEN i.motivo_rechazo END, i.fecha_revision
FROM inmuebles i LEFT JOIN usuarios u ON u.id_usuario = i.id_revisor
WHERE i.sello_verificacion IN ('RECHAZADO', 'APROBADO', 'PROPIETARIO VERIFICADO', 'REPRESENTANTE AUTORIZADO')
ORDER BY i.id_inmueble;
