package pe.utp.myhome;

import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pe.utp.myhome.correo.CapturaCorreoPruebas;
import pe.utp.myhome.correo.CapturaCorreoPruebas.BuzonPruebas;
import pe.utp.myhome.correo.CapturaCorreoPruebas.RelojPruebas;
import pe.utp.myhome.seguridad.UsuarioAutenticado;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Import(CapturaCorreoPruebas.class)
@TestPropertySource(properties = {"myhome.correo.clave-codigos=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "myhome.correo.intervalo-avisos=PT1H"})
class CuentasSegurasTest extends PruebasBackendBase {
    private static final String CODIGO = "/registro/codigo";
    private static final AtomicInteger DIRECCIONES = new AtomicInteger();
    private final String numeroPrueba = Integer.toHexString(DIRECCIONES.incrementAndGet());
    private final String direccionPrueba = "2001:db8::" + numeroPrueba;
    private final String correoDni = "dni-" + numeroPrueba + "@example.invalid";
    @Autowired BuzonPruebas buzon;
    @Autowired RelojPruebas reloj;

    @BeforeEach
    void reiniciarCorreo() { buzon.limpiar(); reloj.reiniciar(); }

    @Test
    void registroWebConClaveCortaMuestraElErrorYConservaLosOtrosCampos() throws Exception {
        String clave = CLAVE.substring(0, 7);
        var resultado = navegador.perform(post("/registro").with(csrf())
                .accept(MediaType.TEXT_HTML)
                .param("correo", "corregir@example.invalid").param("password", clave)
                .param("dni", "81111111").param("rol", "INQUILINO"))
                .andExpect(redirectedUrl("/?vista=registro")).andReturn();
        String html = navegador.perform(get("/?vista=registro").flashAttrs(resultado.getFlashMap()))
                .andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(html).contains("al menos 8 caracteres", "corregir@example.invalid", "minlength=\"8\"")
                .doesNotContain(clave, "name=\"nombreCompleto\"");
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void loginRetomaUnaVisitaLocalEIgnoraUnDestinoExterno() throws Exception {
        var usuario = cuenta("Cuenta con reserva", "INQUILINO");
        String destino = "/?vista=buscar&zona=Bay%C3%B3var&inmueble=123&accion=visita";
        navegador.perform(post("/login").with(csrf())
                .param("correo", usuario.getCorreo()).param("password", CLAVE).param("regreso", destino))
                .andExpect(redirectedUrl(destino));
        navegador.perform(post("/login").with(csrf())
                .param("correo", usuario.getCorreo()).param("password", CLAVE)
                .param("regreso", "//externo.example.invalid/?vista=buscar"))
                .andExpect(redirectedUrl("/?vista=panel"));
    }

    @Test
    void limiteDeIngresoAgrupaElMismoCorreoAunqueCambieLaDireccion() throws Exception {
        var cuenta = cuenta("Cuenta protegida", "INQUILINO");
        String correo = cuenta.getCorreo();
        for (int intento = 1; intento <= 10; intento++) {
            String direccion = "198.51.100." + intento;
            navegador.perform(post("/login").with(csrf()).with(solicitud -> {
                solicitud.setRemoteAddr(direccion);
                return solicitud;
            }).param("correo", correo.toUpperCase(java.util.Locale.ROOT))
                    .param("password", "clave incorrecta de prueba"))
                    .andExpect(redirectedUrl("/?vista=login"));
        }
        navegador.perform(post("/login").with(csrf()).with(solicitud -> {
            solicitud.setRemoteAddr("198.51.100.11");
            return solicitud;
        }).param("correo", correo).param("password", CLAVE))
                .andExpect(status().isTooManyRequests());
        navegador.perform(post("/login").with(csrf()).accept(MediaType.TEXT_HTML).with(solicitud -> {
            solicitud.setRemoteAddr("198.51.100.12");
            return solicitud;
        }).param("correo", correo).param("password", CLAVE))
                .andExpect(redirectedUrl("/?vista=login"))
                .andExpect(flash().attribute("mensajeError", "Demasiados intentos. Espera un minuto."));
    }

    @Test
    void limiteDeIngresoAgrupaLosIntentosPorIpAunqueCambieElCorreo() throws Exception {
        RequestPostProcessor direccion = solicitud -> {
            solicitud.setRemoteAddr("203.0.113.57");
            return solicitud;
        };
        for (int intento = 1; intento <= 10; intento++) {
            navegador.perform(post("/login").with(csrf()).with(direccion)
                            .param("correo", "acceso-ficticio" + intento + "@example.invalid").param("password", CLAVE))
                    .andExpect(redirectedUrl("/?vista=login"));
        }
        navegador.perform(post("/login").with(csrf()).with(direccion)
                        .param("correo", "otra-cuenta-ficticia@example.invalid").param("password", CLAVE))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void registroPublicoRechazaAdministrador() throws Exception {
        navegador.perform(post("/registro").with(csrf())
                .param("correo", "administrador@example.invalid")
                .param("password", CLAVE).param("dni", "81111111").param("rol", "ADMIN"))
                .andExpect(status().isBadRequest());
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void registroNoAceptaIdentificadorNiEstadoInterno() throws Exception {
        var victima = cuenta("Cuenta preservada", "INQUILINO");
        navegador.perform(post("/registro").with(csrf())
                .param("idUsuario", victima.getIdUsuario().toString()).param("estadoCuenta", "ACTIVO")
                .param("correo", "otra@example.invalid")
                .param("password", CLAVE).param("dni", "82222222").param("rol", "PROPIETARIO"))
                .andExpect(status().isBadRequest());
        assertThat(usuarios.findById(victima.getIdUsuario()).orElseThrow().getNombreCompleto()).isEqualTo("Cuenta preservada");
        assertThat(usuarios.count()).isEqualTo(1);
    }

    @Test
    void registroSinContrasenaNoCreaCuenta() throws Exception {
        navegador.perform(post("/registro").with(csrf())
                .param("correo", "sinclave@example.invalid")
                .param("dni", "83333333").param("rol", "INQUILINO"))
                .andExpect(status().isBadRequest());
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void registroConservaFormularioYGuardaSoloHash() throws Exception {
        simularDniEncontrado("04444444");
        String destino = "/?vista=buscar&zona=Campoy";
        var registro = iniciarRegistro(post("/registro").with(csrf())
                .param("correo", " CUENTA@EXAMPLE.INVALID ")
                .param("password", CLAVE).param("dni", "04444444").param("rol", "INQUILINO").param("regreso", destino));
        var sesion = sesion(registro);
        String codigo = buzon.ultimo().codigo();
        assertThat(buzon.ultimo().destinatario()).isEqualTo("cuenta@example.invalid");
        assertThat(usuarios.count()).isZero();
        assertThat(sesion.getAttribute("SPRING_SECURITY_CONTEXT")).isNull();
        navegador.perform(get(CODIGO).session(sesion)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Confirma tu correo")));
        navegador.perform(post(CODIGO).session(sesion).param("codigo", codigo)).andExpect(status().isForbidden());
        navegador.perform(post(CODIGO).with(csrf()).param("codigo", codigo)).andExpect(redirectedUrl("/?vista=registro"));
        navegador.perform(confirmarRegistro(sesion, codigo)).andExpect(redirectedUrl(destino));
        navegador.perform(confirmarRegistro(sesion, codigo)).andExpect(redirectedUrl("/?vista=registro"));
        var cuenta = usuarios.buscarPorCorreo("cuenta@example.invalid").orElseThrow();
        assertThat(cuenta.getDni()).isEqualTo("04444444");
        assertThat(cuenta.getNombreCompleto()).isEqualTo("Nombre de prueba Ficticio");
        assertThat(cuenta.getContrasenaHash()).isNotEqualTo(CLAVE);
        assertThat(codificador.matches(CLAVE, cuenta.getContrasenaHash())).isTrue();
        assertThat(cuenta.getIdRol()).isEqualTo(roles.buscarIdentificador("INQUILINO"));
        assertThat(cuenta.isCorreoVerificado()).isTrue();
        assertThat(sesion.getAttribute("SPRING_SECURITY_CONTEXT")).isNotNull();
    }

    @Test
    void elReenvioInvalidaElCodigoYConservaElLimiteDeIntentos() throws Exception {
        buzon.responder(HttpStatus.SERVICE_UNAVAILABLE);
        var inicio = iniciarRegistro(datosRegistroConDni("04444442"));
        assertThat(inicio.getFlashMap().get("mensajeError")).isNotNull();
        var sesion = sesion(inicio);
        String primero = buzon.ultimo().codigo();
        navegador.perform(post(CODIGO + "/reenviar").session(sesion).with(csrf()))
                .andExpect(flash().attribute("mensajeError", "Espera un minuto antes de solicitar otro código."));
        reloj.avanzar(Duration.ofMinutes(11));
        navegador.perform(confirmarRegistro(sesion, primero)).andExpect(flash().attribute("mensajeError", "El código venció. Solicita uno nuevo."));
        navegador.perform(post(CODIGO + "/reenviar").session(sesion).with(csrf())).andExpect(flash().attributeExists("mensajeExito"));
        assertThat(buzon.ultimo().codigo()).isNotEqualTo(primero);
        for (int restante = 4; restante > 0; restante--) {
            navegador.perform(confirmarRegistro(sesion, primero)).andExpect(redirectedUrl(CODIGO));
        }
        navegador.perform(confirmarRegistro(sesion, primero)).andExpect(redirectedUrl("/?vista=registro"));
        navegador.perform(confirmarRegistro(sesion, buzon.ultimo().codigo())).andExpect(redirectedUrl("/?vista=registro"));
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void registroCompletaElNombreConLosDatosDelDni() throws Exception {
        String dni = "04444443";
        simularDatosDni(dni, """
                {"dni":"04444443","nombres":"  A\u0301NGELA \u00a0 SOFÍA ",
                 "apellidoPaterno":" DE LA CRUZ ", "apellidoMaterno":"D’ÁVILA",
                 "nombreCompleto":"de la Cruz  D’Ávila, Ángela Sofía"}
                """);
        navegador.perform(confirmacionParaDni(dni)).andExpect(redirectedUrl("/?vista=panel"));
        var usuario = usuarios.buscarPorCorreo(correoDni).orElseThrow();
        assertThat(usuario.getNombreCompleto()).isEqualTo("ÁNGELA SOFÍA DE LA CRUZ D’ÁVILA");
        assertThat(usuario.getDni()).isEqualTo(dni);
    }

    @Test
    void registroRechazaUnNombreIntroducidoManualmenteAntesDeConsultar() throws Exception {
        navegador.perform(datosRegistroConDni("81111111").param("nombreCompleto", "Nombre alterado"))
                .andExpect(status().isBadRequest());
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void registroPorDniAdmiteUnSoloApellido() throws Exception {
        simularDatosDni("81111111", """
                {"dni":"81111111","nombres":"María de la Salud","apellidoPaterno":null,"apellidoMaterno":"Paz y Flores"}
                """);
        navegador.perform(confirmacionParaDni("81111111")).andExpect(redirectedUrl("/?vista=panel"));
        assertThat(usuarios.buscarPorCorreo(correoDni).orElseThrow().getNombreCompleto())
                .isEqualTo("María de la Salud Paz y Flores");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"dni\":\"81111111\"}", "{\"dni\":\"81111111\",\"nombres\":\"Ana\"}",
            "{\"dni\":\"81111111\",\"nombres\":\"123\",\"apellidoPaterno\":\"Ríos\"}",
            "{\"dni\":\"81111111\",\"nombres\":\"Ana\",\"apellidoPaterno\":\"Ríos\",\"apellidoMaterno\":37}",
            "{\"dni\":\"81111111\",\"nombres\":\"Ana\",\"apellidoPaterno\":\"Ríos\",\"apellidoMaterno\":\"---\"}",
            "{\"dni\":\"81111111\",\"nombres\":\"Ana\",\"apellidoPaterno\":\"Ríos\",\"nombreCompleto\":\"Ríos, Luz\"}",
            "{\"dni\":\"81111111\",\"nombres\":\"Ana\",\"apellidoPaterno\":\"Ríos\",\"nombreCompleto\":37}"})
    void registroWebConNombreInutilizablePermiteReintentar(String datos) throws Exception {
        String dni = "81111111";
        simularDatosDni(dni, datos);
        simularDniEncontrado(dni);
        var sesion = sesion(iniciarRegistro(datosRegistroConDni(dni)));
        String codigo = buzon.ultimo().codigo();
        navegador.perform(confirmarRegistro(sesion, codigo).accept(MediaType.TEXT_HTML))
                .andExpect(redirectedUrl(CODIGO))
                .andExpect(flash().attribute("mensajeError",
                        "No pudimos obtener un nombre válido para tu DNI. Revisa el número e inténtalo más tarde."));
        assertThat(usuarios.count()).isZero();
        navegador.perform(confirmarRegistro(sesion, codigo)).andExpect(redirectedUrl("/?vista=panel"));
        assertThat(usuarios.buscarPorCorreo(correoDni).orElseThrow().getNombreCompleto())
                .isEqualTo("Nombre de prueba Ficticio");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"dni":"12345678","nombres":"Y SALUD EN EL TRABAJO",
             "apellidoPaterno":"OFICINA DE","apellidoMaterno":"SEGURIDAD",
             "nombreCompleto":"OFICINA DE SEGURIDAD, Y SALUD EN EL TRABAJO"}
            """,
            """
            {"dni":"12345678","nombres":"Sociedad","apellidoPaterno":"Anónima-Cerrada"}
            """
    })
    void registroPorDniRechazaFrasesInstitucionales(String datos) throws Exception {
        simularDatosDni("12345678", datos);
        navegador.perform(confirmacionParaDni("12345678"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(
                        "No pudimos obtener un nombre válido para tu DNI. Revisa el número e inténtalo más tarde."));
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void registroWebConDniSinResultadosPermiteCorregirLosDatos() throws Exception {
        simularConsultaDni("00000000", withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
                .body("""
                      {"success":false,"message":"Documento no encontrado"}
                      """));
        navegador.perform(confirmacionParaDni("00000000").accept(MediaType.TEXT_HTML))
                .andExpect(redirectedUrl("/?vista=registro"))
                .andExpect(flash().attribute("mensajeError", "No encontramos el DNI ingresado. Revisa el número."))
                .andExpect(flash().attributeExists("registroPrevio"));
        assertThat(usuarios.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 404, 500, 503})
    void registroRechazaLaSolicitudCuandoElProveedorNoPuedeVerificar(int estadoProveedor) throws Exception {
        simularConsultaDni("81111111", withStatus(HttpStatus.valueOf(estadoProveedor)).body("Detalle del proveedor"));
        navegador.perform(confirmacionParaDni("81111111"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("No pudimos verificar tu DNI en este momento. Intenta más tarde."));
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void registroInformaLaEsperaCuandoIntiFactLimitaSolicitudes() throws Exception {
        simularConsultaDni("81111111", withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "42"));
        navegador.perform(confirmacionParaDni("81111111"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(
                        "La verificación de DNI está ocupada. Vuelve a intentarlo en 42 segundos."));
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void registroInformaCuandoIntiFactAgotaLaCuota() throws Exception {
        simularConsultaDni("81111111", withStatus(HttpStatus.TOO_MANY_REQUESTS)
                .body("Mensaje de cuota del proveedor"));
        navegador.perform(confirmacionParaDni("81111111"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(
                        "La verificación de DNI alcanzó su límite de consultas. Intenta más adelante."));
        assertThat(usuarios.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"success\":true,\"data\":{\"dni\":\"82222222\",\"nombres\":\"Ana\",\"apellidoPaterno\":\"Ríos\"}}",
            "{\"success\":true,\"data\":{\"dni\":81111111,\"nombres\":\"Ana\",\"apellidoPaterno\":\"Ríos\"}}",
            "{\"success\":\"true\",\"data\":{\"dni\":\"81111111\",\"nombres\":\"Ana\",\"apellidoPaterno\":\"Ríos\"}}",
            "{\"success\":true,\"data\":[]}", "{\"success\":false,\"message\":\"Cuota agotada\"}", "JSON inválido"
    })
    void registroNoAceptaRespuestasQueNoConfirmanElDni(String respuesta) throws Exception {
        simularConsultaDni("81111111", withSuccess(respuesta, MediaType.APPLICATION_JSON));
        navegador.perform(confirmacionParaDni("81111111")).andExpect(status().isServiceUnavailable());
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void registroPuedeReintentarseCuandoLaConsultaAgotaElTiempoDeEspera() throws Exception {
        simularConsultaDni("81111111", withException(new SocketTimeoutException("Detalle privado")));
        simularDniEncontrado("81111111");
        var sesion = sesion(iniciarRegistro(datosRegistroConDni("81111111")));
        String codigo = buzon.ultimo().codigo();
        navegador.perform(confirmarRegistro(sesion, codigo)).andExpect(status().isServiceUnavailable());
        assertThat(usuarios.count()).isZero();
        navegador.perform(confirmarRegistro(sesion, codigo))
                .andExpect(redirectedUrl("/?vista=panel"));
        assertThat(usuarios.count()).isEqualTo(1);
    }

    @Test
    void registroRechazaDniConMenosDeOchoDigitosAntesDeConsultar() throws Exception {
        navegador.perform(datosRegistroConDni("1234567")).andExpect(status().isBadRequest());
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void registroLimitaIntentosSinBloquearElInicioDeSesion() throws Exception {
        var usuario = cuenta("Cuenta existente", "INQUILINO");
        for (int intento = 0; intento < 10; intento++) {
            navegador.perform(datosRegistroConDni(usuario.getDni())).andExpect(status().isConflict());
        }
        navegador.perform(datosRegistroConDni("81111111")).andExpect(status().isTooManyRequests());
        navegador.perform(post("/login").with(csrf())
                .param("correo", usuario.getCorreo()).param("password", CLAVE)
                .with(desdeDireccionPrueba()))
                .andExpect(redirectedUrl("/?vista=panel"));
        assertThat(usuarios.count()).isEqualTo(1);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "MYHOME_PRUEBAS_URL", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/myhome_pruebas")
    void dosAltasConElMismoDniSoloGuardanUnaCuenta() throws Exception {
        String dni = "81111111";
        var consultasIniciadas = new CountDownLatch(2);
        var respuesta = withSuccess("""
                {"success":true,"data":{"dni":"81111111","nombres":"Ana","apellidoPaterno":"Ríos"}}
                """, MediaType.APPLICATION_JSON);
        simularConsultaDni(dni, ExpectedCount.twice(), solicitud -> {
            consultasIniciadas.countDown();
            try {
                assertThat(consultasIniciadas.await(5, TimeUnit.SECONDS)).isTrue();
            } catch (InterruptedException excepcion) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Se interrumpió la prueba de altas simultáneas.", excepcion);
            }
            return respuesta.createResponse(solicitud);
        });

        var confirmarPrimera = confirmacionParaRegistro(datosRegistroConDni(dni, "primera@example.invalid"));
        var confirmarSegunda = confirmacionParaRegistro(datosRegistroConDni(dni, "segunda@example.invalid"));
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var primera = ejecutor.submit(() -> navegador.perform(confirmarPrimera)
                    .andReturn().getResponse().getStatus());
            var segunda = ejecutor.submit(() -> navegador.perform(confirmarSegunda)
                    .andReturn().getResponse().getStatus());
            assertThat(new Integer[]{primera.get(15, TimeUnit.SECONDS), segunda.get(15, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(HttpStatus.FOUND.value(), HttpStatus.CONFLICT.value());
        }
        assertThat(usuarios.findAll()).singleElement().satisfies(cuenta -> assertThat(cuenta.getDni()).isEqualTo(dni));
    }

    private MockHttpServletRequestBuilder datosRegistroConDni(String dni) {
        return datosRegistroConDni(dni, correoDni);
    }

    private MockHttpServletRequestBuilder datosRegistroConDni(String dni, String correo) {
        return post("/registro").with(csrf())
                .param("correo", correo)
                .param("password", CLAVE).param("dni", dni).param("rol", "INQUILINO")
                .with(desdeDireccionPrueba());
    }

    private RequestPostProcessor desdeDireccionPrueba() {
        return solicitud -> {
            solicitud.setRemoteAddr(direccionPrueba);
            return solicitud;
        };
    }

    private MvcResult iniciarRegistro(MockHttpServletRequestBuilder solicitud) throws Exception {
        return navegador.perform(solicitud).andExpect(redirectedUrl(CODIGO)).andReturn();
    }

    private MockHttpSession sesion(MvcResult resultado) { return (MockHttpSession) resultado.getRequest().getSession(false); }

    private MockHttpServletRequestBuilder confirmarRegistro(MockHttpSession sesion, String codigo) {
        return post(CODIGO).session(sesion).with(csrf()).with(desdeDireccionPrueba()).param("codigo", codigo);
    }

    private MockHttpServletRequestBuilder confirmacionParaRegistro(MockHttpServletRequestBuilder solicitud) throws Exception {
        var sesion = sesion(iniciarRegistro(solicitud));
        return confirmarRegistro(sesion, buzon.ultimo().codigo());
    }

    private MockHttpServletRequestBuilder confirmacionParaDni(String dni) throws Exception {
        return confirmacionParaRegistro(datosRegistroConDni(dni));
    }

    @Test
    void loginRenuevaSesionYLimpiaCredenciales() throws Exception {
        var usuario = cuenta("Cuenta de sesión", "INQUILINO");
        MockHttpSession anterior = new MockHttpSession();
        anterior.setAttribute("idsCitasSesion", java.util.List.of(999L));
        String identificadorAnterior = anterior.getId();
        var resultado = navegador.perform(post("/login").session(anterior).with(csrf())
                .with(solicitud -> {
                    solicitud.setRequestedSessionId(identificadorAnterior);
                    solicitud.setRequestedSessionIdValid(true);
                    return solicitud;
                })
                .param("correo", usuario.getCorreo()).param("password", CLAVE))
                .andExpect(redirectedUrl("/?vista=panel")).andReturn();
        var nueva = resultado.getRequest().getSession(false);
        assertThat(nueva.getId()).isNotEqualTo(identificadorAnterior);
        assertThat(nueva.getAttribute("idsCitasSesion")).isNull();
        SecurityContext contexto = (SecurityContext) nueva.getAttribute("SPRING_SECURITY_CONTEXT");
        assertThat(((UsuarioAutenticado) contexto.getAuthentication().getPrincipal()).getPassword()).isNull();
    }

    @Test
    void cuentaInactivaNoIngresa() throws Exception {
        var usuario = cuenta("Cuenta inactiva", "INQUILINO");
        usuario.setEstadoCuenta("INACTIVO");
        usuarios.saveAndFlush(usuario);
        var resultado = navegador.perform(post("/login").with(csrf())
                .param("correo", usuario.getCorreo()).param("password", CLAVE))
                .andExpect(redirectedUrl("/?vista=login")).andReturn();
        assertThat(resultado.getRequest().getSession(false)).isNull();
    }

    @Test
    void rolesSeResuelvenPorNombreYNoPorNumeroFijo() throws Exception {
        int identificadorOriginal = roles.buscarIdentificador("PROPIETARIO");
        consultas.update("UPDATE roles SET id_rol = 123 WHERE nombre_rol='PROPIETARIO'");
        try {
            simularDniEncontrado("85555555");
            navegador.perform(confirmacionParaRegistro(post("/registro").with(csrf())
                    .param("correo", "rol@example.invalid")
                    .param("password", CLAVE).param("dni", "85555555").param("rol", "PROPIETARIO")))
                    .andExpect(status().is3xxRedirection());
            assertThat(usuarios.buscarPorCorreo("rol@example.invalid").orElseThrow().getIdRol()).isEqualTo(123);
        } finally {
            usuarios.deleteAll();
            consultas.update("UPDATE roles SET id_rol = ? WHERE nombre_rol='PROPIETARIO'", identificadorOriginal);
        }
    }

    @Test
    void mismoCorreoNormalizadoNoSeRegistraDosVeces() throws Exception {
        var usuario = cuenta("Primera cuenta", "INQUILINO");
        navegador.perform(post("/registro").with(csrf())
                .param("correo", usuario.getCorreo().toUpperCase(java.util.Locale.ROOT))
                .param("password", UUID.randomUUID().toString()).param("dni", "86666666").param("rol", "INQUILINO"))
                .andExpect(status().isConflict());
        assertThat(usuarios.count()).isEqualTo(1);
    }
}
