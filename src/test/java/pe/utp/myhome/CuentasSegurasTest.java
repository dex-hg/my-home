package pe.utp.myhome;

import java.net.SocketTimeoutException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pe.utp.myhome.seguridad.UsuarioAutenticado;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CuentasSegurasTest extends PruebasBackendBase {
    private static final AtomicInteger DIRECCIONES = new AtomicInteger();
    private final String direccionPrueba = "2001:db8::" + Integer.toHexString(DIRECCIONES.incrementAndGet());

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
        navegador.perform(post("/registro").with(csrf())
                .param("correo", " CUENTA@EXAMPLE.INVALID ")
                .param("password", CLAVE).param("dni", "04444444").param("rol", "INQUILINO"))
                .andExpect(status().is3xxRedirection());
        var cuenta = usuarios.buscarPorCorreo("cuenta@example.invalid").orElseThrow();
        assertThat(cuenta.getDni()).isEqualTo("04444444");
        assertThat(cuenta.getNombreCompleto()).isEqualTo("Nombre de prueba Ficticio");
        assertThat(cuenta.getContrasenaHash()).isNotEqualTo(CLAVE);
        assertThat(codificador.matches(CLAVE, cuenta.getContrasenaHash())).isTrue();
        assertThat(cuenta.getIdRol()).isEqualTo(roles.buscarIdentificador("INQUILINO"));
    }

    @Test
    void registroCompletaElNombreConLosDatosDelDni() throws Exception {
        String dni = "04444443";
        simularConsultaDni(dni, withSuccess("""
                {"dni":"04444443","nombres":"  ÁNGELA   SOFÍA ",
                 "apellidoPaterno":" RÍOS ", "apellidoMaterno":"MÉNDEZ"}
                """, MediaType.APPLICATION_JSON));
        navegador.perform(datosRegistroConDni(dni)).andExpect(redirectedUrl("/?vista=panel"));
        var usuario = usuarios.buscarPorCorreo("dni@example.invalid").orElseThrow();
        assertThat(usuario.getNombreCompleto()).isEqualTo("ÁNGELA SOFÍA RÍOS MÉNDEZ");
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
        simularConsultaDni("81111111", withSuccess("""
                {"dni":"81111111","nombres":"Ana","apellidoPaterno":"Ríos","apellidoMaterno":null}
                """, MediaType.APPLICATION_JSON));
        navegador.perform(datosRegistroConDni("81111111")).andExpect(redirectedUrl("/?vista=panel"));
        assertThat(usuarios.buscarPorCorreo("dni@example.invalid").orElseThrow().getNombreCompleto())
                .isEqualTo("Ana Ríos");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"dni\":\"81111111\"}", "{\"dni\":\"81111111\",\"nombres\":\"Ana\"}",
            "{\"dni\":\"81111111\",\"nombres\":\"123\",\"apellidoPaterno\":\"Ríos\"}"})
    void registroWebConNombreInutilizablePermiteReintentar(String datos) throws Exception {
        String dni = "81111111";
        simularConsultaDni(dni, withSuccess(datos, MediaType.APPLICATION_JSON));
        simularDniEncontrado(dni);
        navegador.perform(datosRegistroConDni(dni).accept(MediaType.TEXT_HTML))
                .andExpect(redirectedUrl("/?vista=registro"))
                .andExpect(flash().attribute("mensajeError",
                        "No pudimos obtener un nombre válido para tu DNI. Intenta más tarde."))
                .andExpect(flash().attributeExists("registroPrevio"));
        assertThat(usuarios.count()).isZero();
        navegador.perform(datosRegistroConDni(dni))
                .andExpect(redirectedUrl("/?vista=panel"));
        assertThat(usuarios.buscarPorCorreo("dni@example.invalid").orElseThrow().getNombreCompleto())
                .isEqualTo("Nombre de prueba Ficticio");
    }

    @Test
    void registroWebConDniSinResultadosPermiteCorregirLosDatos() throws Exception {
        simularConsultaDni("00000000", withSuccess("""
                {"success":false,"message":"No se encontraron resultados."}
                """, MediaType.APPLICATION_JSON));
        navegador.perform(datosRegistroConDni("00000000").accept(MediaType.TEXT_HTML))
                .andExpect(redirectedUrl("/?vista=registro"))
                .andExpect(flash().attribute("mensajeError", "No encontramos el DNI ingresado. Revisa el número."))
                .andExpect(flash().attributeExists("registroPrevio"));
        assertThat(usuarios.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 429, 503})
    void registroRechazaLaSolicitudCuandoElProveedorNoPuedeVerificar(int estadoProveedor) throws Exception {
        simularConsultaDni("81111111", withStatus(HttpStatus.valueOf(estadoProveedor)).body("Detalle del proveedor"));
        navegador.perform(datosRegistroConDni("81111111"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("No pudimos verificar tu DNI en este momento. Intenta más tarde."));
        assertThat(usuarios.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"dni\":\"82222222\"}", "{\"success\":false,\"message\":\"Cuota agotada\"}", "JSON inválido"})
    void registroNoAceptaRespuestasQueNoConfirmanElDni(String respuesta) throws Exception {
        simularConsultaDni("81111111", withSuccess(respuesta, MediaType.APPLICATION_JSON));
        navegador.perform(datosRegistroConDni("81111111")).andExpect(status().isServiceUnavailable());
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void registroPuedeReintentarseCuandoLaConsultaAgotaElTiempoDeEspera() throws Exception {
        simularConsultaDni("81111111", withException(new SocketTimeoutException("Detalle privado")));
        simularDniEncontrado("81111111");
        navegador.perform(datosRegistroConDni("81111111")).andExpect(status().isServiceUnavailable());
        assertThat(usuarios.count()).isZero();
        navegador.perform(datosRegistroConDni("81111111"))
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

    private MockHttpServletRequestBuilder datosRegistroConDni(String dni) {
        return post("/registro").with(csrf())
                .param("correo", "dni@example.invalid")
                .param("password", CLAVE).param("dni", dni).param("rol", "INQUILINO")
                .with(desdeDireccionPrueba());
    }

    private RequestPostProcessor desdeDireccionPrueba() {
        return solicitud -> {
            solicitud.setRemoteAddr(direccionPrueba);
            return solicitud;
        };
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
            navegador.perform(post("/registro").with(csrf())
                    .param("correo", "rol@example.invalid")
                    .param("password", CLAVE).param("dni", "85555555").param("rol", "PROPIETARIO"))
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
