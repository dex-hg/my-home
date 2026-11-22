package pe.utp.myhome;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "MYHOME_LEGADO_URL", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_legado_pruebas")
class MigracionesPostgresqlTest {
    private static final String CLAVE_ANTERIOR = UUID.randomUUID().toString();

    @Test
    void convierteEsquemaHeredadoSinInventarPertenenciaNiPerderFilas() throws Exception {
        String url = System.getenv("MYHOME_LEGADO_URL");
        prepararLegado(url, false);
        var anterior = Flyway.configure().dataSource(url, "auditor_pruebas", "")
                .baselineOnMigrate(true).baselineVersion("0").target(MigrationVersion.fromVersion("2")).load();
        assertThat(anterior.migrate().migrationsExecuted).isEqualTo(2);
        var agenda = Flyway.configure().dataSource(url, "auditor_pruebas", "")
                .target(MigrationVersion.fromVersion("3")).load();
        assertThat(agenda.migrate().migrationsExecuted).isEqualTo(1);
        var validacion = Flyway.configure().dataSource(url, "auditor_pruebas", "")
                .target(MigrationVersion.fromVersion("4")).load();
        assertThat(validacion.migrate().migrationsExecuted).isEqualTo(1);
        var antesDeDisponibilidad = Flyway.configure().dataSource(url, "auditor_pruebas", "")
                .target(MigrationVersion.fromVersion("11")).load();
        assertThat(antesDeDisponibilidad.migrate().migrationsExecuted).isEqualTo(7);
        Flyway migrador = migrador(url);
        try (Connection conexion = conexion(url)) {
            assertThat(numero(conexion, "SELECT count(*) FROM usuarios")).isEqualTo(4);
            assertThat(numero(conexion, "SELECT count(*) FROM inmuebles")).isEqualTo(1);
            assertThat(numero(conexion, "SELECT count(*) FROM inmuebles WHERE ubicacion_confirmada=TRUE")).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM inmuebles WHERE id_sustento_actual IS NOT NULL OR id_foto_portada IS NOT NULL")).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM sustentos_inmueble")).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM fotos_inmueble")).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM citas_visita")).isEqualTo(1);
            assertThat(numero(conexion, "SELECT count(*) FROM resenas_verificadas")).isEqualTo(1);
            assertThat(numero(conexion, "SELECT count(*) FROM usuarios WHERE password IS NOT NULL")).isZero();
            String hash = texto(conexion, "SELECT password_bcrypt FROM usuarios WHERE id_usuario=101");
            assertThat(new BCryptPasswordEncoder().matches(CLAVE_ANTERIOR, hash)).isTrue();
            assertThat(texto(conexion, "SELECT estado_cuenta FROM usuarios WHERE id_usuario=103")).isEqualTo("REQUIERE_RESTABLECIMIENTO");
            assertThat(texto(conexion, "SELECT estado_cuenta FROM usuarios WHERE id_usuario=104")).isEqualTo("REQUIERE_RESTABLECIMIENTO");
            assertThat(numero(conexion, "SELECT id_propietario FROM inmuebles WHERE id_inmueble=201")).isEqualTo(102);
            assertThat(texto(conexion, "SELECT sello_verificacion FROM inmuebles WHERE id_inmueble=201"))
                    .isEqualTo("PROPIETARIO VERIFICADO");
            assertThat(texto(conexion, "SELECT motivo_rechazo FROM inmuebles WHERE id_inmueble=201")).isNull();
            assertThat(texto(conexion, "SELECT estado_disponibilidad FROM inmuebles WHERE id_inmueble=201")).isEqualTo("DISPONIBLE");
            assertThat(numero(conexion, "SELECT count(*) FROM propuestas_alquiler")).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM notificaciones")).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM pg_indexes WHERE indexname='uq_myhome_alquiler_vigente'")).isEqualTo(1);
            assertThat(numero(conexion, "SELECT count(*) FROM invitaciones_administrativas")).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM pg_indexes WHERE indexname='uq_myhome_invitacion_pendiente'")).isEqualTo(1);
            assertThat(numero(conexion, "SELECT count(*) FROM citas_visita WHERE id_inquilino IS NULL")).isEqualTo(1);
            assertThat(texto(conexion, "SELECT detalle_mascota_inquilino FROM citas_visita")).isEqualTo("Gato de 4 kg; dato histórico");
            assertThat(texto(conexion, "SELECT fecha_hora_visita FROM citas_visita")).isEqualTo("Sábado 10:30 AM - 11:15 AM");
            assertThat(numero(conexion, "SELECT count(*) FROM citas_visita WHERE inicio_visita IS NOT NULL")).isZero();
            assertThat(texto(conexion, "SELECT is_nullable FROM information_schema.columns WHERE table_name='citas_visita' AND column_name='fecha_hora_visita'"))
                    .isEqualTo("YES");
            assertThat(numero(conexion, "SELECT count(*) FROM pg_indexes WHERE indexname IN ('uq_myhome_turno_inmueble', 'uq_myhome_turno_visitante')"))
                    .isEqualTo(2);
            assertThat(numero(conexion, "SELECT count(*) FROM resenas_verificadas WHERE visible=FALSE")).isEqualTo(1);
            assertThat(texto(conexion, "SELECT promedio_resenas_legado::text FROM inmuebles")).isEqualTo("4.80");
            assertThat(texto(conexion, "SELECT data_type FROM information_schema.columns WHERE table_name='usuarios' AND column_name='id_usuario'"))
                    .isEqualTo("bigint");
            assertThat(numero(conexion, "SELECT nextval(pg_get_serial_sequence('usuarios','id_usuario'))")).isGreaterThan(104);
            String huella = huella(conexion);
            ensayarDisponibilidad(conexion, migrador);
            migrador.validate();
            assertThat(migrador.migrate().migrationsExecuted).isZero();
            assertThat(huella(conexion)).isEqualTo(huella);
        }
    }

    @Test
    void duplicadosHeredadosDetienenMigracionSinBorrarNiConvertirParcialmente() throws Exception {
        String url = System.getenv("MYHOME_LEGADO_URL").replace("myhome_legado_pruebas", "myhome_conflicto_pruebas");
        prepararLegado(url, true);
        assertThatThrownBy(() -> migrador(url).migrate()).isInstanceOf(FlywayException.class);
        try (Connection conexion = conexion(url)) {
            assertThat(numero(conexion, "SELECT count(*) FROM citas_visita")).isEqualTo(2);
            assertThat(numero(conexion, "SELECT count(*) FROM usuarios")).isEqualTo(4);
            assertThat(numero(conexion, "SELECT count(*) FROM usuarios WHERE password IS NOT NULL")).isEqualTo(2);
            assertThat(texto(conexion, "SELECT data_type FROM information_schema.columns WHERE table_name='usuarios' AND column_name='id_usuario'"))
                    .isEqualTo("integer");
            assertThat(numero(conexion, "SELECT count(*) FROM information_schema.columns WHERE table_name='citas_visita' AND column_name='id_inquilino'"))
                    .isZero();
        }
    }

    @Test
    void notificaPropuestasYaPendientesSinRepetirAvisosDelHistorial() throws Exception {
        String url = System.getenv("MYHOME_LEGADO_URL").replace("myhome_legado_pruebas", "myhome_notificaciones_pruebas");
        prepararLegado(url, false);
        Flyway.configure().dataSource(url, "auditor_pruebas", "").baselineOnMigrate(true).baselineVersion("0")
                .target(MigrationVersion.fromVersion("6")).load().migrate();
        try (Connection conexion = conexion(url); var sentencia = conexion.createStatement()) {
            sentencia.execute("UPDATE citas_visita SET id_inquilino=101, estado_cita='CONFIRMADA' WHERE id_cita=301");
            sentencia.execute("""
                    INSERT INTO propuestas_alquiler(id_propuesta,id_inmueble,id_cita,id_propietario,id_inquilino,
                        titulo_inmueble,nombre_propietario,nombre_inquilino,precio_mensual_soles,garantia_soles,
                        estado,fecha_propuesta,fecha_respuesta)
                    VALUES (501,201,301,102,101,'Título heredado','Propietario ficticio','Inquilino ficticio',1000,1000,
                        'PENDIENTE',CURRENT_TIMESTAMP,NULL),
                        (502,201,301,102,101,'Título heredado','Propietario ficticio','Inquilino ficticio',1000,1000,
                        'RECHAZADA',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                    """);
        }
        var hastaAgenda = Flyway.configure().dataSource(url, "auditor_pruebas", "").target(MigrationVersion.fromVersion("12")).load();
        assertThat(hastaAgenda.migrate().migrationsExecuted).isEqualTo(6);
        var antesDeJerarquia = Flyway.configure().dataSource(url, "auditor_pruebas", "")
                .target(MigrationVersion.fromVersion("14")).load();
        assertThat(antesDeJerarquia.migrate().migrationsExecuted).isEqualTo(2);
        Flyway migrador = migrador(url);
        var antesDePlantillas = Flyway.configure().dataSource(url, "auditor_pruebas", "")
                .target(MigrationVersion.fromVersion("20")).load();
        try (Connection conexion = conexion(url)) {
            try (var sentencia = conexion.createStatement()) {
                sentencia.execute("UPDATE usuarios SET correo='admin@demo.myhome.invalid' WHERE id_usuario=103");
                sentencia.execute("UPDATE usuarios SET rol='ADMIN', id_rol=31 WHERE id_usuario=104");
                sentencia.execute("""
                        UPDATE inmuebles SET latitud=-12.0164, longitud=-76.969, ubicacion_confirmada=TRUE
                        WHERE id_inmueble=201;
                        INSERT INTO historial_anuncios(id_inmueble,accion,observacion)
                        VALUES (201,'APROBADO',NULL),
                               (201,'UBICACION','Punto anterior: -12.0165000, -76.9690000. Punto enviado: -12.0164000, -76.9690000.'),
                               (201,'APROBADO',NULL)
                        """);
            }
            String antes = huella(conexion);
            assertThat(antesDePlantillas.migrate().migrationsExecuted).isEqualTo(6);
            assertThat(huella(conexion)).isEqualTo(antes);
            assertThat(numero(conexion, "SELECT id_usuario FROM usuarios WHERE administrador_principal")).isEqualTo(103);
            assertThat(numero(conexion, "SELECT version_acceso FROM usuarios WHERE administrador_principal")).isEqualTo(1);
            assertThat(texto(conexion, "SELECT latitud_referencia::text FROM inmuebles WHERE id_inmueble=201")).isEqualTo("-12.0165");
            assertThat(texto(conexion, "SELECT longitud_referencia::text FROM inmuebles WHERE id_inmueble=201")).isEqualTo("-76.969");
            assertThat(numero(conexion, "SELECT count(*) FROM vetos_cuenta")).isZero();
            try (var sentencia = conexion.createStatement()) {
                assertThatThrownBy(() -> sentencia.execute("UPDATE usuarios SET administrador_principal=TRUE WHERE id_usuario=104"))
                        .isInstanceOf(java.sql.SQLException.class).hasMessageContaining("uq_myhome_administrador_principal");
                assertThatThrownBy(() -> sentencia.execute("UPDATE usuarios SET vetado_hasta=CURRENT_TIMESTAMP WHERE id_usuario=103"))
                        .isInstanceOf(java.sql.SQLException.class).hasMessageContaining("ck_myhome_principal_sin_veto");
                sentencia.execute("UPDATE usuarios SET correo='principal@example.invalid' WHERE id_usuario=103");
                sentencia.execute("UPDATE usuarios SET correo='admin@demo.myhome.invalid' WHERE id_usuario=104");
            }
            assertThat(numero(conexion, "SELECT id_usuario FROM usuarios WHERE administrador_principal")).isEqualTo(103);
            assertThat(numero(conexion, "SELECT count(*) FROM notificaciones")).isEqualTo(1);
            assertThat(numero(conexion, "SELECT id_destinatario FROM notificaciones")).isEqualTo(101);
            assertThat(numero(conexion, "SELECT id_referencia FROM notificaciones")).isEqualTo(501);
            assertThat(texto(conexion, "SELECT tipo FROM notificaciones")).isEqualTo("PROPUESTA_RECIBIDA");
            assertThat(numero(conexion, "SELECT count(*) FROM notificaciones WHERE fecha_lectura IS NULL")).isEqualTo(1);
            assertThat(numero(conexion, "SELECT count(*) FROM propuestas_alquiler")).isEqualTo(2);
            assertThat(texto(conexion, "SELECT estado FROM propuestas_alquiler WHERE id_propuesta=501")).isEqualTo("PENDIENTE");
            assertThat(numero(conexion, "SELECT count(*) FROM envios_notificacion")).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM conversaciones_chat")).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM mensajes_chat")).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM reportes_chat")).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM usuarios WHERE dos_pasos OR correo_verificado_en IS NOT NULL OR avisos_correo <> 0")).isZero();
            ensayarCorreosEnCola(conexion, migrador);
            assertThat(migrador.migrate().migrationsExecuted).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM notificaciones")).isEqualTo(2);
        }
    }

    private void ensayarCorreosEnCola(Connection conexion, Flyway migrador) throws Exception {
        try (var sentencia = conexion.createStatement()) {
            sentencia.execute("""
                    INSERT INTO notificaciones (id_destinatario, tipo, id_referencia, id_inmueble, contenido, fecha_creacion)
                    VALUES (102, 'ANUNCIO_APROBADO', 601, 201, 'Aviso de prueba', CURRENT_TIMESTAMP);
                    INSERT INTO envios_notificacion (id_notificacion, clave_envio, destino, estado, intentos, siguiente_en, vence_en)
                    SELECT n.id_notificacion, gen_random_uuid(), u.correo, 'PENDIENTE',
                           CASE WHEN n.tipo = 'PROPUESTA_RECIBIDA' THEN 1 ELSE 0 END,
                           CURRENT_TIMESTAMP, CURRENT_TIMESTAMP + INTERVAL '1 hour'
                    FROM notificaciones n JOIN usuarios u ON u.id_usuario = n.id_destinatario
                    """);
        }
        String claves = "SELECT string_agg(clave_envio::text, ',' ORDER BY id_notificacion) FROM envios_notificacion";
        String antes = texto(conexion, claves);
        assertThat(migrador.migrate().migrationsExecuted).isGreaterThanOrEqualTo(9);
        assertThat(texto(conexion, claves)).isEqualTo(antes);
        assertThat(texto(conexion, "SELECT detalle_correo FROM envios_notificacion WHERE intentos = 0"))
                .isEqualTo(texto(conexion, "SELECT titulo FROM inmuebles WHERE id_inmueble = 201"));
        assertThat(numero(conexion, "SELECT count(*) FROM envios_notificacion WHERE estado = 'PENDIENTE' AND version_plantilla IS NULL"))
                .isEqualTo(2);
        assertThat(numero(conexion, "SELECT count(*) FROM restablecimientos_contrasena")).isZero();
        assertThat(numero(conexion, "SELECT count(*) FROM favoritos_inmueble")).isZero();
        assertThat(numero(conexion, "SELECT count(*) FROM inmuebles WHERE tipo_vivienda IS NOT NULL OR pausado_en IS NOT NULL"
                + " OR disponibilidad_confirmada_en IS NOT NULL")).isZero();
    }

    private void ensayarDisponibilidad(Connection conexion, Flyway migrador) throws Exception {
        try (var sentencia = conexion.createStatement()) {
            sentencia.execute("""
                    INSERT INTO inmuebles(id_inmueble,id_propietario,titulo,zona_sjl,direccion_referencia,precio_mensual_soles,
                        garantia_soles,area_m2,habitaciones,propietario_nombre,tipo_acreditacion,codigo_documento,sello_verificacion,
                        perfil_familiar,cantidad_max_hijos,especie_permitida,cantidad_max_mascotas,regla_areas_comunes)
                    SELECT 202,id_propietario,'Otro inmueble del propietario',zona_sjl,direccion_referencia,precio_mensual_soles,
                        garantia_soles,area_m2,habitaciones,propietario_nombre,tipo_acreditacion,codigo_documento,sello_verificacion,
                        perfil_familiar,cantidad_max_hijos,especie_permitida,cantidad_max_mascotas,regla_areas_comunes
                    FROM inmuebles WHERE id_inmueble=201
                    """);
            sentencia.execute("""
                    INSERT INTO citas_visita(id_cita,id_inmueble,id_inquilino,estado_cita,inicio_visita,titulo_inmueble,
                        nombre_inquilino,dni_inquilino,telefono_inquilino,detalle_mascota_inquilino)
                    SELECT fila.cita,fila.inmueble,fila.visitante,fila.estado,fila.inicio,i.titulo,
                        u.nombre_completo,u.dni,u.telefono,'Sin mascotas'
                    FROM (VALUES (302,201,101,'CONFIRMADA',CURRENT_DATE + INTERVAL '20 days 10 hours'),
                           (303,202,104,'CONFIRMADA',CURRENT_DATE + INTERVAL '20 days 10 hours 30 minutes'),
                           (304,202,104,'CONFIRMADA',CURRENT_DATE + INTERVAL '20 days 11 hours 15 minutes'),
                           (305,201,101,'CANCELADA',CURRENT_DATE + INTERVAL '20 days 10 hours 15 minutes'))
                        AS fila(cita,inmueble,visitante,estado,inicio)
                    JOIN usuarios u ON u.id_usuario=fila.visitante JOIN inmuebles i ON i.id_inmueble=fila.inmueble
                    """);
            try (var hallazgos = sentencia.executeQuery(Files.readString(Path.of("db/auditar_solapamientos_visitas.sql")))) {
                assertThat(hallazgos.next()).isTrue();
                assertThat(hallazgos.getLong("id_primera")).isEqualTo(302);
                assertThat(hallazgos.getLong("id_segunda")).isEqualTo(303);
                assertThat(hallazgos.getBoolean("mismo_propietario")).isTrue();
                assertThat(hallazgos.getBoolean("hay_visita_futura")).isTrue();
                assertThat(hallazgos.next()).isFalse();
            }
        }
        String consultaCitas = "SELECT md5(string_agg((to_jsonb(c) - 'id_veto')::text, '' ORDER BY id_cita)) FROM citas_visita c";
        String citasAntes = texto(conexion, consultaCitas);
        var hastaFavoritos = Flyway.configure().dataSource(conexion.getMetaData().getURL(), "auditor_pruebas", "")
                .target(MigrationVersion.fromVersion("25")).load();
        assertThat(hastaFavoritos.migrate().migrationsExecuted).isEqualTo(14);
        assertThat(numero(conexion, "SELECT count(*) FROM disponibilidad_visitas")).isZero();
        assertThat(numero(conexion, "SELECT count(*) FROM franjas_visita")).isZero();
        assertThat(texto(conexion, consultaCitas)).isEqualTo(citasAntes);
        ensayarRegistrosAlquiler(conexion, migrador);
    }

    private void ensayarRegistrosAlquiler(Connection conexion, Flyway migrador) throws Exception {
        try (var sentencia = conexion.createStatement()) {
            sentencia.execute("""
                    INSERT INTO propuestas_alquiler(id_propuesta,id_inmueble,id_cita,id_propietario,id_inquilino,
                        titulo_inmueble,nombre_propietario,nombre_inquilino,precio_mensual_soles,garantia_soles,
                        estado,fecha_propuesta,fecha_respuesta)
                    VALUES (501,201,302,102,101,'Anuncio histórico','Propietario ficticio','Inquilino ficticio',1000,1000,
                        'ACEPTADA',CURRENT_TIMESTAMP - INTERVAL '1 day',CURRENT_TIMESTAMP),
                        (502,202,303,102,104,'Otra propuesta','Propietario ficticio','Otra persona ficticia',1000,1000,
                        'PENDIENTE',CURRENT_TIMESTAMP,NULL)
                    """);
        }
        var hastaContratos = Flyway.configure().dataSource(conexion.getMetaData().getURL(), "auditor_pruebas", "")
                .target("28").load();
        assertThat(hastaContratos.migrate().migrationsExecuted).isEqualTo(3);
        assertThat(numero(conexion, """
                SELECT count(*) FROM alquileres a JOIN propuestas_alquiler p USING (id_propuesta)
                WHERE a.id_propuesta=501 AND a.estado='ACTIVO' AND a.fecha_inicio IS NULL AND a.fecha_fin IS NULL
                    AND a.confirmado_en=p.fecha_respuesta AND p.estado='ACEPTADA'
                """)).isEqualTo(1);
        assertThat(numero(conexion, "SELECT count(*) FROM alquileres")).isEqualTo(1);
        assertThat(texto(conexion, "SELECT estado FROM propuestas_alquiler WHERE id_propuesta=502")).isEqualTo("PENDIENTE");
        assertThat(texto(conexion, "SELECT estado_disponibilidad FROM inmuebles WHERE id_inmueble=201")).isEqualTo("ALQUILADO");
        assertThat(numero(conexion, """
                SELECT count(*) FROM pg_indexes
                WHERE indexname IN ('uq_myhome_alquiler_activo', 'uq_myhome_propuesta_pendiente')
                """)).isEqualTo(2);
        assertThat(numero(conexion, "SELECT count(*) FROM pg_indexes WHERE indexname='uq_myhome_alquiler_vigente'")).isZero();
        try (var sentencia = conexion.createStatement()) {
            assertThatThrownBy(() -> sentencia.execute("""
                    INSERT INTO alquileres(id_propuesta,id_inmueble,confirmado_en,estado)
                    VALUES (502,202,CURRENT_TIMESTAMP,'ACTIVO')
                    """)).isInstanceOfSatisfying(java.sql.SQLException.class,
                    excepcion -> assertThat(excepcion.getSQLState()).isEqualTo("23503"));
            sentencia.execute("""
                    INSERT INTO propuestas_alquiler(id_propuesta,id_inmueble,id_cita,id_propietario,id_inquilino,
                        titulo_inmueble,nombre_propietario,nombre_inquilino,precio_mensual_soles,garantia_soles,
                        estado,fecha_propuesta,fecha_respuesta)
                    SELECT 503,id_inmueble,id_cita,id_propietario,id_inquilino,titulo_inmueble,nombre_propietario,
                        nombre_inquilino,precio_mensual_soles,garantia_soles,estado,fecha_propuesta,fecha_respuesta
                    FROM propuestas_alquiler WHERE id_propuesta=501
                    """);
            assertThatThrownBy(() -> sentencia.execute("""
                    INSERT INTO alquileres(id_propuesta,id_inmueble,confirmado_en,estado)
                    VALUES (503,201,CURRENT_TIMESTAMP,'ACTIVO')
                    """)).isInstanceOfSatisfying(java.sql.SQLException.class,
                    excepcion -> assertThat(excepcion.getSQLState()).isEqualTo("23505"));
            sentencia.execute("DELETE FROM propuestas_alquiler WHERE id_propuesta=503");
        }
        ensayarRetiroDeContrasenas(conexion, migrador);
    }

    private void ensayarRetiroDeContrasenas(Connection conexion, Flyway migrador) throws Exception {
        try (var sentencia = conexion.createStatement()) {
            sentencia.execute("UPDATE usuarios SET password = 'dato ficticio pendiente' WHERE id_usuario=101");
            assertThatThrownBy(() -> migrador.migrate()).isInstanceOf(FlywayException.class)
                    .hasMessageContaining("Quedan credenciales heredadas");
            assertThat(numero(conexion, "SELECT count(*) FROM usuarios WHERE password IS NOT NULL")).isEqualTo(1);
            sentencia.execute("UPDATE usuarios SET password = NULL WHERE id_usuario=101");
        }
        migrador.migrate();
        assertThat(numero(conexion, """
                SELECT count(*) FROM information_schema.columns
                WHERE table_schema=current_schema() AND table_name='usuarios' AND column_name='password'
                """)).isZero();
    }

    private Flyway migrador(String url) {
        return Flyway.configure().dataSource(url, "auditor_pruebas", "")
                .baselineOnMigrate(true).baselineVersion("0").load();
    }

    private Connection conexion(String url) throws Exception {
        if (!url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_(legado|conflicto|notificaciones)_pruebas")) {
            throw new IllegalArgumentException("Solo se admiten las bases temporales del verificador.");
        }
        return DriverManager.getConnection(url, "auditor_pruebas", "");
    }

    private void prepararLegado(String url, boolean duplicado) throws Exception {
        try (Connection conexion = conexion(url); var recurso = getClass().getResourceAsStream("/legado/script_bd_myhome_postgresql16.sql")) {
            if (recurso == null) { throw new IllegalStateException("Falta el esquema de prueba."); }
            conexion.setAutoCommit(false);
            try (var sentencia = conexion.createStatement()) {
                sentencia.execute(new String(recurso.readAllBytes(), StandardCharsets.UTF_8));
                // Hibernate añadía esta columna al ejecutar la aplicación anterior.
                sentencia.execute("ALTER TABLE usuarios ADD COLUMN password VARCHAR(255)");
                sentencia.execute("INSERT INTO roles(id_rol,nombre_rol,descripcion) VALUES (7,'INQUILINO','Prueba'),(13,'PROPIETARIO','Prueba'),(29,'REPRESENTANTE','Prueba'),(31,'ADMIN','Prueba')");
                try (var insercion = conexion.prepareStatement("INSERT INTO usuarios(id_usuario,id_rol,dni,nombre_completo,correo,password_bcrypt,password,telefono) VALUES (?,?,?,?,?,?,?,?)")) {
                    for (int indice = 1; indice <= 4; indice++) {
                        insercion.setInt(1, 100 + indice);
                        insercion.setInt(2, indice == 2 ? 13 : indice == 3 ? 31 : 7);
                        insercion.setString(3, "8100000" + indice);
                        insercion.setString(4, "Cuenta heredada ficticia " + indice);
                        insercion.setString(5, "LEGADO" + indice + "@EXAMPLE.INVALID");
                        insercion.setString(6, "hash-heredado-no-verificable");
                        insercion.setString(7, indice == 1 || indice == 3 ? CLAVE_ANTERIOR : null);
                        insercion.setString(8, "900000001");
                        insercion.addBatch();
                    }
                    insercion.executeBatch();
                }
                sentencia.execute("INSERT INTO inmuebles(id_inmueble,id_propietario,titulo,zona_sjl,direccion_referencia,precio_mensual_soles,garantia_soles,area_m2,habitaciones,propietario_nombre,tipo_acreditacion,codigo_documento,sello_verificacion,perfil_familiar,cantidad_max_hijos,especie_permitida,cantidad_max_mascotas,regla_areas_comunes) VALUES (201,102,'Título heredado','Campoy','Dirección ficticia',1000,1000,70,2,'Propietario ficticio','Partida Registral SUNARP','FICTICIO','PROPIETARIO VERIFICADO','Familia con hijos',2,'Perros y Gatos',1,'Normas ficticias')");
                sentencia.execute("INSERT INTO citas_visita(id_cita,id_inmueble,titulo_inmueble,nombre_inquilino,dni_inquilino,telefono_inquilino,detalle_mascota_inquilino,fecha_hora_visita) VALUES (301,201,'Título heredado','Cuenta ficticia','81000001','900000001','Gato de 4 kg; dato histórico','Sábado 10:30 AM - 11:15 AM')");
                if (duplicado) {
                    sentencia.execute("INSERT INTO citas_visita(id_inmueble,titulo_inmueble,nombre_inquilino,dni_inquilino,telefono_inquilino,detalle_mascota_inquilino,fecha_hora_visita) SELECT id_inmueble,titulo_inmueble,nombre_inquilino,dni_inquilino,telefono_inquilino,detalle_mascota_inquilino,fecha_hora_visita FROM citas_visita WHERE id_cita=301");
                }
                sentencia.execute("INSERT INTO resenas_verificadas(id_resena,id_inmueble,titulo_inmueble,nombre_autor,codigo_contrato_cerrado,pts_comunicacion,pts_veracidad_fotos,pts_trato_mascotas,pts_instalaciones,pts_seguridad_ruido_sjl,pts_cumplimiento,promedio_seis_criterios,comentario) VALUES (401,201,'Título heredado','Autor ficticio','CONTRATO-LEGADO',5,5,5,5,5,5,5,'Opinión histórica sin autor por ID.')");
                conexion.commit();
            } catch (Exception excepcion) {
                conexion.rollback();
                throw excepcion;
            }
        }
    }

    private long numero(Connection conexion, String sql) throws Exception {
        try (var consulta = conexion.createStatement(); var resultado = consulta.executeQuery(sql)) {
            resultado.next(); return resultado.getLong(1);
        }
    }

    private String texto(Connection conexion, String sql) throws Exception {
        try (var consulta = conexion.createStatement(); var resultado = consulta.executeQuery(sql)) {
            resultado.next(); return resultado.getString(1);
        }
    }

    private String huella(Connection conexion) throws Exception {
        return texto(conexion, """
                SELECT md5(string_agg((to_jsonb(u) - ARRAY['correo_verificado_en', 'dos_pasos', 'version_acceso', 'avisos_correo',
                    'administrador_principal', 'rol_anterior', 'vetado_hasta', 'password'])::text,
                    '' ORDER BY id_usuario)) FROM usuarios u
                """);
    }
}
