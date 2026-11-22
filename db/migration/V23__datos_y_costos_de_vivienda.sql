ALTER TABLE inmuebles
    ADD COLUMN tipo_vivienda VARCHAR(16) CHECK (tipo_vivienda IN ('CASA', 'DEPARTAMENTO', 'ESTUDIO', 'CUARTO')),
    ADD COLUMN banos INTEGER CHECK (banos BETWEEN 1 AND 10),
    ADD COLUMN bano_cuarto VARCHAR(12) CHECK (bano_cuarto IN ('PRIVADO', 'COMPARTIDO')),
    ADD COLUMN espacios_compartidos VARCHAR(220),
    ADD COLUMN mantenimiento_soles NUMERIC(10, 2) CHECK (mantenimiento_soles >= 0),
    ADD COLUMN adelanto_soles NUMERIC(10, 2) CHECK (adelanto_soles >= 0),
    ADD COLUMN fecha_disponible DATE CHECK (fecha_disponible BETWEEN DATE '1900-01-01' AND DATE '9999-12-31'),
    ADD COLUMN agua_cobro VARCHAR(16) CHECK (agua_cobro IN ('INCLUIDO', 'CONSUMO', 'FIJO', 'NO_APLICA')),
    ADD COLUMN luz_cobro VARCHAR(16) CHECK (luz_cobro IN ('INCLUIDO', 'CONSUMO', 'FIJO', 'NO_APLICA')),
    ADD COLUMN internet_cobro VARCHAR(16) CHECK (internet_cobro IN ('INCLUIDO', 'CONSUMO', 'FIJO', 'NO_APLICA')),
    ADD COLUMN gas_cobro VARCHAR(16) CHECK (gas_cobro IN ('INCLUIDO', 'CONSUMO', 'FIJO', 'NO_APLICA')),
    ADD COLUMN agua_importe NUMERIC(10, 2) CHECK (agua_importe > 0),
    ADD COLUMN luz_importe NUMERIC(10, 2) CHECK (luz_importe > 0),
    ADD COLUMN internet_importe NUMERIC(10, 2) CHECK (internet_importe > 0),
    ADD COLUMN gas_importe NUMERIC(10, 2) CHECK (gas_importe > 0),
    ADD CONSTRAINT ck_myhome_area_por_vivienda CHECK (tipo_vivienda IS NULL OR (area_m2 IS NOT NULL AND
        area_m2 BETWEEN CASE tipo_vivienda WHEN 'CUARTO' THEN 5 WHEN 'ESTUDIO' THEN 12 ELSE 20 END AND 500)),
    ADD CONSTRAINT ck_myhome_datos_cuarto CHECK (
        (tipo_vivienda IS NOT DISTINCT FROM 'CUARTO' AND habitaciones IS NOT NULL AND habitaciones = 1
            AND bano_cuarto IS NOT NULL AND NULLIF(BTRIM(espacios_compartidos), '') IS NOT NULL)
        OR (tipo_vivienda IS DISTINCT FROM 'CUARTO' AND bano_cuarto IS NULL AND espacios_compartidos IS NULL)),
    ADD CONSTRAINT ck_myhome_importes_servicios CHECK (
        ((agua_cobro IS NOT DISTINCT FROM 'FIJO') = (agua_importe IS NOT NULL)) AND
        ((luz_cobro IS NOT DISTINCT FROM 'FIJO') = (luz_importe IS NOT NULL)) AND
        ((internet_cobro IS NOT DISTINCT FROM 'FIJO') = (internet_importe IS NOT NULL)) AND
        ((gas_cobro IS NOT DISTINCT FROM 'FIJO') = (gas_importe IS NOT NULL)));

ALTER TABLE historial_anuncios DROP CONSTRAINT historial_anuncios_accion_check,
    ADD CONSTRAINT historial_anuncios_accion_check
        CHECK (accion IN ('APROBADO', 'RECHAZADO', 'REENVIADO', 'UBICACION', 'ARCHIVOS', 'FICHA'));
