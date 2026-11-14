-- Ejecutar en la copia de ensayo. Los intervalos comparten una agenda si usan el
-- mismo inmueble o si comparten una cuenta como visitante o propietario.
WITH visitas AS (
    SELECT c.id_cita, c.id_inmueble, c.id_inquilino, i.id_propietario, c.inicio_visita
    FROM citas_visita c
    LEFT JOIN inmuebles i ON i.id_inmueble = c.id_inmueble
    WHERE c.estado_cita = 'CONFIRMADA' AND c.inicio_visita IS NOT NULL
)
SELECT primera.id_cita AS id_primera, segunda.id_cita AS id_segunda,
       primera.inicio_visita AT TIME ZONE 'America/Lima' AS primera_en_lima,
       segunda.inicio_visita AT TIME ZONE 'America/Lima' AS segunda_en_lima,
       COALESCE(primera.id_inmueble = segunda.id_inmueble, FALSE) AS mismo_inmueble,
       COALESCE(primera.id_inquilino = segunda.id_inquilino, FALSE) AS mismo_visitante,
       COALESCE(primera.id_propietario = segunda.id_propietario, FALSE) AS mismo_propietario,
       COALESCE(primera.id_inquilino = segunda.id_propietario
           OR primera.id_propietario = segunda.id_inquilino, FALSE) AS visitante_y_propietario,
       (primera.inicio_visita > CURRENT_TIMESTAMP OR segunda.inicio_visita > CURRENT_TIMESTAMP) AS hay_visita_futura
FROM visitas primera
JOIN visitas segunda ON primera.id_cita < segunda.id_cita
    AND segunda.inicio_visita > primera.inicio_visita - INTERVAL '45 minutes'
    AND segunda.inicio_visita < primera.inicio_visita + INTERVAL '45 minutes'
WHERE primera.id_inmueble = segunda.id_inmueble
   OR primera.id_inquilino = segunda.id_inquilino
   OR primera.id_propietario = segunda.id_propietario
   OR primera.id_inquilino = segunda.id_propietario
   OR primera.id_propietario = segunda.id_inquilino
ORDER BY primera.inicio_visita, segunda.inicio_visita, primera.id_cita, segunda.id_cita;
