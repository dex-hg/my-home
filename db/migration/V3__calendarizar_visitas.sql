-- Las visitas heredadas conservan el texto de su horario y no ocupan fechas nuevas.
ALTER TABLE citas_visita ADD COLUMN inicio_visita TIMESTAMP WITH TIME ZONE;
ALTER TABLE citas_visita ADD COLUMN motivo_cancelacion VARCHAR(40);
ALTER TABLE citas_visita ALTER COLUMN fecha_hora_visita DROP NOT NULL;

DROP INDEX IF EXISTS uq_myhome_turno_activo;
CREATE UNIQUE INDEX uq_myhome_turno_inmueble ON citas_visita(id_inmueble, inicio_visita)
    WHERE estado_cita = 'CONFIRMADA' AND inicio_visita IS NOT NULL;
CREATE UNIQUE INDEX uq_myhome_turno_visitante ON citas_visita(id_inquilino, inicio_visita)
    WHERE estado_cita = 'CONFIRMADA' AND inicio_visita IS NOT NULL;
