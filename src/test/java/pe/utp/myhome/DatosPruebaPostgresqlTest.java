package pe.utp.myhome;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "MYHOME_LEGADO_URL", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_legado_pruebas")
class DatosPruebaPostgresqlTest {
    @BeforeEach
    void prepararBaseDedicada() throws Exception {
        try (Connection conexion = conexion(); var sentencia = conexion.createStatement()) {
            sentencia.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public");
        }
    }

    @Test
    void cargaEscenariosConClavesValidasYLaReejecucionConservaCambiosYFilasAjenas() throws Exception {
        migrar(null);
        try (Connection conexion = conexion(); var sentencia = conexion.createStatement()) {
            sentencia.execute("""
                    INSERT INTO usuarios(id_rol,nombre_completo,correo,dni,rol,password_bcrypt)
                    SELECT id_rol,'Cuenta anterior ficticia','anterior@example.invalid','00000999','INQUILINO','hash-anterior'
                    FROM roles WHERE nombre_rol='INQUILINO'
                    """);
            cargar(conexion);
            assertThat(numero(conexion, "SELECT count(*) FROM usuarios")).isEqualTo(9);
            assertThat(numero(conexion, "SELECT count(*) FROM inmuebles")).isEqualTo(11);
            assertThat(numero(conexion, "SELECT count(*) FROM citas_visita")).isEqualTo(11);
            assertThat(numero(conexion, "SELECT count(*) FROM propuestas_alquiler")).isEqualTo(4);
            assertThat(numero(conexion, "SELECT count(*) FROM notificaciones")).isEqualTo(8);
            assertThat(numero(conexion, "SELECT count(*) FROM historial_anuncios")).isEqualTo(10);
            assertThat(numero(conexion, "SELECT count(*) FROM resenas_verificadas")).isEqualTo(2);
            assertThat(numero(conexion, """
                    SELECT count(*) FROM information_schema.columns
                    WHERE table_schema=current_schema() AND table_name='usuarios' AND column_name='password'
                    """)).isZero();
            try (var filas = sentencia.executeQuery("SELECT password_bcrypt FROM usuarios WHERE correo LIKE '%@demo.myhome.invalid'")) {
                var codificador = new BCryptPasswordEncoder();
                while (filas.next()) { assertThat(codificador.matches("MyHome-Demo2026!", filas.getString(1))).isTrue(); }
            }
            assertThat(numero(conexion, """
                    SELECT count(*) FROM citas_visita WHERE inicio_visita > CURRENT_TIMESTAMP
                    AND (inicio_visita > CURRENT_TIMESTAMP + INTERVAL '28 days'
                        OR extract(isodow FROM inicio_visita AT TIME ZONE 'America/Lima') NOT IN (6,7))
                    """)).isZero();
            assertThat(numero(conexion, """
                    SELECT count(*) FROM propuestas_alquiler p JOIN inmuebles i USING(id_inmueble)
                    WHERE (p.estado='ACEPTADA') <> (i.estado_disponibilidad='ALQUILADO')
                    """)).isZero();
            sentencia.execute("UPDATE inmuebles SET precio_mensual_soles=1234 WHERE codigo_documento='DEMO-001'");
            sentencia.execute("UPDATE notificaciones SET fecha_lectura=CURRENT_TIMESTAMP");
            cargar(conexion);
            assertThat(numero(conexion, "SELECT count(*) FROM usuarios")).isEqualTo(9);
            assertThat(numero(conexion, "SELECT count(*) FROM inmuebles")).isEqualTo(11);
            assertThat(numero(conexion, "SELECT precio_mensual_soles FROM inmuebles WHERE codigo_documento='DEMO-001'")).isEqualTo(1234);
            assertThat(numero(conexion, "SELECT count(*) FROM notificaciones WHERE fecha_lectura IS NULL")).isZero();
            assertThat(numero(conexion, "SELECT count(*) FROM usuarios WHERE correo='anterior@example.invalid' AND password_bcrypt='hash-anterior'"))
                    .isEqualTo(1);
        }
    }

    @Test
    void unConflictoDeIdentidadCancelaTodaLaCargaSinReemplazarLaCuenta() throws Exception {
        migrar(null);
        try (Connection conexion = conexion(); var sentencia = conexion.createStatement()) {
            sentencia.execute("""
                    INSERT INTO usuarios(nombre_completo,correo,dni,rol,password_bcrypt)
                    VALUES('Otra cuenta ficticia','ajena@example.invalid','00000004','INQUILINO','hash-conservado')
                    """);
            assertThatThrownBy(() -> cargar(conexion)).isInstanceOf(java.sql.SQLException.class)
                    .hasMessageContaining("correo o DNI reservado");
            sentencia.execute("ROLLBACK");
            assertThat(numero(conexion, "SELECT count(*) FROM usuarios WHERE password_bcrypt='hash-conservado'")).isEqualTo(1);
            assertThat(numero(conexion, "SELECT count(*) FROM usuarios")).isEqualTo(1);
            assertThat(numero(conexion, "SELECT count(*) FROM inmuebles")).isZero();
        }
    }

    @Test
    void v8ConservaElMotivoHeredadoSinInventarRevisorOFecha() throws Exception {
        migrar("7");
        try (Connection conexion = conexion(); var sentencia = conexion.createStatement()) {
            sentencia.execute("INSERT INTO inmuebles(titulo,sello_verificacion,motivo_rechazo) VALUES('Anuncio heredado','RECHAZADO','Motivo anterior')");
        }
        migrar(null);
        try (Connection conexion = conexion(); var sentencia = conexion.createStatement();
             var filas = sentencia.executeQuery("SELECT accion,observacion,id_actor,fecha_evento FROM historial_anuncios")) {
            assertThat(filas.next()).isTrue();
            assertThat(filas.getString(1)).isEqualTo("RECHAZADO");
            assertThat(filas.getString(2)).isEqualTo("Motivo anterior");
            assertThat(filas.getObject(3)).isNull();
            assertThat(filas.getObject(4)).isNull();
            assertThat(filas.next()).isFalse();
        }
    }

    @Test
    void v9ConservaAvisosAnterioresYNoGeneraAvisosRetrospectivos() throws Exception {
        migrar("8");
        try (Connection conexion = conexion(); var sentencia = conexion.createStatement()) {
            sentencia.execute("""
                    INSERT INTO usuarios(nombre_completo,correo,dni,rol)
                    VALUES('Propietario anterior','anterior@example.invalid','00000991','PROPIETARIO');
                    INSERT INTO inmuebles(id_propietario,titulo,sello_verificacion)
                    SELECT id_usuario,'Anuncio anterior','APROBADO' FROM usuarios;
                    INSERT INTO historial_anuncios(id_inmueble,accion) SELECT id_inmueble,'APROBADO' FROM inmuebles;
                    INSERT INTO citas_visita(id_inmueble,estado_cita,inicio_visita)
                    SELECT id_inmueble,'CONFIRMADA',CURRENT_TIMESTAMP + INTERVAL '7 days' FROM inmuebles;
                    INSERT INTO notificaciones(id_destinatario,tipo,id_referencia,contenido,fecha_creacion,fecha_lectura)
                    SELECT id_usuario,'PROPUESTA_RECIBIDA',101,'Aviso anterior',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP FROM usuarios
                    """);
        }
        migrar(null);
        try (Connection conexion = conexion(); var sentencia = conexion.createStatement()) {
            assertThat(numero(conexion, "SELECT count(*) FROM notificaciones")).isEqualTo(1);
            assertThat(numero(conexion, "SELECT count(*) FROM notificaciones WHERE fecha_lectura IS NOT NULL AND id_inmueble IS NULL"))
                    .isEqualTo(1);
            sentencia.execute("""
                    INSERT INTO notificaciones(id_destinatario,tipo,id_referencia,id_inmueble,contenido,fecha_creacion)
                    SELECT i.id_propietario,'ANUNCIO_APROBADO',h.id_evento,i.id_inmueble,'Decisión nueva',CURRENT_TIMESTAMP
                    FROM inmuebles i JOIN historial_anuncios h USING(id_inmueble)
                    """);
            assertThatThrownBy(() -> sentencia.execute("""
                    INSERT INTO notificaciones(id_destinatario,tipo,id_referencia,contenido,fecha_creacion)
                    SELECT id_usuario,'ANUNCIO_RECHAZADO',102,'Sin inmueble',CURRENT_TIMESTAMP FROM usuarios
                    """)).isInstanceOf(java.sql.SQLException.class).hasMessageContaining("ck_myhome_aviso_revision_inmueble");
            assertThat(numero(conexion, "SELECT count(*) FROM notificaciones")).isEqualTo(2);
        }
    }

    private void cargar(Connection conexion) throws Exception {
        try (var sentencia = conexion.createStatement()) { sentencia.execute(Files.readString(Path.of("db/datos_prueba.sql"))); }
    }

    private void migrar(String version) {
        var configuracion = Flyway.configure().dataSource(url(), "auditor_pruebas", "");
        if (version != null) { configuracion.target(version); }
        configuracion.load().migrate();
    }

    private String url() {
        String direccion = System.getenv("MYHOME_LEGADO_URL").replace("myhome_legado_pruebas", "myhome_demostracion_pruebas");
        if (!direccion.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_demostracion_pruebas")) {
            throw new IllegalStateException("Solo se admite la base temporal de demostración del verificador.");
        }
        return direccion;
    }

    private Connection conexion() throws Exception { return DriverManager.getConnection(url(), "auditor_pruebas", ""); }

    private long numero(Connection conexion, String consulta) throws Exception {
        try (var sentencia = conexion.createStatement(); var filas = sentencia.executeQuery(consulta)) {
            filas.next();
            return filas.getLong(1);
        }
    }
}
