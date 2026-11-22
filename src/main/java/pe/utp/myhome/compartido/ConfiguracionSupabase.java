package pe.utp.myhome.compartido;

import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
@Profile("supabase")
public class ConfiguracionSupabase {
    private static final String ESQUEMA = "myhome";
    private static final String ROL_APLICACION = "myhome_aplicacion";
    private static final String ROL_MIGRACIONES = "myhome_migraciones";

    @Bean
    HikariDataSource datosSupabase(Environment entorno) {
        if (entorno.getProperty("spring.flyway.enabled", Boolean.class, false)) {
            throw new IllegalStateException("Usa migrar-supabase en un proceso separado para actualizar la base.");
        }

        var origen = conectar(entorno, ROL_APLICACION, "MYHOME_DB_CLAVE", 5);
        try {
            comprobarRol(origen, ROL_APLICACION, false);
            return origen;
        } catch (RuntimeException excepcion) {
            origen.close();
            throw excepcion;
        }
    }

    public static void migrar(Environment entorno) {
        try (var origen = conectar(entorno, ROL_MIGRACIONES, "MYHOME_DB_CLAVE_MIGRACIONES", 2)) {
            comprobarRol(origen, ROL_MIGRACIONES, true);
            var resultado = Flyway.configure().dataSource(origen).defaultSchema(ESQUEMA).schemas(ESQUEMA)
                    .createSchemas(false).baselineOnMigrate(false).cleanDisabled(true).load().migrate();
            System.out.printf("Migraciones aplicadas en %s: %d%n", ESQUEMA, resultado.migrationsExecuted);
        }
    }

    private static HikariDataSource conectar(Environment entorno, String rol, String variableClave, int limite) {
        String servidor = entorno.getRequiredProperty("MYHOME_DB_HOST");
        int puerto = entorno.getProperty("MYHOME_DB_PUERTO", Integer.class, 5432);
        String proyecto = entorno.getProperty("MYHOME_DB_PROYECTO", "");
        String clave = entorno.getRequiredProperty(variableClave);
        Path certificado = Path.of(entorno.getRequiredProperty("MYHOME_DB_CERTIFICADO"));

        if (!servidor.matches("[a-zA-Z0-9][a-zA-Z0-9.-]{0,252}") || puerto < 1 || puerto > 65535) {
            throw new IllegalArgumentException("Revisa MYHOME_DB_HOST y MYHOME_DB_PUERTO.");
        }
        if (!proyecto.matches("[a-z0-9]{0,40}")) {
            throw new IllegalArgumentException("MYHOME_DB_PROYECTO debe contener la referencia del proyecto de Supabase.");
        }
        if (clave.isBlank()) {
            throw new IllegalArgumentException("Configura " + variableClave + " con la contraseña del rol PostgreSQL.");
        }
        if (!Files.isRegularFile(certificado) || !Files.isReadable(certificado)) {
            throw new IllegalArgumentException("MYHOME_DB_CERTIFICADO debe apuntar a un archivo CA legible.");
        }

        var origen = new HikariDataSource();
        origen.setJdbcUrl("jdbc:postgresql://%s:%d/postgres".formatted(servidor, puerto));
        origen.setUsername(proyecto.isEmpty() ? rol : rol + "." + proyecto);
        origen.setPassword(clave);
        origen.setMaximumPoolSize(limite);
        origen.setMinimumIdle(0);
        origen.setConnectionTimeout(10_000);
        origen.setConnectionInitSql("SET search_path TO " + ESQUEMA + ", pg_temp");
        origen.addDataSourceProperty("connectTimeout", "5");
        origen.addDataSourceProperty("gssEncMode", "disable");
        origen.addDataSourceProperty("sslmode", "verify-full");
        origen.addDataSourceProperty("sslrootcert", certificado.toAbsolutePath().toString());
        return origen;
    }

    private static void comprobarRol(HikariDataSource origen, String rol, boolean propietario) {
        try (var conexion = origen.getConnection(); var consulta = conexion.prepareStatement("""
                SELECT session_user = current_user AND current_user = ? AND current_schema() = esquema.nspname
                    AND (esquema.nspowner = rol.oid) = ? AND has_schema_privilege(esquema.oid, 'CREATE') = ?
                    AND NOT (rol.rolsuper OR rol.rolcreatedb OR rol.rolcreaterole OR rol.rolreplication OR rol.rolbypassrls)
                    AND NOT has_database_privilege(current_database(), 'CREATE')
                    AND NOT EXISTS (SELECT FROM pg_auth_members WHERE member = rol.oid)
                    AND NOT EXISTS (SELECT FROM pg_namespace otro WHERE otro.oid <> esquema.oid
                        AND otro.nspname !~ '^pg_(toast_)?temp_' AND has_schema_privilege(otro.oid, 'CREATE'))
                FROM pg_roles rol CROSS JOIN pg_namespace esquema
                WHERE rol.rolname = current_user AND esquema.nspname = ?
                """)) {
            consulta.setString(1, rol);
            consulta.setBoolean(2, propietario);
            consulta.setBoolean(3, propietario);
            consulta.setString(4, ESQUEMA);
            try (var filas = consulta.executeQuery()) {
                if (!filas.next() || !filas.getBoolean(1)) {
                    throw new IllegalStateException("Revisa el esquema y los permisos de " + rol
                            + " según db/SUPABASE.md.");
                }
            }
        } catch (SQLException excepcion) {
            throw new IllegalStateException("No se pudo comprobar la conexión PostgreSQL para " + rol + ".", excepcion);
        }
    }
}
