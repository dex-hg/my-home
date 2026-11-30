package pe.utp.myhome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.utp.myhome.correo.CapturaCorreoPruebas;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Import(CapturaCorreoPruebas.class)
@TestPropertySource(properties = {"myhome.correo.clave-codigos=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "myhome.correo.intervalo-avisos=PT1H"})
class ProteccionSolicitudesTest extends PruebasBackendBase {
    @Autowired CapturaCorreoPruebas.BuzonPruebas buzon;

    @BeforeEach
    void limpiarBuzon() { buzon.limpiar(); }

    @Test
    void unEnlaceNoPuedeMostrarAvisosDelSistema() throws Exception {
        navegador.perform(get("/").param("vista", "login")
                        .param("err", "Aviso externo").param("msg", "Confirmación externa"))
                .andExpect(status().isOk())
                .andExpect(model().attributeDoesNotExist("mensajeError", "mensajeExito"));
    }

    @Test
    void formularioDesdeOtroOrigenEsRechazado() throws Exception {
        navegador.perform(post("/registro").accept(MediaType.TEXT_HTML)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .header("Origin", "https://otro.example.invalid").header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unaCargaDeArchivosSinTokenSigueRechazada() throws Exception {
        navegador.perform(multipart("/publicar").accept(MediaType.TEXT_HTML).header("Sec-Fetch-Site", "same-origin"))
                .andExpect(status().isForbidden());
    }

    @Test
    void inclusoUnFormularioDelMismoOrigenRequiereToken() throws Exception {
        navegador.perform(post("/registro").header("Origin", "http://localhost")
                        .header("Referer", "http://localhost/?vista=registro"))
                .andExpect(status().isForbidden());
        navegador.perform(post("/login").header("Origin", "http://localhost").with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden());
    }

    @Test
    void tokenValidoPermiteClienteSinCabecerasDeNavegador() throws Exception {
        simularDniEncontrado("87777777");
        navegador.perform(post("/registro").with(csrf())
                .param("correo", "token@example.invalid").param("password", CLAVE)
                .param("dni", "87777777").param("rol", "INQUILINO"))
                .andExpect(redirectedUrl("/registro/codigo"));
        assertThat(buzon.ultimo().destinatario()).isEqualTo("token@example.invalid");
    }

    @Test
    void lasCredencialesSoloSeAceptanDentroDelFormulario() throws Exception {
        navegador.perform(post("/login").with(csrf()).queryParam("correo", "privado@example.invalid")
                        .param("password", CLAVE))
                .andExpect(status().isBadRequest());
        navegador.perform(post("/login").with(csrf()).param("correo", "privado@example.invalid", "segundo@example.invalid")
                        .param("password", CLAVE))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cancelarPorGetNoModificaRegistros() throws Exception {
        var usuario = cuenta("Usuario autenticado", "INQUILINO");
        navegador.perform(get("/visitas/cancelar?idCita=1").with(como(usuario)))
                .andExpect(status().isForbidden());
    }

    @Test
    void elLoginRenuevaElTokenYElCierreRequierePostConTokenVigente() throws Exception {
        var usuario = cuenta("Usuario con sesión", "INQUILINO");
        var sesion = new MockHttpSession();
        String anterior = tokenDeSesion(sesion);
        navegador.perform(post("/login").session(sesion).header("X-CSRF-TOKEN", anterior)
                        .param("correo", usuario.getCorreo()).param("password", CLAVE))
                .andExpect(redirectedUrl("/?vista=panel"));
        navegador.perform(get("/logout").session(sesion).header("Referer", "http://localhost/"))
                .andExpect(status().isForbidden());
        navegador.perform(post("/logout").session(sesion).header("X-CSRF-TOKEN", anterior))
                .andExpect(status().isForbidden());
        navegador.perform(post("/logout").session(sesion).header("X-CSRF-TOKEN", tokenDeSesion(sesion)))
                .andExpect(redirectedUrl("/?vista=inicio"));
    }

    @Test
    void registroRecuperaElFormularioDespuesDePerderLaSesion() throws Exception {
        String anterior = tokenDeSesion(new MockHttpSession());
        String correo = "propietario-recuperado@example.invalid";
        String dni = "87777776";
        var respuesta = navegador.perform(formulario("/registro", anterior)
                        .param("correo", correo).param("password", CLAVE).param("dni", dni).param("rol", "PROPIETARIO"))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl("/?vista=registro")).andReturn();
        assertThat(usuarios.buscarPorCorreo(correo)).isEmpty();

        var recuperada = (MockHttpSession) respuesta.getRequest().getSession(false);
        navegador.perform(get("/?vista=registro").session(recuperada))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("El formulario caducó.")))
                .andExpect(content().string(containsString("data-renovar-csrf=\"/sesion/csrf\"")));
        simularDniEncontrado(dni);
        navegador.perform(formulario("/registro", tokenDeSesion(recuperada)).session(recuperada)
                        .param("correo", correo).param("password", CLAVE).param("dni", dni).param("rol", "PROPIETARIO"))
                .andExpect(redirectedUrl("/registro/codigo"));
        assertThat(usuarios.buscarPorCorreo(correo)).isEmpty();
        navegador.perform(formulario("/registro/codigo", tokenDeSesion(recuperada)).session(recuperada)
                        .param("codigo", buzon.ultimo().codigo()))
                .andExpect(redirectedUrl("/?vista=panel"));
        assertThat(usuarios.buscarPorCorreo(correo).orElseThrow().getRol()).isEqualTo("PROPIETARIO");
    }

    @Test
    void verificacionDesdeUnaSesionPerdidaPideVolverAIngresar() throws Exception {
        String anterior = tokenDeSesion(new MockHttpSession());
        var respuesta = navegador.perform(formulario("/cuenta/seguridad/codigo/iniciar", anterior)
                        .param("accion", "verificar").param("actual", CLAVE))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl("/?vista=login")).andReturn();
        navegador.perform(get("/?vista=login").session((MockHttpSession) respuesta.getRequest().getSession(false)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tu sesión terminó. Inicia sesión para continuar.")));
        assertThat(consultas.queryForObject("SELECT count(*) FROM verificaciones_correo", Integer.class)).isZero();
    }

    @Test
    void cerrarUnaSesionPerdidaVuelveAlInicioConUnAviso() throws Exception {
        var respuesta = navegador.perform(formulario("/logout", tokenDeSesion(new MockHttpSession())))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl("/?vista=inicio")).andReturn();
        navegador.perform(get("/?vista=inicio").session((MockHttpSession) respuesta.getRequest().getSession(false)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Tu sesión ya terminó.")));
    }

    @Test
    void formularioViejoDeCierreMantieneUnaSesionAutenticada() throws Exception {
        var usuario = cuenta("Usuario que mantiene la sesión", "INQUILINO");
        var sesion = new MockHttpSession();
        String anterior = tokenDeSesion(sesion);
        navegador.perform(formulario("/login", anterior).session(sesion)
                        .param("correo", usuario.getCorreo()).param("password", CLAVE))
                .andExpect(redirectedUrl("/?vista=panel"));
        navegador.perform(formulario("/logout", anterior).session(sesion))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl("/?vista=cuenta"));
        navegador.perform(get("/?vista=cuenta").session(sesion))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Vuelve a pulsar Cerrar sesión.")));
    }

    @Test
    void protegeLaPaginaYLosEnlacesDeActivacionConCabeceras() throws Exception {
        navegador.perform(get("/?vista=login")).andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")))
                .andExpect(header().string("Content-Security-Policy", containsString("style-src 'self';")))
                .andExpect(header().string("Content-Security-Policy",
                        containsString("img-src 'self' data: blob: https://tile.openstreetmap.org;")))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(content().string(containsString("content=\"noindex, nofollow\"")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        navegador.perform(get("/activar-acceso").param("token", "invitacion-ficticia"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    private MockHttpServletRequestBuilder formulario(String ruta, String token) {
        return post(ruta).accept(MediaType.TEXT_HTML).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .header("Sec-Fetch-Site", "same-origin").param("_csrf", token);
    }

    private String tokenDeSesion(MockHttpSession sesion) throws Exception {
        byte[] respuesta = navegador.perform(get("/sesion/csrf").session(sesion)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.token").isNotEmpty()).andReturn().getResponse().getContentAsByteArray();
        return JsonMapper.shared().readTree(respuesta).path("token").stringValue();
    }
}
