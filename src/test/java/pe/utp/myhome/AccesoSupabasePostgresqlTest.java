package pe.utp.myhome;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import pe.utp.myhome.cuenta.RepositorioRoles;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.cuenta.Usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "MYHOME_LEGADO_URL", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_legado_pruebas")
class AccesoSupabasePostgresqlTest {
    private static final String MIGRACIONES = "myhome_migraciones";
    private static final String APLICACION = "myhome_aplicacion";

    @BeforeAll
    static void prepararBasePrivada() throws Exception {
        var configuracion = Flyway.configure().dataSource(direccion(), MIGRACIONES, "").defaultSchema("myhome")
                .createSchemas(false).target("28");
        configuracion.load().migrate();
        try (var conexion = conectar(MIGRACIONES); var consulta = conexion.createStatement()) {
            consulta.execute("""
                    GRANT USAGE ON SCHEMA myhome TO anon, authenticated, service_role;
                    GRANT SELECT ON ALL TABLES IN SCHEMA myhome TO anon, authenticated, service_role;
                    GRANT USAGE ON ALL SEQUENCES IN SCHEMA myhome TO PUBLIC;
                    """);
        }
        configuracion.target("latest").load().migrate();
    }

    @Test
    void aplicaPrivilegiosLimitadosAlRolDeSpring() throws Exception {
        try (var conexion = conectar(APLICACION); var consulta = conexion.createStatement()) {
            assertThat(numero(consulta, "SELECT count(*) FROM myhome.flyway_schema_history")).isGreaterThanOrEqualTo(30);
            denegado(consulta, "SET ROLE myhome_migraciones");
            denegado(consulta, "CREATE TABLE myhome.intrusa (id integer)");
            denegado(consulta, "CREATE TABLE public.intrusa (id integer)");
            denegado(consulta, "ALTER TABLE myhome.usuarios ADD COLUMN intrusa text");
            denegado(consulta, "TRUNCATE myhome.usuarios");
            denegado(consulta, "DELETE FROM myhome.usuarios WHERE false");
            denegado(consulta, "UPDATE myhome.flyway_schema_history SET success = false WHERE false");
            denegado(consulta, "UPDATE myhome.roles SET nombre_rol = 'otro' WHERE false");
            denegado(consulta, "SELECT * FROM myhome.expedientes_verificacion");
        }
    }

    @Test
    void deniegaLaApiYProtegeFilasAnteUnPermisoAccidental() throws Exception {
        try (var conexion = conectar("auditor_pruebas"); var consulta = conexion.createStatement()) {
            for (String rol : new String[]{"anon", "authenticated", "service_role"}) {
                consulta.execute("SET ROLE " + rol);
                try {
                    denegado(consulta, "SELECT * FROM myhome.usuarios");
                    denegado(consulta, "SELECT * FROM myhome.contratos_alquiler");
                } finally {
                    consulta.execute("RESET ROLE");
                }
            }
            assertThat(numero(consulta, """
                    SELECT count(*) FROM pg_class WHERE relnamespace = 'myhome'::regnamespace
                        AND relkind IN ('r', 'p') AND relname <> 'flyway_schema_history' AND NOT relrowsecurity
                    """)).isZero();
            conexion.setAutoCommit(false);
            try {
                consulta.execute("GRANT USAGE ON SCHEMA myhome TO anon");
                consulta.execute("GRANT SELECT ON myhome.roles TO anon");
                consulta.execute("SET LOCAL ROLE anon");
                assertThat(numero(consulta, "SELECT count(*) FROM myhome.roles")).isZero();
            } finally {
                conexion.rollback();
            }
        }
    }

    @Test
    void arrancaSpringConElRolLimitadoYConservaLaEscrituraNormal() {
        try (var contexto = new SpringApplicationBuilder(MyHomeApplication.class).run(
                "--spring.main.web-application-type=none", "--spring.config.location=classpath:/application-pruebas.properties",
                "--spring.datasource.url=" + direccion(), "--spring.datasource.username=" + APLICACION,
                "--spring.datasource.password=", "--spring.flyway.enabled=false",
                "--spring.jpa.hibernate.ddl-auto=validate", "--spring.jpa.properties.hibernate.default_schema=myhome",
                "--myhome.verificar-esquema=true", "--logging.level.root=ERROR")) {
            var usuarios = contexto.getBean(RepositorioUsuarios.class);
            var roles = contexto.getBean(RepositorioRoles.class);
            var usuario = new Usuario();
            usuario.setIdRol(roles.buscarIdentificador("INQUILINO"));
            usuario.setRol("INQUILINO");
            usuario.setNombreCompleto("Cuenta de prueba");
            usuario.setDni("80999999");
            usuario.setCorreo("aislamiento@example.invalid");
            usuario.setContrasenaHash(new BCryptPasswordEncoder(4).encode("clave ficticia para PostgreSQL"));
            assertThat(usuarios.saveAndFlush(usuario).getIdUsuario()).isPositive();
            usuario.setTelefono("999999999");
            usuarios.saveAndFlush(usuario);
            assertThat(usuarios.findById(usuario.getIdUsuario())).get().extracting(Usuario::getTelefono)
                    .isEqualTo("999999999");
        }
    }

    @Test
    void nuevasTablasYFuncionesRequierenPermisosExplicitos() throws Exception {
        try (var conexion = conectar(MIGRACIONES); var consulta = conexion.createStatement()) {
            conexion.setAutoCommit(false);
            try {
                consulta.execute("CREATE TABLE myhome.prueba_privilegios (id integer)");
                consulta.execute("CREATE FUNCTION myhome.prueba_privilegios() RETURNS int LANGUAGE sql RETURN 1");
                assertThat(numero(consulta, """
                        SELECT count(*) FROM pg_roles WHERE rolname IN ('myhome_aplicacion', 'anon', 'authenticated', 'service_role')
                            AND (has_table_privilege(rolname, 'myhome.prueba_privilegios', 'SELECT')
                              OR has_function_privilege(rolname, 'myhome.prueba_privilegios()', 'EXECUTE'))
                        """)).isZero();
            } finally {
                conexion.rollback();
            }
        }
    }

    private static String direccion() {
        String url = System.getenv("MYHOME_LEGADO_URL");
        if (url == null || !url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_legado_pruebas")) {
            throw new IllegalStateException("Solo se admite la instancia temporal de pruebas.");
        }
        return url.replace("myhome_legado_pruebas", "myhome_seguridad_pruebas") + "?currentSchema=myhome,pg_temp";
    }

    private static Connection conectar(String rol) throws SQLException {
        return DriverManager.getConnection(direccion(), rol, "");
    }

    private static long numero(Statement consulta, String sql) throws SQLException {
        try (var filas = consulta.executeQuery(sql)) {
            filas.next();
            return filas.getLong(1);
        }
    }

    private static void denegado(Statement consulta, String sql) {
        assertThatThrownBy(() -> consulta.execute(sql)).isInstanceOfSatisfying(SQLException.class,
                excepcion -> assertThat(excepcion.getSQLState()).isEqualTo("42501"));
    }
}
