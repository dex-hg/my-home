package pe.utp.myhome;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.correo.CapturaCorreoPruebas;
import pe.utp.myhome.correo.CapturaCorreoPruebas.BuzonPruebas;
import pe.utp.myhome.correo.CapturaCorreoPruebas.RelojPruebas;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.seguridad.UsuarioAutenticado;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Import(CapturaCorreoPruebas.class)
@TestPropertySource(properties = {
        "myhome.correo.clave-codigos=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=",
        "myhome.correo.intervalo-avisos=PT1H"
})
class SeguridadCorreoTest extends PruebasBackendBase {
    private static final String SEGURIDAD = "/cuenta/seguridad/codigo";
    private static final String INGRESO = "/login/codigo";
    private static final String INVITACION = "/admin/invitaciones/codigo";
    private static final String CUENTA = "/?vista=cuenta#seguridad";
    private static final AtomicInteger DIRECCIONES = new AtomicInteger();
    private final String direccion = "2001:db8:3::" + Integer.toHexString(DIRECCIONES.incrementAndGet());
    @Autowired private BuzonPruebas buzon;
    @Autowired private RelojPruebas reloj;

    @BeforeEach
    void reiniciarBuzon() { buzon.limpiar(); reloj.reiniciar(); }

    @Test
    void correoVerificadoYActivacionExigenContrasenaYCodigoSeparados() throws Exception {
        var usuario = cuenta("Cuenta ficticia", "INQUILINO");
        navegador.perform(iniciar(usuario, "activar", CLAVE)).andExpect(redirectedUrl(CUENTA));
        navegador.perform(iniciar(usuario, "verificar", "Clave falsa"))
                .andExpect(flash().attribute("mensajeError", "La contraseña actual no es correcta."));
        assertThat(buzon.recibidos()).isEmpty();
        var verificar = sesion(navegador.perform(iniciar(usuario, "verificar", CLAVE)).andExpect(redirectedUrl(SEGURIDAD)).andReturn());
        assertThat(actual(usuario).isCorreoVerificado()).isFalse();
        String codigoCorreo = buzon.ultimo().codigo();
        assertThat(buzon.ultimo().destinatario()).isEqualTo(usuario.getCorreo());
        assertThat(buzon.ultimo().asunto()).isEqualTo("Confirma tu correo en My Home");
        assertThat(buzon.ultimo().texto()).contains("hora de Lima", "Mantenlo en privado");
        assertThat(buzon.ultimo().html()).contains(codigoCorreo, "hora de Lima", "Mantenlo en privado");
        assertThat(consultas.queryForObject("SELECT huella FROM verificaciones_correo", String.class)).hasSize(64).isNotEqualTo(codigoCorreo);
        navegador.perform(get(SEGURIDAD).session(verificar).with(como(usuario))).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("one-time-code")));
        navegador.perform(confirmar(SEGURIDAD, verificar, codigoCorreo).with(como(usuario))).andExpect(redirectedUrl(CUENTA));
        assertThat(actual(usuario).isCorreoVerificado()).isTrue();
        assertThat(actual(usuario).isDosPasos()).isFalse();

        var activar = sesion(navegador.perform(iniciar(usuario, "activar", CLAVE)).andExpect(redirectedUrl(SEGURIDAD)).andReturn());
        navegador.perform(confirmar(SEGURIDAD, activar, buzon.ultimo().codigo()).with(como(usuario)))
                .andExpect(redirectedUrl("/?vista=login"));
        assertThat(actual(usuario).isDosPasos()).isTrue();
        navegador.perform(get("/?vista=cuenta").with(como(usuario))).andExpect(redirectedUrl("/?vista=login"));
    }

    @Test
    void elIngresoQuedaAnonimoHastaConsumirElCodigoDelIntento() throws Exception {
        var cuenta = conDosPasos("INQUILINO");
        String destino = "/?vista=buscar&zona=Campoy";
        var primera = sesion(navegador.perform(login(cuenta).param("regreso", destino)).andExpect(redirectedUrl(INGRESO)).andReturn());
        String codigoPrimero = buzon.ultimo().codigo();
        var segunda = empezarIngreso(cuenta);
        String codigoSegundo = buzon.ultimo().codigo();
        assertThat(primera.getAttribute("SPRING_SECURITY_CONTEXT")).isNull();
        navegador.perform(get("/?vista=cuenta").session(primera)).andExpect(redirectedUrl("/?vista=login"));
        var soloContrasena = new UsuarioAutenticado(cuenta);
        navegador.perform(get("/?vista=cuenta").with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                soloContrasena, null, soloContrasena.getAuthorities())))).andExpect(redirectedUrl("/?vista=login"));
        navegador.perform(post(INGRESO).session(primera).param("codigo", codigoPrimero)).andExpect(status().isForbidden());
        if (!codigoPrimero.equals(codigoSegundo)) {
            navegador.perform(confirmar(INGRESO, segunda, codigoPrimero)).andExpect(flash().attribute("mensajeError", "El código no es correcto."));
        }
        String idPrevio = primera.getId();
        var acceso = navegador.perform(confirmar(INGRESO, primera, codigoPrimero).with(peticion -> {
            peticion.setRequestedSessionId(idPrevio);
            peticion.setRequestedSessionIdValid(true);
            return peticion;
        })).andExpect(redirectedUrl(destino)).andReturn();
        assertThat(sesion(acceso).getId()).isNotEqualTo(idPrevio);
        assertThat(sesion(acceso).getAttribute("SPRING_SECURITY_CONTEXT")).isNotNull();
        navegador.perform(confirmar(INGRESO, sesion(acceso), codigoPrimero)).andExpect(redirectedUrl("/?vista=login"));
    }

    @Test
    void reenvioConservaIntentosEInvalidaElCodigoAnterior() throws Exception {
        var cuenta = conDosPasos("INQUILINO");
        var sesion = empezarIngreso(cuenta);
        String inicial = buzon.ultimo().codigo();
        String incorrecto = codigoDistinto(inicial);
        for (int intento = 0; intento < 2; intento++) {
            navegador.perform(confirmar(INGRESO, sesion, incorrecto)).andExpect(redirectedUrl(INGRESO));
        }
        navegador.perform(postSeguro(INGRESO + "/reenviar").session(sesion)).andExpect(flash().attributeExists("mensajeError"));
        assertThat(buzon.recibidos()).hasSize(1);
        reloj.avanzar(Duration.ofMinutes(1));
        navegador.perform(postSeguro(INGRESO + "/reenviar").session(sesion)).andExpect(flash().attributeExists("mensajeExito"));
        String vigente = buzon.ultimo().codigo();
        assertThat(vigente).isNotEqualTo(inicial);
        for (int intento = 0; intento < 2; intento++) {
            navegador.perform(confirmar(INGRESO, sesion, inicial)).andExpect(redirectedUrl(INGRESO));
        }
        navegador.perform(confirmar(INGRESO, sesion, inicial)).andExpect(redirectedUrl("/?vista=login"));
        navegador.perform(confirmar(INGRESO, sesion, vigente)).andExpect(redirectedUrl("/?vista=login"));
        assertThat(sesion.getAttribute("SPRING_SECURITY_CONTEXT")).isNull();
    }

    @Test
    void toleraUnaCaidaDeEnvioYElCodigoVenceALosDiezMinutos() throws Exception {
        var usuario = conDosPasos("INQUILINO");
        buzon.responder(HttpStatus.SERVICE_UNAVAILABLE);
        var sesion = sesion(navegador.perform(login(usuario)).andExpect(redirectedUrl(INGRESO))
                .andExpect(flash().attributeExists("mensajeError")).andReturn());
        reloj.avanzar(Duration.ofMinutes(1));
        navegador.perform(postSeguro(INGRESO + "/reenviar").session(sesion)).andExpect(flash().attributeExists("mensajeExito"));
        reloj.avanzar(Duration.ofMinutes(10));
        navegador.perform(confirmar(INGRESO, sesion, buzon.ultimo().codigo()))
                .andExpect(flash().attribute("mensajeError", "El código venció. Solicita uno nuevo."));
        assertThat(sesion.getAttribute("SPRING_SECURITY_CONTEXT")).isNull();
        navegador.perform(postSeguro(INGRESO + "/reenviar").session(sesion)).andExpect(flash().attributeExists("mensajeExito"));
        navegador.perform(confirmar(INGRESO, sesion, buzon.ultimo().codigo())).andExpect(redirectedUrl("/?vista=panel"));
    }

    @Test
    void cambiarCorreoMantieneLosDosPasosYDesactivarlosRequiereOtroCodigo() throws Exception {
        var usuario = conDosPasos("INQUILINO");
        String nuevo = "nuevo@example.invalid";
        var sesion = sesion(navegador.perform(iniciar(usuario, "cambiar", CLAVE).param("nuevoCorreo", nuevo))
                .andExpect(redirectedUrl(SEGURIDAD)).andReturn());
        assertThat(buzon.ultimo().destinatario()).isEqualTo(usuario.getCorreo());
        navegador.perform(confirmar(SEGURIDAD, sesion, buzon.ultimo().codigo()).with(como(usuario))).andExpect(redirectedUrl(SEGURIDAD));
        assertThat(actual(usuario).getCorreo()).isEqualTo(usuario.getCorreo());
        assertThat(buzon.ultimo().destinatario()).isEqualTo(nuevo);
        navegador.perform(confirmar(SEGURIDAD, sesion, buzon.ultimo().codigo()).with(como(usuario)))
                .andExpect(redirectedUrl("/?vista=login"));
        var actual = actual(usuario);
        assertThat(actual.getCorreo()).isEqualTo(nuevo);
        assertThat(actual.isDosPasos()).isTrue();
        var desactivar = sesion(navegador.perform(iniciar(actual, "desactivar", CLAVE)).andExpect(redirectedUrl(SEGURIDAD)).andReturn());
        navegador.perform(confirmar(SEGURIDAD, desactivar, buzon.ultimo().codigo()).with(como(actual)))
                .andExpect(redirectedUrl("/?vista=login"));
        assertThat(actual(usuario).isDosPasos()).isFalse();
        navegador.perform(login(actual)).andExpect(redirectedUrl("/?vista=panel"));
    }

    @Test
    void invitacionYRevocacionConDosPasosSeConfirmanEnLaSesionQueLasInicio() throws Exception {
        var admin = designarPrincipal(conDosPasos("ADMIN"));
        String correo = "invitado@example.invalid";
        var sesion = sesion(navegador.perform(postSeguro("/admin/invitaciones").with(como(admin)).param("correo", correo)
                .param("contrasenaActual", CLAVE)).andExpect(redirectedUrl(INVITACION)).andReturn());
        assertThat(consultas.queryForObject("SELECT count(*) FROM invitaciones_administrativas", Integer.class)).isZero();
        navegador.perform(confirmar(INVITACION, new MockHttpSession(), buzon.ultimo().codigo()).with(como(admin)))
                .andExpect(flash().attributeExists("mensajeError"));
        navegador.perform(confirmar(INVITACION, sesion, buzon.ultimo().codigo()).with(como(admin)))
                .andExpect(flash().attributeExists("invitacionCreada"));
        Long id = consultas.queryForObject("SELECT id_invitacion FROM invitaciones_administrativas WHERE correo = ?", Long.class, correo);
        navegador.perform(postSeguro("/admin/invitaciones/revocar").with(como(admin)).session(sesion)
                .param("idInvitacion", id.toString()).param("contrasenaActual", CLAVE)).andExpect(redirectedUrl(INVITACION));
        assertThat(consultas.queryForObject("SELECT count(*) FROM invitaciones_administrativas WHERE revocada_en IS NOT NULL", Integer.class)).isZero();
        navegador.perform(confirmar(INVITACION, sesion, buzon.ultimo().codigo()).with(como(admin)))
                .andExpect(flash().attribute("mensajeExito", "Invitación revocada."));
    }

    @Test
    void elCodigoDeGestionIdentificaUnaAccionYElVetoInvalidaElIngresoPendiente() throws Exception {
        var principal = designarPrincipal(conDosPasos("ADMIN"));
        var afectada = conDosPasos("INQUILINO");
        var ingresoPendiente = empezarIngreso(afectada);
        String codigoIngreso = buzon.ultimo().codigo();
        String ruta = "/admin/cuentas/codigo";
        String fecha = LocalDateTime.now(ZoneId.of("America/Lima")).plusDays(1)
                .format(DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm"));
        var sesion = sesion(navegador.perform(postSeguro("/admin/cuentas/accion").with(como(principal))
                        .param("cuenta", afectada.getIdUsuario().toString()).param("operacion", "VETAR")
                        .param("contrasenaActual", CLAVE).param("vencimiento", fecha).param("motivo", "Motivo ficticio"))
                .andExpect(redirectedUrl(ruta)).andReturn());
        String codigo = buzon.ultimo().codigo();
        assertThat(buzon.ultimo().destinatario()).isEqualTo(principal.getCorreo());
        var vista = navegador.perform(get(ruta).session(sesion).with(como(principal))).andExpect(status().isOk())
                .andReturn();
        String intento = vista.getModelAndView().getModel().get("intentoCuenta").toString();
        assertThat(vista.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .contains(afectada.getCorreo(), "Confirma el veto de la cuenta");
        navegador.perform(confirmar(ruta, new MockHttpSession(), codigo).with(como(principal)).param("intento", intento))
                .andExpect(status().isConflict());
        navegador.perform(confirmar(ruta, sesion, codigo).with(como(principal)).param("intento", UUID.randomUUID().toString()))
                .andExpect(status().isConflict());
        navegador.perform(confirmar(ruta, sesion, codigoDistinto(codigo)).with(como(principal)).param("intento", intento))
                .andExpect(status().isBadRequest());
        assertThat(actual(afectada).getVetadoHasta()).isNull();
        navegador.perform(confirmar(ruta, sesion, codigo).with(como(principal)).param("intento", intento))
                .andExpect(flash().attribute("mensajeExito", "Se aplicó el veto de la cuenta."));
        assertThat(actual(afectada).getVetadoHasta()).isNotNull();
        navegador.perform(confirmar(ruta, sesion, codigo).with(como(principal)).param("intento", intento))
                .andExpect(status().isConflict());
        navegador.perform(confirmar(INGRESO, ingresoPendiente, codigoIngreso)).andExpect(redirectedUrl("/?vista=login"));
        assertThat(consultas.queryForObject("SELECT count(*) FROM verificaciones_correo WHERE id_usuario=?", Integer.class,
                afectada.getIdUsuario())).isZero();
    }

    private Usuario conDosPasos(String rol) {
        var usuario = cuenta("Cuenta con correo", rol);
        consultas.update("UPDATE usuarios SET dos_pasos = TRUE, correo_verificado_en = CURRENT_TIMESTAMP WHERE id_usuario = ?", usuario.getIdUsuario());
        return actual(usuario);
    }

    private Usuario actual(Usuario usuario) { return usuarios.findById(usuario.getIdUsuario()).orElseThrow(); }
    private MockHttpSession sesion(MvcResult respuesta) { return (MockHttpSession) respuesta.getRequest().getSession(false); }
    private MockHttpSession empezarIngreso(Usuario usuario) throws Exception {
        return sesion(navegador.perform(login(usuario)).andExpect(redirectedUrl(INGRESO)).andReturn());
    }
    private MockHttpServletRequestBuilder login(Usuario usuario) {
        return postSeguro("/login").param("correo", usuario.getCorreo()).param("password", CLAVE);
    }
    private MockHttpServletRequestBuilder iniciar(Usuario usuario, String accion, String clave) {
        return postSeguro(SEGURIDAD + "/iniciar").with(como(usuario)).param("accion", accion).param("actual", clave);
    }
    private MockHttpServletRequestBuilder confirmar(String ruta, MockHttpSession sesion, String codigo) {
        return postSeguro(ruta).session(sesion).param("codigo", codigo);
    }
    private MockHttpServletRequestBuilder postSeguro(String ruta) {
        return post(ruta).with(csrf()).with(peticion -> { peticion.setRemoteAddr(direccion); return peticion; });
    }
    private String codigoDistinto(String codigo) { return "000000".equals(codigo) ? "111111" : "000000"; }
}
