package pe.utp.myhome;

import com.zaxxer.hikari.HikariDataSource;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import pe.utp.myhome.cuenta.RepositorioRoles;
import pe.utp.myhome.alquileres.RepositorioAlquileres;
import pe.utp.myhome.alquileres.CondicionesAlquiler;
import pe.utp.myhome.notificaciones.RepositorioNotificaciones;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.cuenta.VerificadorDni;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.inmuebles.RepositorioHistorialAnuncios;
import pe.utp.myhome.resenas.RepositorioAcreditaciones;
import pe.utp.myhome.resenas.RepositorioResenas;
import pe.utp.myhome.seguridad.UsuarioAutenticado;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.RepositorioCitas;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@SpringBootTest(classes = {MyHomeApplication.class, PruebasBackendBase.ConfiguracionPruebas.class},
        properties = "spring.config.location=classpath:/application-pruebas.properties")
@ActiveProfiles("pruebas")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
public abstract class PruebasBackendBase {
    protected static final String CLAVE = UUID.randomUUID().toString();
    private static final String URL_H2 = "jdbc:h2:mem:myhome_pruebas";
    private static final String USUARIO_POSTGRESQL = "auditor_pruebas";
    private static final AtomicInteger DOCUMENTOS = new AtomicInteger(90000000);
    @Autowired protected MockMvc navegador;
    @Autowired protected JdbcTemplate consultas;
    @Autowired protected RepositorioUsuarios usuarios;
    @Autowired protected RepositorioInmuebles inmuebles;
    @Autowired protected RepositorioHistorialAnuncios movimientos;
    @Autowired protected RepositorioAlquileres propuestas;
    @Autowired protected RepositorioNotificaciones notificaciones;
    @Autowired protected RepositorioCitas citas;
    @Autowired protected RepositorioResenas resenas;
    @Autowired protected RepositorioAcreditaciones acreditaciones;
    @Autowired protected RepositorioRoles roles;
    @Autowired protected PasswordEncoder codificador;
    @Autowired private SimulacionDni dniSimulado;

    @DynamicPropertySource
    static void configurarBaseTemporal(DynamicPropertyRegistry propiedades) {
        String direccion = direccionTemporal();
        boolean postgresql = direccion.startsWith("jdbc:postgresql:");
        propiedades.add("spring.jpa.hibernate.ddl-auto", () -> postgresql ? "validate" : "create-drop");
        propiedades.add("spring.flyway.enabled", () -> postgresql);
        propiedades.add("spring.flyway.baseline-on-migrate", () -> false);
        propiedades.add("spring.flyway.url", () -> direccion);
        propiedades.add("spring.flyway.user", () -> postgresql ? USUARIO_POSTGRESQL : "sa");
        propiedades.add("spring.flyway.password", () -> "");
        propiedades.add("spring.sql.init.mode", () -> "never");
        propiedades.add("myhome.verificar-esquema", () -> postgresql);
    }

    private static String direccionTemporal() {
        String direccion = System.getenv("MYHOME_PRUEBAS_URL");
        if (direccion == null || direccion.isBlank()) {
            return URL_H2 + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        }
        if (!direccion.matches("jdbc:postgresql://127\\.0\\.0\\.1:[1-9][0-9]{0,4}/myhome_pruebas")) {
            throw new IllegalStateException("MYHOME_PRUEBAS_URL debe apuntar al PostgreSQL temporal del verificador.");
        }
        return direccion;
    }

    @BeforeEach
    void prepararDatosAislados() {
        dniSimulado.servidor().reset();
        String url = consultas.execute((java.sql.Connection conexion) -> conexion.getMetaData().getURL());
        String esperada = direccionTemporal();
        if (!esperada.equals(url) && !(URL_H2.equals(url) && esperada.startsWith(URL_H2 + ";"))) {
            throw new IllegalStateException("Las pruebas solo pueden limpiar una base dedicada myhome_pruebas.");
        }
        SecurityContextHolder.clearContext();
        movimientos.deleteAll();
        consultas.update("DELETE FROM envios_notificacion");
        notificaciones.deleteAll();
        consultas.update("DELETE FROM contratos_alquiler");
        consultas.update("DELETE FROM alquileres");
        propuestas.deleteAll();
        consultas.update("DELETE FROM reportes_chat");
        consultas.update("DELETE FROM mensajes_chat");
        consultas.update("DELETE FROM conversaciones_chat");
        acreditaciones.deleteAll();
        consultas.update("DELETE FROM invitaciones_administrativas");
        resenas.deleteAll();
        citas.deleteAll();
        consultas.update("DELETE FROM franjas_visita");
        consultas.update("DELETE FROM disponibilidad_visitas");
        consultas.update("DELETE FROM revisiones_foto");
        consultas.update("DELETE FROM lotes_fotos");
        consultas.update("DELETE FROM cotejos_sustento");
        consultas.update("DELETE FROM favoritos_inmueble");
        consultas.update("DELETE FROM busquedas_guardadas");
        inmuebles.deleteAll();
        consultas.update("DELETE FROM fotos_inmueble");
        consultas.update("DELETE FROM sustentos_inmueble");
        consultas.update("DELETE FROM verificaciones_correo");
        consultas.update("DELETE FROM restablecimientos_contrasena");
        consultas.update("DELETE FROM vetos_cuenta");
        usuarios.deleteAll();
        consultas.execute("CREATE TABLE IF NOT EXISTS roles (id_rol INTEGER GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, nombre_rol VARCHAR(40) UNIQUE, descripcion VARCHAR(150))");
        for (String rol : new String[]{"INQUILINO", "PROPIETARIO", "REPRESENTANTE", "ADMIN"}) {
            if (consultas.queryForObject("SELECT count(*) FROM roles WHERE nombre_rol=?", Integer.class, rol) == 0) {
                consultas.update("INSERT INTO roles(nombre_rol, descripcion) VALUES (?, ?)", rol, "Prueba ficticia");
            }
        }
    }

    @AfterEach
    void limpiarContexto() {
        SecurityContextHolder.clearContext();
        dniSimulado.servidor().verify();
    }

    protected void simularDniEncontrado(String dni) {
        simularDatosDni(dni, """
                {"dni":"%s","nombres":"Nombre de prueba","apellidoPaterno":"Ficticio",
                 "nombreCompleto":"FICTICIO, NOMBRE DE PRUEBA"}
                """.formatted(dni));
    }

    protected void simularDatosDni(String dni, String datos) {
        simularConsultaDni(dni, withSuccess("""
                {"success":true,"data":%s}
                """.formatted(datos), MediaType.APPLICATION_JSON));
    }

    protected void simularConsultaDni(String dni, ResponseCreator respuesta) {
        simularConsultaDni(dni, ExpectedCount.once(), respuesta);
    }

    protected void simularConsultaDni(String dni, ExpectedCount veces, ResponseCreator respuesta) {
        dniSimulado.servidor()
                .expect(veces, requestTo("https://api-consultas.intifact.com/api/v1/dni/" + dni))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer token+pruebas="))
                .andRespond(respuesta);
    }

    protected Usuario cuenta(String nombre, String rol) {
        Usuario usuario = new Usuario();
        usuario.setNombreCompleto(nombre);
        usuario.setCorreo(UUID.randomUUID() + "@example.invalid");
        usuario.setDni(String.valueOf(DOCUMENTOS.incrementAndGet()));
        usuario.setRol(rol);
        usuario.setIdRol(roles.buscarIdentificador(rol));
        usuario.setContrasenaHash(codificador.encode(CLAVE));
        return usuarios.saveAndFlush(usuario);
    }

    protected Usuario designarPrincipal(Usuario administrador) {
        consultas.update("UPDATE usuarios SET administrador_principal = TRUE WHERE id_usuario = ?", administrador.getIdUsuario());
        return usuarios.findById(administrador.getIdUsuario()).orElseThrow();
    }

    protected CitaVisita iniciarVisita(CitaVisita cita) {
        cita.setInicioVisita(CalendarioVisitas.ahora().minusDays(1));
        return citas.saveAndFlush(cita);
    }

    protected CondicionesAlquiler acuerdoDePrueba() {
        var inicio = CalendarioVisitas.ahora().toLocalDate().plusDays(1);
        return new CondicionesAlquiler(inicio, inicio.plusMonths(6), "La renta y la garantía corresponden a esta propuesta.");
    }

    protected Inmueble propiedad(Usuario propietario) {
        Inmueble inmueble = new Inmueble();
        inmueble.setIdPropietario(propietario.getIdUsuario());
        inmueble.setPropietarioNombre(propietario.getNombreCompleto());
        inmueble.setTitulo("Departamento ficticio de pruebas");
        inmueble.setTipoOperacion("Alquiler");
        inmueble.setZonaSjl("Campoy");
        inmueble.setDireccionReferencia("Dirección ficticia de pruebas");
        inmueble.setPrecioMensualSoles(new BigDecimal("1000.00"));
        inmueble.setGarantiaSoles(new BigDecimal("1000.00"));
        inmueble.setAreaM2(70);
        inmueble.setHabitaciones(2);
        inmueble.setTipoAcreditacion("Partida Registral SUNARP");
        inmueble.setCodigoDocumento("FICTICIO-PRUEBAS");
        inmueble.setSelloVerificacion("PROPIETARIO VERIFICADO");
        inmueble.setPerfilFamiliar("Familia con hijos, pareja o persona sola");
        inmueble.setCantidadMaxHijos(2);
        inmueble.setCantidadMaxMascotas(1);
        inmueble.setAceptaMascotas(true);
        inmueble.setEspeciePermitida("Perros y Gatos");
        inmueble.setReglaAreasComunes("Normas ficticias de pruebas");
        inmueble.setPromedioResenas(BigDecimal.ZERO);
        inmueble.setImagenUrl("https://images.unsplash.com/photo-1502672260266-1c1ef2d93688");
        inmueble.setLatitud(-12.0165);
        inmueble.setLongitud(-76.9690);
        inmueble.setUbicacionConfirmada(true);
        return inmuebles.saveAndFlush(inmueble);
    }

    protected UsernamePasswordAuthenticationToken identidad(Usuario usuario) {
        UsuarioAutenticado principal = new UsuarioAutenticado(usuario, usuario.isDosPasos());
        principal.eraseCredentials();
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
    }

    protected RequestPostProcessor como(Usuario usuario) { return authentication(identidad(usuario)); }

    protected void actuarComo(Usuario usuario) {
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(identidad(usuario));
        SecurityContextHolder.setContext(contexto);
    }

    protected MultiValueMap<String, String> datosPublicacion() {
        MultiValueMap<String, String> datos = new LinkedMultiValueMap<>();
        String[][] campos = {{"titulo", "Departamento ficticio de publicación"}, {"zonaSjl", "Campoy"},
                {"direccionReferencia", "Dirección ficticia para pruebas"}, {"precioMensualSoles", "1000.00"},
                {"garantiaSoles", "1000.00"}, {"areaM2", "70"}, {"habitaciones", "2"}, {"ficha.tipoVivienda", "DEPARTAMENTO"},
                {"tipoAcreditacion", "Partida Registral SUNARP"}, {"codigoDocumento", "PRUEBA-FICTICIA"},
                {"perfilFamiliar", "Familia con hijos, pareja o persona sola"}, {"cantidadMaxHijos", "2"},
                {"cantidadMaxMascotas", "1"}, {"especiePermitida", "Perros y Gatos"},
                {"tipoOperacion", "Alquiler"}, {"reglaAreasComunes", "Normas ficticias de pruebas"},
                {"latitud", "-12.0165"}, {"longitud", "-76.9690"}, {"confirmarUbicacion", "true"}};
        for (String[] campo : campos) { datos.add(campo[0], campo[1]); }
        return datos;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ConfiguracionPruebas {
        @Bean
        SimulacionDni simulacionDni() {
            var constructor = RestClient.builder();
            var servidor = MockRestServiceServer.bindTo(constructor).build();
            return new SimulacionDni(constructor.build(), servidor);
        }

        @Bean @Primary
        VerificadorDni verificadorDniPruebas(SimulacionDni simulacion) {
            return new VerificadorDni("token+pruebas=", simulacion.cliente());
        }

        @Bean
        HikariDataSource datosAislados() {
            String direccion = direccionTemporal();
            var fuente = new HikariDataSource();
            fuente.setJdbcUrl(direccion);
            fuente.setUsername(direccion.startsWith("jdbc:postgresql:") ? USUARIO_POSTGRESQL : "sa");
            fuente.setPassword("");
            fuente.setMaximumPoolSize(5);
            fuente.setMinimumIdle(0);
            return fuente;
        }

        @Bean @Primary PasswordEncoder codificadorRapido() { return new BCryptPasswordEncoder(4); }
    }

    private record SimulacionDni(RestClient cliente, MockRestServiceServer servidor) { }
}
