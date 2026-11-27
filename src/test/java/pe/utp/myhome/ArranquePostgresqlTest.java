package pe.utp.myhome;

import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;
import pe.utp.myhome.cuenta.VerificadorDni;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@EnabledIfEnvironmentVariable(named = "MYHOME_LEGADO_URL", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_legado_pruebas")
class ArranquePostgresqlTest {
    @Test
    void herramientaLocalCreaYRestableceAdministradorSinServidorHttp() throws Exception {
        String url = direccion("mantenimiento");
        String primera = UUID.randomUUID().toString();
        List<String> argumentos = argumentos(url);
        argumentos.addAll(List.of("--MYHOME_CUENTA_ACCION=crear-admin", "--MYHOME_CUENTA_CORREO=admin-prueba@example.invalid",
                "--MYHOME_CUENTA_CLAVE=" + primera, "--MYHOME_CUENTA_DNI=89999999"));
        List<String> creacion = List.copyOf(argumentos);
        comprobarAltaRechazada(creacion, "No encontramos el DNI",
                withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
                        .body("""
                              {"success":false,"message":"Documento no encontrado"}
                              """));
        comprobarAltaRechazada(creacion, "No pudimos obtener un nombre válido", withSuccess("""
                {"success":true,"data":{"dni":"89999999","nombres":"Alba"}}
                """, MediaType.APPLICATION_JSON));
        comprobarAltaRechazada(creacion, "No pudimos obtener un nombre válido", withSuccess("""
                {"success":true,"data":{"dni":"89999999","nombres":"Oficina","apellidoPaterno":"de Seguridad"}}
                """, MediaType.APPLICATION_JSON));
        comprobarAltaRechazada(creacion, "No pudimos verificar tu DNI", withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        try (var conexion = DriverManager.getConnection(url, "auditor_pruebas", ""); var consulta = conexion.createStatement();
             var resultado = consulta.executeQuery("SELECT id_usuario FROM usuarios")) {
            assertThat(resultado.next()).isFalse();
        }
        var contexto = ejecutarAlta(creacion, withSuccess("""
                {"success":true,"data":{"dni":"89999999","nombres":"Alba","apellidoPaterno":"Ficticia",
                 "nombreCompleto":"FICTICIA, ALBA"}}
                """, MediaType.APPLICATION_JSON));
        assertThat(contexto.isActive()).isFalse();
        try (var conexion = DriverManager.getConnection(url, "auditor_pruebas", ""); var consulta = conexion.createStatement();
             var resultado = consulta.executeQuery("SELECT rol,password_bcrypt,estado_cuenta,nombre_completo FROM usuarios")) {
            assertThat(resultado.next()).isTrue();
            assertThat(resultado.getString(1)).isEqualTo("ADMIN");
            assertThat(new BCryptPasswordEncoder().matches(primera, resultado.getString(2))).isTrue();
            assertThat(resultado.getString(3)).isEqualTo("ACTIVO");
            assertThat(resultado.getString(4)).isEqualTo("Alba Ficticia");
            assertThat(resultado.next()).isFalse();
        }
        comprobarAltaRechazada(creacion, "El correo o DNI ya se encuentra registrado", null);
        String segunda = UUID.randomUUID().toString();
        argumentos = argumentos(url);
        argumentos.addAll(List.of("--MYHOME_CUENTA_ACCION=restablecer", "--MYHOME_CUENTA_CORREO=admin-prueba@example.invalid",
                "--MYHOME_CUENTA_CLAVE=" + segunda));
        contexto = new SpringApplicationBuilder(MyHomeApplication.class).profiles("mantenimiento")
                .run(argumentos.toArray(String[]::new));
        assertThat(contexto.isActive()).isFalse();
        try (var conexion = DriverManager.getConnection(url, "auditor_pruebas", ""); var consulta = conexion.createStatement();
             var resultado = consulta.executeQuery("SELECT password_bcrypt FROM usuarios")) {
            resultado.next();
            assertThat(new BCryptPasswordEncoder().matches(segunda, resultado.getString(1))).isTrue();
            assertThat(new BCryptPasswordEncoder().matches(primera, resultado.getString(1))).isFalse();
        }

        String claveRecuperada = UUID.randomUUID().toString();
        List<String> recuperacion = argumentos(url);
        recuperacion.addAll(List.of("--MYHOME_CUENTA_ACCION=recuperar-admin",
                "--MYHOME_CUENTA_CORREO=admin-prueba@example.invalid", "--MYHOME_CUENTA_CLAVE=" + claveRecuperada));
        assertThatThrownBy(() -> new SpringApplicationBuilder(MyHomeApplication.class).profiles("mantenimiento")
                .run(recuperacion.toArray(String[]::new)))
                .hasStackTraceContaining("La cuenta indicada no es un administrador pendiente");
        try (var conexion = DriverManager.getConnection(url, "auditor_pruebas", ""); var consulta = conexion.createStatement()) {
            assertThat(consulta.executeUpdate("""
                    UPDATE usuarios SET estado_cuenta = 'REQUIERE_RESTABLECIMIENTO'
                    WHERE rol = 'ADMIN' AND correo = 'admin-prueba@example.invalid'
                    """)).isEqualTo(1);
        }
        contexto = new SpringApplicationBuilder(MyHomeApplication.class).profiles("mantenimiento")
                .run(recuperacion.toArray(String[]::new));
        assertThat(contexto.isActive()).isFalse();
        try (var conexion = DriverManager.getConnection(url, "auditor_pruebas", ""); var consulta = conexion.createStatement();
             var resultado = consulta.executeQuery("SELECT rol,password_bcrypt,estado_cuenta FROM usuarios")) {
            assertThat(resultado.next()).isTrue();
            assertThat(resultado.getString(1)).isEqualTo("ADMIN");
            assertThat(new BCryptPasswordEncoder().matches(claveRecuperada, resultado.getString(2))).isTrue();
            assertThat(resultado.getString(3)).isEqualTo("ACTIVO");
            assertThat(resultado.next()).isFalse();
        }
    }

    private void comprobarAltaRechazada(List<String> argumentos, String mensaje, ResponseCreator respuesta) {
        assertThatThrownBy(() -> ejecutarAlta(argumentos, respuesta))
                .hasStackTraceContaining(mensaje);
    }

    private ConfigurableApplicationContext ejecutarAlta(List<String> argumentos, ResponseCreator respuesta) {
        var constructor = RestClient.builder();
        var simulacion = MockRestServiceServer.bindTo(constructor).build();
        if (respuesta != null) {
            simulacion.expect(requestTo("https://api-consultas.intifact.com/api/v1/dni/89999999"))
                    .andExpect(method(HttpMethod.GET))
                    .andExpect(header("Authorization", "Bearer clave-ficticia"))
                    .andRespond(respuesta);
        }
        try {
            return new SpringApplicationBuilder(MyHomeApplication.class).profiles("mantenimiento")
                    .initializers((GenericApplicationContext contexto) -> contexto.registerBean(
                            "verificadorDniSimulado", VerificadorDni.class,
                            () -> new VerificadorDni("clave-ficticia", constructor.build()), definicion -> definicion.setPrimary(true)))
                    .run(argumentos.toArray(String[]::new));
        } finally {
            simulacion.verify();
        }
    }

    @Test
    void dosArranquesNoCambianUsuariosNiDatosFamiliaresHeredados() throws Exception {
        String url = direccion("arranque");
        try (var contexto = new SpringApplicationBuilder(MyHomeApplication.class).run(argumentos(url).toArray(String[]::new))) {
            try (var conexion = DriverManager.getConnection(url, "auditor_pruebas", ""); var consulta = conexion.createStatement()) {
                String hash = new BCryptPasswordEncoder(4).encode(UUID.randomUUID().toString());
                try (var insercion = conexion.prepareStatement("INSERT INTO usuarios(id_rol,nombre_completo,correo,dni,telefono,password_bcrypt,rol,estado_cuenta) SELECT id_rol,'Cuenta histórica','historica@example.invalid','81111111','',?,'INQUILINO','ACTIVO' FROM roles WHERE nombre_rol='INQUILINO'")) {
                    insercion.setString(1, hash); insercion.executeUpdate();
                }
                consulta.execute("INSERT INTO inmuebles(titulo) VALUES ('Inmueble histórico por conciliar')");
                consulta.execute("INSERT INTO citas_visita(id_inmueble,nombre_inquilino,detalle_mascota_inquilino) SELECT id_inmueble,'Andrea ficticia de pruebas','Mascota de 4 kg' FROM inmuebles");
            }
        }
        String anterior = huella(url);
        List<String> sinMigrar = argumentos(url);
        sinMigrar.replaceAll(argumento -> argumento.equals("--spring.flyway.enabled=true")
                ? "--spring.flyway.enabled=false" : argumento);
        try (var contexto = new SpringApplicationBuilder(MyHomeApplication.class).run(sinMigrar.toArray(String[]::new))) {
            assertThat(huella(url)).isEqualTo(anterior);
        }
    }

    private String direccion(String tipo) {
        String origen = System.getenv("MYHOME_LEGADO_URL");
        if (origen == null || !origen.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_legado_pruebas")) {
            throw new IllegalArgumentException("Se requiere la instancia temporal de pruebas.");
        }
        return origen.replace("myhome_legado_pruebas", "myhome_" + tipo + "_pruebas");
    }

    private List<String> argumentos(String url) {
        return new ArrayList<>(List.of("--spring.main.web-application-type=none",
                "--spring.config.location=classpath:/application-pruebas.properties",
                "--spring.datasource.url=" + url, "--spring.datasource.hikari.jdbc-url=" + url,
                "--spring.datasource.username=auditor_pruebas", "--spring.datasource.password=",
                "--spring.datasource.hikari.username=auditor_pruebas", "--spring.datasource.hikari.password=",
                "--spring.flyway.enabled=true", "--spring.flyway.url=" + url,
                "--spring.flyway.user=auditor_pruebas", "--spring.flyway.password=",
                "--spring.flyway.baseline-on-migrate=false", "--spring.jpa.hibernate.ddl-auto=validate",
                "--myhome.verificar-esquema=true", "--logging.level.root=ERROR", "--spring.main.banner-mode=off"));
    }

    private String huella(String url) throws Exception {
        StringBuilder huellas = new StringBuilder();
        try (var conexion = DriverManager.getConnection(url, "auditor_pruebas", ""); var consulta = conexion.createStatement()) {
            for (String[] tabla : new String[][]{{"usuarios", "id_usuario"}, {"inmuebles", "id_inmueble"}, {"citas_visita", "id_cita"}}) {
                try (var resultado = consulta.executeQuery("SELECT md5(string_agg(row_to_json(t)::text,'' ORDER BY " + tabla[1] + ")) FROM " + tabla[0] + " t")) {
                    resultado.next(); huellas.append(resultado.getString(1));
                }
            }
        }
        return huellas.toString();
    }
}
